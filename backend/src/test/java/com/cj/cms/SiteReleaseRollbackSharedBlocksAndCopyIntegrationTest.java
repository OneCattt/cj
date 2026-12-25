package com.cj.cms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #28、#29、#30、#31、#32、#33 全部验收条件的集成测试：
 * 1. Issue #28：整站发布前检查未上线依赖、取消无变化、拒绝未确认依赖、确认后原子联合发布；
 * 2. Issue #29：单页/单产品/单文章及整站回退、历史素材可访问、询盘/积分/账号状态不受影响；
 * 3. Issue #30：检查产品页面引用、取消保留引用、确认后解除关联并移除唯一商品空区块且不夹带未发布草稿；
 * 4. Issue #31：全站公共页眉发布同步关联页、单页隐藏恢复后仍跟随、解除关联后独立编辑不被覆盖；
 * 5. Issue #32：我的区块仅本工作空间可见、插入两次独立 ID、跨站插入清空业务绑定并提示重绑、删除库设计不改页面；
 * 6. Issue #33：跨站复制主题与有权素材、拒绝无权素材、不覆盖目标站域名、不回读源站产品、修改副本不影响源站。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SiteReleaseRollbackSharedBlocksAndCopyIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void wholeSiteReleaseRollbackSafeUnpublishSharedBlocksLibraryAndCrossSiteCopy() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode entA = onboardEnterprise(adminToken, "发布回退测试企业甲", "rel-alpha@export.test", "Alpha@123456", "req-rel-alpha");
        JsonNode entB = onboardEnterprise(adminToken, "隔离企业乙", "rel-beta@export.test", "Beta@123456", "req-rel-beta");
        String wsAId = entA.get("workspaceId").asText();

        // 甲企业扩容至 2 站
        mockMvc.perform(patch("/api/platform/workspaces/" + wsAId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "跨站复用测试"))))
                .andExpect(status().isOk());

        String tokenA = login("/api/workspace/auth/login", "rel-alpha@export.test", "Alpha@123456");
        String tokenB = login("/api/workspace/auth/login", "rel-beta@export.test", "Beta@123456");

        JsonNode siteA = createSite(tokenA, "Alpha Valves", "req-rel-sa");
        JsonNode siteB = createSite(tokenA, "Alpha Fittings", "req-rel-sb");
        JsonNode siteOtherWs = createSite(tokenB, "Beta Site", "req-rel-other");
        String siteAId = siteA.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String siteBId = siteB.get("id").asText();
        String hostB = siteB.get("testDomain").asText();
        String otherSiteId = siteOtherWs.get("id").asText();

        String homePageId = findPageIdByPath(tokenA, siteAId, "/");

        // 上传两张图给甲站，一张图给乙企业（用于验证跨企业素材权限拦截）
        String img1Id = uploadPng(tokenA, siteAId, "v1.png", Color.BLUE);
        String img2Id = uploadPng(tokenA, siteAId, "v2.png", Color.GREEN);
        String otherWsImgId = uploadPng(tokenB, otherSiteId, "secret.png", Color.RED);

        // 创建草稿产品 P1（挂 img1）与草稿文章 A1
        MvcResult prodRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Gate Valve V1",
                                "modelNo", "GV-100",
                                "description", "Version 1 product",
                                "imageAssetIds", List.of(img1Id)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String prod1Id = objectMapper.readTree(prodRes.getResponse().getContentAsString()).path("data").path("id").asText();
        String prod1Slug = objectMapper.readTree(prodRes.getResponse().getContentAsString()).path("data").path("slug").asText();

        MvcResult artRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/articles")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Valve Guide V1",
                                "summary", "Summary V1",
                                "bodyContent", "Body V1",
                                "coverImageAssetId", img1Id
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String art1Id = objectMapper.readTree(artRes.getResponse().getContentAsString()).path("data").path("id").asText();
        String art1Slug = objectMapper.readTree(artRes.getResponse().getContentAsString()).path("data").path("slug").asText();

        // 首页区块显式引用 P1（唯一绑定商品）
        List<Map<String, Object>> homeBlocksV1 = List.of(
                Map.of("id", "hero-1", "type", "hero-banner", "props", Map.of("headline", "Home V1")),
                Map.of("id", "prod-showcase-1", "type", "product-grid", "props", Map.of(
                        "title", "Flagship Valve",
                        "productIds", List.of(prod1Id)
                ))
        );
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Home Title V1",
                                "draftBlocksJson", objectMapper.writeValueAsString(homeBlocksV1)
                        ))))
                .andExpect(status().isOk());

        // ==================== Issue #28：整站发布前检查、取消无变化、确认联合发布 ====================
        MvcResult checkRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/publish-check")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode checkData = objectMapper.readTree(checkRes.getResponse().getContentAsString()).path("data");
        assertThat(checkData.path("unpublishedDependencies").toString()).contains("Gate Valve V1");

        // 取消（不联合发布依赖时返回 409），线上保持未发布（404）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/publish-all")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("includeDependencies", false))))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isNotFound());

        // 确认一起发布 -> 首页、产品、文章同步上线，生成整站快照 #1
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/publish-all")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("releaseNote", "Release 1", "includeDependencies", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.releaseNo").value(1));

        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Home Title V1"));
        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Gate Valve V1"));
        mockMvc.perform(get("/api/public/articles/" + art1Slug).param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Valve Guide V1"));

        // ==================== Issue #29：提交询盘与记录积分后，验证单项与整站回退 ====================
        // 提交一条买家询盘，用于验证回退不改变询盘与积分
        mockMvc.perform(post("/api/public/inquiries").param("host", hostA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "inq-before-rollback-1",
                                "buyerName", "Buyer Tom",
                                "buyerEmail", "tom@buyer.test",
                                "message", "Need 500 valves"
                        ))))
                .andExpect(status().isOk());

        long creditsBefore = fetchWorkspaceCredits(tokenA);

        // 升级到 V2 并执行整站发布 #2
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Home Title V2",
                                "draftBlocksJson", objectMapper.writeValueAsString(homeBlocksV1)
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/products/" + prod1Id)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Gate Valve V2",
                                "modelNo", "GV-200",
                                "description", "Version 2 product",
                                "imageAssetIds", List.of(img2Id)
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/articles/" + art1Id)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Valve Guide V2",
                                "summary", "Summary V2",
                                "bodyContent", "Body V2",
                                "coverImageAssetId", img2Id
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/publish-all")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("releaseNote", "Release 2", "includeDependencies", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.releaseNo").value(2));

        // 单项回退页面到 v1（产品/文章保持 v2）
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/rollback")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("versionNo", 1, "syncDraft", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Home Title V1"));
        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Gate Valve V2"));

        // 单项回退产品到 v1，历史图片 img1 保持可访问
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products/" + prod1Id + "/rollback")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("versionNo", 1, "syncDraft", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Gate Valve V1"));
        mockMvc.perform(get("/api/public/media/" + img1Id).param("host", hostA))
                .andExpect(status().isOk());

        // 单项回退文章到 v1
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/articles/" + art1Id + "/rollback")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("versionNo", 1, "syncDraft", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/articles/" + art1Slug).param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Valve Guide V1"));

        // 整站回退到 Release #2 再回退到 Release #1，确认询盘与积分未受影响
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/releases/2/rollback")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Home Title V2"));
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/releases/1/rollback")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Home Title V1"));
        assertThat(fetchWorkspaceCredits(tokenA)).isEqualTo(creditsBefore);
        mockMvc.perform(get("/api/workspace/inquiries").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));

        // ==================== Issue #30：安全下架被引用产品（唯一商品去空块、不夹带未发布草稿） ====================
        // 在首页制造一条未发布的草稿标题修改，下架产品时绝不可夹带上线
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homePageId + "/draft")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Unpublished Draft Do Not Leak",
                                "draftBlocksJson", objectMapper.writeValueAsString(homeBlocksV1)
                        ))))
                .andExpect(status().isOk());

        // 查询引用位置
        MvcResult refRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/products/" + prod1Id + "/references")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode refData = objectMapper.readTree(refRes.getResponse().getContentAsString()).path("data");
        assertThat(refData.path("references").size()).isGreaterThanOrEqualTo(1);
        assertThat(refData.path("references").get(0).path("soleProduct").asBoolean()).isTrue();

        // 未确认解除引用 -> 拒绝下架（409），产品和引用全部保留
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products/" + prod1Id + "/unpublish")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", false))))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isOk());

        // 确认解除并安全下架 -> 产品 404，首页唯一商品空区块被移除，且未发布草稿标题未泄漏上线
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products/" + prod1Id + "/unpublish")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.removedEmptyBlockCount").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/api/public/products/" + prod1Slug).param("host", hostA))
                .andExpect(status().isNotFound());
        MvcResult homeAfterUnpublish = mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Home Title V1"))
                .andReturn();
        assertThat(objectMapper.readTree(homeAfterUnpublish.getResponse().getContentAsString())
                .path("data").path("blocksJson").asText()).doesNotContain("prod-showcase-1");

        // ==================== Issue #31：全站公共区块（同步、单页隐藏恢复仍跟随、解除关联独立） ====================
        String aboutPageId = createAndPublishPage(tokenA, siteAId, "About Us", "/about-shared");
        String landingPageId = createAndPublishPage(tokenA, siteAId, "Landing", "/landing-shared");

        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/shared-blocks/header")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "全站页眉",
                                "draftConfigJson", objectMapper.writeValueAsString(Map.of("announcement", "Banner V1"))
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/shared-blocks/header/publish")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        // /about-shared 设为单页隐藏，/landing-shared 设为解除关联并自定义
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + aboutPageId + "/shared-overrides/header")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("overrideMode", "HIDDEN"))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + landingPageId + "/shared-overrides/header")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "overrideMode", "DETACHED",
                                "detachedConfigJson", objectMapper.writeValueAsString(Map.of("announcement", "Detached Custom Header"))
                        ))))
                .andExpect(status().isOk());

        // 全站公共页眉升级到 Banner V2 并发布
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/shared-blocks/header")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "全站页眉",
                                "draftConfigJson", objectMapper.writeValueAsString(Map.of("announcement", "Banner V2"))
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/shared-blocks/header/publish")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        // 首页跟随更新到 V2，/about-shared 隐藏，/landing-shared 保持独立配置
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sharedHeaderHidden").value(false))
                .andExpect(jsonPath("$.data.sharedHeaderJson").value(org.hamcrest.Matchers.containsString("Banner V2")));
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/about-shared"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sharedHeaderHidden").value(true));
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/landing-shared"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sharedHeaderJson").value(org.hamcrest.Matchers.containsString("Detached Custom Header")));

        // /about-shared 取消隐藏恢复 FOLLOW -> 立即跟随最新 Banner V2
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + aboutPageId + "/shared-overrides/header")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("overrideMode", "FOLLOW"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/about-shared"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sharedHeaderHidden").value(false))
                .andExpect(jsonPath("$.data.sharedHeaderJson").value(org.hamcrest.Matchers.containsString("Banner V2")));

        // ==================== Issue #32：我的区块（工作空间隔离、双插独立、跨站清绑定、删除不改页） ====================
        MvcResult saveLibRes = mockMvc.perform(post("/api/workspace/block-library")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourceSiteId", Long.parseLong(siteAId),
                                "name", "Reusable Valve Grid",
                                "category", "product-grid",
                                "blockJson", objectMapper.writeValueAsString(Map.of(
                                        "id", "orig-grid",
                                        "type", "product-grid",
                                        "props", Map.of("title", "Valves", "productIds", List.of(prod1Id))
                                ))
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String savedBlockId = objectMapper.readTree(saveLibRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 乙企业不可见且不可实例化（404）
        mockMvc.perform(get("/api/workspace/block-library").header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(post("/api/workspace/block-library/" + savedBlockId + "/instantiate")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 同站插入两次获得不同独立 ID
        MvcResult inst1 = mockMvc.perform(post("/api/workspace/block-library/" + savedBlockId + "/instantiate")
                        .param("targetSiteId", siteAId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult inst2 = mockMvc.perform(post("/api/workspace/block-library/" + savedBlockId + "/instantiate")
                        .param("targetSiteId", siteAId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String id1 = objectMapper.readTree(objectMapper.readTree(inst1.getResponse().getContentAsString()).path("data").path("blockJson").asText()).path("id").asText();
        String id2 = objectMapper.readTree(objectMapper.readTree(inst2.getResponse().getContentAsString()).path("data").path("blockJson").asText()).path("id").asText();
        assertThat(id1).isNotEqualTo(id2);

        // 跨站插入 Site B 自动清空源站 productIds 并提示重新绑定
        MvcResult crossInst = mockMvc.perform(post("/api/workspace/block-library/" + savedBlockId + "/instantiate")
                        .param("targetSiteId", siteBId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.requiresRebind").value(true))
                .andReturn();
        String crossBlockJson = objectMapper.readTree(crossInst.getResponse().getContentAsString()).path("data").path("blockJson").asText();
        assertThat(crossBlockJson).doesNotContain(prod1Id);

        // 删除库中设计不影响任何已发布页面
        mockMvc.perform(delete("/api/workspace/block-library/" + savedBlockId)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/pages").param("host", hostA).param("path", "/"))
                .andExpect(status().isOk());

        // ==================== Issue #33：跨站复制主题（权限校验、不覆盖目标域名、副本独立） ====================
        // 带出无权素材（乙企业素材）必须被拒绝（403）
        mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/themes/copy-from")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourceSiteId", Long.parseLong(siteAId),
                                "mediaAssetIds", List.of(Long.parseLong(otherWsImgId))
                        ))))
                .andExpect(status().isForbidden());

        // 合法跨站复制主题与有权素材
        MvcResult copyRes = mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/themes/copy-from")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "sourceSiteId", Long.parseLong(siteAId),
                                "presetName", "Copied From Alpha Valves",
                                "mediaAssetIds", List.of(Long.parseLong(img1Id)),
                                "activateImmediately", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.targetDomainPreserved").value(hostB))
                .andExpect(jsonPath("$.data.copiedMediaAssetIds[0]").value(img1Id))
                .andReturn();
        String copiedPresetId = objectMapper.readTree(copyRes.getResponse().getContentAsString())
                .path("data").path("createdPreset").path("id").asText();

        // 目标站域名未改变且不包含源站产品
        mockMvc.perform(get("/api/workspace/sites/" + siteBId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.site.testDomain").value(hostB));
        mockMvc.perform(get("/api/workspace/sites/" + siteBId + "/products").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // 修改目标站复制出的主题副本不影响源站主题
        String sourceThemeBefore = objectMapper.readTree(
                mockMvc.perform(get("/api/workspace/sites/" + siteAId).header("Authorization", "Bearer " + tokenA))
                        .andReturn().getResponse().getContentAsString()
        ).path("data").path("themeConfigJson").asText();
        mockMvc.perform(put("/api/workspace/sites/" + siteBId + "/themes/" + copiedPresetId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Modified Target Theme",
                                "themeConfigJson", "{\"primaryColor\":\"#7c3aed\",\"accentColor\":\"#1e1b4b\",\"surfaceColor\":\"#ffffff\",\"fontFamily\":\"Inter, sans-serif\"}"
                        ))))
                .andExpect(status().isOk());
        String sourceThemeAfter = objectMapper.readTree(
                mockMvc.perform(get("/api/workspace/sites/" + siteAId).header("Authorization", "Bearer " + tokenA))
                        .andReturn().getResponse().getContentAsString()
        ).path("data").path("themeConfigJson").asText();
        assertThat(sourceThemeAfter).isEqualTo(sourceThemeBefore);
    }

    private String findPageIdByPath(String token, String siteId, String path) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        for (JsonNode p : objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("pages")) {
            if (path.equals(p.path("path").asText())) return p.path("id").asText();
        }
        throw new IllegalStateException("Page not found: " + path);
    }

    private String createAndPublishPage(String token, String siteId, String title, String path) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("title", title, "path", path))))
                .andExpect(status().isOk())
                .andReturn();
        String pageId = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages/" + pageId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return pageId;
    }

    private long fetchWorkspaceCredits(String token) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("aiCreditBalance").asLong();
    }

    private String uploadPng(String token, String siteId, String name, Color color) throws Exception {
        BufferedImage img = new BufferedImage(80, 60, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 80, 60);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        MvcResult res = mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/media/images")
                        .file(new MockMultipartFile("file", name, "image/png", out.toByteArray()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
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
                        .content(objectMapper.writeValueAsString(Map.of("name", siteName, "requestKey", requestKey))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }
}
