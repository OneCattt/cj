package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.mapper.SiteInquiryMapper;
import com.cj.cms.service.EmailDeliveryGateway;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #7（询盘双渠道提醒 · Q57）全部验收条件的集成测试：
 * 1. 业务员同时收到站内通知与邮件提醒，通知可按 sourceId 追溯到原询盘；
 * 2. 邮件通道故障时买家仍正常收到 200 成功确认（不提示重新提交），询盘与站内通知均正常入库可查；
 * 3. 邮件通道恢复后人工补发成功，原询盘绝不重复入库，已发送任务幂等不再重复发信。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InquiryNotificationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SiteInquiryMapper siteInquiryMapper;

    @MockitoBean
    private EmailDeliveryGateway emailDeliveryGateway;

    @Test
    void dualChannelDeliveryAndFailureRecoveryWithoutDuplicateInquiry() throws Exception {
        reset(emailDeliveryGateway);

        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "双渠道提醒公司", "sales-p7@export.test", "Sales@123456", "req-p7-sales");
        String salesToken = login("/api/workspace/auth/login", "sales-p7@export.test", "Sales@123456");

        JsonNode site = createSite(salesToken, "P7 Export Site", "site-p7");
        String siteId = site.get("id").asText();
        String host = site.get("testDomain").asText();

        JsonNode prod = createProduct(salesToken, siteId, "Laser Welder", "LW-2000", "Handheld welder");
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + prod.get("id").asText() + "/publish")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk());

        // 1. 邮件通道正常：买家提交询盘 -> 同时收到站内通知与真实邮件投递
        doNothing().when(emailDeliveryGateway).sendPlainText(anyString(), anyString(), anyString());

        String firstPayload = objectMapper.writeValueAsString(Map.of(
                "submissionKey", "p7-inq-ok-1",
                "productSlug", prod.get("slug").asText(),
                "buyerName", "David Lee",
                "buyerEmail", "david@importer.com",
                "message", "Need FOB quote for LW-2000."
        ));
        MvcResult firstRes = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andReturn();
        String firstInquiryId = objectMapper.readTree(firstRes.getResponse().getContentAsString())
                .get("data").get("inquiryId").asText();

        // 幂等重试同一询盘不重复发邮件
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(firstPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        verify(emailDeliveryGateway, times(1))
                .sendPlainText(eq("sales-p7@export.test"), contains("Laser Welder"), contains("David Lee"));

        MvcResult centerRes1 = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.failedEmailCount").value(0))
                .andExpect(jsonPath("$.data.notifications[0].sourceType").value("INQUIRY"))
                .andExpect(jsonPath("$.data.notifications[0].sourceId").value(firstInquiryId))
                .andExpect(jsonPath("$.data.emailDeliveries[0].sourceId").value(firstInquiryId))
                .andExpect(jsonPath("$.data.emailDeliveries[0].status").value("SENT"))
                .andReturn();
        String firstNotifId = objectMapper.readTree(centerRes1.getResponse().getContentAsString())
                .get("data").get("notifications").get(0).get("id").asText();

        mockMvc.perform(patch("/api/workspace/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        // 2. 模拟 SMTP 故障：买家提交第二条询盘仍返回 200（绝不提示买家重新提交），询盘与站内通知可查
        doThrow(new MailSendException("SMTP connection refused"))
                .when(emailDeliveryGateway).sendPlainText(anyString(), anyString(), anyString());

        MvcResult secondRes = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "p7-inq-mail-fail-2",
                                "productSlug", prod.get("slug").asText(),
                                "buyerName", "Emma Chen",
                                "buyerEmail", "emma@eu-trade.de",
                                "message", "Requesting CE certificate and price list."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andReturn();
        String secondInquiryId = objectMapper.readTree(secondRes.getResponse().getContentAsString())
                .get("data").get("inquiryId").asText();

        // 核对询盘已入库可查
        mockMvc.perform(get("/api/workspace/inquiries/" + secondInquiryId)
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buyerName").value("Emma Chen"));

        // 核对通知中心：站内通知已生成，邮件任务记录为 FAILED 且保留错误类型与原因
        MvcResult centerRes2 = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(1))
                .andExpect(jsonPath("$.data.failedEmailCount").value(1))
                .andExpect(jsonPath("$.data.notifications[0].sourceId").value(secondInquiryId))
                .andExpect(jsonPath("$.data.emailDeliveries[0].sourceId").value(secondInquiryId))
                .andExpect(jsonPath("$.data.emailDeliveries[0].status").value("FAILED"))
                .andExpect(jsonPath("$.data.emailDeliveries[0].attemptCount").value(1))
                .andExpect(jsonPath("$.data.emailDeliveries[0].lastErrorMessage").value(org.hamcrest.Matchers.containsString("SMTP connection refused")))
                .andReturn();
        String failedTaskId = objectMapper.readTree(centerRes2.getResponse().getContentAsString())
                .get("data").get("emailDeliveries").get(0).get("id").asText();

        // 3. 恢复 SMTP 通道后手动补发 -> 成功置为 SENT，且询盘总数仍严格为 2（绝不重复入库）
        reset(emailDeliveryGateway);
        doNothing().when(emailDeliveryGateway).sendPlainText(anyString(), anyString(), anyString());

        mockMvc.perform(post("/api/workspace/notifications/email-tasks/" + failedTaskId + "/retry")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SENT"))
                .andExpect(jsonPath("$.data.attemptCount").value(2))
                .andExpect(jsonPath("$.data.sourceId").value(secondInquiryId));

        // 再次点击补发已发送任务：幂等不重复发送
        mockMvc.perform(post("/api/workspace/notifications/email-tasks/" + failedTaskId + "/retry")
                        .header("Authorization", "Bearer " + salesToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SENT"))
                .andExpect(jsonPath("$.data.attemptCount").value(2));

        verify(emailDeliveryGateway, times(1))
                .sendPlainText(eq("sales-p7@export.test"), contains("Laser Welder"), contains("Emma Chen"));

        Long persistedInquiryCount = siteInquiryMapper.selectCount(
                new LambdaQueryWrapper<SiteInquiry>().eq(SiteInquiry::getSiteId, Long.parseLong(siteId))
        );
        assertThat(persistedInquiryCount).isEqualTo(2L);
    }

    private JsonNode createProduct(String token, String siteId, String name, String modelNo, String desc) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "modelNo", modelNo,
                                "description", desc
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }

    private JsonNode createSite(String token, String name, String requestKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }

    private void onboardEnterprise(
            String adminToken,
            String enterpriseName,
            String username,
            String password,
            String requestKey
    ) throws Exception {
        mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", enterpriseName,
                                "username", username,
                                "password", password,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk());
    }

    private String login(String path, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }
}
