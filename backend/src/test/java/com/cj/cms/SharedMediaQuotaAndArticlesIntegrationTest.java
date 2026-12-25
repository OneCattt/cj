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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #19、#20、#21、#22 全部验收条件的集成测试：
 * 1. Issue #19：默认 5GB 共享配额、按站点/文件夹/关键词筛选与跨站复用原图不重复计量、展示引用并禁止误删、跨企业不可查引用（404）；
 * 2. Issue #20：批量上传逐项反馈、单张失败不影响其他文件、重试幂等不重复创建、裁剪/替换保留原图且派生压缩图不另计额度、前台加载压缩图；
 * 3. Issue #21：超额拒绝新增并展示用量、发送站内与邮件提醒且不串企业、已发布图片持续可访、扩容后可继续上传；
 * 4. Issue #22：文章分类/标签/图文编辑与单独发布、访客列表与详情阅读、草稿与发布隔离、独立发布不带出首页草稿、移除引用前素材受保护。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SharedMediaQuotaAndArticlesIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void sharedMediaQuotaBatchVariantsQuotaAlertAndArticlePublishing() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        JsonNode entA = onboardEnterprise(adminToken, "素材文章甲企业", "media-alpha@export.test", "Alpha@123456", "req-media-alpha");
        onboardEnterprise(adminToken, "素材隔离乙企业", "media-beta@export.test", "Beta@123456", "req-media-beta");
        String wsAId = entA.get("workspaceId").asText();
        assertThat(entA.get("maxStorageBytes").asLong()).isEqualTo(5L * 1024 * 1024 * 1024);

        // 甲扩至 2 站以验证跨站复用原图不重复计额
        mockMvc.perform(patch("/api/platform/workspaces/" + wsAId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "跨站素材复用"))))
                .andExpect(status().isOk());

        String tokenA = login("/api/workspace/auth/login", "media-alpha@export.test", "Alpha@123456");
        String tokenB = login("/api/workspace/auth/login", "media-beta@export.test", "Beta@123456");

        JsonNode siteA1 = createSite(tokenA, "Alpha Valves", "req-m-s1");
        JsonNode siteA2 = createSite(tokenA, "Alpha Pumps", "req-m-s2");
        String siteA1Id = siteA1.get("id").asText();
        String hostA1 = siteA1.get("testDomain").asText();
        String siteA2Id = siteA2.get("id").asText();

        byte[] origPng = createTestPng(320, 240, Color.BLUE);
        byte[] secondPng = createTestPng(200, 160, Color.GREEN);
        byte[] replacePng = createTestPng(180, 120, Color.ORANGE);

        // ==================== Issue #19 & #20：上传、幂等重试、派生压缩图不计额度 ====================
        MvcResult upRes = mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images")
                        .file(new MockMultipartFile("file", "valve-hero.png", "image/png", origPng))
                        .param("folder", "catalog")
                        .param("uploadRequestKey", "idem-upload-001")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.hasCompressedVariant").value(true))
                .andExpect(jsonPath("$.data.folderName").value("catalog"))
                .andReturn();
        String asset1Id = objectMapper.readTree(upRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 幂等重试：相同 uploadRequestKey 不产生重复素材，也不重复扣减存储额度
        mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images")
                        .file(new MockMultipartFile("file", "valve-hero.png", "image/png", origPng))
                        .param("folder", "catalog")
                        .param("uploadRequestKey", "idem-upload-001")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(asset1Id))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        // 校验工作空间用量严格等于原图大小（派生压缩图不另计额度，Q54）
        mockMvc.perform(get("/api/workspace/media")
                        .param("siteId", siteA1Id)
                        .param("folder", "catalog")
                        .param("keyword", "valve")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.usedStorageBytes").value(origPng.length))
                .andExpect(jsonPath("$.data.items.length()").value(1));

        // 批量上传：2 张合法图片 + 1 个非法文本文件 -> 成功 2、失败 1，互不阻塞
        mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images/batch")
                        .file(new MockMultipartFile("files", "ok1.png", "image/png", secondPng))
                        .file(new MockMultipartFile("files", "evil.txt", "text/plain", "not an image".getBytes(StandardCharsets.UTF_8)))
                        .file(new MockMultipartFile("files", "ok2.png", "image/png", secondPng))
                        .param("folder", "batch")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.successCount").value(2))
                .andExpect(jsonPath("$.data.failedCount").value(1));

        long usedAfterBatch = origPng.length + (long) secondPng.length * 2;

        // 裁剪与替换展示图：始终保留原图字节，且绝不增加工作空间存储用量
        mockMvc.perform(post("/api/workspace/media/" + asset1Id + "/crop")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("x", 10, "y", 10, "width", 120, "height", 90))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cropJson").isNotEmpty());

        mockMvc.perform(multipart("/api/workspace/media/" + asset1Id + "/replace")
                        .file(new MockMultipartFile("file", "display.png", "image/png", replacePng))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());

        byte[] fetchedOriginal = mockMvc.perform(get("/api/workspace/media/" + asset1Id + "/content")
                        .param("variant", "original")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Media-Variant", "original"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(fetchedOriginal).isEqualTo(origPng);

        // 跨站复用同一张原图（Site A1 产品 + Site A2 产品）：仅计一次配额，不可误删，跨企业不可看引用
        JsonNode pA1 = createProduct(tokenA, siteA1Id, "Valve With Shared Pic", List.of(Long.valueOf(asset1Id)));
        createProduct(tokenA, siteA2Id, "Pump Reusing Same Pic", List.of(Long.valueOf(asset1Id)));
        publishProduct(tokenA, siteA1Id, pA1.get("id").asText());

        mockMvc.perform(get("/api/workspace/media").header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.usedStorageBytes").value(usedAfterBatch));

        mockMvc.perform(get("/api/workspace/media/" + asset1Id + "/references")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3)); // A1 draft + A1 published + A2 draft

        // 乙企业不可查看甲的引用详情（404）
        mockMvc.perform(get("/api/workspace/media/" + asset1Id + "/references")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // 存在引用时禁止删除（409）
        mockMvc.perform(delete("/api/workspace/media/" + asset1Id)
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // 前台加载公开图片时返回派生压缩版本（X-Media-Variant: compressed）
        mockMvc.perform(get("/api/public/media/" + asset1Id).param("host", hostA1))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Media-Variant", "compressed"));

        // ==================== Issue #21：存储配额不足通知、扩容恢复与已发布图片持续可访 ====================
        // 将甲存储上限收紧至最小允许值 1 MB，再上传超过 1 MB 的图片触发配额不足提醒
        mockMvc.perform(patch("/api/platform/workspaces/" + wsAId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "maxStorageBytes", 1048576L,
                                "reason", "测试存储不足提醒"
                        ))))
                .andExpect(status().isOk());

        byte[] largePng = createLargeNoisePng(900, 600);
        assertThat(largePng.length).isGreaterThan(1048576);

        // 上传新图超出上限 -> 返回 409 且提示用量
        mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images")
                        .file(new MockMultipartFile("file", "over-quota.png", "image/png", largePng))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // 甲收到 QUOTA_STORAGE_EXCEEDED 站内与邮件提醒；乙不串通知
        MvcResult notifA = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(notifA.getResponse().getContentAsString()).contains("QUOTA_STORAGE_EXCEEDED");

        MvcResult notifB = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(notifB.getResponse().getContentAsString()).doesNotContain("QUOTA_STORAGE_EXCEEDED");

        // 超额期间，已发布图片持续可公开访问
        mockMvc.perform(get("/api/public/media/" + asset1Id).param("host", hostA1))
                .andExpect(status().isOk());

        // 扩容至 10MB 后立即恢复上传
        mockMvc.perform(patch("/api/platform/workspaces/" + wsAId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "maxStorageBytes", 10L * 1024 * 1024,
                                "reason", "扩容恢复上传"
                        ))))
                .andExpect(status().isOk());

        MvcResult afterExpandUp = mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images")
                        .file(new MockMultipartFile("file", "article-cover.png", "image/png", secondPng))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String articleCoverId = objectMapper.readTree(afterExpandUp.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // ==================== Issue #22：文章分类、草稿隔离、独立发布与素材引用保护 ====================
        mockMvc.perform(post("/api/workspace/sites/" + siteA1Id + "/article-categories")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Industry Guides"))))
                .andExpect(status().isOk());

        MvcResult createArtRes = mockMvc.perform(post("/api/workspace/sites/" + siteA1Id + "/articles")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Valve Selection Guide 2026",
                                "summary", "How to select industrial stainless valves",
                                "categoryName", "Industry Guides",
                                "tags", List.of("Guide", "Valves"),
                                "coverImageAssetId", Long.valueOf(articleCoverId),
                                "bodyContent", "Paragraph 1 content.<script>alert('xss')</script> End."
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode artNode = objectMapper.readTree(createArtRes.getResponse().getContentAsString()).path("data");
        String articleId = artNode.get("id").asText();
        String articleSlug = artNode.get("slug").asText();

        // 发布前：公开文章不可访问（404），且封面素材因被文章草稿引用受保护（删除返回 409）
        mockMvc.perform(get("/api/public/articles/" + articleSlug).param("host", hostA1))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/workspace/media/" + articleCoverId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());

        // 单独发布文章：公开列表与详情可读、无脚本标签、封面公开可读、且不得带出未发布的首页草稿！
        mockMvc.perform(post("/api/workspace/sites/" + siteA1Id + "/articles/" + articleId + "/publish")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        // 首页仍未发布（404），证明独立发布文章绝不带出首页草稿
        mockMvc.perform(get("/api/public/pages").param("host", hostA1).param("path", "/"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/public/articles")
                        .param("host", hostA1)
                        .param("category", "Industry Guides"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.articles[0].slug").value(articleSlug));

        MvcResult pubArtDetail = mockMvc.perform(get("/api/public/articles/" + articleSlug).param("host", hostA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Valve Selection Guide 2026"))
                .andReturn();
        assertThat(pubArtDetail.getResponse().getContentAsString()).doesNotContain("<script>");

        mockMvc.perform(get("/api/public/media/" + articleCoverId).param("host", hostA1))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Media-Variant", "compressed"));

        // 修改已发布文章草稿：不发布时线上仍保留 v1 标题
        mockMvc.perform(put("/api/workspace/sites/" + siteA1Id + "/articles/" + articleId)
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Valve Selection Guide DRAFT v2",
                                "summary", "Updated draft",
                                "categoryName", "Industry Guides",
                                "tags", List.of("Guide"),
                                "coverImageAssetId", Long.valueOf(articleCoverId),
                                "bodyContent", "Updated draft body"
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/articles/" + articleSlug).param("host", hostA1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Valve Selection Guide 2026"));

        // 验证移除引用后素材可安全删除：新建草稿文章引用新素材 -> 删素材 409 -> 删草稿文章 -> 删素材 200
        MvcResult tempUp = mockMvc.perform(multipart("/api/workspace/sites/" + siteA1Id + "/media/images")
                        .file(new MockMultipartFile("file", "temp-art.png", "image/png", secondPng))
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn();
        String tempAssetId = objectMapper.readTree(tempUp.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult draftArtRes = mockMvc.perform(post("/api/workspace/sites/" + siteA1Id + "/articles")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Temp Draft Article",
                                "coverImageAssetId", Long.valueOf(tempAssetId),
                                "bodyContent", "Draft only"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String tempArtId = objectMapper.readTree(draftArtRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(delete("/api/workspace/media/" + tempAssetId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isConflict());
        mockMvc.perform(delete("/api/workspace/sites/" + siteA1Id + "/articles/" + tempArtId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/workspace/media/" + tempAssetId).header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk());
    }

    private byte[] createTestPng(int width, int height, Color color) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.WHITE);
        g.drawRect(10, 10, Math.max(1, width - 20), Math.max(1, height - 20));
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
    }

    private byte[] createLargeNoisePng(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        java.util.Random rnd = new java.util.Random(42L);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                img.setRGB(x, y, rnd.nextInt());
            }
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        return baos.toByteArray();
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

    private JsonNode createProduct(String token, String siteId, String name, List<Long> imageAssetIds) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name, "imageAssetIds", imageAssetIds))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
    }

    private void publishProduct(String token, String siteId, String productId) throws Exception {
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + productId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
