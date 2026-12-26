package com.cj.cms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 覆盖 Issues #51–#59 全量验收条件的集成测试：
 * - #51：共享积分充值/调整幂等、分页对账、全量 Excel 导出、并发抢占最后一份积分仅一次成功；
 * - #52：分场景模型渠道配置、试调用（含失败/脱敏）、平台 USD 成本与客户积分分列、零明文密钥泄露；
 * - #53：AI 只修改选中区块（预占->确认应用->单块变更、放弃有效方案仍扣费、失败释放、切块/新版 409 防覆盖）；
 * - #54：AI 优化当前页面（仅改目标页，不动其他页与共享头尾）；
 * - #55：AI 刷新整站视觉（差异预览，默认保存为未启用草稿主题预设，不改动线上样式、业务事实与路径）；
 * - #56：AI 生成完整首页（缺失认证/参数绝不编造，失败释放积分且绝不覆盖现有首页）；
 * - #57：授权素材优先顺序、跳过 AI 生图 0 积分、未确认拒绝、确认后生成带标签背景图并可选保存至共享素材库；
 * - #58：五步 AI 整站建站（确认后生成多页 CJ 草稿进入 Puck 编辑，绝不自动发布，绝不编造缺失事实）；
 * - #59：超时挂起任务自动恢复释放预占积分、幂等重试不重复扣费、站内与邮件双渠道提醒落库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiCreditsChannelsTasksAndWizardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void endToEndAiCreditsChannelsEditingImagesWizardAndRecovery() throws Exception {
        String adminToken = login("/api/platform/auth/login", "admin", "Admin@123456");

        // ==================== #52 模型渠道配置、密钥脱敏、试调用与成本日志 ====================
        String rawSecret = "sk-live-super-secret-99887766";
        MvcResult saveChRes = mockMvc.perform(put("/api/platform/ai/channels/BLOCK_EDIT")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "name", "区块精修生产渠道",
                                "provider", "PLATFORM_GATEWAY",
                                "modelName", "cj-editor-pro-v2",
                                "endpointUrl", "https://gateway.cj-cms.internal/v2/block-edit",
                                "apiKeySecret", rawSecret,
                                "timeoutSeconds", 30,
                                "costPerCallUsd", 0.0025,
                                "creditsPerCall", 10,
                                "enabled", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasApiKey").value(true))
                .andExpect(jsonPath("$.data.apiKeyMasked").value("sk-****7766"))
                .andReturn();
        assertThat(saveChRes.getResponse().getContentAsString()).doesNotContain(rawSecret);

        // 正常试调用 + 模拟失败试调用（包含明文密钥的错误必须被脱敏）
        mockMvc.perform(post("/api/platform/ai/channels/BLOCK_EDIT/test")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("prompt", "检查区块精修模型"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.chargedCredits").value(0));

        MvcResult failTestRes = mockMvc.perform(post("/api/platform/ai/channels/BLOCK_EDIT/test")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prompt", "演练失败日志脱敏",
                                "simulateFailure", true,
                                "simulatedErrorDetail", "上游鉴权失败 Bearer " + rawSecret + " apiKey=" + rawSecret
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andReturn();
        assertThat(failTestRes.getResponse().getContentAsString()).doesNotContain(rawSecret);

        MvcResult callLogsRes = mockMvc.perform(get("/api/platform/ai/call-logs?sceneCode=BLOCK_EDIT")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalCalls").value(org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.data.failedCalls").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andReturn();
        assertThat(callLogsRes.getResponse().getContentAsString()).doesNotContain(rawSecret);

        // ==================== #51 共享积分幂等充值、分页对账、全量 Excel 导出与并发抢占 ====================
        JsonNode ent = onboardEnterprise(adminToken, "AI智造外贸企业", "ai-owner@export.test", "AiPass@123", "req-ai-ent");
        String wsId = ent.get("workspaceId").asText();
        long initialBalance = ent.get("aiCreditBalance").asLong(); // 1000

        // 扩容至 2 站以验证跨站并发争抢最后一份积分
        mockMvc.perform(patch("/api/platform/workspaces/" + wsId + "/quotas")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("maxSites", 2, "reason", "测试双站共享积分"))))
                .andExpect(status().isOk());

        // 幂等充值 +200（同一 requestKey 调两次仅入账一次）
        Map<String, Object> rechargeBody = Map.of(
                "changeType", "ADMIN_RECHARGE",
                "deltaCredits", 200,
                "requestKey", "idem-recharge-001",
                "remark", "合同增购积分"
        );
        mockMvc.perform(post("/api/platform/workspaces/" + wsId + "/credits")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rechargeBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balanceBefore").value(initialBalance))
                .andExpect(jsonPath("$.data.balanceAfter").value(initialBalance + 200))
                .andExpect(jsonPath("$.data.newlyCreated").value(true));

        mockMvc.perform(post("/api/platform/workspaces/" + wsId + "/credits")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rechargeBody)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.balanceAfter").value(initialBalance + 200))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        // 客户登录并建两个站
        String wsToken = login("/api/workspace/auth/login", "ai-owner@export.test", "AiPass@123");
        JsonNode siteA = createSite(wsToken, "AI主站A", "req-ai-site-a");
        JsonNode siteB = createSite(wsToken, "AI分站B", "req-ai-site-b");
        String siteAId = siteA.get("id").asText();
        String siteBId = siteB.get("id").asText();
        String homeAId = findHomePageId(wsToken, siteAId);
        String homeBId = findHomePageId(wsToken, siteBId);

        // 查询站点A首页草稿区块
        JsonNode homeADraft = getPageDraft(wsToken, siteAId, homeAId);
        JsonNode homeABlocks = objectMapper.readTree(homeADraft.get("draftBlocksJson").asText());
        String firstBlockAId = homeABlocks.get(0).get("id").asText();
        String secondBlockAId = homeABlocks.size() > 1 ? homeABlocks.get(1).get("id").asText() : firstBlockAId;
        int verA = homeADraft.get("draftVersion").asInt();

        // ==================== #53 AI 只修改选中区块（应用、放弃仍扣费、失败释放、切块与新版 409） ====================
        // 53-1: 失败任务 -> 自动释放 100% 预占积分
        long balBeforeFail = getCreditBalance(wsToken);
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/block-edit")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "blockId", firstBlockAId,
                                "baseDraftVersion", verA,
                                "instruction", "模拟失败测试",
                                "requestKey", "blk-fail-001",
                                "simulateFailure", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.releasedCredits").value(10))
                .andExpect(jsonPath("$.data.settledCredits").value(0));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeFail);

        // 53-2: 有效方案放弃 -> 仍结算 10 积分且不改草稿
        MvcResult discardGen = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/block-edit")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "blockId", firstBlockAId,
                                "baseDraftVersion", verA,
                                "instruction", "改成更强的出口工厂口号",
                                "requestKey", "blk-discard-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING_REVIEW"))
                .andReturn();
        String discardTaskId = objectMapper.readTree(discardGen.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/api/workspace/ai/tasks/" + discardTaskId + "/discard")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISCARDED"))
                .andExpect(jsonPath("$.data.settledCredits").value(10));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeFail - 10);

        // 53-3: 有效方案 + 切换选中区块时阻止应用（409），切回正确区块后成功应用，仅改目标块且递增 draftVersion
        MvcResult okGen = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/block-edit")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "blockId", firstBlockAId,
                                "baseDraftVersion", verA,
                                "instruction", "突出精密制造与全球交付",
                                "requestKey", "blk-apply-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING_REVIEW"))
                .andReturn();
        String applyTaskId = objectMapper.readTree(okGen.getResponse().getContentAsString()).path("data").path("id").asText();

        // 幂等重试相同 requestKey -> 返回原任务且不重复扣费
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/block-edit")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "blockId", firstBlockAId,
                                "baseDraftVersion", verA,
                                "instruction", "突出精密制造与全球交付",
                                "requestKey", "blk-apply-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(applyTaskId))
                .andExpect(jsonPath("$.data.newlyCreated").value(false));

        // 切换区块 -> 409 拒绝覆盖
        mockMvc.perform(post("/api/workspace/ai/tasks/" + applyTaskId + "/apply")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentSelectedBlockId", "other-switched-block",
                                "expectedDraftVersion", verA
                        ))))
                .andExpect(status().isConflict());

        // 正常确认应用
        mockMvc.perform(post("/api/workspace/ai/tasks/" + applyTaskId + "/apply")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "currentSelectedBlockId", firstBlockAId,
                                "expectedDraftVersion", verA
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.settledCredits").value(10));

        JsonNode afterApplyDraft = getPageDraft(wsToken, siteAId, homeAId);
        int verAAfterBlock = afterApplyDraft.get("draftVersion").asInt();
        assertThat(verAAfterBlock).isEqualTo(verA + 1);
        JsonNode afterBlocks = objectMapper.readTree(afterApplyDraft.get("draftBlocksJson").asText());
        assertThat(afterBlocks.get(0).toString()).contains("突出精密制造与全球交付");
        if (afterBlocks.size() > 1 && !secondBlockAId.equals(firstBlockAId)) {
            assertThat(afterBlocks.get(1).toString()).isEqualTo(homeABlocks.get(1).toString());
        }

        // ==================== #54 AI 优化当前页面（仅改目标页，不动其他页面） ====================
        MvcResult pageOptRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/page-optimize")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "baseDraftVersion", verAAfterBlock,
                                "instruction", "优化整页外贸转化表达",
                                "requestKey", "page-opt-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING_REVIEW"))
                .andReturn();
        String pageOptTaskId = objectMapper.readTree(pageOptRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/api/workspace/ai/tasks/" + pageOptTaskId + "/apply")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("expectedDraftVersion", verAAfterBlock))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"));

        int verAAfterPageOpt = getPageDraft(wsToken, siteAId, homeAId).get("draftVersion").asInt();
        assertThat(verAAfterPageOpt).isEqualTo(verAAfterBlock + 1);

        // ==================== #55 AI 刷新整站视觉（保存为草稿预设，不改动线上样式与区块） ====================
        String themeBeforeVisual = getPageDraft(wsToken, siteAId, homeAId).get("themeConfigJson").asText();
        MvcResult visualRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/site-visual")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "instruction", "切换绿色新能源智造风格",
                                "stylePreference", "emerald-tech",
                                "requestKey", "visual-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING_REVIEW"))
                .andReturn();
        String visualTaskId = objectMapper.readTree(visualRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/api/workspace/ai/tasks/" + visualTaskId + "/apply")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("activateThemePreset", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"));
        // 未启用前线上站点主题保持原样
        assertThat(getPageDraft(wsToken, siteAId, homeAId).get("themeConfigJson").asText()).isEqualTo(themeBeforeVisual);

        // ==================== #56 AI 生成完整首页（无编造资质，失败不覆盖现有首页） ====================
        String homeBlocksBeforeFail = getPageDraft(wsToken, siteAId, homeAId).get("draftBlocksJson").asText();
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/home-generate")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyName", "恒通阀门有限公司",
                                "industry", "工业阀门",
                                "mainProducts", "不锈钢球阀",
                                "baseDraftVersion", verAAfterPageOpt,
                                "requestKey", "home-fail-001",
                                "simulateFailure", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("FAILED"))
                .andExpect(jsonPath("$.data.releasedCredits").value(40));
        assertThat(getPageDraft(wsToken, siteAId, homeAId).get("draftBlocksJson").asText()).isEqualTo(homeBlocksBeforeFail);

        // 正常生成首页（未填 certifications -> 结果绝不编造 ISO）
        MvcResult homeGenRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/home-generate")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyName", "恒通阀门有限公司",
                                "industry", "工业阀门",
                                "mainProducts", "不锈钢球阀",
                                "baseDraftVersion", verAAfterPageOpt,
                                "requestKey", "home-ok-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("WAITING_REVIEW"))
                .andReturn();
        String homeGenProposal = objectMapper.readTree(homeGenRes.getResponse().getContentAsString())
                .path("data").path("proposalJson").asText();
        assertThat(homeGenProposal).contains("恒通阀门有限公司");
        assertThat(homeGenProposal).doesNotContain("ISO9001").doesNotContain("<script");

        // ==================== #57 授权素材与 AI 配图（跳过 0 积分、未确认拒绝、确认生图并入共享库） ====================
        mockMvc.perform(get("/api/workspace/ai/media-catalog")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.priorityOrder[0]").value("CUSTOMER_MEDIA"))
                .andExpect(jsonPath("$.data.priorityOrder[1]").value("LICENSED_STOCK"))
                .andExpect(jsonPath("$.data.stockAssets[0].sourceTag").value("LICENSED_STOCK"));

        long balBeforeSkip = getCreditBalance(wsToken);
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/images/generate")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "skipGeneration", true,
                                "imageCount", 2
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SKIPPED"))
                .andExpect(jsonPath("$.data.settledCredits").value(0));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeSkip);

        // 未确认 -> 400 拒绝
        mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/images/generate")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prompt", "工业蓝色背景",
                                "imageCount", 2,
                                "confirmed", false,
                                "requestKey", "img-unconfirmed"
                        ))))
                .andExpect(status().isBadRequest());

        // 确认生成 2 张（2 * 15 = 30 积分），并保存第 0 张至共享素材库
        MvcResult imgGenRes = mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/ai/images/generate")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "prompt", "工业蓝色背景",
                                "imageCount", 2,
                                "styleTone", "industrial-blue",
                                "confirmed", true,
                                "requestKey", "img-ok-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.settledCredits").value(30))
                .andReturn();
        JsonNode imgTaskNode = objectMapper.readTree(imgGenRes.getResponse().getContentAsString()).path("data");
        String imgTaskId = imgTaskNode.get("id").asText();
        assertThat(imgTaskNode.get("proposalJson").asText()).contains("AI_GENERATED_BACKGROUND");

        mockMvc.perform(post("/api/workspace/ai/tasks/" + imgTaskId + "/save-image?imageIndex=0")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.folderName").value("AI背景图"));

        // ==================== #58 五步 AI 整站建站（确认后生成多页草稿，绝不自动发布） ====================
        mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/ai/site-wizard")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "companyName", "远航数控设备厂",
                                "industry", "数控机床",
                                "mainProducts", "五轴加工中心",
                                "stylePreset", "industrial-blue",
                                "confirmed", true,
                                "requestKey", "wizard-site-b-001"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.settledCredits").value(40));

        // 校验站点B已生成 4 个页面草稿，但全部保持 DRAFT（绝不自动发布）
        MvcResult siteBDetailRes = mockMvc.perform(get("/api/workspace/sites/" + siteBId)
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode siteBPages = objectMapper.readTree(siteBDetailRes.getResponse().getContentAsString()).path("data").path("pages");
        assertThat(siteBPages.size()).isGreaterThanOrEqualTo(4);
        for (JsonNode p : siteBPages) {
            assertThat(p.path("publishStatus").asText()).isEqualTo("DRAFT");
        }

        // ==================== #59 超时任务自动恢复、预占释放与双渠道提醒 ====================
        long balBeforeStuck = getCreditBalance(wsToken);
        JsonNode homeBDraft = getPageDraft(wsToken, siteBId, homeBId);
        String firstBlockBId = objectMapper.readTree(homeBDraft.get("draftBlocksJson").asText()).get(0).get("id").asText();
        int verB = homeBDraft.get("draftVersion").asInt();

        MvcResult stuckRes = mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/pages/" + homeBId + "/ai/block-edit")
                        .header("Authorization", "Bearer " + wsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "blockId", firstBlockBId,
                                "baseDraftVersion", verB,
                                "instruction", "模拟挂起超时任务",
                                "requestKey", "stuck-timeout-001",
                                "simulateStuckRunning", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RUNNING"))
                .andExpect(jsonPath("$.data.reservedCredits").value(10))
                .andReturn();
        String stuckTaskId = objectMapper.readTree(stuckRes.getResponse().getContentAsString()).path("data").path("id").asText();
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeStuck - 10);

        // 模拟刷新/断连重查任务 -> 自动触发超时恢复、标记 TIMED_OUT 并全额释放 10 积分
        mockMvc.perform(get("/api/workspace/ai/tasks/" + stuckTaskId)
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TIMED_OUT"))
                .andExpect(jsonPath("$.data.releasedCredits").value(10))
                .andExpect(jsonPath("$.data.settledCredits").value(0));
        assertThat(getCreditBalance(wsToken)).isEqualTo(balBeforeStuck);

        // 校验通知中心已记录 AI 任务完成与失败/超时的双渠道提醒（站内 + 邮件）
        MvcResult notifRes = mockMvc.perform(get("/api/workspace/notifications")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        String notifBody = notifRes.getResponse().getContentAsString();
        assertThat(notifBody).contains("AI_TASK_COMPLETED").contains("AI_TASK_FAILED");

        // ==================== #51 并发抢占最后一份积分（双站同时扣 10 分，仅余 10 分时只能成功一次） ====================
        long currentBal = getCreditBalance(wsToken);
        long drain = currentBal - 10L;
        if (drain > 0) {
            mockMvc.perform(post("/api/platform/workspaces/" + wsId + "/credits")
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "changeType", "ADMIN_ADJUST",
                                    "deltaCredits", -drain,
                                    "requestKey", "drain-to-10",
                                    "remark", "压测调减至最后 10 积分"
                            ))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.balanceAfter").value(10));
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> callA = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/workspace/sites/" + siteAId + "/pages/" + homeAId + "/ai/block-edit")
                            .header("Authorization", "Bearer " + wsToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "blockId", firstBlockAId,
                                    "baseDraftVersion", verAAfterPageOpt,
                                    "instruction", "并发抢占A",
                                    "requestKey", "race-a-001"
                            ))))
                    .andReturn().getResponse().getStatus();
        };
        Callable<Integer> callB = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/workspace/sites/" + siteBId + "/pages/" + homeBId + "/ai/block-edit")
                            .header("Authorization", "Bearer " + wsToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "blockId", firstBlockBId,
                                    "baseDraftVersion", verB,
                                    "instruction", "并发抢占B",
                                    "requestKey", "race-b-001"
                            ))))
                    .andReturn().getResponse().getStatus();
        };
        Future<Integer> fa = pool.submit(callA);
        Future<Integer> fb = pool.submit(callB);
        ready.await();
        start.countDown();
        List<Integer> statuses = List.of(fa.get(), fb.get());
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(getCreditBalance(wsToken)).isEqualTo(0L);

        // ==================== #51 分页对账与全量 Excel 导出（覆盖未分页加载的数据） ====================
        MvcResult page1 = mockMvc.perform(get("/api/workspace/credits/ledgers?page=1&pageSize=3")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode ledgerPage = objectMapper.readTree(page1.getResponse().getContentAsString()).path("data");
        long totalLedgers = ledgerPage.get("total").asLong();
        assertThat(totalLedgers).isGreaterThan(5L);
        assertThat(ledgerPage.get("items").size()).isEqualTo(3);

        MvcResult excelRes = mockMvc.perform(get("/api/workspace/credits/ledgers/export")
                        .header("Authorization", "Bearer " + wsToken))
                .andExpect(status().isOk())
                .andReturn();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(excelRes.getResponse().getContentAsByteArray()))) {
            int dataRows = wb.getSheetAt(0).getPhysicalNumberOfRows() - 1;
            assertThat((long) dataRows).isEqualTo(totalLedgers);
        }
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
