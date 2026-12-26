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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #75 验收集成测试：
 * 1. 同空间跨站共享素材仅在一站发布时，已发布站 200、未发布站 404；跨空间访问 404；仅草稿引用 404；
 * 2. 多处引用（产品 + 文章同时引用同一素材）：下架产品后仍可通过文章引用访问（200）；替换文章素材再发布后最后引用解除，立即 404；
 * 3. 产品回退至旧版本后，旧版本素材引用自动恢复可访问（200）；
 * 4. 存量分批回填与差异对账幂等且完全一致（inSync=true, missingCount=0, extraCount=0）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicMediaRefIndexIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void indexedPublicMediaAuthorizationCoversMultiSourceRollbackUnpublishAndParity() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        JsonNode entA = onboardEnterprise(adminToken, "图片索引企业A", "mref-a@test.local", "Mref@123456", "req-mref-a");
        JsonNode entB = onboardEnterprise(adminToken, "图片索引企业B", "mref-b@test.local", "Mref@123456", "req-mref-b");
        mockMvc.perform(patch("/api/platform/workspaces/" + entA.get("workspaceId").asText() + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "测试同空间双站共享素材"))))
                .andExpect(status().isOk());

        String tokA = login("/api/workspace/auth/login", "mref-a@test.local", "Mref@123456");
        String tokB = login("/api/workspace/auth/login", "mref-b@test.local", "Mref@123456");

        JsonNode siteA1 = createSite(tokA, "索引站A1", "req-mref-sa1");
        JsonNode siteA2 = createSite(tokA, "索引站A2", "req-mref-sa2");
        JsonNode siteB1 = createSite(tokB, "索引站B1", "req-mref-sb1");

        String sa1Id = siteA1.get("id").asText();
        String hostA1 = siteA1.get("testDomain").asText();
        String hostA2 = siteA2.get("testDomain").asText();
        String hostB1 = siteB1.get("testDomain").asText();

        String asset1 = uploadPng(tokA, sa1Id, "img1.png", Color.BLUE, "mref-img-1");
        String asset2 = uploadPng(tokA, sa1Id, "img2.png", Color.GREEN, "mref-img-2");
        String draftOnlyAsset = uploadPng(tokA, sa1Id, "draft.png", Color.RED, "mref-img-draft");

        // 1. 仅草稿引用不公开（404）
        String prodId = createProduct(tokA, sa1Id, "Valve X", List.of(asset1), "mref-p1");
        createProduct(tokA, sa1Id, "Draft Only", List.of(draftOnlyAsset), "mref-pdraft");
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA1)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/media/" + draftOnlyAsset + "?host=" + hostA1)).andExpect(status().isNotFound());

        // 2. 发布产品 -> 站点 A1 可访（200），同空间未发布该图的 A2 拒绝（404），跨空间 B1 拒绝（404）
        mockMvc.perform(post("/api/workspace/sites/" + sa1Id + "/products/" + prodId + "/publish")
                        .header("Authorization", "Bearer " + tokA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA1)).andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA2)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostB1)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/media/" + draftOnlyAsset + "?host=" + hostA1)).andExpect(status().isNotFound());

        // 3. 文章同时引用 asset1 并发布 -> 此时 asset1 有产品 + 文章两处有效引用
        String artId = createArticle(tokA, sa1Id, "Guide 1", asset1, "mref-art-1");
        mockMvc.perform(post("/api/workspace/sites/" + sa1Id + "/articles/" + artId + "/publish")
                        .header("Authorization", "Bearer " + tokA))
                .andExpect(status().isOk());

        // 4. 安全下架产品（撤下一处引用）-> 因文章仍在引用 asset1，继续 200！
        mockMvc.perform(post("/api/workspace/sites/" + sa1Id + "/products/" + prodId + "/unpublish")
                        .header("Authorization", "Bearer " + tokA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA1)).andExpect(status().isOk());

        // 5. 替换文章封面为 asset2 并重新发布 -> 最后一处 asset1 引用解除：asset1 立即 404，asset2 立即 200！
        mockMvc.perform(put("/api/workspace/sites/" + sa1Id + "/articles/" + artId)
                        .header("Authorization", "Bearer " + tokA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Guide 1 Updated",
                                "coverImageAssetId", asset2,
                                "bodyContent", "Updated body"
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + sa1Id + "/articles/" + artId + "/publish")
                        .header("Authorization", "Bearer " + tokA))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA1)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/media/" + asset2 + "?host=" + hostA1)).andExpect(status().isOk());

        // 6. 产品回退至 v1（恢复 asset1）-> asset1 重新 200！
        mockMvc.perform(post("/api/workspace/sites/" + sa1Id + "/products/" + prodId + "/rollback")
                        .header("Authorization", "Bearer " + tokA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("versionNo", 1, "syncDraft", false))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + asset1 + "?host=" + hostA1)).andExpect(status().isOk());

        // 7. 差异对账与分批回填幂等验证
        mockMvc.perform(get("/api/platform/maintenance/media-ref-index/reconcile?siteId=" + sa1Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inSync").value(true))
                .andExpect(jsonPath("$.data.missingCount").value(0))
                .andExpect(jsonPath("$.data.extraCount").value(0));

        mockMvc.perform(post("/api/platform/maintenance/media-ref-index/rebuild?batchSize=50")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/platform/maintenance/media-ref-index/reconcile?siteId=" + sa1Id)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.inSync").value(true));
    }

    private String createArticle(String token, String siteId, String title, String coverId, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/articles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", title,
                                "coverImageAssetId", coverId,
                                "bodyContent", "Article body",
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
    }

    private String createProduct(String token, String siteId, String name, List<String> imgIds, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "imageAssetIds", imgIds,
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
    }

    private String uploadPng(String token, String siteId, String name, Color color, String key) throws Exception {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 16, 16);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        MockMultipartFile file = new MockMultipartFile("file", name, "image/png", out.toByteArray());
        MvcResult res = mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/media/images")
                        .file(file)
                        .param("uploadRequestKey", key)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asText();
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
