package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteInquiry;
import com.cj.cms.mapper.SiteInquiryMapper;
import com.cj.cms.mapper.SiteMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #6 全部验收条件的集成测试（Q17、Q48、Q57）：
 * 1. 产品详情提交询价，后台可核对原产品快照、来源标记与完整留言，后续产品更新不改写历史快照；
 * 2. 超时重试（顺序与并发）严格只入库一条；
 * 3. 校验失败、未发布产品及停服站点均拒绝入库并返回明确错误；
 * 4. 买家再次主动提交更换新幂等键产生独立询盘，分页总数严格覆盖授权范围；
 * 5. 跨工作空间完全隔离。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SiteInquiryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SiteInquiryMapper siteInquiryMapper;

    @Autowired
    private SiteMapper siteMapper;

    @Test
    void submitRetryIndependentInquirySnapshotIsolationAndPagination() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "甲询盘测试公司", "inq-alpha@export.test", "Alpha@123456", "req-inq-alpha");
        onboardEnterprise(adminToken, "乙询盘测试公司", "inq-beta@export.test", "Beta@123456", "req-inq-beta");

        String alphaToken = login("/api/workspace/auth/login", "inq-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "inq-beta@export.test", "Beta@123456");

        JsonNode alphaSite = createSite(alphaToken, "Alpha Machinery", "site-inq-alpha");
        String alphaSiteId = alphaSite.get("id").asText();
        String alphaDomain = alphaSite.get("testDomain").asText();

        // 创建未发布产品 A 与已发布产品 B
        JsonNode prodA = createProduct(alphaToken, alphaSiteId, "Unpublished A", "UA-1", "Draft");
        JsonNode prodB = createProduct(alphaToken, alphaSiteId, "Hydraulic Valve B", "HV-500", "Export v1");
        String prodBId = prodB.get("id").asText();
        String prodBSlug = prodB.get("slug").asText();

        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk());

        // 1. 失败场景：非法邮箱返回 400；对未发布产品 A 提交返回 404；均不入库
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", alphaDomain)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-invalid-1",
                                "productSlug", prodBSlug,
                                "buyerName", "John",
                                "buyerEmail", "not-an-email",
                                "message", "Quote please"
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", alphaDomain)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-draft-prod-1",
                                "productSlug", prodA.get("slug").asText(),
                                "buyerName", "John",
                                "buyerEmail", "john@buyer.com",
                                "message", "Trying draft product"
                        ))))
                .andExpect(status().isNotFound());

        assertThat(countSiteInquiries(alphaSiteId)).isEqualTo(0L);

        // 2. 正常提交询价（含来源 URL、UTM 与 Referrer）
        String inquiryPayload1 = objectMapper.writeValueAsString(Map.ofEntries(
                Map.entry("submissionKey", "inq-retry-key-001"),
                Map.entry("productSlug", prodBSlug),
                Map.entry("buyerName", "Alice Smith"),
                Map.entry("buyerEmail", "alice@globalbuyer.com"),
                Map.entry("buyerCompany", "Global Sourcing LLC"),
                Map.entry("buyerPhone", "+1 555-0199"),
                Map.entry("quantity", "100 units"),
                Map.entry("message", "Please quote FOB Ningbo for 100 units of HV-500."),
                Map.entry("sourcePageUrl", "https://" + alphaDomain + "/products/" + prodBSlug + "?utm_source=google&utm_medium=cpc&utm_campaign=valve_q1"),
                Map.entry("sourcePath", "/products/" + prodBSlug + "?utm_source=google"),
                Map.entry("utmSource", "google"),
                Map.entry("utmMedium", "cpc"),
                Map.entry("utmCampaign", "valve_q1"),
                Map.entry("referrerUrl", "https://www.google.com/"),
                Map.entry("visitorKey", "visitor-alice-01")
        ));

        MvcResult firstSubmit = mockMvc.perform(post("/api/public/inquiries")
                        .header("X-Forwarded-Host", alphaDomain)
                        .header("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inquiryPayload1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andReturn();
        String firstInquiryId = objectMapper.readTree(firstSubmit.getResponse().getContentAsString())
                .get("data").get("inquiryId").asText();

        // 3. 模拟超时重试（使用同一 submissionKey）：返回相同 inquiryId，数据库中仅 1 条
        mockMvc.perform(post("/api/public/inquiries")
                        .header("X-Forwarded-Host", alphaDomain)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(inquiryPayload1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inquiryId").value(firstInquiryId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));
        assertThat(countSiteInquiries(alphaSiteId)).isEqualTo(1L);

        // 4. 更新产品 B 并重新发布至 v2 -> 核对历史询盘依然保留 v1 的原产品名称与型号快照
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId)
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Hydraulic Valve B Renamed v2",
                                "modelNo", "HV-900",
                                "description", "New v2",
                                "expectedVersion", 0
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/inquiries/" + firstInquiryId)
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productName").value("Hydraulic Valve B"))
                .andExpect(jsonPath("$.data.productModelNo").value("HV-500"))
                .andExpect(jsonPath("$.data.productVersionNo").value(1))
                .andExpect(jsonPath("$.data.utmSource").value("google"))
                .andExpect(jsonPath("$.data.utmMedium").value("cpc"))
                .andExpect(jsonPath("$.data.utmCampaign").value("valve_q1"))
                .andExpect(jsonPath("$.data.referrerUrl").value("https://www.google.com/"))
                .andExpect(jsonPath("$.data.message").value("Please quote FOB Ningbo for 100 units of HV-500."))
                .andExpect(jsonPath("$.data.status").value("NEW"));

        // 标记已读
        mockMvc.perform(patch("/api/workspace/inquiries/" + firstInquiryId + "/read")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("READ"));

        // 5. 买家再次主动提交（新 submissionKey）-> 产生独立询盘（关联此时最新的 v2 快照）
        MvcResult secondSubmit = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", alphaDomain)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-second-active-002",
                                "productSlug", prodBSlug,
                                "buyerName", "Alice Smith",
                                "buyerEmail", "alice@globalbuyer.com",
                                "message", "Second active inquiry for HV-900."
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andReturn();
        String secondInquiryId = objectMapper.readTree(secondSubmit.getResponse().getContentAsString())
                .get("data").get("inquiryId").asText();
        assertThat(secondInquiryId).isNotEqualTo(firstInquiryId);
        assertThat(countSiteInquiries(alphaSiteId)).isEqualTo(2L);

        // 核对分页与跨分页总数
        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("page", "1")
                        .param("pageSize", "1")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(secondInquiryId))
                .andExpect(jsonPath("$.data.items[0].productVersionNo").value(2));

        // 6. 跨工作空间隔离：乙看不到甲的任何询盘，也不能越权查看详情或按甲的 siteId 筛选
        mockMvc.perform(get("/api/workspace/inquiries")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));

        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("siteId", alphaSiteId)
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/workspace/inquiries/" + firstInquiryId)
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        // 7. 停服后不能继续提交询盘
        Site alphaEntity = siteMapper.selectById(Long.parseLong(alphaSiteId));
        alphaEntity.setServiceStatus("MANUAL_SUSPENDED");
        siteMapper.updateById(alphaEntity);

        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", alphaDomain)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-suspended-003",
                                "productSlug", prodBSlug,
                                "buyerName", "Bob",
                                "buyerEmail", "bob@buyer.com",
                                "message", "After suspend"
                        ))))
                .andExpect(status().isNotFound());
        assertThat(countSiteInquiries(alphaSiteId)).isEqualTo(2L);
    }

    @Test
    void concurrentRetryWithSameSubmissionKeyPersistsOnlyOneInquiry() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "并发询盘公司", "inq-conc@export.test", "Conc@123456", "req-inq-conc");
        String token = login("/api/workspace/auth/login", "inq-conc@export.test", "Conc@123456");

        JsonNode site = createSite(token, "Concurrent Inquiry Site", "site-inq-conc");
        String siteId = site.get("id").asText();
        String host = site.get("testDomain").asText();
        JsonNode prod = createProduct(token, siteId, "CNC Cutter", "CC-9", "Desc");
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + prod.get("id").asText() + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        String payload = objectMapper.writeValueAsString(Map.of(
                "submissionKey", "inq-concurrent-same-key",
                "productSlug", prod.get("slug").asText(),
                "buyerName", "Concurrent Buyer",
                "buyerEmail", "conc@buyer.com",
                "message", "Timeout retry burst"
        ));

        int threads = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<String>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/public/inquiries")
                                .param("host", host)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(payload))
                        .andReturn();
                assertThat(res.getResponse().getStatus()).isEqualTo(200);
                return objectMapper.readTree(res.getResponse().getContentAsString())
                        .get("data").get("inquiryId").asText();
            });
        }

        List<Future<String>> futures = tasks.stream().map(executor::submit).toList();
        ready.await();
        start.countDown();

        Set<String> returnedIds = new HashSet<>();
        for (Future<String> future : futures) {
            returnedIds.add(future.get());
        }
        executor.shutdown();

        assertThat(returnedIds).hasSize(1);
        assertThat(countSiteInquiries(siteId)).isEqualTo(1L);
    }

    private Long countSiteInquiries(String siteId) {
        return siteInquiryMapper.selectCount(
                new LambdaQueryWrapper<SiteInquiry>().eq(SiteInquiry::getSiteId, Long.parseLong(siteId))
        );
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
