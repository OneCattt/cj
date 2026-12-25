package com.cj.cms;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePageVersion;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageVersionMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issue #3 全部验收条件的集成测试（Q6、Q48、Q49、Q51、Q58）：
 * 1. 未发布页面不公开，草稿接口禁止匿名访问与跨工作空间越权读取；
 * 2. 保存草稿仅改草稿不改线上，手动发布生成不可变版本快照后方可通过测试域名公开访问；
 * 3. 两家企业同路径（/）按测试域名显示各自内容，互不串页；
 * 4. 站点停服后测试域名公开访问及 TLS 校验均拒绝；
 * 5. 并发发布同一页面版本号严格递增、无唯一键冲突。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SitePagePublishIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SiteMapper siteMapper;

    @Autowired
    private SitePageVersionMapper sitePageVersionMapper;

    @Test
    void publishDefaultHomeIsolatesTwoEnterprisesDraftsAndUnpublishedPages() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        // 1. 为甲、乙两家企业开户并各自使用默认模板开站
        onboardEnterprise(adminToken, "华南家具外贸", "pub-alpha@export.test", "Alpha@123456", "req-pub-alpha");
        onboardEnterprise(adminToken, "华东机械制造", "pub-beta@export.test", "Beta@123456", "req-pub-beta");

        String alphaToken = login("/api/workspace/auth/login", "pub-alpha@export.test", "Alpha@123456");
        String betaToken = login("/api/workspace/auth/login", "pub-beta@export.test", "Beta@123456");

        JsonNode alphaSite = createSite(alphaToken, "Alpha Furniture", "pub-create-alpha");
        JsonNode betaSite = createSite(betaToken, "Beta Machinery", "pub-create-beta");

        String alphaSiteId = alphaSite.get("id").asText();
        String alphaDomain = alphaSite.get("testDomain").asText();
        String betaSiteId = betaSite.get("id").asText();
        String betaDomain = betaSite.get("testDomain").asText();
        assertThat(alphaDomain).isNotEqualTo(betaDomain);

        JsonNode alphaHome = findPageByPath(alphaToken, alphaSiteId, "/");
        JsonNode betaHome = findPageByPath(betaToken, betaSiteId, "/");
        String alphaHomeId = alphaHome.get("id").asText();
        String betaHomeId = betaHome.get("id").asText();

        // 2. 草稿地址禁止匿名读取（401），且乙不能读取甲的草稿（404）
        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/draft"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/draft")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isNotFound());

        // 3. 未发布前，测试域名公开访问首页与其他路径均返回 404
        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/pages").param("host", betaDomain).param("path", "/"))
                .andExpect(status().isNotFound());

        // 4. 甲保存首页草稿（未发布）-> 公开访问依然 404，私有草稿可见新内容
        String alphaBlocksV1 = objectMapper.writeValueAsString(List.of(
                Map.of("id", "hero-1", "type", "hero-banner", "props", Map.of(
                        "headline", "Alpha Luxury Furniture v1",
                        "subheadline", "Direct export from Foshan factory"
                ))
        ));
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/draft")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Alpha Home v1",
                                "draftBlocksJson", alphaBlocksV1
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Alpha Home v1"))
                .andExpect(jsonPath("$.data.publishStatus").value("DRAFT"));

        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isNotFound());

        // 5. 甲手动发布默认首页 -> 公开访问甲的测试域名返回 200（v1），未发布页面仍 404
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.testDomain").value(alphaDomain))
                .andExpect(jsonPath("$.data.path").value("/"));

        mockMvc.perform(get("/api/public/pages")
                        .header("X-Forwarded-Host", alphaDomain.toUpperCase() + ":443")
                        .param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.data.siteName").value("Alpha Furniture"))
                .andExpect(jsonPath("$.data.title").value("Alpha Home v1"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.blocksJson").value(org.hamcrest.Matchers.containsString("Alpha Luxury Furniture v1")))
                .andExpect(jsonPath("$.data.navPages.length()").value(1))
                .andExpect(jsonPath("$.data.navPages[0].path").value("/"));

        // 未发布页面（/products、/about、/contact）仍不可公开访问
        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/products"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/about"))
                .andExpect(status().isNotFound());

        // 6. 甲再次修改首页草稿但不发布 -> 线上仍展示 v1，私有草稿为 v2 草稿（Q6）
        String alphaBlocksV2Draft = objectMapper.writeValueAsString(List.of(
                Map.of("id", "hero-1", "type", "hero-banner", "props", Map.of(
                        "headline", "Alpha Secret Draft v2"
                ))
        ));
        mockMvc.perform(put("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/draft")
                        .header("Authorization", "Bearer " + alphaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Alpha Draft v2",
                                "draftBlocksJson", alphaBlocksV2Draft
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Alpha Home v1"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1))
                .andExpect(jsonPath("$.data.blocksJson").value(org.hamcrest.Matchers.containsString("Alpha Luxury Furniture v1")))
                .andExpect(jsonPath("$.data.blocksJson").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Alpha Secret Draft v2"))));

        // 7. 乙修改首页草稿并发布 -> 两家企业同路径 / 显示各自内容，互不串页
        String betaBlocksV1 = objectMapper.writeValueAsString(List.of(
                Map.of("id", "hero-1", "type", "hero-banner", "props", Map.of(
                        "headline", "Beta CNC Machinery Export",
                        "subheadline", "Industrial automation systems"
                ))
        ));
        mockMvc.perform(put("/api/workspace/sites/" + betaSiteId + "/pages/" + betaHomeId + "/draft")
                        .header("Authorization", "Bearer " + betaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Beta Home v1",
                                "draftBlocksJson", betaBlocksV1
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + betaSiteId + "/pages/" + betaHomeId + "/publish")
                        .header("Authorization", "Bearer " + betaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(1));

        // 同时核对两家企业同路径 /
        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("Alpha Furniture"))
                .andExpect(jsonPath("$.data.blocksJson").value(org.hamcrest.Matchers.containsString("Alpha Luxury Furniture v1")));

        mockMvc.perform(get("/api/public/pages").param("host", betaDomain).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("Beta Machinery"))
                .andExpect(jsonPath("$.data.blocksJson").value(org.hamcrest.Matchers.containsString("Beta CNC Machinery Export")));

        // 8. 甲再发布一次首页 -> 升级为 v2，历史快照保留 2 条
        mockMvc.perform(post("/api/workspace/sites/" + alphaSiteId + "/pages/" + alphaHomeId + "/publish")
                        .header("Authorization", "Bearer " + alphaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2));

        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Alpha Draft v2"))
                .andExpect(jsonPath("$.data.publishedVersionNo").value(2));

        List<SitePageVersion> alphaVersions = sitePageVersionMapper.selectList(
                new LambdaQueryWrapper<SitePageVersion>()
                        .eq(SitePageVersion::getPageId, Long.parseLong(alphaHomeId))
                        .orderByAsc(SitePageVersion::getVersionNo)
        );
        assertThat(alphaVersions).hasSize(2);
        assertThat(alphaVersions.get(0).getVersionNo()).isEqualTo(1);
        assertThat(alphaVersions.get(0).getTitleSnapshot()).isEqualTo("Alpha Home v1");
        assertThat(alphaVersions.get(1).getVersionNo()).isEqualTo(2);
        assertThat(alphaVersions.get(1).getTitleSnapshot()).isEqualTo("Alpha Draft v2");

        // 9. TLS 校验与站点停服隔离（Q51、Q58、ADR-0004）
        mockMvc.perform(get("/api/public/tls/verify").param("domain", alphaDomain))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/public/tls/verify").param("domain", "unknown.preview.cj-cms.local"))
                .andExpect(status().isNotFound());

        Site alphaEntity = siteMapper.selectById(Long.parseLong(alphaSiteId));
        alphaEntity.setServiceStatus("MANUAL_SUSPENDED");
        siteMapper.updateById(alphaEntity);

        mockMvc.perform(get("/api/public/pages").param("host", alphaDomain).param("path", "/"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/public/tls/verify").param("domain", alphaDomain))
                .andExpect(status().isNotFound());

        // 乙站点不受甲停服影响
        mockMvc.perform(get("/api/public/pages").param("host", betaDomain).param("path", "/"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteName").value("Beta Machinery"));
    }

    @Test
    void concurrentPagePublishProducesStrictlySequentialVersions() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        onboardEnterprise(adminToken, "并发发布公司", "pub-conc@export.test", "Conc@123456", "req-pub-conc");
        String token = login("/api/workspace/auth/login", "pub-conc@export.test", "Conc@123456");

        JsonNode site = createSite(token, "Concurrent Publish Site", "pub-create-conc");
        String siteId = site.get("id").asText();
        JsonNode home = findPageByPath(token, siteId, "/");
        String homeId = home.get("id").asText();

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/workspace/sites/" + siteId + "/pages/" + homeId + "/publish")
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
        List<SitePageVersion> versions = sitePageVersionMapper.selectList(
                new LambdaQueryWrapper<SitePageVersion>()
                        .eq(SitePageVersion::getPageId, Long.parseLong(homeId))
                        .orderByAsc(SitePageVersion::getVersionNo)
        );
        assertThat(versions).extracting(SitePageVersion::getVersionNo).containsExactly(1, 2, 3, 4);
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
        throw new AssertionError("未找到路径为 " + path + " 的页面");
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
