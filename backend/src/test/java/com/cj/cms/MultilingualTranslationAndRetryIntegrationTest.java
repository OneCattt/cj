package com.cj.cms;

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

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #60–#62 全量验收条件的集成测试：
 * - #60：默认语言 en、默认最多启用 5 种（超限 409）、首次缺译回退默认语言、切换语言不跨站串读缓存；
 * - #61：发布前预估字词与积分、源语言优先上线（余额不足不阻止源文发布）、5 语 3 成功 2 失败仅结算 3 语并释放 2 语、重复任务不重复扣费；
 * - #62：失败语言单独重试不改已成功译文、旧版译文在新版翻译失败期间继续可见、人工校订在源文变更后提示复核、源文再次变更后旧重试 409 防覆盖且不扣费。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MultilingualTranslationAndRetryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void multilingualFallbackPartialSettlementManualReviewAndStaleRetryGuard() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");
        JsonNode ent = onboardEnterprise(adminToken, "多语言出海企业", "i18n-owner@export.test", "I18n@123456", "req-i18n-ent");
        String wsId = ent.get("workspaceId").asText();

        // 允许建 2 个站验证跨站语言隔离（默认 maxLanguagesPerSite = 5）
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "测试双站多语言隔离"))))
                .andExpect(status().isOk());

        String wsToken = login("/api/workspace/auth/login", "i18n-owner@export.test", "I18n@123456");
        JsonNode siteA = createSite(wsToken, "欧洲主站A", "req-i18n-site-a");
        JsonNode siteB = createSite(wsToken, "亚太分站B", "req-i18n-site-b");
        String siteAId = siteA.get("id").asText();
        String siteBId = siteB.get("id").asText();
        String hostA = siteA.get("testDomain").asText();
        String hostB = siteB.get("testDomain").asText();
        String homeAId = findHomePageId(wsToken, siteAId);
        String homeBId = findHomePageId(wsToken, siteBId);

        // ==================== #60 默认上限 5 种（含默认 en），选 6 种应 409 拒绝 ====================
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/languages")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "langCodes", List.of("en", "es", "de", "fr", "ja", "ar")
                        ))))
                .andExpect(status().isConflict());

        // 启用 5 种（en + es/de/fr/ja）成功
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/languages")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "langCodes", List.of("en", "es", "de", "fr", "ja")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabledLanguages.length()").value(5));

        // 分别发布站点 A 和站点 B（先不翻译），验证 #60 首次缺译展示默认语言且双站互不串读
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/pages/" + homeBId + "/publish")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/&lang=es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteAId))
                .andExpect(jsonPath("$.data.resolvedLanguage").value("en"))
                .andExpect(jsonPath("$.data.languageFallbackUsed").value(true));

        // 平台扩容该工作空间至 6 语（en + 5 种目标语言）以验证 #61 "五种语言三成功两失败"
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxLanguagesPerSite", 6, "reason", "支持5目标语翻译"))))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/languages")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "langCodes", List.of("en", "es", "de", "fr", "ja", "ar")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabledLanguages.length()").value(6));

        // ==================== #61 发布前预估字词与积分 + 5语3成2败仅扣3语并释放2语 + 幂等不重扣 ====================
        mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/translations")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.estimatedWordCount").value(org.hamcrest.Matchers.greaterThan(0)))
                .andExpect(jsonPath("$.data.targetLanguages.length()").value(5))
                .andExpect(jsonPath("$.data.totalEstimatedCredits").value(25));

        long balBefore5 = getCreditBalance(wsToken);
        MvcResult partialRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish-with-translation")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "trans-5-lang-batch-1",
                                "simulateFailedLanguages", List.of("ja", "ar")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIAL_FAILED"))
                .andExpect(jsonPath("$.data.succeededLanguages.length()").value(3))
                .andExpect(jsonPath("$.data.failedLanguages.length()").value(2))
                .andExpect(jsonPath("$.data.reservedCredits").value(25))
                .andExpect(jsonPath("$.data.settledCredits").value(15))
                .andExpect(jsonPath("$.data.releasedCredits").value(10))
                .andReturn();
        int pubVerAfterBatch1 = objectMapper.readTree(partialRes.getResponse().getContentAsString())
                .path("data").path("sourceVersionNo").asInt();
        // 仅扣 3 种成功语言积分（15），其余 10 积分已释放
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBefore5 - 15);

        // 重复提交相同 requestKey -> 幂等返回且绝不重复扣费
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish-with-translation")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "trans-5-lang-batch-1",
                                "simulateFailedLanguages", List.of("ja", "ar")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.newlyCreated").value(false));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBefore5 - 15);

        // 公开访问站点 A 西语返回西语译文；站点 B 切西语绝不串读站点 A 内容
        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/&lang=es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteAId))
                .andExpect(jsonPath("$.data.resolvedLanguage").value("es"))
                .andExpect(jsonPath("$.data.languageFallbackUsed").value(false))
                .andExpect(jsonPath("$.data.title").value(org.hamcrest.Matchers.startsWith("[ES]")));
        mockMvc.perform(get("/api/public/pages?host=" + hostB + "&path=/&lang=es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.siteId").value(siteBId))
                .andExpect(jsonPath("$.data.resolvedLanguage").value("en"))
                .andExpect(jsonPath("$.data.languageFallbackUsed").value(true));

        // ==================== #62 人工校订 + 仅重试失败语言（不动已成功译文） ====================
        // 先人工校订西语译文
        String manualEsBlocks = "[{\"id\":\"hero-1\",\"type\":\"hero-banner\",\"props\":{\"headline\":\"Válvulas Industriales Precisas\"}}]";
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/translations/es")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "translatedTitle", "Inicio Manual ES",
                                "translatedBlocksJson", manualEsBlocks
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.manuallyEdited").value(true))
                .andExpect(jsonPath("$.data.needsManualReview").value(false));

        // 仅重试失败的 ja、ar -> 结算 10 分，不改动已校订的 es
        long balBeforeRetry = getCreditBalance(wsToken);
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/translations/retry")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedSourceVersionNo", pubVerAfterBatch1,
                                "requestKey", "retry-ja-ar-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.targetLangCount").value(2))
                .andExpect(jsonPath("$.data.settledCredits").value(10));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeRetry - 10);

        // 验证人工校订的西语完好无损
        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/&lang=es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Inicio Manual ES"));

        // ==================== #62 源文更新发布（新译文失败时旧版译文继续可见，人工校订提示复核，旧重试 409 防覆盖） ====================
        // 更新源语言草稿并发布，同时模拟 es 失败、de 成功
        JsonNode draftA = getPageDraft(wsToken, siteAId, homeAId);
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/draft")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Updated Home V2",
                                "draftBlocksJson", "[{\"id\":\"hero-1\",\"type\":\"hero-banner\",\"props\":{\"headline\":\"New Global Valves V2\"}}]",
                                "expectedDraftVersion", draftA.get("draftVersion").asInt()
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish-with-translation")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "trans-v2-fail-es",
                                "targetLanguages", List.of("es", "de"),
                                "simulateFailedLanguages", List.of("es")
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PARTIAL_FAILED"))
                .andExpect(jsonPath("$.data.settledCredits").value(5))
                .andExpect(jsonPath("$.data.releasedCredits").value(5));

        // 1) es 新译文失败，但旧版人工译文 "Inicio Manual ES" 仍在线上可见！
        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/&lang=es"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Inicio Manual ES"));

        // 2) es 此前人工校订过，源文变化后标记 needsManualReview = true
        MvcResult overRes = mockMvc.perform(get("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/translations")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode translations = objectMapper.readTree(overRes.getResponse().getContentAsString()).path("data").path("translations");
        boolean esNeedsReview = false;
        for (JsonNode tr : translations) {
            if ("es".equals(tr.path("langCode").asText())) {
                esNeedsReview = tr.path("needsManualReview").asBoolean();
            }
        }
        assertThat(esNeedsReview).isTrue();

        // 3) 用过期的旧源版本号（pubVerAfterBatch1）发起重试 -> 409 拒绝覆盖且 0 扣费
        long balBeforeStaleRetry = getCreditBalance(wsToken);
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/translations/retry")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "expectedSourceVersionNo", pubVerAfterBatch1,
                                "requestKey", "stale-retry-001"
                        ))))
                .andExpect(status().isConflict());
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeStaleRetry);

        // ==================== #61 余额不足时不阻止源语言上线 ====================
        long drainAll = getCreditBalance(wsToken);
        if (drainAll > 0) {
            mockMvc.perform(post("/api/platform/workspaces/" + wsId + "/credits")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "changeType", "ADMIN_ADJUST",
                                    "deltaCredits", -drainAll,
                                    "requestKey", "drain-i18n-zero",
                                    "remark", "清零测试余额不足不阻断源文发布"
                            ))))
                    .andExpect(status().isOk());
        }
        JsonNode draftA2 = getPageDraft(wsToken, siteAId, homeAId);
        mockMvc.perform(put("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/draft")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Source Live With Zero Credits",
                                "draftBlocksJson", "[{\"id\":\"hero-1\",\"type\":\"hero-banner\",\"props\":{\"headline\":\"Zero Credit Source Live\"}}]",
                                "expectedDraftVersion", draftA2.get("draftVersion").asInt()
                        ))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/publish-with-translation")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "requestKey", "pub-zero-credits-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourcePublished").value(true))
                .andExpect(jsonPath("$.data.status").value("SKIPPED_INSUFFICIENT_CREDITS"));

        // 验证英文源页已经成功发布上线！
        mockMvc.perform(get("/api/public/pages?host=" + hostA + "&path=/&lang=en"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Source Live With Zero Credits"));
    }

    private long getCreditBalance(String wsToken) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/credits/ledgers?page=1&pageSize=1")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("aiCreditBalance").asLong();
    }

    private JsonNode getPageDraft(String wsToken, String siteId, String pageId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId + "/pages/" + pageId + "/draft")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private String findHomePageId(String wsToken, String siteId) throws Exception {
        MvcResult res = mockMvc.perform(get("/api/workspace/sites/" + siteId)
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode pages = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("pages");
        for (JsonNode p : pages) {
            if (p.path("home").asBoolean() || "/".equals(p.path("path").asText())) {
                return p.path("id").asText();
            }
        }
        return pages.get(0).path("id").asText();
    }

    private JsonNode createSite(String wsToken, String name, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/workspace/sites")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", name,
                                "templateCode", "default-export",
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private JsonNode onboardEnterprise(String adminToken, String name, String username, String password, String reqKey) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/platform/enterprises")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "enterpriseName", name,
                                "username", username,
                                "password", password,
                                "requestKey", reqKey
                        ))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
    }

    private String login(String url, String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("accessToken").asText();
    }
}
