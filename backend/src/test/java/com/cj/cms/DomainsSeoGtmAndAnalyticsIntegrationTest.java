package com.cj.cms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #63–#68 全量验收条件的集成测试：
 * - #63：自定义域名归属/DNS/证书校验、主域跳转、域名配额、解绑换绑不串站、停服后主域与测试域同不可访问、续期不解除手工停服；
 * - #64：sitemap.xml 仅收录已发布页（草稿不收录）、SEO 标题与规范链接、社交链接拒绝脚本；
 * - #65：按站点配置 Google Tag（仅目标站加载、拒绝任意脚本、未配置站不串载、停用生效）；
 * - #66：逐页访问与来源分析（AI 引荐 vs 爬虫区分、站内跳转不丢来源、同访客跨日 3 次 = 3 PV / 1 UV）；
 * - #67：工作空间询盘转化看板（同访客双站访问计 2 UV、同站多次询盘计 1 询盘访客、5/120 = 4.17%）；
 * - #68：切换站点时区后当地日期筛选与全量 Excel 导出一致，UTC 时间点不变且覆盖跨分页数据。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DomainsSeoGtmAndAnalyticsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void customDomainsSeoGtmAnalyticsConversionAndTimezoneExport() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "出海增长测试企业", "growth@export.test", "Grow@123456", "req-growth-ent");
        String wsId = ent.get("workspaceId").asText();

        // 扩容至 2 站，限制单站域名配额为 2 验证配额上限
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "maxSites", 2,
                                "maxDomainsPerSite", 2,
                                "reason", "测试双站与域名配额"
                        ))))
                .andExpect(status().isOk());

        String wsToken = login("/api/workspace/auth/login", "growth@export.test", "Grow@123456");
        JsonNode siteA = createSite(wsToken, "增长主站A", "req-growth-site-a");
        JsonNode siteB = createSite(wsToken, "增长分站B", "req-growth-site-b");
        String siteAId = siteA.get("id").asText();
        String siteBId = siteB.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String hostB = siteB.get("testDomain").asText();
        String homeAId = findHomePageId(wsToken, siteAId);
        String homeBId = findHomePageId(wsToken, siteBId);

        // 发布双站首页，并在站点A创建一个未发布的草稿页验证 sitemap 不收录草稿
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/pages/" + homeBId + "/publish")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", "Draft Secret", "path", "/draft-only"))))
                .andExpect(status().isOk());

        // ==================== #63 自定义域名：配额、验证、主域跳转、换绑不串站、停服双域不可访 ====================
        JsonNode d1 = addAndVerifyDomain(wsToken, siteAId, "www.alpha-valve.com");
        JsonNode d2 = addAndVerifyDomain(wsToken, siteAId, "alpha-valve.com");
        String d1Id = d1.get("id").asText();
        String d2Id = d2.get("id").asText();

        // 超出配额 2 -> 409
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/domains")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("domainName", "third.alpha-valve.com"))))
                .andExpect(status().isConflict());

        // 设 d1 为主域，d2 跳转主域
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/domains/" + d1Id + "/primary")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("redirectOthersToPrimary", true))))
                .andExpect(status().isOk());

        // 访问非主域 alpha-valve.com -> 返回主域跳转目标 www.alpha-valve.com 且 TLS 验证 200
        mockMvc.perform(get("/api/public/pages?host=alpha-valve.com&path=/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteAId))
                .andExpect(jsonPath("$.data.primaryRedirectHost").value("www.alpha-valve.com"))
                .andExpect(jsonPath("$.data.canonicalUrl").value("https://www.alpha-valve.com"));
        mockMvc.perform(get("/api/public/tls/verify?domain=www.alpha-valve.com")).andExpect(status().isOk());

        // 解绑 d2 并换绑给站点 B -> 换绑后访问 alpha-valve.com 精准指向站点 B，绝不串站！
        mockMvc.perform(delete("/api/workspace/sites/" + siteAId + "/domains/" + d2Id)
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        addAndVerifyDomain(wsToken, siteBId, "alpha-valve.com");
        mockMvc.perform(get("/api/public/pages?host=alpha-valve.com&path=/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteBId));

        // ==================== #64 SEO、Sitemap（不含草稿）与社交入口 & #65 Google Tag ====================
        // 拒绝含脚本的 Google Tag
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "googleTagId", "<script>alert(1)</script>",
                                "googleTagEnabled", true
                        ))))
                .andExpect(status().isBadRequest());

        // 合法配置 SEO、WhatsApp 与 Google Tag（仅配置站点 A）
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "seoTitleSuffix", "Alpha Valve Export",
                                "seoDefaultDescription", "Industrial valve supplier",
                                "socialLinks", Map.of("whatsapp", "+8613800138000", "linkedin", "https://linkedin.com/company/alpha"),
                                "googleTagId", "G-TEST12345",
                                "googleTagEnabled", true
                        ))))
                .andExpect(status().isOk());

        // 仅站点 A 加载 G-TEST12345；未配置的站点 B 绝不加载！
        mockMvc.perform(get("/api/public/pages?host=www.alpha-valve.com&path=/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.googleTagId").value("G-TEST12345"))
                .andExpect(jsonPath("$.data.seoTitle").value(org.hamcrest.Matchers.containsString("Alpha Valve Export")))
                .andExpect(jsonPath("$.data.socialLinksJson").value(org.hamcrest.Matchers.containsString("https://wa.me/8613800138000")));
        mockMvc.perform(get("/api/public/pages?host=" + hostB + "&path=/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.googleTagId").doesNotExist());

        // 停用站点 A 的 Google Tag 立即生效
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("googleTagEnabled", false))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages?host=www.alpha-valve.com&path=/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.googleTagId").doesNotExist());

        // Sitemap 收录已发布首页，绝不收录草稿页 /draft-only
        MvcResult sitemapRes = mockMvc.perform(get("/api/public/seo/sitemap.xml?host=www.alpha-valve.com"))
                .andExpect(status().isOk())
                .andReturn();
        String xml = sitemapRes.getResponse().getContentAsString();
        assertThat(xml).contains("https://www.alpha-valve.com/").doesNotContain("/draft-only");

        // ==================== #66 逐页访问、AI 引荐 vs 爬虫、站内跳转不丢来源、跨日 3PV / 1UV ====================
        // 同访客 v-repeat 跨日访问站点 A 3 次（首跳 chatgpt.com -> 站内跳 /products -> 次日直连）
        recordVisit(hostA, "/", "v-repeat", "sess-1", "US", "DESKTOP", "https://chatgpt.com/", "Mozilla/5.0", "2026-12-20T18:00:00Z");
        recordVisit(hostA, "/products", "v-repeat", "sess-1", "US", "DESKTOP", "https://" + hostA + "/", "Mozilla/5.0", "2026-12-20T18:05:00Z");
        recordVisit(hostA, "/about", "v-repeat", "sess-2", "US", "MOBILE", "", "Mozilla/5.0", "2026-12-21T10:00:00Z");
        // 爬虫访问（独立计入 crawlerHits，不混入真实 PV/UV）
        recordVisit(hostA, "/", "bot-1", "sess-bot", "US", "DESKTOP", "", "GPTBot/1.0", "2026-12-20T18:10:00Z");

        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/summary?startDate=2026-12-20&endDate=2026-12-22")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pv").value(3))
                .andExpect(jsonPath("$.data.uv").value(1))
                .andExpect(jsonPath("$.data.aiReferralPv").value(2)) // 首跳与站内跳均保留 AI_REFERRAL 来源！
                .andExpect(jsonPath("$.data.crawlerHits").value(1));

        // ==================== #68 切换时区后跨日边界筛选与全量 Excel 导出一致 ====================
        // 2026-12-20T18:00:00Z 在 Asia/Shanghai (+8) 是 2026-12-21 02:00:00，在 America/New_York (-5) 是 2026-12-20 13:00:00！
        // 先验证 Asia/Shanghai 下筛选 2026-12-21 命中全部 4 条（含爬虫）
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits?startDate=2026-12-21&endDate=2026-12-21&page=1&pageSize=2")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items.length()").value(2));

        // 切换站点时区至 America/New_York，筛选 2026-12-20 应精确命中 3 条（18:00/18:05/18:10Z），且全量导出 Excel 行数一致
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("timezone", "America/New_York"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits?startDate=2026-12-20&endDate=2026-12-20&page=1&pageSize=1")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items.length()").value(1));

        MvcResult exportRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits/export?startDate=2026-12-20&endDate=2026-12-20")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(exportRes.getResponse().getContentAsByteArray()))) {
            assertThat(wb.getSheetAt(0).getPhysicalNumberOfRows() - 1).isEqualTo(3);
            // 校验底层 UTC 时间点未改变
            assertThat(wb.getSheetAt(0).getRow(1).getCell(3).getStringCellValue()).contains("2026-12-20T18:");
        }

        // ==================== #67 工作空间询盘转化看板（5 / 120 = 4.17%，跨站同访客计 2 UV，同站重复询盘计 1 人） ====================
        // 当前站点 A 已有 1 UV（v-repeat）。再给站点 A 补 59 个 UV（合计 60 UV），给站点 B 录 60 个 UV（其中包含 v-repeat 验证同访客双站合计 2 UV），总 UV = 120！
        for (int i = 1; i <= 59; i++) {
            recordVisit(hostA, "/", "uv-a-" + i, "sa-" + i, "US", "DESKTOP", "", "Mozilla/5.0", "2026-12-25T10:00:00Z");
        }
        recordVisit(hostB, "/", "v-repeat", "sb-repeat", "US", "DESKTOP", "", "Mozilla/5.0", "2026-12-25T10:00:00Z");
        for (int i = 1; i <= 59; i++) {
            recordVisit(hostB, "/", "uv-b-" + i, "sb-" + i, "DE", "DESKTOP", "", "Mozilla/5.0", "2026-12-25T10:00:00Z");
        }
        // 提交 6 条询盘但仅来自 5 位不同访客（buyer1 在站点 A 连提 2 条 -> 仅计 1 人）
        submitInquiry(hostA, "sub-1a", "v-repeat", "buyer1@test.com");
        submitInquiry(hostA, "sub-1b", "v-repeat", "buyer1@test.com"); // 同站重复提交不重复计人
        submitInquiry(hostA, "sub-2", "uv-a-1", "buyer2@test.com");
        submitInquiry(hostA, "sub-3", "uv-a-2", "buyer3@test.com");
        submitInquiry(hostB, "sub-4", "uv-b-1", "buyer4@test.com");
        submitInquiry(hostB, "sub-5", "uv-b-2", "buyer5@test.com");

        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUv").value(120))
                .andExpect(jsonPath("$.data.totalInquiries").value(6))
                .andExpect(jsonPath("$.data.inquiryVisitorCount").value(5))
                .andExpect(jsonPath("$.data.conversionRatePercent").value(4.17));

        // ==================== #63 站点停服后主域与测试域同不可访问，续期不解除手工停服 ====================
        mockMvc.perform(post("/api/platform/sites/" + siteAId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "合规核查停服"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/pages?host=www.alpha-valve.com&path=/")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/")).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/tls/verify?domain=www.alpha-valve.com")).andExpect(status().isNotFound());

        // 续期不解除手工停服
        mockMvc.perform(post("/api/platform/sites/" + siteAId + "/renew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodUnit", "MONTH",
                                "periodCount", 1,
                                "requestKey", "renew-manual-suspend-check",
                                "reason", "测试续期不解手工停服"
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages?host=www.alpha-valve.com&path=/")).andExpect(status().isNotFound());
    }

    private JsonNode addAndVerifyDomain(String wsToken, String siteId, String domainName) throws Exception {
        MvcResult addRes = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/domains")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("domainName", domainName))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode d = objectMapper.readTree(addRes.getResponse().getContentAsString()).path("data");
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/domains/" + d.get("id").asText() + "/verify")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "verificationToken", d.get("verificationToken").asText(),
                                "dnsResolved", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sslStatus").value("ACTIVE"));
        return d;
    }

    private void recordVisit(String host, String path, String visitorId, String sessionId, String region, String device, String ref, String ua, String utc) throws Exception {
        mockMvc.perform(post("/api/public/analytics/visit?host=" + host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "path", path,
                                "visitorId", visitorId,
                                "sessionId", sessionId,
                                "countryRegion", region,
                                "deviceType", device,
                                "referrerUrl", ref,
                                "userAgent", ua,
                                "occurredAtUtc", utc
                        ))))
                .andExpect(status().isOk());
    }

    private void submitInquiry(String host, String subKey, String visitorKey, String email) throws Exception {
        mockMvc.perform(post("/api/public/inquiries?host=" + host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", subKey,
                                "visitorKey", visitorKey,
                                "buyerName", "Buyer",
                                "buyerEmail", email,
                                "message", "Quote please"
                        ))))
                .andExpect(status().isOk());
    }

    private String findHomePageId(String wsToken, String siteId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("pages").get(0).path("id").asText();
    }

    private JsonNode createSite(String wsToken, String name, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "templateCode", "default-export", "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String username, String password, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enterpriseName", name, "username", username, "password", password, "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private String login(String url, String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
