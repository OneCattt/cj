package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteProductVersion;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteProductVersionMapper;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #5 全部验收条件的集成测试（Q6、Q11、Q49、Q58）：
 * 1. 只上架产品 B，不暴露未发布产品 A（及 A 的私有图片）或首页未发布草稿；
 * 2. 更新已发布产品 B 草稿未发布前，列表与详情仍共同显示 v1；
 * 3. 更新发布失败（如草稿引用图片失效）整体回滚，线上列表与详情仍可稳定访问上一版 v1；
 * 4. 修正后重新发布 B 至 v2，刷新列表和详情严格对应同一发布版本 v2；
 * 5. 两家企业同路径 /products 互不串站，停服后公开列表、详情及图片均返回 404；
 * 6. 并发发布同一产品版本号严格递增。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductPublishIntegrationTest {

    private static final byte[] VALID_PNG_A = new byte[]{
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
            0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
            0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4, (byte) 0x89,
            0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41, 0x54,
            0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00, 0x05, 0x00, 0x01,
            0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00, 0x00, 0x00, 0x00,
            0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82
    };

    private static final byte[] VALID_JPEG_B = new byte[]{
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0,
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            (byte) 0xFF, (byte) 0xD9
    };

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MediaAssetMapper mediaAssetMapper;

    @Autowired
    private SiteMapper siteMapper;

    @Autowired
    private SiteProductVersionMapper siteProductVersionMapper;

    @Test
    void publishSingleProductIsolatesDraftsHandlesFailedUpdateAndKeepsListDetailInSync() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        onboardEnterprise(adminToken, "甲独立发布公司", "p5-alpha@export.test", "Alpha@123456", "req-p5-alpha");
        onboardEnterprise(adminToken, "乙独立发布公司", "p5-beta@export.test", "Beta@123456", "req-p5-beta");

        String alphaToken = login("/api/workspace/auth/login", "p5-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "p5-beta@export.test", "Beta@123456");

        JsonNode alphaSite = createSite(alphaToken, "Alpha Industrial", "site-p5-alpha");
        JsonNode betaSite = createSite(betaToken, "Beta Hardware", "site-p5-beta");
        String alphaSiteId = alphaSite.get("id").asText();
        String alphaDomain = alphaSite.get("testDomain").asText();
        String betaSiteId = betaSite.get("id").asText();
        String betaDomain = betaSite.get("testDomain").asText();

        // 1. 甲先修改首页草稿但不发布（验证后续单发产品 B 不暴露首页草稿）
        JsonNode alphaHome = findPageByPath(alphaToken, alphaSiteId, "/");
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHome.get("id").asText() + "/draft")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Unpublished Home Draft",
                                "draftBlocksJson", "[{\"id\":\"h1\",\"type\":\"hero-banner\",\"props\":{\"headline\":\"HOME_DRAFT_SECRET\"}}]"
                        ))))
                .andExpect(status().isOk());

        // 2. 甲上传图片并录入产品 A、产品 B（均未发布）
        String imgAId = uploadImage(alphaToken, alphaSiteId, "prod-a.png", "image/png", VALID_PNG_A).get("id").asText();
        String imgB1Id = uploadImage(alphaToken, alphaSiteId, "prod-b1.jpg", "image/jpeg", VALID_JPEG_B).get("id").asText();
        String imgB2BrokenId = uploadImage(alphaToken, alphaSiteId, "prod-b2-broken.png", "image/png", VALID_PNG_A).get("id").asText();
        String imgB2ValidId = uploadImage(alphaToken, alphaSiteId, "prod-b2-valid.png", "image/png", VALID_PNG_A).get("id").asText();

        JsonNode prodA = createProduct(alphaToken, alphaSiteId, "Draft Only Product A", "A-100", "Secret A", List.of(Long.parseLong(imgAId)));
        JsonNode prodB = createProduct(alphaToken, alphaSiteId, "Export Valve B", "VB-100", "Version 1 specs", List.of(Long.parseLong(imgB1Id)));
        String prodASlug = prodA.get("slug").asText();
        String prodBId = prodB.get("id").asText();
        String prodBSlug = prodB.get("slug").asText();

        // 未发布前公开产品列表与详情均 404
        mockMvc.perform(get("/api/public/products").param("host", alphaDomain))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isNotFound());

        // 3. 只单独上架产品 B（不发布产品 A，也不发布首页）
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.publicPath").value("/products/" + prodBSlug));

        // 验证：公开产品列表仅包含 B（版本 1），绝不暴露 A
        mockMvc.perform(get("/api/public/products").param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.products.length()").value(1))
                .andExpect(jsonPath("$.data.products[0].slug").value(prodBSlug))
                .andExpect(jsonPath("$.data.products[0].name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.products[0].modelNo").value("VB-100"))
                .andExpect(jsonPath("$.data.products[0].publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.products[0].coverImageUrl").value("/api/public/media/" + imgB1Id));

        // 验证：产品 B 详情可读（v1），产品 A 详情返回 404，首页未发布仍返回 404
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.modelNo").value("VB-100"))
                .andExpect(jsonPath("$.data.description").value("Version 1 specs"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.images.length()").value(1))
                .andExpect(jsonPath("$.data.images[0].url").value("/api/public/media/" + imgB1Id));

        mockMvc.perform(get("/api/public/products/" + prodASlug).param("host", alphaDomain))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isNotFound());

        // 验证公开图片隔离：B 的已发布图片返回 200，A 的未发布图片返回 404
        mockMvc.perform(get("/api/public/media/" + imgB1Id).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(content().bytes(VALID_JPEG_B));
        mockMvc.perform(get("/api/public/media/" + imgAId).param("host", alphaDomain))
                .andExpect(status().isNotFound());

        // 4. 更新产品 B 草稿（引用 imgB2BrokenId），未发布前列表与详情仍共同保持 v1
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId)
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Export Valve B Draft v2",
                                "modelNo", "VB-200",
                                "description", "Version 2 upgraded specs",
                                "imageAssetIds", List.of(Long.parseLong(imgB2BrokenId)),
                                "expectedVersion", 0
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/products").param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products[0].name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.products[0].publishedVersionNo").value(1));
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));
        mockMvc.perform(get("/api/public/media/" + imgB2BrokenId).param("host", alphaDomain))
                .andExpect(status().isNotFound());

        // 5. 模拟更新发布失败（草稿引用的图片被逻辑删除导致发布校验失败）-> 线上列表和详情仍可正常访问上一版 v1
        mediaAssetMapper.deleteById(Long.parseLong(imgB2BrokenId));
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("线上旧版未受影响")));

        // 核对发布失败后，列表与详情仍然稳定返回 v1 且封面图仍可用
        mockMvc.perform(get("/api/public/products").param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products[0].name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.products[0].modelNo").value("VB-100"))
                .andExpect(jsonPath("$.data.products[0].publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.products[0].coverImageUrl").value("/api/public/media/" + imgB1Id));
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Export Valve B"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        // 6. 修正草稿图片并成功发布至 v2 -> 列表与详情严格对应同一版本 v2
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId)
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "Export Valve B Pro v2",
                                "modelNo", "VB-200-PRO",
                                "description", "Version 2 certified export valve",
                                "imageAssetIds", List.of(Long.parseLong(imgB2ValidId), Long.parseLong(imgB1Id)),
                                "expectedVersion", 1
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/products/" + prodBId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2));

        mockMvc.perform(get("/api/public/products").param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.products.length()").value(1))
                .andExpect(jsonPath("$.data.products[0].name").value("Export Valve B Pro v2"))
                .andExpect(jsonPath("$.data.products[0].modelNo").value("VB-200-PRO"))
                .andExpect(jsonPath("$.data.products[0].publishedVersionNo").value(2))
                .andExpect(jsonPath("$.data.products[0].coverImageUrl").value("/api/public/media/" + imgB2ValidId));

        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("Export Valve B Pro v2"))
                .andExpect(jsonPath("$.data.modelNo").value("VB-200-PRO"))
                .andExpect(jsonPath("$.data.description").value("Version 2 certified export valve"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2))
                .andExpect(jsonPath("$.data.images.length()").value(2))
                .andExpect(jsonPath("$.data.images[0].url").value("/api/public/media/" + imgB2ValidId));

        List<SiteProductVersion> versions = siteProductVersionMapper.selectList(
                new LambdaQueryWrapper<SiteProductVersion>()
                        .eq(SiteProductVersion::getProductId, Long.parseLong(prodBId))
                        .orderByAsc(SiteProductVersion::getVersionNo)
        );
        assertThat(versions).extracting(SiteProductVersion::getVersionNo).containsExactly(1, 2);
        assertThat(versions.get(0).getNameSnapshot()).isEqualTo("Export Valve B");
        assertThat(versions.get(1).getNameSnapshot()).isEqualTo("Export Valve B Pro v2");

        // 7. 乙站点同名产品独立隔离，绝不串站
        JsonNode betaProd = createProduct(betaToken, betaSiteId, "Export Valve B", "VB-100", "Beta own product", List.of());
        mockMvc.perform(post("/api/workspace/sites/" + betaSiteId + "/products/" + betaProd.get("id").asText() + "/publish")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/products/" + betaProd.get("slug").asText()).param("host", betaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("Beta Hardware"))
                .andExpect(jsonPath("$.data.description").value("Beta own product"));
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("Alpha Industrial"))
                .andExpect(jsonPath("$.data.description").value("Version 2 certified export valve"));

        // 8. 甲站点停服后公开列表、详情与图片全部 404，乙不受影响
        Site alphaEntity = siteMapper.selectById(Long.parseLong(alphaSiteId));
        alphaEntity.setServiceStatus("MANUAL_SUSPENDED");
        siteMapper.updateById(alphaEntity);

        mockMvc.perform(get("/api/public/products").param("host", alphaDomain)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/products/" + prodBSlug).param("host", alphaDomain)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/media/" + imgB2ValidId).param("host", alphaDomain)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/products").param("host", betaDomain)).andExpect(status().isOk());
    }

    @Test
    void concurrentProductPublishProducesStrictlySequentialVersions() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "并发发品公司", "p5-conc@export.test", "Conc@123456", "req-p5-conc");
        String token = login("/api/workspace/auth/login", "p5-conc@export.test", "Conc@123456");
        String siteId = createSite(token, "Concurrent Product Site", "site-p5-conc").get("id").asText();
        String productId = createProduct(token, siteId, "Concurrent Pump", "CP-1", "Desc", List.of()).get("id").asText();

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + productId + "/publish")
                                .header("Authorization", "Bearer " + token))
                        .andReturn();
                return res.getResponse().getStatus();
            });
        }

        List<Future<Integer>> futures = tasks.stream().map(executor::submit).toList();
        ready.await();
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statuses.add(future.get());
        }
        executor.shutdown();

        assertThat(statuses).allMatch(s -> s == 200);
        List<SiteProductVersion> versions = siteProductVersionMapper.selectList(
                new LambdaQueryWrapper<SiteProductVersion>()
                        .eq(SiteProductVersion::getProductId, Long.parseLong(productId))
                        .orderByAsc(SiteProductVersion::getVersionNo)
        );
        assertThat(versions).extracting(SiteProductVersion::getVersionNo).containsExactly(1, 2, 3, 4);
    }

    private JsonNode createProduct(
            String token,
            String siteId,
            String name,
            String modelNo,
            String description,
            List<Long> imageIds
    ) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "modelNo", modelNo,
                                "description", description,
                                "imageAssetIds", imageIds
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("data");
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

    private JsonNode findPageByPath(String token, String siteId, String path) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pages = objectMapper.readTree(res.getResponse().getContentAsString()).get("data").get("pages");
        for (JsonNode page : pages) {
            if (path.equals(page.get("path").asText())) {
                return page;
            }
        }
        throw new AssertionError("未找到页面: " + path);
    }

    private void onboardEnterprise(
            String adminToken,
            String enterpriseName,
            String username,
            String password,
            String requestKey
    ) throws Exception {
        mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", enterpriseName,
                                "username", username,
                                "password", password,
                                "requestKey", requestKey
                        ))))
                .andExpect(status().isOk());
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
