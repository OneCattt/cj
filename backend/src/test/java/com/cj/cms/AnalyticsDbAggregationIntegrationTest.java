package com.cj.cms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Sheet;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #77 验收测试：访问与询盘看板聚合下推数据库、分页与流式导出、统计口径严格保持一致。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnalyticsDbAggregationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void analyticsAndConversionPushdownPreservesExactMetricsTimezoneAuthorizationAndStreamingExport() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        JsonNode entA = onboardEnterprise(adminToken, "Analytics Co A", "ana-a@export.test", "AnaA@123456", "ana-a-77");
        onboardEnterprise(adminToken, "Analytics Co B", "ana-b@export.test", "AnaB@123456", "ana-b-77");
        mockMvc.perform(patch("/api/platform/workspaces/" + entA.get("workspaceId").asText() + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "双站转化统计测试"))))
                .andExpect(status().isOk());
        String tokenA = login("/api/workspace/auth/login", "ana-a@export.test", "AnaA@123456");
        String tokenB = login("/api/workspace/auth/login", "ana-b@export.test", "AnaB@123456");

        JsonNode siteA = createSite(tokenA, "Site A", "ana-site-a-77");
        JsonNode siteB = createSite(tokenA, "Site B", "ana-site-b-77");
        JsonNode siteOtherWs = createSite(tokenB, "Other WS Site", "ana-site-other-77");

        String siteAId = siteA.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String siteBId = siteB.get("id").asText();
        String hostB = siteB.get("testDomain").asText();
        String otherSiteId = siteOtherWs.get("id").asText();

        // 0. 零分母校验：无访问无询盘时转化率严格为 0.00
        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUv").value(0))
                .andExpect(jsonPath("$.data.conversionRatePercent").value(0.0));

        // 1. 越权站点校验：携带其他工作空间站点 ID 必须被拒绝
        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .param("siteIds", siteAId + "," + otherSiteId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/workspace/sites/" + otherSiteId + "/analytics/summary")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isNotFound());

        // 2. 同一访客 A 站跨两天访问 3 次、B 站访问 1 次：
        //    总 PV = 4，站点 UV 合计 = 2（绝不跨站去重，也绝不相加每日 UV）；只选 A 站 = PV 3 / UV 1
        recordVisit(hostA, "/", "v-cross", "s1", "US", "DESKTOP", "https://chatgpt.com/c/1", "Mozilla/5.0", "2026-12-20T17:00:00Z"); // Asia/Shanghai 2026-12-21 01:00
        recordVisit(hostA, "/products", "v-cross", "s1", "US", "DESKTOP", "https://" + hostA + "/", "Mozilla/5.0", "2026-12-20T17:05:00Z");
        recordVisit(hostA, "/contact", "v-cross", "s2", "US", "DESKTOP", "", "Mozilla/5.0", "2026-12-21T17:30:00Z"); // Asia/Shanghai 2026-12-22 01:30
        recordVisit(hostB, "/", "v-cross", "sb1", "DE", "MOBILE", "https://www.google.com/", "Mozilla/5.0 iPhone", "2026-12-21T10:00:00Z");
        // 加 1 条爬虫访问（不计入真实 PV/UV，但独立统计在 crawlerHits）
        recordVisit(hostA, "/", "bot-1", "sbot", "US", "DESKTOP", "", "Googlebot/2.1", "2026-12-20T17:10:00Z");

        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPv").value(4))
                .andExpect(jsonPath("$.data.totalUv").value(2));

        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .param("siteIds", siteAId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalPv").value(3))
                .andExpect(jsonPath("$.data.totalUv").value(1));

        // 3. 时区跨日边界验证：2026-12-20T17:00:00Z 在 Asia/Shanghai 属于 2026-12-21，切到 America/Los_Angeles 属于 2026-12-20
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/summary")
                        .param("startDate", "2026-12-21")
                        .param("endDate", "2026-12-21")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pv").value(2))
                .andExpect(jsonPath("$.data.uv").value(1))
                .andExpect(jsonPath("$.data.aiReferralPv").value(2))
                .andExpect(jsonPath("$.data.crawlerHits").value(1))
                .andExpect(jsonPath("$.data.byDate['2026-12-21']").value(2));

        // 切换 Site A 时区至 America/Los_Angeles，同样 UTC 事件归属日期变为 2026-12-20
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("timezone", "America/Los_Angeles"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/summary")
                        .param("startDate", "2026-12-20")
                        .param("endDate", "2026-12-20")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pv").value(2))
                .andExpect(jsonPath("$.data.byDate['2026-12-20']").value(2));

        // 切回 Asia/Shanghai
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/seo-tracking")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("timezone", "Asia/Shanghai"))))
                .andExpect(status().isOk());

        // 4. 精确复现 #77 转化率案例：
        //    A 站补足到 100 UV（已有 v-cross 1 UV，再加 99 个访客），B 站补足到 20 UV（已有 v-cross 1 UV，再加 19 个访客）
        for (int i = 1; i <= 99; i++) {
            recordVisit(hostA, "/", "va-" + i, "sa-" + i, "US", "DESKTOP", "", "Mozilla/5.0", "2026-12-25T10:00:00Z");
        }
        for (int i = 1; i <= 19; i++) {
            recordVisit(hostB, "/", "vb-" + i, "sb-" + i, "DE", "DESKTOP", "", "Mozilla/5.0", "2026-12-25T10:00:00Z");
        }

        // A 站：5 位访客共提交 12 条询盘（并测试重复 submissionKey 幂等不增条数）
        for (int p = 1; p <= 5; p++) {
            int countForPerson = (p == 1) ? 4 : 2; // 4 + 2 + 2 + 2 + 2 = 12 条
            for (int k = 1; k <= countForPerson; k++) {
                submitInquiry(hostA, "sub-a-" + p + "-" + k, "iq-a-" + p, "buyerA" + p + "@test.com");
            }
        }
        // 幂等重放同一 submissionKey，绝不增加条数
        submitInquiry(hostA, "sub-a-1-1", "iq-a-1", "buyerA1@test.com");

        // 此时 B 站 0 条询盘：共 12 条询盘、5 位询盘访客、120 UV => 5 / 120 = 4.17%
        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUv").value(120))
                .andExpect(jsonPath("$.data.totalInquiries").value(12))
                .andExpect(jsonPath("$.data.inquiryVisitorCount").value(5))
                .andExpect(jsonPath("$.data.conversionRatePercent").value(4.17));

        // B 站再加 1 人 1 条询盘 => 共 13 条、6 位询盘访客、120 UV => 6 / 120 = 5.00%
        submitInquiry(hostB, "sub-b-1", "iq-b-1", "buyerB1@test.com");
        mockMvc.perform(get("/api/workspace/analytics/conversion")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUv").value(120))
                .andExpect(jsonPath("$.data.totalInquiries").value(13))
                .andExpect(jsonPath("$.data.inquiryVisitorCount").value(6))
                .andExpect(jsonPath("$.data.conversionRatePercent").value(5.0));

        // 5. 数据库分页与流式导出完整性校验：A 站共 3 + 1(bot) + 99 = 103 条访问明细
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits")
                        .param("page", "1")
                        .param("pageSize", "20")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(103))
                .andExpect(jsonPath("$.data.items.length()").value(20));

        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits")
                        .param("page", "6")
                        .param("pageSize", "20")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(103))
                .andExpect(jsonPath("$.data.items.length()").value(3));

        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits")
                        .param("page", "99")
                        .param("pageSize", "20")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(103))
                .andExpect(jsonPath("$.data.items.length()").value(0));

        // 流式导出必须覆盖跨分页的全部 103 条记录（含 1 条爬虫 + 102 条真实访客，可与看板 PV=102 复算对齐）
        MvcResult exportRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/analytics/visits/export")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(exportRes.getResponse().getContentAsByteArray()))) {
            Sheet sheet = wb.getSheetAt(0);
            int exportedDataRows = sheet.getLastRowNum(); // 排除表头行 0
            assertThat(exportedDataRows).isEqualTo(103);
            long humanRows = 0;
            for (int r = 1; r <= exportedDataRows; r++) {
                if ("否".equals(sheet.getRow(r).getCell(10).getStringCellValue())) {
                    humanRows++;
                }
            }
            assertThat(humanRows).isEqualTo(102);
        }
    }

    private void recordVisit(String host, String path, String visitorId, String sessionId, String region, String device, String ref, String ua, String utc) throws Exception {
        mockMvc.perform(post("/api/public/analytics/visit")
                        .param("host", host)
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
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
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

    private JsonNode createSite(String token, String name, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "templateCode", "default-export", "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String u, String p, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enterpriseName", name, "username", u, "password", p, "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private String login(String url, String u, String p) throws Exception {
        MvcResult res = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", u, "password", p))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
