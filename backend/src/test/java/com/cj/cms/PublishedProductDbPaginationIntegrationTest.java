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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #76 验收集成测试：
 * - 产品列表基于物化 published_* 列在数据库层完成筛选、总数统计与分页；
 * - 验证最后一页、越界空页、分类+关键词组合筛选、未发布草稿修改绝不提前影响公开搜索/分类、
 *   安全下架后立即消失、版本回退后恢复旧版可检索字段。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublishedProductDbPaginationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void databasePaginationMatchesPublishedFieldsAndIsolatesDraftEdits() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "分页测试企业", "dbpage@test.local", "DbPage@123", "req-dbpage-ent");
        String token = login("/api/workspace/auth/login", "dbpage@test.local", "DbPage@123");
        JsonNode site = createSite(token, "分页测试站", "req-dbpage-site");
        String siteId = site.get("id").asText();
        String host = site.get("testDomain").asText();

        // 创建并发布 45 个产品（23 Valves + 22 Pumps）
        String targetProdId = null;
        for (int i = 1; i <= 45; i++) {
            String cat = i % 2 == 1 ? "Valves" : "Pumps";
            MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "name", cat + " Unit " + String.format("%02d", i),
                                    "modelNo", "M-" + String.format("%03d", i),
                                    "categoryName", cat,
                                    "tags", List.of(cat.toLowerCase(), i <= 10 ? "featured" : "standard"),
                                    "description", "Published description " + i,
                                    "requestKey", "dbp-" + i
                            ))))
                    .andExpect(status().isOk())
                    .andReturn();
            String pid = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
            if (i == 1) targetProdId = pid;
            mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + pid + "/publish")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isOk());
        }

        // 1. 最后一页（page=3, pageSize=20 -> 5 条）与越界空页（page=4 -> 0 条但 total=45）
        mockMvc.perform(get("/api/public/products?host=" + host + "&page=3&pageSize=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(45))
                .andExpect(jsonPath("$.data.products.length()").value(5));

        mockMvc.perform(get("/api/public/products?host=" + host + "&page=4&pageSize=20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(45))
                .andExpect(jsonPath("$.data.products.length()").value(0));

        // 2. 分类 + 关键词 + 标签组合筛选
        mockMvc.perform(get("/api/public/products?host=" + host + "&category=Valves&tag=featured&keyword=Unit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(5));

        // 3. 修改产品 1 草稿（改名、改分类）但不发布 -> 公开列表绝对不能搜到草稿新名或归入新分类！
        mockMvc.perform(put("/api/workspace/sites/" + siteId + "/products/" + targetProdId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "UNPUBLISHED_DRAFT_SECRET_NAME",
                                "modelNo", "M-001-DRAFT",
                                "categoryName", "Sensors",
                                "tags", List.of("draft-only-tag"),
                                "description", "Draft only"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/products?host=" + host + "&keyword=UNPUBLISHED_DRAFT_SECRET"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/public/products?host=" + host + "&category=Sensors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/public/products?host=" + host + "&keyword=M-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.products[0].name").value("Valves Unit 01"));

        // 4. 发布 v2 后可搜到新名；回退至 v1 后又恢复旧名 Valves Unit 01！
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + targetProdId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/products?host=" + host + "&keyword=UNPUBLISHED_DRAFT_SECRET"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + targetProdId + "/rollback")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("versionNo", 1, "syncDraft", false))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/products?host=" + host + "&keyword=UNPUBLISHED_DRAFT_SECRET"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(get("/api/public/products")
                        .param("host", host)
                        .param("keyword", "Valves Unit 01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // 5. 安全下架后总数减至 44
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + targetProdId + "/unpublish")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/products?host=" + host + "&page=1&pageSize=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(44));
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

    private void onboardEnterprise(String adminToken, String name, String u, String p, String reqKey) throws Exception {
        mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("enterpriseName", name, "username", u, "password", p, "requestKey", reqKey))))
                .andExpect(status().isOk());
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
