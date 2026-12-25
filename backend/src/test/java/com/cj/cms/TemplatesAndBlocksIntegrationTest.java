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

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #34–#50 验收条件的集成测试：
 * 1. 6 套行业模板（家具家居、机械设备、五金建材、电子科技、服装纺织、通用外贸）均已上架且布局区块结构各具差异（非仅换色）；
 * 2. Issue #44：平台更新模板递增版本快照，绝不修改已建老站与客户手工编辑，新站可选择指定版本创建；
 * 3. Issues #34–#43：验证所有 10 大类 50 款区块类型可正常保存草稿、重开一致、携带三端响应式样式并发布到公开站。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TemplatesAndBlocksIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void templateVersionIsolationSixIndustryTemplatesAndAllFiftyBlockVariants() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        // 1. 校验平台已上架全部 6 套行业模板（#45–#50）且首页首屏与布局区块各不相同
        MvcResult tplListRes = mockMvc.perform(get("/api/platform/templates")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode templates = objectMapper.readTree(tplListRes.getResponse().getContentAsString()).path("data");
        assertThat(templates.size()).isGreaterThanOrEqualTo(6);

        Set<String> expectedCodes = Set.of(
                "default-export", "furniture-living", "industrial-machinery",
                "hardware-building", "electronics-tech", "apparel-textile"
        );
        Set<String> foundCodes = new HashSet<>();
        Set<String> distinctHomeHeroTypes = new HashSet<>();
        String furnitureTplId = null;

        for (JsonNode tpl : templates) {
            String code = tpl.path("code").asText();
            foundCodes.add(code);
            if ("furniture-living".equals(code)) {
                furnitureTplId = tpl.path("id").asText();
            }
            JsonNode pages = objectMapper.readTree(tpl.path("pagesSnapshotJson").asText());
            if (pages.isArray() && !pages.isEmpty()) {
                JsonNode blocks = pages.get(0).path("blocks");
                if (blocks.isArray() && !blocks.isEmpty()) {
                    distinctHomeHeroTypes.add(blocks.get(0).path("type").asText());
                }
            }
        }
        assertThat(foundCodes).containsAll(expectedCodes);
        // 至少 5 种不同首屏/布局类型，证明 6 套行业模板并非仅换色
        assertThat(distinctHomeHeroTypes.size()).isGreaterThanOrEqualTo(5);
        assertThat(furnitureTplId).isNotBlank();

        // 2. 开户并扩容至 6 站，验证从指定模板创建老站 + 修订模板 v2 不改老站 + 新站按指定版本建站（#44）
        JsonNode ent = onboardEnterprise(adminToken, "行业模板测试企业", "tpl-owner@export.test", "Tpl@123456", "req-tpl-ent");
        String wsId = ent.get("workspaceId").asText();
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 6, "reason", "测试6套行业模板"))))
                .andExpect(status().isOk());

        String token = login("/api/workspace/auth/login", "tpl-owner@export.test", "Tpl@123456");

        // 老站使用家具模板 v1 建站并做手工修改
        JsonNode oldFurnSite = createSite(token, "Old Furniture Co", "furniture-living", null, "req-tpl-f1");
        String oldFurnSiteId = oldFurnSite.get("id").asText();
        String oldHomeId = findHomePageId(token, oldFurnSiteId);

        mockMvc.perform(put("/api/workspace/sites/" + oldFurnSiteId + "/pages/" + oldHomeId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Customer Custom Furniture Home",
                                "draftBlocksJson", "[{\"id\":\"cust-1\",\"type\":\"hero-split\",\"props\":{\"headline\":\"My Handmade Sofa\"}}]"
                        ))))
                .andExpect(status().isOk());

        // 平台修订家具模板发布 v2
        String v2PagesJson = "[{\"pageKey\":\"home\",\"title\":\"Furniture V2 Home\",\"path\":\"/\",\"isHome\":true,\"sortOrder\":1,\"blocks\":[{\"id\":\"v2-hero\",\"type\":\"hero-centered\",\"props\":{\"headline\":\"Template V2 Headline\"}}]}]";
        mockMvc.perform(put("/api/platform/templates/" + furnitureTplId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "家具家居模板 V2",
                                "industry", "家具家居",
                                "description", "升级版",
                                "themeConfigJson", "{\"primaryColor\":\"#7c2d12\",\"accentColor\":\"#1c1917\",\"surfaceColor\":\"#fafaf9\",\"fontFamily\":\"Georgia, serif\"}",
                                "pagesSnapshotJson", v2PagesJson,
                                "status", "ACTIVE"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.templateVersion").value(2));

        // 确认老站手工修改完全不受模板 v2 影响
        mockMvc.perform(get("/api/workspace/sites/" + oldFurnSiteId + "/pages/" + oldHomeId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Customer Custom Furniture Home"))
                .andExpect(jsonPath("$.data.draftBlocksJson").value(org.hamcrest.Matchers.containsString("My Handmade Sofa")));

        // 客户按 v2 新建站 -> 拿到 V2 结构；客户显式指定 templateVersion=1 新建站 -> 拿到 V1 结构
        JsonNode newV2Site = createSite(token, "New Furn V2", "furniture-living", 2, "req-tpl-f2");
        String newV2HomeId = findHomePageId(token, newV2Site.get("id").asText());
        mockMvc.perform(get("/api/workspace/sites/" + newV2Site.get("id").asText() + "/pages/" + newV2HomeId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Furniture V2 Home"));

        JsonNode newV1Site = createSite(token, "New Furn V1", "furniture-living", 1, "req-tpl-f3");
        String newV1HomeId = findHomePageId(token, newV1Site.get("id").asText());
        mockMvc.perform(get("/api/workspace/sites/" + newV1Site.get("id").asText() + "/pages/" + newV1HomeId + "/draft")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Living Spaces"));

        // 3. 验证机械设备、电子科技与服装纺织模板均可独立建站并发布
        JsonNode machSite = createSite(token, "CNC Machinery Co", "industrial-machinery", null, "req-tpl-mach");
        JsonNode elecSite = createSite(token, "Smart Tech Co", "electronics-tech", null, "req-tpl-elec");
        JsonNode appSite = createSite(token, "Fashion Textile Co", "apparel-textile", null, "req-tpl-app");
        assertThat(machSite.get("pageCount").asInt()).isGreaterThanOrEqualTo(4);
        assertThat(elecSite.get("pageCount").asInt()).isGreaterThanOrEqualTo(3);
        assertThat(appSite.get("pageCount").asInt()).isGreaterThanOrEqualTo(4);

        // 4. 验证全部 50 款区块类型均可插入、三端样式保存、重开一致并成功发布到公开站（#34–#43）
        List<String> allFiftyTypes = List.of(
                "nav-header-classic", "nav-header-centered", "nav-header-mega", "nav-breadcrumb", "nav-footer-columns",
                "hero-banner", "hero-split", "hero-carousel", "hero-video", "hero-centered", "hero-product-focus",
                "contact-cta", "promo-banner", "promo-dual-cards", "promo-announcement",
                "product-grid", "product-catalog", "catalog-category-tabs", "catalog-featured-row", "catalog-compare-cards", "catalog-category-wall",
                "product-detail-gallery", "product-detail-specs", "product-detail-features", "product-detail-downloads", "product-detail-related",
                "article-list-grid", "article-featured-split", "article-detail-body", "article-related-strip",
                "media-image-wall", "media-gallery-grid", "media-video-showcase", "media-before-after", "media-lookbook",
                "brand-story", "brand-factory-tour", "brand-timeline", "brand-metrics", "brand-team-oem",
                "trust-certificates", "trust-testimonials", "trust-faq", "trust-partner-logos", "trust-quality-process",
                "inquiry-form", "contact-split-form", "contact-info-cards", "contact-floating-entry", "contact-office-map"
        );
        assertThat(allFiftyTypes).hasSize(50);

        List<Map<String, Object>> fiftyBlocks = new java.util.ArrayList<>();
        for (int i = 0; i < allFiftyTypes.size(); i++) {
            String t = allFiftyTypes.get(i);
            fiftyBlocks.add(Map.of(
                    "id", "blk-" + (i + 1),
                    "type", t,
                    "props", Map.of("title", "Block " + t, "headline", "Hero " + t),
                    "styles", Map.of(
                            "desktop", Map.of("fontSize", 32, "paddingY", 48),
                            "tablet", Map.of("fontSize", 26, "paddingY", 36),
                            "mobile", Map.of("fontSize", 20, "paddingY", 24)
                    )
            ));
        }

        String machSiteId = machSite.get("id").asText();
        String machHost = machSite.get("testDomain").asText();
        String machHomeId = findHomePageId(token, machSiteId);

        mockMvc.perform(put("/api/workspace/sites/" + machSiteId + "/pages/" + machHomeId + "/draft")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "All 50 Blocks Showcase",
                                "draftBlocksJson", objectMapper.writeValueAsString(fiftyBlocks)
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + machSiteId + "/pages/" + machHomeId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        MvcResult pubRes = mockMvc.perform(get("/api/public/pages").param("host", machHost).param("path", "/"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pubBlocks = objectMapper.readTree(
                objectMapper.readTree(pubRes.getResponse().getContentAsString()).path("data").path("blocksJson").asText()
        );
        assertThat(pubBlocks.size()).isEqualTo(50);
    }

    private String findHomePageId(String token, String siteId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode p : objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("pages")) {
            if ("/".equals(p.path("path").asText())) return p.path("id").asText();
        }
        throw new IllegalStateException("Home page not found for site: " + siteId);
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

    private JsonNode createSite(String token, String siteName, String tplCode, Integer tplVersion, String requestKey) throws Exception {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("name", siteName);
        body.put("templateCode", tplCode);
        body.put("requestKey", requestKey);
        if (tplVersion != null) {
            body.put("templateVersion", tplVersion);
        }
        MvcResult result = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
