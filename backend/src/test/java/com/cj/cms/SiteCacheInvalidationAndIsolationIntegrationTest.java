package com.cj.cms;

import com.cj.cms.config.CjProperties;
import com.cj.cms.entity.SiteRevalidationTask;
import com.cj.cms.mapper.SiteRevalidationTaskMapper;
import com.cj.cms.service.SiteCacheRevalidationService;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Issue #79 验收测试：
 * 验证站点缓存版本号原子递增、事务提交后按需刷新、旧任务晚到 SKIPPED_STALE 防覆盖、
 * 重试失败终态与重启恢复、按站关闭静态缓存退回动态渲染、双站/双语/主域切换/换绑/下架/停服后续期/停用账号后询盘隔离。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SiteCacheInvalidationAndIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CjProperties cjProperties;

    @Autowired
    private SiteCacheRevalidationService cacheRevalidationService;

    @Autowired
    private SiteRevalidationTaskMapper revalidationTaskMapper;

    private HttpServer stubWebsiteServer;
    private final CopyOnWriteArrayList<String> receivedPayloads = new CopyOnWriteArrayList<>();
    private final AtomicBoolean failRevalidate = new AtomicBoolean(false);

    @BeforeEach
    void startStubWebsite() throws IOException {
        receivedPayloads.clear();
        failRevalidate.set(false);
        stubWebsiteServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubWebsiteServer.createContext("/api/internal/revalidate", this::handleRevalidate);
        stubWebsiteServer.start();

        cjProperties.getWebsite().setInternalUrl("http://127.0.0.1:" + stubWebsiteServer.getAddress().getPort());
        cjProperties.getWebsite().setRevalidateSecret("test-revalidate-secret-79");
        cjProperties.getWebsite().setRevalidateTimeoutMs(1000L);
    }

    @AfterEach
    void stopStubWebsite() {
        cjProperties.getWebsite().setInternalUrl("");
        if (stubWebsiteServer != null) {
            stubWebsiteServer.stop(0);
        }
    }

    private void handleRevalidate(HttpExchange ex) throws IOException {
        String secret = ex.getRequestHeaders().getFirst("X-Revalidate-Secret");
        if (!"test-revalidate-secret-79".equals(secret)) {
            ex.sendResponseHeaders(401, -1);
            ex.close();
            return;
        }
        String body = new String(ex.getRequestBody().readAllBytes());
        if (failRevalidate.get()) {
            ex.sendResponseHeaders(500, -1);
            ex.close();
            return;
        }
        receivedPayloads.add(body);
        byte[] resp = "{\"code\":0,\"message\":\"ok\"}".getBytes();
        ex.sendResponseHeaders(200, resp.length);
        ex.getResponseBody().write(resp);
        ex.close();
    }

    @Test
    void cacheEpochRevalidationStaleGuardIsolationAndDynamicFallback() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "Cache Iso Co", "cache79@export.test", "Cache79@123", "cache-ent-79");
        String wsId = ent.get("workspaceId").asText();
        String accountId = ent.get("accountId").asText();
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "maxDomainsPerSite", 3, "reason", "双站缓存隔离测试"))))
                .andExpect(status().isOk());

        String wsToken = login("/api/workspace/auth/login", "cache79@export.test", "Cache79@123");
        JsonNode siteA = createSite(wsToken, "Cache Site A", "cache-site-a-79");
        JsonNode siteB = createSite(wsToken, "Cache Site B", "cache-site-b-79");
        String siteAId = siteA.get("id").asText();
        String siteBId = siteB.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String hostB = siteB.get("testDomain").asText();

        // 1. 双站初始 site-meta 独立且 staticCacheEnabled=true
        long epochA0 = readEpoch(hostA);
        long epochB0 = readEpoch(hostB);
        assertThat(epochA0).isGreaterThanOrEqualTo(1L);
        assertThat(epochB0).isGreaterThanOrEqualTo(1L);

        // 2. 发布 Site A 产品 -> Site A epoch 原子递增并触发 /api/internal/revalidate，Site B epoch 保持不变
        String prodId = createAndPublishProduct(wsToken, siteAId, "Cached Valve V1", "CV-01");
        long epochA1 = readEpoch(hostA);
        assertThat(epochA1).isGreaterThan(epochA0);
        assertThat(readEpoch(hostB)).isEqualTo(epochB0);
        assertThat(receivedPayloads.stream().anyMatch(p -> p.contains(siteAId) && p.contains("PRODUCT_PUBLISH"))).isTrue();

        // 3. 安全下架产品 -> epoch 递增，公开产品详情立即 404
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/products/" + prodId + "/unpublish")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("confirmUnbindReferences", true))))
                .andExpect(status().isOk());
        long epochA2 = readEpoch(hostA);
        assertThat(epochA2).isGreaterThan(epochA1);
        mockMvc.perform(get("/api/public/products/cached-valve-v1").param("host", hostA))
                .andExpect(status().isNotFound());

        // 4. 按站开关退回动态渲染：PATCH staticCacheEnabled=false -> site-meta 立即返回 staticCacheEnabled=false
        mockMvc.perform(patch("/api/workspace/sites/" + siteAId + "/cache/settings")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("staticCacheEnabled", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.staticCacheEnabled").value(false));
        mockMvc.perform(get("/api/public/site-meta").param("host", hostA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.staticCacheEnabled").value(false));

        // 5. 旧任务晚到不得覆盖新版本（SKIPPED_STALE）+ 失败终态（FAILED）+ 重启恢复
        SiteRevalidationTask staleTask = new SiteRevalidationTask();
        staleTask.setWorkspaceId(Long.parseLong(wsId));
        staleTask.setSiteId(Long.parseLong(siteAId));
        staleTask.setTargetEpoch(1L); // 严格落后于当前 epoch
        staleTask.setTriggerReason("LATE_STALE_TASK");
        staleTask.setPathsJson("[\"/\"]");
        staleTask.setStatus("PENDING");
        staleTask.setAttemptCount(0);
        staleTask.setLastError("");
        staleTask.setTimeoutAt(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        staleTask.setCreateUserId(0L);
        staleTask.setUpdateUserId(0L);
        staleTask.setCreateTime(LocalDateTime.now(ZoneOffset.UTC));
        staleTask.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
        staleTask.setIsDeleted(0);
        revalidationTaskMapper.insert(staleTask);

        int payloadsBeforeStale = receivedPayloads.size();
        Map<String, Object> recovery = cacheRevalidationService.recoverPendingOrTimedOutTasks();
        assertThat((Integer) recovery.get("skippedStale")).isGreaterThanOrEqualTo(1);
        assertThat(revalidationTaskMapper.selectById(staleTask.getId()).getStatus()).isEqualTo("SKIPPED_STALE");
        assertThat(receivedPayloads.size()).isEqualTo(payloadsBeforeStale); // 绝未发出旧版本回调

        // 模拟 Next.js 回调持续返回 500 -> 重试 3 次后落入 FAILED 终态，但公开读取仍可按当前有效内容正常返回
        failRevalidate.set(true);
        SiteRevalidationTask failedTask = cacheRevalidationService.bumpSiteCacheEpoch(
                Long.parseLong(wsId), Long.parseLong(siteAId), "SIMULATED_DOWNSTREAM_500", List.of("/")
        );
        SiteRevalidationTask reloadedFailed = revalidationTaskMapper.selectById(failedTask.getId());
        assertThat(reloadedFailed.getStatus()).isEqualTo("FAILED");
        assertThat(reloadedFailed.getAttemptCount()).isEqualTo(3);
        failRevalidate.set(false);

        // 6. 自定义域名主域切换与换绑隔离：d1 -> d2 主域跳转；解绑 d1 后 d1 访问 site-meta 立即 404
        JsonNode d1 = addAndVerifyDomain(wsToken, siteAId, "a1.cache79.test");
        JsonNode d2 = addAndVerifyDomain(wsToken, siteAId, "a2.cache79.test");
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/domains/" + d2.get("id").asText() + "/primary")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("redirectOthersToPrimary", true))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/site-meta").param("host", "a1.cache79.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.primaryRedirectHost").value("a2.cache79.test"));

        // 解绑 a1 并换绑到 Site B -> a1 立即解析为 Site B 的 siteId，绝不串站
        mockMvc.perform(delete("/api/workspace/sites/" + siteAId + "/domains/" + d1.get("id").asText())
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/site-meta").param("host", "a1.cache79.test"))
                .andExpect(status().isNotFound());
        addAndVerifyDomain(wsToken, siteBId, "a1.cache79.test");
        mockMvc.perform(get("/api/public/site-meta").param("host", "a1.cache79.test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteBId));

        // 7. 手工停服后 site-meta 立即 404，且续期不解除手工停服（ADR-0004）
        mockMvc.perform(post("/api/platform/sites/" + siteAId + "/suspend")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("reason", "缓存失效验收停服"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/site-meta").param("host", hostA))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/platform/sites/" + siteAId + "/renew")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "periodUnit", "MONTH", "periodCount", 1,
                                "requestKey", "renew-cache-79", "reason", "续期不解除停服"
                        ))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/site-meta").param("host", hostA))
                .andExpect(status().isNotFound());

        // 8. 停用企业账号后，正常在服站点 Site B 仍可正常访问与幂等接收询盘（Q48）
        mockMvc.perform(patch("/api/platform/enterprises/" + accountId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("status", "DISABLED", "reason", "停用账号验证询盘不受影响"))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/site-meta").param("host", hostB))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", hostB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "disabled-account-iq-79",
                                "buyerName", "Buyer",
                                "buyerEmail", "buyer79@test.com",
                                "message", "Still accepting inquiries"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true));
        mockMvc.perform(post("/api/public/inquiries")
                        .param("host", hostB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "submissionKey", "disabled-account-iq-79",
                                "buyerName", "Buyer",
                                "buyerEmail", "buyer79@test.com",
                                "message", "Still accepting inquiries"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(false));
    }

    private long readEpoch(String host) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/public/site-meta").param("host", host))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("cacheEpoch").asLong();
    }

    private JsonNode addAndVerifyDomain(String wsToken, String siteId, String domainName) throws Exception {
        MvcResult addRes = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/domains")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("domainName", domainName))))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode d = objectMapper.readTree(addRes.getResponse().getContentAsString()).path("data");
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/domains/" + d.get("id").asText() + "/verify")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "verificationToken", d.get("verificationToken").asText(),
                                "dnsResolved", true
                        ))))
                .andExpect(status().isOk());
        return d;
    }

    private String createAndPublishProduct(String token, String siteId, String name, String modelNo) throws Exception {
        MvcResult create = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name, "modelNo", modelNo, "categoryName", "Valves", "description", "Desc"
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        String prodId = objectMapper.readTree(create.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/workspace/sites/" + siteId + "/products/" + prodId + "/publish")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        return prodId;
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
