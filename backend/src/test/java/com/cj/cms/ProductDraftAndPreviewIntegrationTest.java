package com.cj.cms;

import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.WorkspaceMapper;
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

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #4 全部验收条件的集成测试（Q6、Q44、Q48、Q54）：
 * 1. 保存名称、型号、图片和描述，重开草稿并私有预览，且多产品间数据完全独立；
 * 2. 图片上传失败（非法格式、存储超额）不入库不扣额度，修正/恢复后可重试成功；
 * 3. 匿名与跨企业账号无法查看产品预览及私有草稿图片，也不能越权引用他人图片；
 * 4. 草稿保存具备幂等与乐观锁版本冲突保护，删除走逻辑删除。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductDraftAndPreviewIntegrationTest {

    /** 最小合法 1x1 PNG 字节序列 */
    private static final byte[] VALID_PNG_BYTES = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89,
            0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
            0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
            0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00, 0x00, 0x00, 0x00,
            0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    /** 最小合法 JPEG 文件头字节序列 */
    private static final byte[] VALID_JPEG_BYTES = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            (byte) 0xFF, (byte) 0xD9
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WorkspaceMapper workspaceMapper;

    @Test
    void saveReopenPreviewIsolateProductsAndProtectPrivateMedia() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        String alphaWsId = onboardEnterprise(adminToken, "甲精密制造", "prod-alpha@export.test", "Alpha@123456", "req-prod-alpha");
        onboardEnterprise(adminToken, "乙电子科技", "prod-beta@export.test", "Beta@123456", "req-prod-beta");

        String alphaToken = login("/api/workspace/auth/login", "prod-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "prod-beta@export.test", "Beta@123456");

        String alphaSiteId = createSite(alphaToken, "Alpha Precision Site", "site-prod-alpha").get("id").asText();
        String betaSiteId = createSite(betaToken, "Beta Tech Site", "site-prod-beta").get("id").asText();

        // 1. 上传非法伪装图片（应失败返回 400，且不增加工作空间已用存储）
        MockMultipartFile invalidFile = new MockMultipartFile(
                "file", "fake.png", "image/png", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/workspace/sites/" + alphaSiteId + "/media/images")
                        .file(invalidFile)
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("PNG")));

        Workspace wsAfterInvalid = workspaceMapper.selectById(Long.parseLong(alphaWsId));
        assertThat(wsAfterInvalid.getUsedStorageBytes()).isEqualTo(0L);

        // 2. 存储额度不足时上传失败（409），恢复额度后重试上传成功
        long originalQuota = wsAfterInvalid.getMaxStorageBytes();
        wsAfterInvalid.setMaxStorageBytes(10L);
        workspaceMapper.updateById(wsAfterInvalid);

        MockMultipartFile validPng = new MockMultipartFile("file", "press-a.png", "image/png", VALID_PNG_BYTES);
        mockMvc.perform(multipart("/api/workspace/sites/" + alphaSiteId + "/media/images")
                        .file(validPng)
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isConflict());

        wsAfterInvalid.setMaxStorageBytes(originalQuota);
        workspaceMapper.updateById(wsAfterInvalid);

        // 重试上传两张有效图片（分别给产品 A 与产品 B）
        JsonNode imageA = uploadImage(alphaToken, alphaSiteId, "press-a.png", "image/png", VALID_PNG_BYTES);
        JsonNode imageB = uploadImage(alphaToken, alphaSiteId, "lathe-b.jpg", "image/jpeg", VALID_JPEG_BYTES);
        String imageAId = imageA.get("id").asText();
        String imageBId = imageB.get("id").asText();

        Workspace wsAfterUploads = workspaceMapper.selectById(Long.parseLong(alphaWsId));
        assertThat(wsAfterUploads.getUsedStorageBytes()).isEqualTo(VALID_PNG_BYTES.length + VALID_JPEG_BYTES.length);

        // 3. 保存产品 A（含幂等防重）与产品 B
        String createABody = objectMapper.writeValueAsString(Map.of(
                "name", "Hydraulic Press 500T",
                "modelNo", "HP-500T",
                "description", "Heavy-duty hydraulic press for stamping.",
                "imageAssetIds", List.of(Long.parseLong(imageAId)),
                "requestKey", "create-prod-a"
        ));
        MvcResult createARes = mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createABody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.name").value("Hydraulic Press 500T"))
                .andExpect(jsonPath("$.data.modelNo").value("HP-500T"))
                .andExpect(jsonPath("$.data.publishStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.images.length()").value(1))
                .andExpect(jsonPath("$.data.images[0].assetId").value(imageAId))
                .andReturn();
        String productAId = objectMapper.readTree(createARes.getResponse().getContentAsString())
                .get("data").get("id").asText();

        // 相同 requestKey 重试不重复创建
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createABody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(productAId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        MvcResult createBRes = mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "CNC Lathe Pro",
                                "modelNo", "CL-800",
                                "description", "High precision turning center.",
                                "imageAssetIds", List.of(Long.parseLong(imageBId))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("CNC Lathe Pro"))
                .andReturn();
        String productBId = objectMapper.readTree(createBRes.getResponse().getContentAsString())
                .get("data").get("id").asText();

        // 4. 重开草稿与私有预览：两个产品的标题、型号、描述和图片严格对应各自产品
        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/products/" + productAId + "/preview")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Hydraulic Press 500T"))
                .andExpect(jsonPath("$.data.modelNo").value("HP-500T"))
                .andExpect(jsonPath("$.data.description").value("Heavy-duty hydraulic press for stamping."))
                .andExpect(jsonPath("$.data.images[0].assetId").value(imageAId));

        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/products/" + productBId + "/preview")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("CNC Lathe Pro"))
                .andExpect(jsonPath("$.data.modelNo").value("CL-800"))
                .andExpect(jsonPath("$.data.description").value("High precision turning center."))
                .andExpect(jsonPath("$.data.images[0].assetId").value(imageBId));

        // 5. 私有图片仅甲可读取，返回原始字节与 nosniff 头
        mockMvc.perform(get("/api/workspace/media/" + imageAId + "/content")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(VALID_PNG_BYTES));

        // 6. 未授权用户（匿名 401、乙企业 404）看不到产品预览与私有图片，且乙不能引用甲的图片
        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/products/" + productAId + "/preview"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/workspace/media/" + imageAId + "/content"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/products/" + productAId + "/preview")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/workspace/media/" + imageAId + "/content")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/workspace/sites/" + betaSiteId + "/products")
                        .header("Authorization", "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Stolen Image Product",
                                "imageAssetIds", List.of(Long.parseLong(imageAId))
                        ))))
                .andExpect(status().isBadRequest());

        // 7. 草稿更新与乐观锁冲突保护
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/products/" + productAId)
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Hydraulic Press 500T Rev2",
                                "modelNo", "HP-500T-V2",
                                "description", "Updated specs.",
                                "imageAssetIds", List.of(Long.parseLong(imageAId), Long.parseLong(imageBId)),
                                "expectedVersion", 0
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.version").value(1))
                .andExpect(jsonPath("$.data.images.length()").value(2));

        // 使用过期的 expectedVersion=0 提交应返回 409 冲突
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/products/" + productAId)
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Stale Overwrite Attempt",
                                "expectedVersion", 0
                        ))))
                .andExpect(status().isConflict());

        // 8. 逻辑删除产品 B 草稿后，列表只剩产品 A
        mockMvc.perform(delete("/api/workspace/sites/" + alphaSiteId + "/products/" + productBId)
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/products")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(productAId));
    }

    private JsonNode uploadImage(
            String token,
            String siteId,
            String filename,
            String contentType,
            byte[] bytes
    ) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", filename, contentType, bytes);
        MvcResult res = mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/media/images")
                        .file(file)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }

    private JsonNode createSite(String token, String name, String requestKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
    }

    private String onboardEnterprise(
            String adminToken,
            String enterpriseName,
            String username,
            String password,
            String requestKey
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", enterpriseName,
                                "username", username,
                                "password", password,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
                .get("data").get("workspaceId").asText();
    }

    private String login(String path, String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post(path)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }
}
