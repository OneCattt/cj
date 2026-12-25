package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.Workspace;
import com.cj.cms.entity.WorkspaceCreditLedger;
import com.cj.cms.mapper.WorkspaceCreditLedgerMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #1 全部验收条件的集成测试：
 * 1. 平台开户与独立工作空间隔离；
 * 2. 重复开户不重复赠送 1,000 AI 积分；
 * 3. 数据库重复迁移与服务重启后仍可登录且不重复发放积分。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OnboardingAndRestartIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private WorkspaceMapper workspaceMapper;

    @Autowired
    private WorkspaceCreditLedgerMapper creditLedgerMapper;

    @Test
    void onboardingIsolationAndIdempotentCreditGrant() throws Exception {
        String adminToken = loginAsPlatformAdmin("admin", "Admin@123456");

        // 1. 为甲企业开户
        String createAlphaBody = objectMapper.writeValueAsString(Map.of(
                "enterpriseName", "阿尔法外贸有限公司",
                "username", "alpha@export.test",
                "displayName", "阿尔法负责人",
                "password", "Alpha@123456",
                "requestKey", "onboard-alpha-001"
        ));
        MvcResult alphaCreateResult = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAlphaBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000))
                .andExpect(jsonPath("$.data.maxSites").value(1))
                .andExpect(jsonPath("$.data.maxStorageBytes").value(5368709120L))
                .andExpect(jsonPath("$.data.maxDomainsPerSite").value(3))
                .andExpect(jsonPath("$.data.maxLanguagesPerSite").value(5))
                .andReturn();

        JsonNode alphaData = objectMapper.readTree(alphaCreateResult.getResponse().getContentAsString()).get("data");
        String alphaWorkspaceId = alphaData.get("workspaceId").asText();

        // 2. 使用相同 requestKey 重复开户：幂等返回原记录，不重复赠送积分
        mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createAlphaBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceId").value(alphaWorkspaceId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000));

        // 3. 不带 requestKey 重复提交同账号同企业：同样幂等，不重复赠分
        String retryAlphaWithoutKey = objectMapper.writeValueAsString(Map.of(
                "enterpriseName", "阿尔法外贸有限公司",
                "username", "alpha@export.test",
                "password", "Alpha@123456"
        ));
        mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(retryAlphaWithoutKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceId").value(alphaWorkspaceId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000));

        // 4. 核对数据库积分余额与流水条数仅为 1 条
        Long wsId = Long.parseLong(alphaWorkspaceId);
        Workspace alphaWs = workspaceMapper.selectById(wsId);
        assertThat(alphaWs.getAiCreditBalance()).isEqualTo(1000L);
        Long ledgerCount = creditLedgerMapper.selectCount(
                new LambdaQueryWrapper<WorkspaceCreditLedger>().eq(WorkspaceCreditLedger::getWorkspaceId, wsId)
        );
        assertThat(ledgerCount).isEqualTo(1L);

        // 5. 为乙企业开户
        String createBetaBody = objectMapper.writeValueAsString(Map.of(
                "enterpriseName", "贝塔机电出口有限公司",
                "username", "beta@export.test",
                "password", "Beta@123456",
                "requestKey", "onboard-beta-001"
        ));
        MvcResult betaResult = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBetaBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000))
                .andReturn();
        String betaWorkspaceId = objectMapper.readTree(betaResult.getResponse().getContentAsString())
                .get("data").get("workspaceId").asText();
        assertThat(betaWorkspaceId).isNotEqualTo(alphaWorkspaceId);

        // 6. 甲、乙分别登录客户工作台，各自仅看到自己的空工作台
        String alphaToken = loginAsEnterprise("alpha@export.test", "Alpha@123456");
        mockMvc.perform(get("/api/workspace/dashboard")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceId").value(alphaWorkspaceId))
                .andExpect(jsonPath("$.data.enterpriseName").value("阿尔法外贸有限公司"))
                .andExpect(jsonPath("$.data.siteCount").value(0))
                .andExpect(jsonPath("$.data.sites").isArray())
                .andExpect(jsonPath("$.data.sites.length()").value(0))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000))
                .andExpect(jsonPath("$.data.recentCreditLedgers.length()").value(1));

        String betaToken = loginAsEnterprise("beta@export.test", "Beta@123456");
        mockMvc.perform(get("/api/workspace/dashboard")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.workspaceId").value(betaWorkspaceId))
                .andExpect(jsonPath("$.data.enterpriseName").value("贝塔机电出口有限公司"))
                .andExpect(jsonPath("$.data.aiCreditBalance").value(1000));

        // 7. 客户账号不可访问平台管理接口
        mockMvc.perform(get("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void concurrentDuplicateOnboardingGrantsCreditsOnlyOnce() throws Exception {
        String adminToken = loginAsPlatformAdmin("admin", "Admin@123456");
        String body = objectMapper.writeValueAsString(Map.of(
                "enterpriseName", "并发测试外贸公司",
                "username", "concurrent@export.test",
                "password", "Concurrent@123",
                "requestKey", "concurrent-key-001"
        ));

        int threads = 5;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                MvcResult result = mockMvc.perform(post("/api/platform/enterprises")
                                .header("Authorization", "Bearer " + adminToken)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value(0))
                        .andExpect(jsonPath("$.data.aiCreditBalance").value(1000))
                        .andReturn();
                return objectMapper.readTree(result.getResponse().getContentAsString())
                        .get("data").get("workspaceId").asText();
            });
        }

        List<Future<String>> futures = tasks.stream().map(executor::submit).toList();
        ready.await();
        start.countDown();

        Set<String> workspaceIds = futures.stream()
                .map(f -> {
                    try {
                        return f.get();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                })
                .collect(Collectors.toSet());
        executor.shutdown();

        assertThat(workspaceIds).hasSize(1);
        Long wsId = Long.parseLong(workspaceIds.iterator().next());
        Workspace ws = workspaceMapper.selectById(wsId);
        assertThat(ws.getAiCreditBalance()).isEqualTo(1000L);
        Long ledgerCount = creditLedgerMapper.selectCount(
                new LambdaQueryWrapper<WorkspaceCreditLedger>().eq(WorkspaceCreditLedger::getWorkspaceId, wsId)
        );
        assertThat(ledgerCount).isEqualTo(1L);
    }

    @Test
    void restartAndRepeatedMigrationKeepLoginAndDoNotDoubleGrantCredits(@TempDir Path tempDir) throws Exception {
        String dbFilePath = tempDir.resolve("cj_restart_db").toAbsolutePath().toString();
        String jdbcUrl = "jdbc:h2:file:" + dbFilePath + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=FALSE";
        HttpClient httpClient = HttpClient.newHttpClient();

        String savedEnterpriseToken;
        String savedWorkspaceId;

        // 首次启动服务并开户
        try (ConfigurableApplicationContext ctx1 = startPersistentServer(jdbcUrl)) {
            int port1 = Integer.parseInt(ctx1.getEnvironment().getProperty("local.server.port"));
            String adminToken = httpLogin(httpClient, port1, "/api/platform/auth/login", "admin", "Admin@123456");

            HttpResponse<String> createResp = httpClient.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port1 + "/api/platform/enterprises"))
                            .header("Authorization", "Bearer " + adminToken)
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
                                    "enterpriseName", "重启验证外贸公司",
                                    "username", "restart@export.test",
                                    "password", "Restart@123456",
                                    "requestKey", "restart-key-001"
                            ))))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            assertThat(createResp.statusCode()).isEqualTo(200);
            JsonNode createJson = objectMapper.readTree(createResp.body()).get("data");
            assertThat(createJson.get("aiCreditBalance").asLong()).isEqualTo(1000L);
            savedWorkspaceId = createJson.get("workspaceId").asText();

            savedEnterpriseToken = httpLogin(
                    httpClient, port1, "/api/workspace/auth/login", "restart@export.test", "Restart@123456"
            );

            // 显式重复执行 Flyway 迁移
            Flyway flyway = ctx1.getBean(Flyway.class);
            var migrateResult = flyway.migrate();
            assertThat(migrateResult.migrationsExecuted).isZero();
        }

        // 模拟部署重启：基于同一持久化数据库再次启动服务
        try (ConfigurableApplicationContext ctx2 = startPersistentServer(jdbcUrl)) {
            int port2 = Integer.parseInt(ctx2.getEnvironment().getProperty("local.server.port"));

            // 1. 重启后重新登录仍成功
            String freshToken = httpLogin(
                    httpClient, port2, "/api/workspace/auth/login", "restart@export.test", "Restart@123456"
            );
            assertThat(freshToken).isNotBlank();

            // 2. 重启前签发的令牌与重启后新签发令牌均可正常访问工作台，且积分仍为 1,000
            for (String token : new String[]{savedEnterpriseToken, freshToken}) {
                HttpResponse<String> dashResp = httpClient.send(
                        HttpRequest.newBuilder(URI.create("http://localhost:" + port2 + "/api/workspace/dashboard"))
                                .header("Authorization", "Bearer " + token)
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString()
                );
                assertThat(dashResp.statusCode()).isEqualTo(200);
                JsonNode dashData = objectMapper.readTree(dashResp.body()).get("data");
                assertThat(dashData.get("workspaceId").asText()).isEqualTo(savedWorkspaceId);
                assertThat(dashData.get("aiCreditBalance").asLong()).isEqualTo(1000L);
                assertThat(dashData.get("recentCreditLedgers").size()).isEqualTo(1);
            }
        }
    }

    private ConfigurableApplicationContext startPersistentServer(String jdbcUrl) {
        return SpringApplication.run(
                CjCmsApplication.class,
                "--spring.profiles.active=test",
                "--server.port=0",
                "--spring.datasource.url=" + jdbcUrl,
                "--spring.datasource.username=sa",
                "--spring.datasource.password="
        );
    }

    private String loginAsPlatformAdmin(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/platform/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    private String loginAsEnterprise(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/workspace/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .get("data").get("accessToken").asText();
    }

    private String httpLogin(HttpClient client, int port, String path, String username, String password)
            throws Exception {
        HttpResponse<String> resp = client.send(
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(Map.of(
                                "username", username,
                                "password", password
                        ))))
                        .build(),
                HttpResponse.BodyHandlers.ofString()
        );
        assertThat(resp.statusCode()).isEqualTo(200);
        return objectMapper.readTree(resp.body()).get("data").get("accessToken").asText();
    }
}
