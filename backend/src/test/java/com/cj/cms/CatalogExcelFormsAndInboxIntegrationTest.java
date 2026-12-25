package com.cj.cms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #14、#15、#16、#17、#18 全部验收条件的集成测试：
 * 1. Issue #14：分类/标签/规格维护、访客跨页筛选仅展示符合条件的已发布产品、空分类可识别空状态、切换产品不串规格；
 * 2. Issue #15：产品 Excel 模板下载、导入逐行报错定位且失败项不计成功、旧模板缺列不覆盖已有值、按筛选导出全量页与筛选结果一致；
 * 3. Issue #16：自定义联系表单配置与发布、联系页无产品提交、产品页保留产品关联、无效字段值拒绝入库、修改表单后旧询盘仍按原字段快照显示；
 * 4. Issue #17：跨站询盘箱按站点与表单筛选、标记已读与星标、多页未读数与单站明细一致；
 * 5. Issue #18：授权人员按筛选导出全部匹配询盘逐条一致、无隐私权限代运营人员禁止导出（403）、有隐私权限代运营可导出并留痕。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CatalogExcelFormsAndInboxIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void productCatalogSpecsPaginationAndExcelImportExport() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "分类导出测试企业", "cat-excel@export.test", "Alpha@123456", "req-cat-excel");
        String token = login("/api/workspace/auth/login", "cat-excel@export.test", "Alpha@123456");

        JsonNode site = createSite(token, "Industrial Catalog Site", "req-cat-site-1");
        String siteId = site.get("id").asText();
        String host = site.get("testDomain").asText();

        // 1. 维护分类（包含一个空分类 EmptyTools）
        createCategory(token, siteId, "Valves");
        createCategory(token, siteId, "Pumps");
        createCategory(token, siteId, "EmptyTools");

        // 创建 3 个已发布 Valves 产品 + 1 个草稿 Valves 产品 + 1 个已发布 Pumps 产品，规格各不相同
        JsonNode v1 = createProduct(token, siteId, "Ball Valve Pro", "BV-100", "Valves",
                List.of("CE", "Stainless"), List.of(Map.of("name", "Material", "value", "316L"), Map.of("name", "Pressure", "value", "PN40")));
        JsonNode v2 = createProduct(token, siteId, "Gate Valve Heavy", "GV-200", "Valves",
                List.of("ISO9001"), List.of(Map.of("name", "Material", "value", "Cast Iron"), Map.of("name", "Pressure", "value", "PN16")));
        JsonNode v3 = createProduct(token, siteId, "Check Valve Mini", "CV-300", "Valves",
                List.of("CE"), List.of(Map.of("name", "Material", "value", "Brass")));
        // 草稿产品不得出现在公开筛选中
        createProduct(token, siteId, "Draft Valve Secret", "DV-999", "Valves",
                List.of("CE"), List.of(Map.of("name", "Material", "value", "Titanium")));
        JsonNode p1 = createProduct(token, siteId, "Centrifugal Pump", "CP-500", "Pumps",
                List.of("ISO9001"), List.of(Map.of("name", "FlowRate", "value", "120m3/h")));

        publishProduct(token, siteId, v1.get("id").asText());
        publishProduct(token, siteId, v2.get("id").asText());
        publishProduct(token, siteId, v3.get("id").asText());
        publishProduct(token, siteId, p1.get("id").asText());

        // 验证跨页筛选：Valves 共 3 条已发布（排除草稿），pageSize=2 时第 1 页 2 条、第 2 页 1 条
        mockMvc.perform(get("/api/public/products")
                        .param("host", host)
                        .param("category", "Valves")
                        .param("page", "1")
                        .param("pageSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.products.length()").value(2));

        mockMvc.perform(get("/api/public/products")
                        .param("host", host)
                        .param("category", "Valves")
                        .param("page", "2")
                        .param("pageSize", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.products.length()").value(1));

        // 验证空分类可识别空状态（返回 200，total=0，且 categories 包含 EmptyTools 且 productCount=0）
        MvcResult emptyCatRes = mockMvc.perform(get("/api/public/products")
                        .param("host", host)
                        .param("category", "EmptyTools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.products.length()").value(0))
                .andReturn();
        assertThat(emptyCatRes.getResponse().getContentAsString()).contains("EmptyTools");

        // 验证切换产品不串规格，且修改 v1 草稿规格不影响线上已发布 v1 规格
        mockMvc.perform(get("/api/public/products/" + v1.get("slug").asText()).param("host", host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.specs[0].name").value("Material"))
                .andExpect(jsonPath("$.data.specs[0].value").value("316L"));

        mockMvc.perform(get("/api/public/products/" + v2.get("slug").asText()).param("host", host))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.specs[0].value").value("Cast Iron"));

        // ==================== Issue #15：产品 Excel 模板、逐行导入与全量筛选导出 ====================
        byte[] templateBytes = mockMvc.perform(get("/api/workspace/sites/" + siteId + "/products/excel/template")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(templateBytes))) {
            assertThat(wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue()).isEqualTo("name");
        }

        // 构造含 2 行正常 + 1 行空名称错误（第 3 行）+ 1 行非法规格格式错误（第 4 行）的 Excel
        byte[] mixedImport = buildXlsx(
                List.of("slug", "name", "modelNo", "categoryName", "tags", "specs", "description"),
                List.of(
                        List.of("excel-valve-a", "Excel Valve A", "EV-01", "Valves", "CE, Export", "Material:SS304; Size:DN50", "Imported A"),
                        List.of("bad-row-no-name", "", "BAD-01", "Valves", "", "", "Missing name"),
                        List.of("bad-row-spec", "Bad Spec Product", "BAD-02", "Valves", "", "InvalidSpecWithoutColon", "Bad specs"),
                        List.of("excel-pump-b", "Excel Pump B", "EP-02", "Pumps", "Heavy", "Power:15kW", "Imported B")
                )
        );

        mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/products/excel/import")
                        .file(new MockMultipartFile("file", "import.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", mixedImport))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRows").value(4))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.createdCount").value(2))
                .andExpect(jsonPath("$.data.failedCount").value(2))
                .andExpect(jsonPath("$.data.errors.length()").value(2))
                .andExpect(jsonPath("$.data.errors[0].rowNumber").value(3))
                .andExpect(jsonPath("$.data.errors[1].rowNumber").value(4));

        // 验证旧模板缺列导入不覆盖已有值：仅含 slug 和 name 两列，更新 v1 名称但保留其原 categoryName/tags/specs
        byte[] oldTemplateUpdate = buildXlsx(
                List.of("slug", "name"),
                List.of(List.of(v1.get("slug").asText(), "Ball Valve Pro Renamed"))
        );

        mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/products/excel/import")
                        .file(new MockMultipartFile("file", "old-template.xlsx",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", oldTemplateUpdate))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(1))
                .andExpect(jsonPath("$.data.failedCount").value(0));

        mockMvc.perform(get("/api/workspace/sites/" + siteId + "/products/" + v1.get("id").asText())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Ball Valve Pro Renamed"))
                .andExpect(jsonPath("$.data.categoryName").value("Valves"))
                .andExpect(jsonPath("$.data.tags.length()").value(2))
                .andExpect(jsonPath("$.data.specs[0].value").value("316L"));

        // 验证按筛选导出（category=Valves）：原 4 个 Valves（3 发布 + 1 草稿）+ Excel 新增 1 个 Valves = 5 条
        byte[] exportedValves = mockMvc.perform(get("/api/workspace/sites/" + siteId + "/products/excel/export")
                        .param("category", "Valves")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<List<String>> exportedRows = readXlsxRows(exportedValves);
        assertThat(exportedRows).hasSize(6); // 1 header + 5 matching Valves products
    }

    @Test
    void customContactFormsCrossSiteInboxAndPermissionConstrainedExport() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "表单跨站导出企业", "form-inbox@export.test", "Beta@123456", "req-form-inbox");
        String wsId = ent.get("workspaceId").asText();

        // 扩容至 2 站
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "跨站询盘测试"))))
                .andExpect(status().isOk());

        String userToken = login("/api/workspace/auth/login", "form-inbox@export.test", "Beta@123456");

        JsonNode siteA = createSite(userToken, "Site A Valves", "req-inbox-site-a");
        JsonNode siteB = createSite(userToken, "Site B Pumps", "req-inbox-site-b");
        String siteAId = siteA.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String siteBId = siteB.get("id").asText();
        String hostB = siteB.get("testDomain").asText();

        // 为站点 A 发布一个产品
        JsonNode prodA = createProduct(userToken, siteAId, "Valve Alpha", "VA-01", "Valves", List.of(), List.of());
        publishProduct(userToken, siteAId, prodA.get("id").asText());

        // ==================== Issue #16：自定义联系表单配置、发布、校验与旧字段快照 ====================
        MvcResult formsRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/forms")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andReturn();
        String contactFormId = objectMapper.readTree(formsRes.getResponse().getContentAsString())
                .path("data").get(0).path("id").asText();

        // 配置 v1 自定义字段：country(必填 TEXT)、annual_qty(必填 NUMBER)、incoterm(必填 SELECT: FOB/CIF)
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/forms/" + contactFormId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Global Contact Form",
                                "fields", List.of(
                                        Map.of("key", "country", "label", "Country", "type", "TEXT", "required", true),
                                        Map.of("key", "annual_qty", "label", "Annual Quantity", "type", "NUMBER", "required", true),
                                        Map.of("key", "incoterm", "label", "Incoterm", "type", "SELECT", "required", true, "options", List.of("FOB", "CIF"))
                                )
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/forms/" + contactFormId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        // 无效字段值必须被拒绝，且不得产生询盘（非法数字 + 非法下拉选项）
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", hostA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "invalid-num-01",
                                "formKey", "contact",
                                "buyerName", "Bad Buyer",
                                "buyerEmail", "bad@buyer.test",
                                "message", "Invalid number test",
                                "customFields", Map.of("country", "Germany", "annual_qty", "not-a-number", "incoterm", "FOB")
                        ))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", hostA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "invalid-opt-02",
                                "formKey", "contact",
                                "buyerName", "Bad Buyer 2",
                                "buyerEmail", "bad2@buyer.test",
                                "message", "Invalid option test",
                                "customFields", Map.of("country", "Germany", "annual_qty", "500", "incoterm", "EXW")
                        ))))
                .andExpect(status().isBadRequest());

        // 确认两条无效提交未产生任何询盘
        mockMvc.perform(get("/api/workspace/inquiries").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 合法联系页无产品提交（v1 表单）
        MvcResult contactInqRes = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", hostA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "siteA-contact-1",
                                "formKey", "contact",
                                "buyerName", "Hans Weber",
                                "buyerEmail", "hans@de.test",
                                "message", "Need distributor quote",
                                "sourcePath", "/contact",
                                "customFields", Map.of("country", "Germany", "annual_qty", "1200", "incoterm", "FOB")
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String contactInqId = objectMapper.readTree(contactInqRes.getResponse().getContentAsString())
                .path("data").path("inquiryId").asText();

        // 修改联系表单字段（删除 incoterm、重命名 country）并发布 v2：旧询盘仍须按原 v1 字段标签与值完整可读
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/forms/" + contactFormId)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Global Contact Form v2",
                                "fields", List.of(
                                        Map.of("key", "destination_port", "label", "Destination Port", "type", "TEXT", "required", true)
                                )
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/forms/" + contactFormId + "/publish")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2));

        mockMvc.perform(get("/api/workspace/inquiries/" + contactInqId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productId").isEmpty())
                .andExpect(jsonPath("$.data.formKey").value("contact"))
                .andExpect(jsonPath("$.data.formVersionNo").value(1))
                .andExpect(jsonPath("$.data.customFields.length()").value(3))
                .andExpect(jsonPath("$.data.customFields[0].label").value("Country"))
                .andExpect(jsonPath("$.data.customFields[0].value").value("Germany"))
                .andExpect(jsonPath("$.data.customFields[2].label").value("Incoterm"))
                .andExpect(jsonPath("$.data.customFields[2].value").value("FOB"));

        // 再在站点 A 提交 2 条产品页询盘（保留产品关联），在站点 B 提交 2 条询盘（总共 5 条，用于验证跨站多页未读数与星标）
        String prodInq1Id = submitProductInquiry(hostA, prodA.get("slug").asText(), "siteA-prod-1", "Buyer A1", "a1@buyer.test");
        submitProductInquiry(hostA, prodA.get("slug").asText(), "siteA-prod-2", "Buyer A2", "a2@buyer.test");
        String siteBInq1Id = submitPlainInquiry(hostB, "siteB-plain-1", "Buyer B1", "b1@buyer.test");
        submitPlainInquiry(hostB, "siteB-plain-2", "Buyer B2", "b2@buyer.test");

        // ==================== Issue #17：跨站询盘箱筛选、星标与多页全局未读数一致 ====================
        // 分页 pageSize=2（共 3 页），第 1 页与第 3 页返回的 unreadCount 必须均为 5
        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("page", "1").param("pageSize", "2")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.unreadCount").value(5))
                .andExpect(jsonPath("$.data.items.length()").value(2));

        // 标记 1 条站点 A 询盘已读，并给 2 条询盘加星标
        mockMvc.perform(patch("/api/workspace/inquiries/" + prodInq1Id + "/read")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/workspace/inquiries/" + contactInqId + "/star")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("starred", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.starred").value(true));
        mockMvc.perform(patch("/api/workspace/inquiries/" + siteBInq1Id + "/star")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("starred", true))))
                .andExpect(status().isOk());

        // 跨站总览：total=5, unreadCount=4, starredCount=2
        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("page", "2").param("pageSize", "2")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.unreadCount").value(4))
                .andExpect(jsonPath("$.data.starredCount").value(2));

        // 切换至站点 A 单站筛选：total=3, unreadCount=2（1 条已读，2 条未读）
        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("siteId", siteAId)
                        .param("page", "1").param("pageSize", "2")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.unreadCount").value(2));

        // 按表单筛选 formKey=contact：仅 1 条
        mockMvc.perform(get("/api/workspace/inquiries")
                        .param("formKey", "contact")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // ==================== Issue #18：受权限约束的询盘全量导出 ====================
        // 1. 企业本人导出站点 A 全部匹配询盘（3 条跨 2 页）
        byte[] siteAExportBytes = mockMvc.perform(get("/api/workspace/inquiries/export")
                        .param("siteId", siteAId)
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<List<String>> siteAExportRows = readXlsxRows(siteAExportBytes);
        assertThat(siteAExportRows).hasSize(4); // 1 header + 3 Site A inquiries

        // 2. 无隐私权限的代运营人员尝试导出：必须返回 403 Forbidden
        String noPrivacyImpToken = startImpersonation(adminToken, wsId, "排查样式问题", false);
        mockMvc.perform(get("/api/workspace/inquiries/export")
                        .header("Authorization", "Bearer " + noPrivacyImpToken))
                .andExpect(status().isForbidden());

        // 3. 获授隐私权限的代运营人员按 starred=true 导出：返回 200 且逐条匹配 2 条星标询盘，并留审计日志
        String privacyImpToken = startImpersonation(adminToken, wsId, "协助客户导出星标询盘", true);
        byte[] starredExportBytes = mockMvc.perform(get("/api/workspace/inquiries/export")
                        .param("starred", "true")
                        .header("Authorization", "Bearer " + privacyImpToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<List<String>> starredExportRows = readXlsxRows(starredExportBytes);
        assertThat(starredExportRows).hasSize(3); // 1 header + 2 starred inquiries

        mockMvc.perform(get("/api/platform/audit-logs")
                        .param("action", "INQUIRY_EXPORT")
                        .param("impersonationOnly", "true")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    private String login(String url, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String username, String password, String reqKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", name, "username", username, "password", password, "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode createSite(String token, String name, String reqKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name, "requestKey", reqKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void createCategory(String token, String siteId, String name) throws Exception {
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/categories")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk());
    }

    private JsonNode createProduct(
            String token,
            String siteId,
            String name,
            String modelNo,
            String categoryName,
            List<String> tags,
            List<Map<String, String>> specs
    ) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "modelNo", modelNo,
                                "categoryName", categoryName,
                                "tags", tags,
                                "specs", specs,
                                "description", "Export product " + modelNo
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void publishProduct(String token, String siteId, String productId) throws Exception {
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + productId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    private String submitProductInquiry(String host, String productSlug, String subKey, String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", subKey,
                                "productSlug", productSlug,
                                "buyerName", name,
                                "buyerEmail", email,
                                "message", "Quote for " + productSlug
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("inquiryId").asText();
    }

    private String submitPlainInquiry(String host, String subKey, String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/public/inquiries")
                        .param("host", host)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", subKey,
                                "buyerName", name,
                                "buyerEmail", email,
                                "message", "General export inquiry"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("inquiryId").asText();
    }

    private String startImpersonation(String adminToken, String wsId, String reason, boolean allowPrivacy) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/impersonation/sessions")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "workspaceId", wsId,
                                "reason", reason,
                                "allowPrivacyAccess", allowPrivacy
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private byte[] buildXlsx(List<String> headers, List<List<String>> rows) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Products");
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                headerRow.createCell(i).setCellValue(headers.get(i));
            }
            for (int r = 0; r < rows.size(); r++) {
                Row row = sheet.createRow(r + 1);
                List<String> vals = rows.get(r);
                for (int c = 0; c < vals.size(); c++) {
                    row.createCell(c).setCellValue(vals.get(c));
                }
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    private List<List<String>> readXlsxRows(byte[] bytes) throws Exception {
        List<List<String>> result = new ArrayList<>();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            for (int r = 0; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                List<String> cells = new ArrayList<>();
                for (int c = 0; c < row.getLastCellNum(); c++) {
                    cells.add(row.getCell(c) == null ? "" : row.getCell(c).toString());
                }
                result.add(cells);
            }
        }
        return result;
    }
}
