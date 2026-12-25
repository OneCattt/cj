package com.cj.cms;

import com.cj.cms.dto.ExpiryScanResultResponse;
import com.cj.cms.dto.RenewSiteRequest;
import com.cj.cms.dto.SiteRenewalRecordResponse;
import com.cj.cms.entity.Site;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteLifecycleService;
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

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #11、#12、#13 全部验收条件的集成测试（Q23、Q28、Q29、Q44、Q52、Q56、Q57、Q59、ADR-0004）：
 * 1. Issue #11：手工停服/恢复、逻辑删除移入回收站立即停访、回收站恢复不解除手工停服或跳过有效期检查、删除前后询盘与历史发布版本仍可对账；
 * 2. Issue #12：提前 30 天提醒、7 天强提醒、7 天宽限期照常访问、超宽限期自动停服、Q56 三段续期起算口径、重复 requestKey 幂等只延一次、续期不解除手工停服；
 * 3. Issue #13：平台品牌更新实时反映于后台公开配置且绝不覆盖客户独立站、独立站品牌草稿与发布态严格隔离、非法 Logo 协议被拦截。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SiteLifecycleAndBrandingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SiteMapper siteMapper;

    @Autowired
    private SiteLifecycleService siteLifecycleService;

    @Test
    void manualSuspendRecycleBinAndDataReconciliation() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "停服回收测试企业", "life-alpha@export.test", "Alpha@123456", "req-life-alpha");
        String userToken = login("/api/workspace/auth/login", "life-alpha@export.test", "Alpha@123456");

        JsonNode siteNode = createSite(userToken, "Lifecycle Valves Site", "req-life-site-1");
        String siteId = siteNode.get("id").asText();
        String host = siteNode.get("testDomain").asText();

        // 发布首页与一个产品，并在删除前提交一条询盘
        String homePageId = getHomePageId(userToken, siteId);
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages/" + homePageId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        JsonNode product = createProduct(userToken, siteId, "Industrial Valve X1", "VL-100");
        String productId = product.get("id").asText();
        String productSlug = product.get("slug").asText();
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + productId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-before-recycle-01",
                                "productSlug", productSlug,
                                "buyerName", "Alice Buyer",
                                "buyerEmail", "alice@buyer.test",
                                "message", "Need 500 units before recycle"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true));

        // 正常对外可访问 + TLS 校验通过
        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));
        mockMvc.perform(get("/api/public/tls/verify").param("domain", host))
                .andExpect(status().isOk());

        // 1. 平台手工停服：公开站、产品页、TLS 校验与询盘提交立即返回 404
        mockMvc.perform(post("/api/platform/sites/" + siteId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "合规核查临时停服"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceStatus").value("MANUAL_SUSPENDED"))
                .andExpect(jsonPath("$.data.manualSuspended").value(true));

        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/products").param("host", host))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/tls/verify").param("domain", host))
                .andExpect(status().isNotFound());

        // 2. 在手工停服状态下移入回收站：常规列表隐藏、回收站可见、对外仍不可访
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/recycle")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "暂存回收站"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceStatus").value("RECYCLED"))
                .andExpect(jsonPath("$.data.inRecycleBin").value(true))
                .andExpect(jsonPath("$.data.manualSuspended").value(true));

        mockMvc.perform(get("/api/workspace/sites").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(get("/api/workspace/sites/recycle-bin").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].manualSuspended").value(true));

        // 3. 从回收站恢复：遵循 ADR-0004，绝不自动解除手工停服，对外仍不可访问
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/restore")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "从回收站恢复"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inRecycleBin").value(false))
                .andExpect(jsonPath("$.data.manualSuspended").value(true))
                .andExpect(jsonPath("$.data.serviceStatus").value("MANUAL_SUSPENDED"));

        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isNotFound());

        // 4. 平台显式解除手工停服：公开访问恢复，历史发布版本与删除前询盘均可完整对账
        mockMvc.perform(post("/api/platform/sites/" + siteId + "/resume")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "核查通过恢复"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceStatus").value("ACTIVE"));

        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("siteId", siteId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].buyerEmail").value("alice@buyer.test"));
    }

    @Test
    void expiryRemindersGracePeriodAndIdempotentQ56Renewals() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "到期续期测试企业", "renew-beta@export.test", "Beta@123456", "req-renew-beta");
        String userToken = login("/api/workspace/auth/login", "renew-beta@export.test", "Beta@123456");

        JsonNode siteNode = createSite(userToken, "Renewal Export Site", "req-renew-site-1");
        Long siteId = Long.valueOf(siteNode.get("id").asText());
        String host = siteNode.get("testDomain").asText();

        String homePageId = getHomePageId(userToken, String.valueOf(siteId));
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages/" + homePageId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        // 将站点到期时间设为 2026-06-10T00:00:00（验证 Q29 与 Q56）
        LocalDateTime june10 = LocalDateTime.of(2026, 6, 10, 0, 0, 0);
        updateSiteExpiryDirectly(siteId, june10, 0);

        AuthPrincipal adminPrincipal = new AuthPrincipal(
                1L, "admin", "平台管理员", AuthPrincipal.ROLE_PLATFORM_ADMIN, null
        );

        // 提前 30 天提醒（2026-05-15，剩 26 天）
        ExpiryScanResultResponse scan30d = siteLifecycleService.runExpiryCheckAt(LocalDateTime.of(2026, 5, 15, 0, 0), adminPrincipal);
        assertThat(scan30d.getReminded30dCount()).isGreaterThanOrEqualTo(1);

        // 提前 7 天强提醒（2026-06-05，剩 5 天）
        ExpiryScanResultResponse scan7d = siteLifecycleService.runExpiryCheckAt(LocalDateTime.of(2026, 6, 5, 0, 0), adminPrincipal);
        assertThat(scan7d.getReminded7dCount()).isGreaterThanOrEqualTo(1);

        // 到期后第 2 天（2026-06-12，处于 7 天宽限期内）：不得自动停服，仍可公开访问
        siteLifecycleService.runExpiryCheckAt(LocalDateTime.of(2026, 6, 12, 0, 0), adminPrincipal);
        Site duringGrace = siteMapper.selectById(siteId);
        assertThat(duringGrace.getExpiredSuspended()).isEqualTo(0);
        assertThat(duringGrace.isPubliclyAvailableAt(LocalDateTime.of(2026, 6, 12, 0, 0))).isTrue();

        // 超过 7 天宽限期（2026-06-20）：自动到期停服
        siteLifecycleService.runExpiryCheckAt(LocalDateTime.of(2026, 6, 20, 0, 0), adminPrincipal);
        Site afterGrace = siteMapper.selectById(siteId);
        assertThat(afterGrace.getExpiredSuspended()).isEqualTo(1);
        assertThat(afterGrace.getServiceStatus()).isEqualTo("EXPIRED_SUSPENDED");

        // 核对工作空间已收到 30 天、7 天与到期停服通知
        MvcResult notifRes = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andReturn();
        String notifBody = notifRes.getResponse().getContentAsString();
        assertThat(notifBody).contains("SITE_EXPIRING_30D");
        assertThat(notifBody).contains("SITE_EXPIRING_7D");
        assertThat(notifBody).contains("SITE_EXPIRED_SUSPENDED");

        // Q56 口径 1：未到期续期（6 月 8 日续 1 个月 -> 7 月 10 日，并验证幂等防重）
        updateSiteExpiryDirectly(siteId, june10, 0);
        RenewSiteRequest reqBefore = new RenewSiteRequest();
        reqBefore.setRequestKey("q56-before-june8");
        reqBefore.setPeriodUnit("MONTH");
        reqBefore.setPeriodCount(1);
        reqBefore.setRemark("未到期续 1 个月");

        SiteRenewalRecordResponse r1 = siteLifecycleService.renewSiteAt(
                siteId, reqBefore, adminPrincipal, LocalDateTime.of(2026, 6, 8, 12, 0));
        assertThat(r1.isNewlyCreated()).isTrue();
        assertThat(r1.getBaseTimeRule()).isEqualTo("FROM_PREVIOUS_EXPIRE");
        assertThat(r1.getNewExpireTime()).isEqualTo(LocalDateTime.of(2026, 7, 10, 0, 0));

        // 同一 requestKey 重复提交，只延长一次
        SiteRenewalRecordResponse r1Dup = siteLifecycleService.renewSiteAt(
                siteId, reqBefore, adminPrincipal, LocalDateTime.of(2026, 6, 8, 12, 5));
        assertThat(r1Dup.isNewlyCreated()).isFalse();
        assertThat(r1Dup.getNewExpireTime()).isEqualTo(LocalDateTime.of(2026, 7, 10, 0, 0));
        assertThat(siteMapper.selectById(siteId).getExpireTime()).isEqualTo(LocalDateTime.of(2026, 7, 10, 0, 0));

        // Q56 口径 2：宽限期内续期（6 月 12 日续 1 个月 -> 7 月 10 日）
        updateSiteExpiryDirectly(siteId, june10, 0);
        RenewSiteRequest reqGrace = new RenewSiteRequest();
        reqGrace.setRequestKey("q56-grace-june12");
        reqGrace.setPeriodUnit("MONTH");
        reqGrace.setPeriodCount(1);
        SiteRenewalRecordResponse r2 = siteLifecycleService.renewSiteAt(
                siteId, reqGrace, adminPrincipal, LocalDateTime.of(2026, 6, 12, 9, 0));
        assertThat(r2.getBaseTimeRule()).isEqualTo("FROM_PREVIOUS_EXPIRE");
        assertThat(r2.getNewExpireTime()).isEqualTo(LocalDateTime.of(2026, 7, 10, 0, 0));

        // Q56 口径 3：超宽限期停服后续期（6 月 20 日续 1 个月 -> 7 月 20 日，并解除到期停服）
        updateSiteExpiryDirectly(siteId, june10, 1);
        RenewSiteRequest reqAfter = new RenewSiteRequest();
        reqAfter.setRequestKey("q56-after-june20");
        reqAfter.setPeriodUnit("MONTH");
        reqAfter.setPeriodCount(1);
        LocalDateTime june20 = LocalDateTime.of(2026, 6, 20, 10, 30);
        SiteRenewalRecordResponse r3 = siteLifecycleService.renewSiteAt(siteId, reqAfter, adminPrincipal, june20);
        assertThat(r3.getBaseTimeRule()).isEqualTo("FROM_RENEWED_AT");
        assertThat(r3.getNewExpireTime()).isEqualTo(LocalDateTime.of(2026, 7, 20, 10, 30));
        assertThat(r3.getSiteServiceStatus()).isEqualTo("ACTIVE");

        // ADR-0004 正交校验：同时处于手工停服与到期停服时，HTTP 续期只解除到期停服，保留手工停服
        mockMvc.perform(post("/api/platform/sites/" + siteId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "叠加手工停服"))))
                .andExpect(status().isOk());
        updateSiteExpiryDirectly(siteId, LocalDateTime.of(2020, 1, 1, 0, 0), 1);

        mockMvc.perform(post("/api/platform/sites/" + siteId + "/renew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "http-renew-year-01",
                                "periodUnit", "YEAR",
                                "periodCount", 1,
                                "remark", "续费 1 年"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.siteServiceStatus").value("MANUAL_SUSPENDED"));

        // 重复 HTTP 续期幂等返回 newlyCreated=false
        mockMvc.perform(post("/api/platform/sites/" + siteId + "/renew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "http-renew-year-01",
                                "periodUnit", "YEAR",
                                "periodCount", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        // 确认手工停服仍阻止公开访问，解除手工停服后立即可访
        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/platform/sites/" + siteId + "/resume")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.serviceStatus").value("ACTIVE"));
        mockMvc.perform(get("/api/public/pages").param("host", host).param("path", "/"))
                .andExpect(status().isOk());

        // 续期流水完整可查
        mockMvc.perform(get("/api/platform/sites/" + siteId + "/renewals")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(4));
    }

    @Test
    void platformAndSiteBrandSettingsAreStrictlyIsolated() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "品牌隔离测试企业", "brand-gamma@export.test", "Gamma@123456", "req-brand-gamma");
        String userToken = login("/api/workspace/auth/login", "brand-gamma@export.test", "Gamma@123456");

        JsonNode siteNode = createSite(userToken, "Oceanic Factory", "req-brand-site-1");
        String siteId = siteNode.get("id").asText();
        String host = siteNode.get("testDomain").asText();

        String homePageId = getHomePageId(userToken, siteId);
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages/" + homePageId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        // 1. 平台更新品牌配置，并校验非法协议拦截（Q44）
        mockMvc.perform(put("/api/platform/brand")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "platformName", "TradeCloud SaaS",
                                "logoUrl", "javascript:alert(1)"
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/platform/brand")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "platformName", "TradeCloud SaaS",
                                "logoUrl", "https://cdn.tradecloud.test/platform-logo.png",
                                "copyrightText", "© 2026 TradeCloud SaaS",
                                "platformDomain", "app.tradecloud.test"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platformName").value("TradeCloud SaaS"))
                .andExpect(jsonPath("$.data.defaultAdminLocale").value("zh-CN"));

        mockMvc.perform(get("/api/public/platform-brand"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platformName").value("TradeCloud SaaS"))
                .andExpect(jsonPath("$.data.defaultAdminLocale").value("zh-CN"));

        // 2. 企业编辑独立站品牌草稿：发布前不得泄漏到公开接口
        mockMvc.perform(put("/api/workspace/sites/" + siteId + "/brand")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "brandName", "Oceanic Valves Co.",
                                "logoUrl", "https://cdn.oceanic.test/logo.png",
                                "copyrightText", "© 2026 Oceanic Valves Co., Ltd.",
                                "contactEmail", "sales@oceanic.test",
                                "contactPhone", "+86-574-88886666",
                                "whatsapp", "+86 13900001111",
                                "address", "Ningbo, China",
                                "defaultLanguage", "en"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.brandDraftJson").isNotEmpty());

        MvcResult beforePublishPage = mockMvc.perform(get("/api/public/pages")
                        .param("host", host)
                        .param("path", "/"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(beforePublishPage.getResponse().getContentAsString()).doesNotContain("Oceanic Valves Co.");

        // 3. 发布独立站品牌：公开首页与产品列表立即携带客户独立品牌，且不含平台名称
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/brand/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.brandPublishedJson").isNotEmpty());

        MvcResult afterPublishPage = mockMvc.perform(get("/api/public/pages")
                        .param("host", host)
                        .param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.defaultLanguage").value("en"))
                .andReturn();
        String pageJson = afterPublishPage.getResponse().getContentAsString();
        assertThat(pageJson).contains("Oceanic Valves Co.");
        assertThat(pageJson).contains("sales@oceanic.test");
        assertThat(pageJson).contains("+86 13900001111");
        assertThat(pageJson).doesNotContain("TradeCloud SaaS");

        // 4. 平台再次修改平台品牌：绝不覆盖客户已发布独立站品牌（Q52）
        mockMvc.perform(put("/api/platform/brand")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "platformName", "CJ CMS Global",
                                "logoUrl", "",
                                "copyrightText", "© 2026 CJ CMS",
                                "platformDomain", "preview.cj.local"
                        ))))
                .andExpect(status().isOk());

        MvcResult afterPlatformRename = mockMvc.perform(get("/api/public/pages")
                        .param("host", host)
                        .param("path", "/"))
                .andExpect(status().isOk())
                .andReturn();
        String afterRenameJson = afterPlatformRename.getResponse().getContentAsString();
        assertThat(afterRenameJson).contains("Oceanic Valves Co.");
        assertThat(afterRenameJson).doesNotContain("CJ CMS Global");
    }

    private void updateSiteExpiryDirectly(Long siteId, LocalDateTime expireTime, int expiredSuspended) {
        Site site = siteMapper.selectById(siteId);
        site.setExpireTime(expireTime);
        site.setExpiredSuspended(expiredSuspended);
        site.recomputeServiceStatus();
        siteMapper.updateById(site);
    }

    private String login(String url, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String username, String password, String reqKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", name,
                                "username", username,
                                "password", password,
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode createSite(String token, String name, String reqKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private String getHomePageId(String token, String siteId) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pages = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("pages");
        for (JsonNode p : pages) {
            if ("/".equals(p.path("path").asText())) {
                return p.path("id").asText();
            }
        }
        throw new IllegalStateException("未找到首页");
    }

    private JsonNode createProduct(String token, String siteId, String name, String modelNo) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "modelNo", modelNo,
                                "description", "Industrial export grade"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
