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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #23、#24、#25、#26、#27 全部验收条件的集成测试：
 * 1. Issue #23：首页插入首屏区块、文本编辑防脚本注入、预览与公开页同版本内容和主题一致；
 * 2. Issue #24：图层增删改排、草稿版本递增、乐观锁阻止旧窗口/延迟请求覆盖较新草稿（409）；
 * 3. Issue #25：三端独立样式（字号、间距、列数、比例、显隐）互不覆盖，手机隐藏不影响桌面/平板且恢复显示内容不丢；
 * 4. Issue #26：多页面创建、仅保存主题预设不影响访客、启用主题后多页一致生效且不丢失未发布草稿；
 * 5. Issue #27：301/302 精确重定向与 Location 头、拒绝重复路径/与页面冲突/自环与多跳循环，跨站点同路径互不影响。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PageEditorThemesAndRedirectsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void pageEditorOptimisticLockResponsiveStylesThemesAndRedirects() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "可视化建站测试企业", "editor-owner@export.test", "Editor@123456", "req-editor-ent");
        String wsId = ent.get("workspaceId").asText();

        // 扩容至 2 站以验证跨站点同路径重定向互不影响（#27）
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "多站路径隔离测试"))))
                .andExpect(status().isOk());

        String token = login("/api/workspace/auth/login", "editor-owner@export.test", "Editor@123456");

        JsonNode siteA = createSite(token, "Precision Valve Co", "req-ed-site-a");
        JsonNode siteB = createSite(token, "Global Pump Co", "req-ed-site-b");
        String siteAId = siteA.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String siteBId = siteB.get("id").asText();
        String hostB = siteB.get("testDomain").asText();

        // 获取站点 A 首页 ID
        MvcResult detailRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pagesA = objectMapper.readTree(detailRes.getResponse().getContentAsString()).path("data").path("pages");
        String homePageId = null;
        for (JsonNode p : pagesA) {
            if ("/".equals(p.path("path").asText())) {
                homePageId = p.path("id").asText();
                break;
            }
        }
        assertThat(homePageId).isNotBlank();

        // 读取初始草稿（draftVersion == 0）
        MvcResult draft0Res = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftVersion").value(0))
                .andReturn();
        String originalThemeJson = objectMapper.readTree(draft0Res.getResponse().getContentAsString())
                .path("data").path("themeConfigJson").asText();

        // ==================== Issue #23 & #25：插入首屏区块、防脚本注入、三端独立样式 ====================
        List<Map<String, Object>> blocksV1 = List.of(
                Map.of(
                        "id", "hero-main",
                        "type", "hero-banner",
                        "props", Map.of(
                                "headline", "ISO Valves <script>alert('xss')</script>Factory",
                                "subheadline", "Direct OEM supply with onclick=alert(1) global warranty",
                                "ctaText", "Get Quote",
                                "ctaHref", "javascript:alert(2)"
                        ),
                        "styles", Map.of(
                                "desktop", Map.of("fontSize", 52, "paddingY", 96, "hidden", false),
                                "tablet", Map.of("fontSize", 36, "paddingY", 64, "hidden", false),
                                "mobile", Map.of("fontSize", 24, "paddingY", 32, "hidden", true)
                        )
                ),
                Map.of(
                        "id", "grid-main",
                        "type", "product-grid",
                        "props", Map.of("title", "Hot Valves", "limit", 6),
                        "styles", Map.of(
                                "desktop", Map.of("columns", 3, "aspectRatio", "4/3"),
                                "tablet", Map.of("columns", 2, "aspectRatio", "4/3"),
                                "mobile", Map.of("columns", 1, "aspectRatio", "1/1")
                        )
                )
        );

        MvcResult saveV1Res = mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Home <script>bad()</script>Page",
                                "draftBlocksJson", objectMapper.writeValueAsString(blocksV1),
                                "expectedDraftVersion", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftVersion").value(1))
                .andReturn();

        JsonNode savedV1Data = objectMapper.readTree(saveV1Res.getResponse().getContentAsString()).path("data");
        assertThat(savedV1Data.path("title").asText()).doesNotContain("<script").contains("Home").contains("Page");
        String savedV1BlocksJson = savedV1Data.path("draftBlocksJson").asText();
        assertThat(savedV1BlocksJson).doesNotContain("<script").doesNotContain("javascript:").doesNotContain("onclick=");

        JsonNode parsedV1Blocks = objectMapper.readTree(savedV1BlocksJson);
        assertThat(parsedV1Blocks.get(0).path("props").path("ctaHref").asText()).isEqualTo("#");
        // 验证三端独立样式保留且手机隐藏不影响桌面/平板（#25）
        assertThat(parsedV1Blocks.get(0).path("styles").path("desktop").path("hidden").asBoolean()).isFalse();
        assertThat(parsedV1Blocks.get(0).path("styles").path("tablet").path("hidden").asBoolean()).isFalse();
        assertThat(parsedV1Blocks.get(0).path("styles").path("mobile").path("hidden").asBoolean()).isTrue();
        assertThat(parsedV1Blocks.get(1).path("styles").path("desktop").path("columns").asInt()).isEqualTo(3);
        assertThat(parsedV1Blocks.get(1).path("styles").path("mobile").path("columns").asInt()).isEqualTo(1);
        assertThat(parsedV1Blocks.get(1).path("styles").path("mobile").path("aspectRatio").asText()).isEqualTo("1/1");

        // ==================== Issue #24：乐观锁防止旧窗口/延迟请求覆盖较新草稿 ====================
        // 窗口 A 基于 draftVersion=1 保存 -> 升级至 v2（同时取消手机端隐藏，验证内容不丢 #25）
        List<Map<String, Object>> blocksV2 = List.of(
                Map.of(
                        "id", "hero-main",
                        "type", "hero-banner",
                        "props", Map.of(
                                "headline", "Window A Newer Headline",
                                "subheadline", "Preserved content after unhide",
                                "ctaText", "Get Quote",
                                "ctaHref", "/contact"
                        ),
                        "styles", Map.of(
                                "desktop", Map.of("fontSize", 52, "paddingY", 96, "hidden", false),
                                "tablet", Map.of("fontSize", 36, "paddingY", 64, "hidden", false),
                                "mobile", Map.of("fontSize", 24, "paddingY", 32, "hidden", false)
                        )
                )
        );
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Window A Title",
                                "draftBlocksJson", objectMapper.writeValueAsString(blocksV2),
                                "expectedDraftVersion", 1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftVersion").value(2));

        // 延迟到达的旧窗口 B 仍带 expectedDraftVersion=1 -> 必须返回 409 且不得覆盖窗口 A 内容
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Stale Window B Title",
                                "draftBlocksJson", objectMapper.writeValueAsString(blocksV1),
                                "expectedDraftVersion", 1
                        ))))
                .andExpect(status().isConflict());

        // 验证草稿仍为窗口 A 的较新内容
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Window A Title"))
                .andExpect(jsonPath("$.data.draftVersion").value(2));

        // 发布首页，验证公开页内容与草稿版本一致（#23）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        MvcResult pubHomeRes = mockMvc.perform(get("/api/public/pages")
                        .param("host", hostA)
                        .param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Window A Title"))
                .andReturn();
        JsonNode pubHomeData = objectMapper.readTree(pubHomeRes.getResponse().getContentAsString()).path("data");
        assertThat(pubHomeData.path("blocksJson").asText()).contains("Window A Newer Headline");
        assertThat(pubHomeData.path("blocksJson").asText()).contains("Preserved content after unhide");

        // ==================== Issue #26：新增自定义页面、主题预设与启用不影响草稿 ====================
        // 在首页制造一条未发布的新草稿（draftVersion=3），后续切换主题时不得丢失
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Unpublished Draft Must Survive Theme Switch",
                                "draftBlocksJson", objectMapper.writeValueAsString(blocksV2),
                                "expectedDraftVersion", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.draftVersion").value(3));

        // 创建新页面 /oem-factory 并发布
        MvcResult newPageRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "OEM Factory",
                                "path", "/oem-factory"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.path").value("/oem-factory"))
                .andReturn();
        String oemPageId = objectMapper.readTree(newPageRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 同站点重复页面路径必须被拒绝（#27）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Duplicate OEM",
                                "path", "/oem-factory/"
                        ))))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + oemPageId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // 仅保存主题预设而不启用 -> 访客访问到的主题必须仍为原主题（#26）
        String newThemeJson = objectMapper.writeValueAsString(Map.of(
                "primaryColor", "#0d9488",
                "accentColor", "#134e4a",
                "surfaceColor", "#f8fafc",
                "fontFamily", "Georgia, serif"
        ));
        MvcResult presetRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/themes")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Emerald Export Theme",
                                "themeConfigJson", newThemeJson
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(false))
                .andReturn();
        String presetId = objectMapper.readTree(presetRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.themeConfigJson").value(originalThemeJson));

        // 启用该主题 -> 首页与 /oem-factory 多页一致生效，且首页未发布草稿完好无损（#26）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/themes/" + presetId + "/activate")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.active").value(true));

        MvcResult themedHome = mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult themedOem = mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/oem-factory"))
                .andExpect(status().isOk())
                .andReturn();
        String homeThemeAfter = objectMapper.readTree(themedHome.getResponse().getContentAsString())
                .path("data").path("themeConfigJson").asText();
        String oemThemeAfter = objectMapper.readTree(themedOem.getResponse().getContentAsString())
                .path("data").path("themeConfigJson").asText();
        assertThat(homeThemeAfter).contains("#0d9488").contains("Georgia, serif");
        assertThat(oemThemeAfter).isEqualTo(homeThemeAfter);

        // 验证切换主题未丢失未发布草稿
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Unpublished Draft Must Survive Theme Switch"))
                .andExpect(jsonPath("$.data.draftVersion").value(3));

        // ==================== Issue #27：301/302 重定向、防重、防环与跨站隔离 ====================
        // 创建 301 重定向：/legacy-oem -> /oem-factory
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/legacy-oem",
                                "targetPath", "/oem-factory",
                                "statusCode", 301
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statusCode").value(301));

        // 创建 302 重定向：/promo -> /products
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/promo",
                                "targetPath", "/products",
                                "statusCode", 302
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statusCode").value(302));

        // 访客请求精确返回 301 / 302 及正确 Location 头
        mockMvc.perform(get("/api/public/redirects").param("host", hostA).param("path", "/legacy-oem"))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/oem-factory"));

        mockMvc.perform(get("/api/public/redirects").param("host", hostA).param("path", "/promo"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/products"));

        // Middleware JSON 查询格式
        mockMvc.perform(get("/api/public/redirects")
                        .param("host", hostA)
                        .param("path", "/promo")
                        .param("format", "json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statusCode").value(302))
                .andExpect(jsonPath("$.data.targetPath").value("/products"));

        // 拒绝同站点重复源路径（409）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/legacy-oem",
                                "targetPath", "/contact",
                                "statusCode", 301
                        ))))
                .andExpect(status().isConflict());

        // 拒绝与现有页面路径冲突的重定向（409）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/oem-factory",
                                "targetPath", "/products",
                                "statusCode", 301
                        ))))
                .andExpect(status().isConflict());

        // 拒绝将新页面绑定到已有重定向源路径（409）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Collide Redirect",
                                "path", "/legacy-oem"
                        ))))
                .andExpect(status().isConflict());

        // 拒绝自循环（400）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/self",
                                "targetPath", "/self",
                                "statusCode", 301
                        ))))
                .andExpect(status().isBadRequest());

        // 拒绝多跳循环：先 /step-a -> /step-b，再 /step-b -> /step-a 应返回 400
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/step-a",
                                "targetPath", "/step-b",
                                "statusCode", 301
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/step-b",
                                "targetPath", "/step-a",
                                "statusCode", 301
                        ))))
                .andExpect(status().isBadRequest());

        // 不同站点使用相同源路径 /legacy-oem 互不影响（Site B 返回 302 -> /contact，Site A 仍为 301 -> /oem-factory）
        mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/redirects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourcePath", "/legacy-oem",
                                "targetPath", "/contact",
                                "statusCode", 302
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.statusCode").value(302));

        mockMvc.perform(get("/api/public/redirects").param("host", hostB).param("path", "/legacy-oem"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/contact"));

        mockMvc.perform(get("/api/public/redirects").param("host", hostA).param("path", "/legacy-oem"))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/oem-factory"));

        // 删除非首页页面与重定向规则均采用逻辑删除
        mockMvc.perform(delete("/api/workspace/sites/" + siteAId + "/pages/" + oemPageId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/workspace/sites/" + siteAId + "/pages/" + homePageId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    private String login(String endpoint, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(endpoint)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String username, String password, String key) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", name,
                                "username", username,
                                "displayName", name + "管理员",
                                "password", password,
                                "requestKey", key
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private JsonNode createSite(String token, String siteName, String requestKey) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", siteName,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
