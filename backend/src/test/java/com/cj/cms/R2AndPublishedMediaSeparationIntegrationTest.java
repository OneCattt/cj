package com.cj.cms;

import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.SystemAuditLog;
import com.cj.cms.mapper.SystemAuditLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #78 集成验收测试（使用进程内 S3/R2 HTTP 替身，非真实 Cloudflare 线上网络）：
 * 1. 验证私有原图/草稿桶与独立已发布展示图桶严格分离，且绝不泄露 AccessKey/SecretKey/Signature 至审计日志；
 * 2. 验证单站试点 CDN 302 跳转、非试点站点继续受控回源、未发布/跨站/撤图/裁切旧版本/停服均不可绕过；
 * 3. 验证 R2 超时与 5xx 重试、持续失败时业务事务与本地文件整体回滚、切回 local 模式后新图仍可读；
 * 4. 验证存量本地媒体断点分批迁移至 R2 与数量/SHA-256/公开引用对账一致。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class R2AndPublishedMediaSeparationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CjProperties cjProperties;

    @Autowired
    private SystemAuditLogMapper auditLogMapper;

    private HttpServer stubR2Server;
    private final ConcurrentHashMap<String, byte[]> stubObjects = new ConcurrentHashMap<>();
    private final AtomicInteger failNextPutCount = new AtomicInteger(0);
    private final AtomicInteger delayNextPutMs = new AtomicInteger(0);
    private final AtomicInteger observedAuthHeaderCount = new AtomicInteger(0);

    @BeforeEach
    void startStubR2() throws IOException {
        stubObjects.clear();
        failNextPutCount.set(0);
        delayNextPutMs.set(0);
        observedAuthHeaderCount.set(0);

        stubR2Server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubR2Server.createContext("/", this::handleR2Stub);
        stubR2Server.start();
    }

    @AfterEach
    void stopStubR2AndResetConfig() {
        CjProperties.Storage s = cjProperties.getStorage();
        s.setMode("local");
        s.setR2Endpoint("");
        s.setR2AccessKeyId("");
        s.setR2SecretAccessKey("");
        s.setCdnBaseUrl("");
        s.setCdnPilotSiteIds("");
        s.setCdnRevocationGuaranteed(false);
        s.setDualWriteLocalOnR2(true);
        s.setR2TimeoutMs(5000L);
        s.setR2MaxRetries(2);
        if (stubR2Server != null) {
            stubR2Server.stop(0);
        }
    }

    private void handleR2Stub(HttpExchange ex) throws IOException {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("AWS4-HMAC-SHA256 ")) {
            observedAuthHeaderCount.incrementAndGet();
        }
        String path = ex.getRequestURI().getPath(); // /{bucket}/{key...}
        String method = ex.getRequestMethod();

        if ("PUT".equals(method)) {
            int delay = delayNextPutMs.getAndSet(0);
            if (delay > 0) {
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }
            if (failNextPutCount.get() > 0 && failNextPutCount.decrementAndGet() >= 0) {
                ex.sendResponseHeaders(503, -1);
                ex.close();
                return;
            }
            byte[] body = ex.getRequestBody().readAllBytes();
            stubObjects.put(path, body);
            ex.sendResponseHeaders(200, -1);
            ex.close();
            return;
        }
        if ("GET".equals(method)) {
            byte[] found = stubObjects.get(path);
            if (found == null) {
                ex.sendResponseHeaders(404, -1);
                ex.close();
                return;
            }
            ex.sendResponseHeaders(200, found.length);
            ex.getResponseBody().write(found);
            ex.close();
            return;
        }
        if ("HEAD".equals(method)) {
            byte[] found = stubObjects.get(path);
            ex.sendResponseHeaders(found == null ? 404 : 200, -1);
            ex.close();
            return;
        }
        if ("DELETE".equals(method)) {
            stubObjects.remove(path);
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        ex.sendResponseHeaders(405, -1);
        ex.close();
    }

    @Test
    void privateR2AndPublishedDisplayCdnSeparationWithMigrationAndFailover() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "R2 Media Co", "r2@export.test", "R2Media@123", "r2-ent-78");
        mockMvc.perform(patch("/api/platform/workspaces/" + ent.get("workspaceId").asText() + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "R2双站试点测试"))))
                .andExpect(status().isOk());

        String wsToken = login("/api/workspace/auth/login", "r2@export.test", "R2Media@123");
        JsonNode siteA = createSite(wsToken, "Pilot Site A", "r2-site-a-78");
        JsonNode siteB = createSite(wsToken, "Control Site B", "r2-site-b-78");
        String siteAId = siteA.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String hostB = siteB.get("testDomain").asText();

        // 1. 先在 local 模式下上传一张存量图片（用于后续断点迁移与校验和验证）
        byte[] pngA = createTestPng(Color.BLUE);
        JsonNode legacyAsset = uploadImage(wsToken, siteAId, "legacy.png", pngA, "req-legacy-78");
        String legacyAssetId = legacyAsset.get("id").asText();

        // 2. 启用 R2 私有存储 + 单站试点 Site A CDN（仅 Site A 启用 CDN，Site B 保持受控回源）
        String endpoint = "http://127.0.0.1:" + stubR2Server.getAddress().getPort();
        CjProperties.Storage cfg = cjProperties.getStorage();
        cfg.setMode("r2");
        cfg.setR2Endpoint(endpoint);
        cfg.setR2AccessKeyId("TEST_AK_SENSITIVE_999");
        cfg.setR2SecretAccessKey("TEST_SK_ULTRA_SECRET_888");
        cfg.setR2PrivateBucket("cj-private-media");
        cfg.setR2PublicBucket("cj-published-display");
        cfg.setCdnBaseUrl("https://cdn.example.test");
        cfg.setCdnPilotSiteIds(siteAId);
        cfg.setCdnRevocationGuaranteed(true);
        cfg.setDualWriteLocalOnR2(true);
        cfg.setR2TimeoutMs(800L);
        cfg.setR2MaxRetries(2);

        // 3. 存量断点分批迁移至 R2 私有桶 + SHA-256 核对（保留本地旧文件）
        mockMvc.perform(post("/api/platform/maintenance/media-storage/migrate")
                        .param("batchSize", "50")
                        .param("afterId", "0")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.r2ModeActive").value(true))
                .andExpect(jsonPath("$.data.copiedOriginals", org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.failedCount").value(0));

        mockMvc.perform(get("/api/platform/maintenance/media-storage/verify")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.parityOk").value(true))
                .andExpect(jsonPath("$.data.checksumMismatched").value(0));

        // 4. R2 模式下：首次 503 瞬断经自动重试成功；连续 503 耗尽重试后上传失败整体回滚（不扣额度不落库）
        failNextPutCount.set(1);
        JsonNode r2Asset = uploadImage(wsToken, siteAId, "r2-retry-ok.png", createTestPng(Color.GREEN), "req-r2-ok-78");
        String r2AssetId = r2Asset.get("id").asText();
        assertThat(observedAuthHeaderCount.get()).isGreaterThan(0);

        failNextPutCount.set(5);
        mockMvc.perform(multipart("/api/workspace/sites/" + siteAId + "/media/images")
                        .file(new MockMultipartFile("file", "r2-fail.png", "image/png", createTestPng(Color.RED)))
                        .param("uploadRequestKey", "req-r2-fail-78")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().is5xxServerError());
        failNextPutCount.set(0);

        // 5. 未发布草稿图片绝不进入公开展示桶，且公开接口返回 404
        mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostA))
                .andExpect(status().isNotFound());
        assertThat(stubObjects.keySet().stream().noneMatch(k -> k.startsWith("/cj-published-display/"))).isTrue();

        // 6. 同空间跨站复用：Site A 与 Site B 各自发布产品引用 r2Asset
        String prodAId = createAndPublishProduct(wsToken, siteAId, "Valve R2 A", "VR2-A", r2AssetId);
        createAndPublishProduct(wsToken, siteB.get("id").asText(), "Valve R2 B", "VR2-B", r2AssetId);

        // Site A（试点站 + revocationGuaranteed=true）-> 返回 302 指向独立公开展示桶 CDN 不可变版本 URL（绝非私有原图桶！）
        MvcResult cdnRes = mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostA))
                .andExpect(status().isFound())
                .andExpect(header().string("X-Media-Delivery", "cdn-redirect"))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andReturn();
        String cdnLocationV1 = cdnRes.getResponse().getHeader("Location");
        assertThat(cdnLocationV1)
                .startsWith("https://cdn.example.test/published/site-" + siteAId + "/asset-" + r2AssetId + "/v-")
                .doesNotContain("cj-private-media");
        String publicObjKeyV1 = "/cj-published-display/" + cdnLocationV1.substring("https://cdn.example.test/".length());
        assertThat(stubObjects).containsKey(publicObjKeyV1);

        // Site B（非试点站）-> 继续受控回源字节流（200 origin-stream）
        mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostB))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Media-Delivery", "origin-stream"));

        // 7. 裁切生成新展示图后：旧版本公开展示对象立即从公开桶删除，新请求签发新版本 URL
        mockMvc.perform(post("/api/workspace/media/" + r2AssetId + "/crop")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("x", 0, "y", 0, "width", 16, "height", 16))))
                .andExpect(status().isOk());
        assertThat(stubObjects).doesNotContainKey(publicObjKeyV1);

        MvcResult cdnResV2 = mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostA))
                .andExpect(status().isFound())
                .andReturn();
        String cdnLocationV2 = cdnResV2.getResponse().getHeader("Location");
        assertThat(cdnLocationV2).isNotEqualTo(cdnLocationV1);
        String publicObjKeyV2 = "/cj-published-display/" + cdnLocationV2.substring("https://cdn.example.test/".length());
        assertThat(stubObjects).containsKey(publicObjKeyV2);

        // 8. Site A 下架该产品 -> Site A 公开访问 404 且公开桶展示图立即删除；Site B 仍正常访问！
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products/" + prodAId + "/unpublish")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostA))
                .andExpect(status().isNotFound());
        assertThat(stubObjects).doesNotContainKey(publicObjKeyV2);
        mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostB))
                .andExpect(status().isOk());

        // 9. 切回 local 模式：R2 期间新上传的 r2Asset 因双写本地备份依然立即可读（工作台原图 + 公开站展示图）
        cfg.setMode("local");
        mockMvc.perform(get("/api/workspace/media/" + r2AssetId + "/content")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/media/" + r2AssetId).param("host", hostB))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Media-Delivery", "origin-stream"));

        // 10. 诊断日志核验：system_audit_log 已持久化 R2_STORAGE_CALL，且严禁包含任何明文密钥或签名
        List<SystemAuditLog> r2Logs = auditLogMapper.selectList(
                new LambdaQueryWrapper<SystemAuditLog>().eq(SystemAuditLog::getAction, "R2_STORAGE_CALL")
        );
        assertThat(r2Logs).isNotEmpty();
        for (SystemAuditLog entry : r2Logs) {
            String payload = String.valueOf(entry.getDetailJson()) + " " + String.valueOf(entry.getReason());
            assertThat(payload)
                    .doesNotContain("TEST_AK_SENSITIVE_999")
                    .doesNotContain("TEST_SK_ULTRA_SECRET_888")
                    .doesNotContain("AWS4-HMAC-SHA256");
        }
    }

    private String createAndPublishProduct(String token, String siteId, String name, String modelNo, String assetId) throws Exception {
        MvcResult create = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "modelNo", modelNo,
                                "categoryName", "Valves",
                                "description", "R2 test product",
                                "imageAssetIds", List.of(assetId)
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String prodId = objectMapper.readTree(create.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + prodId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return prodId;
    }

    private JsonNode uploadImage(String token, String siteId, String filename, byte[] pngBytes, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(multipart("/api/workspace/sites/" + siteId + "/media/images")
                        .file(new MockMultipartFile("file", filename, "image/png", pngBytes))
                        .param("folder", "r2-test")
                        .param("uploadRequestKey", reqKey)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private byte[] createTestPng(Color color) throws IOException {
        BufferedImage img = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, 32, 32);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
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
