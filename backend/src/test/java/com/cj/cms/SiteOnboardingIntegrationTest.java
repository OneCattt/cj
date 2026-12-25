package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteTemplate;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SiteTemplateMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #2 全部验收条件的集成测试：
 * 1. 默认模板建站、工作台列表与重入管理、超额明确反馈；
 * 2. 跨企业站点完全隔离；
 * 3. 默认 1 站上限在并发创建时严格生效；
 * 4. 模板建站生成独立副本，后续模板变更不影响已建站点（ADR-0005）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SiteOnboardingIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SiteMapper siteMapper;

    @Autowired
    private SiteTemplateMapper siteTemplateMapper;

    @Test
    void createDefaultSiteReenterQuotaAndCrossWorkspaceIsolation() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        // 1. 开户甲、乙两家外贸企业
        onboardEnterprise(adminToken, "甲外贸公司", "site-alpha@export.test", "Alpha@123456", "req-site-alpha");
        onboardEnterprise(adminToken, "乙外贸公司", "site-beta@export.test", "Beta@123456", "req-site-beta");

        String alphaToken = login("/api/workspace/auth/login", "site-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "site-beta@export.test", "Beta@123456");

        // 2. 查询默认模板
        mockMvc.perform(get("/api/workspace/templates")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("default-export"))
                .andExpect(jsonPath("$.data[0].defaultTemplate").value(true));

        // 3. 甲使用默认模板建站
        String createBody = objectMapper.writeValueAsString(Map.of(
                "name", "Alpha Export Official",
                "requestKey", "create-alpha-site-1"
        ));
        MvcResult createResult = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.newlyCreated").value(true))
                .andExpect(jsonPath("$.data.name").value("Alpha Export Official"))
                .andExpect(jsonPath("$.data.templateCode").value("default-export"))
                .andExpect(jsonPath("$.data.publishStatus").value("DRAFT"))
                .andExpect(jsonPath("$.data.pageCount").value(4))
                .andReturn();
        JsonNode alphaSite = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("data");
        String alphaSiteId = alphaSite.get("id").asText();
        String alphaWorkspaceId = alphaSite.get("workspaceId").asText();
        assertThat(alphaSite.get("testDomain").asText()).endsWith(".preview.cj-cms.local");

        // 4. 相同 requestKey 重试建站：幂等返回原站点，不触发超额误报
        mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(alphaSiteId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        // 5. 甲再次创建第二站（超额）：返回 409 与明确提示
        String secondSiteBody = objectMapper.writeValueAsString(Map.of(
                "name", "Alpha Second Site",
                "requestKey", "create-alpha-site-2"
        ));
        mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondSiteBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("1/1")));

        // 6. 甲重新进入工作台与站点详情管理
        mockMvc.perform(get("/api/workspace/dashboard")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteCount").value(1))
                .andExpect(jsonPath("$.data.maxSites").value(1))
                .andExpect(jsonPath("$.data.sites.length()").value(1))
                .andExpect(jsonPath("$.data.sites[0].id").value(alphaSiteId));

        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId)
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.site.id").value(alphaSiteId))
                .andExpect(jsonPath("$.data.pages.length()").value(4))
                .andExpect(jsonPath("$.data.pages[0].pageKey").value("home"))
                .andExpect(jsonPath("$.data.pages[0].path").value("/"))
                .andExpect(jsonPath("$.data.pages[0].publishStatus").value("DRAFT"));

        // 7. 乙看不到甲的站点，也不能越权读取甲的站点详情
        mockMvc.perform(get("/api/workspace/sites")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId)
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        // 8. 乙仍可独立创建自己的站点（不与甲共享名额）
        mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "Beta Export Site"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(true));

        // 9. 验证模板副本独立性（ADR-0005）：修改模板主题不影响已建的甲站点
        SiteTemplate tpl = siteTemplateMapper.selectById(100001L);
        String originalTheme = tpl.getThemeConfigJson();
        try {
            tpl.setThemeConfigJson("{\"primaryColor\":\"#dc2626\"}");
            siteTemplateMapper.updateById(tpl);

            MvcResult detailAfterTplUpdate = mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId)
                            .header("Authorization", "Bearer " + alphaToken))
                    .andExpect(status().isOk())
                    .andReturn();
            String siteTheme = objectMapper.readTree(detailAfterTplUpdate.getResponse().getContentAsString())
                    .get("data").get("themeConfigJson").asText();
            assertThat(siteTheme).isEqualTo(originalTheme);
            assertThat(siteTheme).doesNotContain("#dc2626");
        } finally {
            tpl.setThemeConfigJson(originalTheme);
            siteTemplateMapper.updateById(tpl);
        }

        // 核对数据库甲工作空间仅 1 站
        Long alphaSiteCount = siteMapper.selectCount(
                new LambdaQueryWrapper<Site>().eq(Site::getWorkspaceId, Long.parseLong(alphaWorkspaceId))
        );
        assertThat(alphaSiteCount).isEqualTo(1L);
    }

    @Test
    void concurrentSiteCreationStrictlyEnforcesSingleSiteQuota() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        String wsIdStr = onboardEnterprise(
                adminToken, "并发建站测试公司", "site-concurrent@export.test", "Concurrent@123", "req-site-concurrent"
        );
        String token = login("/api/workspace/auth/login", "site-concurrent@export.test", "Concurrent@123");

        int threads = 6;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int index = i;
            tasks.add(() -> {
                ready.countDown();
                start.await();
                String body = objectMapper.writeValueAsString(Map.of(
                        "name", "Concurrent Site " + index,
                        "requestKey", "concurrent-site-key-" + index
                ));
                MvcResult result = mockMvc.perform(post("/api/workspace/sites")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn();
                return result.getResponse().getStatus();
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

        long okCount = statuses.stream().filter(s -> s == 200).count();
        long conflictCount = statuses.stream().filter(s -> s == 409).count();
        assertThat(okCount).isEqualTo(1L);
        assertThat(conflictCount).isEqualTo(threads - 1L);

        Long persistedCount = siteMapper.selectCount(
                new LambdaQueryWrapper<Site>().eq(Site::getWorkspaceId, Long.parseLong(wsIdStr))
        );
        assertThat(persistedCount).isEqualTo(1L);
    }

    private String onboardEnterprise(
            String adminToken,
            String enterpriseName,
            String username,
            String password,
            String requestKey
    ) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/platform/enterprises")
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
        return objectMapper.readTree(result.getResponse().getContentAsString())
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
