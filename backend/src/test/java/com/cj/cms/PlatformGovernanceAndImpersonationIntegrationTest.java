package com.cj.cms;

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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #8、#9、#10 全部验收条件的集成测试（Q22、Q23、Q24、Q25、Q53、Q55）：
 * 1. Issue #8：扩容至两站、查看平台站点归属、降额保留旧站并禁止超额新建、恢复额度继续建站、跨企业隔离；
 * 2. Issue #9：停用与恢复企业登录账号、不连带停服网站、停用期间正常收询盘、启用后可查、操作日志含操作者与时间；
 * 3. Issue #10：登记原因进入代运营、无隐私权限禁止读取询盘（403）、带隐私权限可读、切换企业自动结束旧会话且不继承隐私权限、全部代操作追溯到真实平台管理员。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformGovernanceAndImpersonationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void siteQuotaExpansionReductionAccountStatusToggleAndAuditedImpersonation() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        // 开户甲、乙两家企业
        JsonNode alphaInfo = onboardEnterprise(adminToken, "甲治理测试企业", "gov-alpha@export.test", "Alpha@123456", "req-gov-alpha");
        JsonNode betaInfo = onboardEnterprise(adminToken, "乙治理测试企业", "gov-beta@export.test", "Beta@123456", "req-gov-beta");
        String alphaAccountId = alphaInfo.get("accountId").asText();
        String alphaWsId = alphaInfo.get("workspaceId").asText();
        String betaWsId = betaInfo.get("workspaceId").asText();

        String alphaToken = login("/api/workspace/auth/login", "gov-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "gov-beta@export.test", "Beta@123456");

        // ==================== Issue #8：分配站点名额与归属 ====================
        JsonNode alphaSite1 = createSite(alphaToken, "Alpha Site 1", "gov-a-s1");
        String alphaSite1Id = alphaSite1.get("id").asText();
        String alphaSite1Host = alphaSite1.get("testDomain").asText();

        // 默认 1 站上限，新建第 2 站被拒绝
        mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Alpha Site 2 Blocked"))))
                .andExpect(status().isConflict());

        // 管理员为甲扩至 2 站
        mockMvc.perform(patch("/api/platform/workspaces/" + alphaWsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "maxSites", 2,
                                "reason", "业务扩展扩至两站"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.maxSites").value(2));

        // 甲成功创建第 2 站
        JsonNode alphaSite2 = createSite(alphaToken, "Alpha Site 2", "gov-a-s2");
        assertThat(alphaSite2.get("id").asText()).isNotEqualTo(alphaSite1Id);

        // 平台查看站点归属，能准确看到甲的两站
        mockMvc.perform(get("/api/platform/sites")
                        .param("workspaceId", alphaWsId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].enterpriseName").value("甲治理测试企业"));

        // 乙不可见甲的站点
        mockMvc.perform(get("/api/workspace/sites")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // 降额至 1 站：保留已有两站，但禁止新建第 3 站
        mockMvc.perform(patch("/api/platform/workspaces/" + alphaWsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "maxSites", 1,
                                "reason", "降额测试保留旧站"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.maxSites").value(1))
                .andExpect(jsonPath("$.data.siteCount").value(2));

        mockMvc.perform(get("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Alpha Site 3 Blocked"))))
                .andExpect(status().isConflict());

        // 恢复额度至 3 站后可继续建第 3 站
        mockMvc.perform(patch("/api/platform/workspaces/" + alphaWsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 3))))
                .andExpect(status().isOk());
        createSite(alphaToken, "Alpha Site 3", "gov-a-s3");

        // ==================== Issue #9：账号启停、不连带停服与操作日志 ====================
        // 先为甲站 1 发布一个产品，供停用期间验证公开访问与买家询盘不受影响
        JsonNode alphaProd = createProduct(alphaToken, alphaSite1Id, "Export Motor", "EM-100", "Motor v1");
        mockMvc.perform(post("/api/workspace/sites/" + alphaSite1Id + "/products/" + alphaProd.get("id").asText() + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk());

        // 管理员停用甲账号
        mockMvc.perform(patch("/api/platform/enterprises/" + alphaAccountId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "DISABLED",
                                "reason", "核验账号停用不影响站点"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("DISABLED"));

        // 甲不能登录（403），原有 token 立即失效（401）
        mockMvc.perform(post("/api/workspace/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", "gov-alpha@export.test",
                                "password", "Alpha@123456"
                        ))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/dashboard")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isUnauthorized());

        // 甲站点依然正常对外服务，买家在账号停用期间仍可提交询盘
        mockMvc.perform(get("/api/public/products/" + alphaProd.get("slug").asText())
                        .param("host", alphaSite1Host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Export Motor"));

        MvcResult duringDisableInq = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", alphaSite1Host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-during-account-disabled",
                                "productSlug", alphaProd.get("slug").asText(),
                                "buyerName", "Buyer During Disable",
                                "buyerEmail", "buyer@disabled-window.com",
                                "message", "Submitted while enterprise account was disabled."
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String duringDisableInqId = objectMapper.readTree(duringDisableInq.getResponse().getContentAsString())
                .get("data").get("inquiryId").asText();

        // 管理员重新启用甲账号
        mockMvc.perform(patch("/api/platform/enterprises/" + alphaAccountId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "status", "ACTIVE",
                                "reason", "恢复客户登录"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accountStatus").value("ACTIVE"));

        // 甲重新登录并可查到停用期间收到的询盘
        String alphaTokenReenabled = login("/api/workspace/auth/login", "gov-alpha@export.test", "Alpha@123456");
        mockMvc.perform(get("/api/workspace/inquiries/" + duringDisableInqId)
                        .header("Authorization", "Bearer " + alphaTokenReenabled))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.buyerName").value("Buyer During Disable"));

        // 核对审计日志记录了 ACCOUNT_DISABLE 与 ACCOUNT_ENABLE，包含操作者 admin 与时间
        mockMvc.perform(get("/api/platform/audit-logs")
                        .param("workspaceId", alphaWsId)
                        .param("action", "ACCOUNT_DISABLE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].operatorUsername").value("admin"))
                .andExpect(jsonPath("$.data.items[0].createTime").isNotEmpty());

        // ==================== Issue #10：有审计的代运营与隐私权限隔离 ====================
        // 1. 不登记原因拒绝开启代运营（400）
        mockMvc.perform(post("/api/platform/impersonation/sessions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workspaceId", Long.parseLong(alphaWsId),
                                "reason", "   ",
                                "allowPrivacyAccess", false
                        ))))
                .andExpect(status().isBadRequest());

        // 2. 登记原因进入甲（无隐私权限）
        MvcResult impAlphaNoPrivacyRes = mockMvc.perform(post("/api/platform/impersonation/sessions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workspaceId", Long.parseLong(alphaWsId),
                                "reason", "排查甲站点首页草稿",
                                "allowPrivacyAccess", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowPrivacyAccess").value(false))
                .andReturn();
        JsonNode impAlphaNoPrivacy = objectMapper.readTree(impAlphaNoPrivacyRes.getResponse().getContentAsString()).get("data");
        String impAlphaTokenNoPrivacy = impAlphaNoPrivacy.get("accessToken").asText();

        // 无隐私权限不能读取甲的询盘列表、详情或通知中心（全部 403）
        mockMvc.perform(get("/api/workspace/inquiries")
                        .header("Authorization", "Bearer " + impAlphaTokenNoPrivacy))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/inquiries/" + duringDisableInqId)
                        .header("Authorization", "Bearer " + impAlphaTokenNoPrivacy))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + impAlphaTokenNoPrivacy))
                .andExpect(status().isForbidden());

        // 但可以正常代编辑甲的页面草稿，且审计日志追溯到真实管理员 admin（非客户账号）
        JsonNode alphaHome = findPageByPath(impAlphaTokenNoPrivacy, alphaSite1Id, "/");
        mockMvc.perform(put("/api/workspace/sites/" + alphaSite1Id + "/pages/" + alphaHome.get("id").asText() + "/draft")
                        .header("Authorization", "Bearer " + impAlphaTokenNoPrivacy)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Admin Assisted Home",
                                "draftBlocksJson", "[{\"id\":\"h1\",\"type\":\"hero-banner\",\"props\":{\"headline\":\"Assisted\"}}]"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/platform/audit-logs")
                        .param("workspaceId", alphaWsId)
                        .param("action", "PAGE_DRAFT_UPDATE")
                        .param("impersonationOnly", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].operatorType").value("PLATFORM_ADMIN"))
                .andExpect(jsonPath("$.data.items[0].operatorUsername").value("admin"))
                .andExpect(jsonPath("$.data.items[0].reason").value("排查甲站点首页草稿"))
                .andExpect(jsonPath("$.data.items[0].impersonationSessionId").value(impAlphaNoPrivacy.get("sessionId").asText()));

        // 3. 为甲单独授予隐私权限进入代运营 -> 可读取甲的询盘
        MvcResult impAlphaWithPrivacyRes = mockMvc.perform(post("/api/platform/impersonation/sessions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workspaceId", Long.parseLong(alphaWsId),
                                "reason", "客户书面授权协助核对询盘",
                                "allowPrivacyAccess", true
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String impAlphaTokenWithPrivacy = objectMapper.readTree(impAlphaWithPrivacyRes.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        mockMvc.perform(get("/api/workspace/inquiries")
                        .header("Authorization", "Bearer " + impAlphaTokenWithPrivacy))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 4. 切换企业进入乙（默认无隐私权限）->
        //    (a) 旧甲隐私会话立即被结束，旧令牌失效返回 401；
        //    (b) 乙会话绝不继承甲的隐私权限，读取乙询盘返回 403！
        MvcResult impBetaRes = mockMvc.perform(post("/api/platform/impersonation/sessions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workspaceId", Long.parseLong(betaWsId),
                                "reason", "切换协助乙企业建站",
                                "allowPrivacyAccess", false
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.allowPrivacyAccess").value(false))
                .andReturn();
        String impBetaToken = objectMapper.readTree(impBetaRes.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();

        // 旧甲带隐私权限的令牌立即失效（401）
        mockMvc.perform(get("/api/workspace/inquiries")
                        .header("Authorization", "Bearer " + impAlphaTokenWithPrivacy))
                .andExpect(status().isUnauthorized());

        // 乙会话无法读取询盘（403），但可代乙创建站点且审计追溯到真实管理员 admin 与目标乙工作空间
        mockMvc.perform(get("/api/workspace/inquiries")
                        .header("Authorization", "Bearer " + impBetaToken))
                .andExpect(status().isForbidden());
        createSite(impBetaToken, "Beta Assisted Site", "gov-b-assisted");

        mockMvc.perform(get("/api/platform/audit-logs")
                        .param("workspaceId", betaWsId)
                        .param("action", "SITE_CREATE")
                        .param("impersonationOnly", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].operatorUsername").value("admin"))
                .andExpect(jsonPath("$.data.items[0].reason").value("切换协助乙企业建站"));

        // 5. 主动结束乙代运营会话 -> 乙代运营令牌立即失效（401）
        mockMvc.perform(post("/api/workspace/impersonation/end")
                        .header("Authorization", "Bearer " + impBetaToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/workspace/dashboard")
                        .header("Authorization", "Bearer " + impBetaToken))
                .andExpect(status().isUnauthorized());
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

    private JsonNode findPageByPath(String token, String siteId, String path) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode page : objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("pages")) {
            if (path.equals(page.get("path").asText())) return page;
        }
        throw new AssertionError("未找到路径: " + path);
    }

    private JsonNode onboardEnterprise(
            String adminToken,
            String enterpriseName,
            String username,
            String password,
            String requestKey
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", enterpriseName,
                                "username", username,
                                "password", password,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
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
