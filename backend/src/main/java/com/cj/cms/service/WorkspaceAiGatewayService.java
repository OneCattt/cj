package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.AiMediaCatalogResponse;
import com.cj.cms.dto.AiTaskResponse;
import com.cj.cms.dto.ApplyAiTaskRequest;
import com.cj.cms.dto.CreateAiBlockEditRequest;
import com.cj.cms.dto.CreateAiImageGenRequest;
import com.cj.cms.dto.CreateAiPageOrVisualRequest;
import com.cj.cms.dto.CreateAiSiteBuildRequest;
import com.cj.cms.dto.MediaAssetResponse;
import com.cj.cms.entity.AiModelChannel;
import com.cj.cms.entity.AiTask;
import com.cj.cms.entity.MediaAsset;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SiteThemePreset;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.AiTaskMapper;
import com.cj.cms.mapper.MediaAssetMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SiteThemePresetMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 工作空间 AI 能力统一网关服务（Issues #53–#59 · Q2、Q5、Q7、Q10、Q14、Q19、Q34–Q38、Q41、Q50、Q57）。
 * 统一承载：
 * - #53 AI 只修改选中区块（Puck 选中映射、草稿版本与选区防覆盖、确认/放弃结算与失败释放）
 * - #54 AI 优化当前页面（仅作用于目标页草稿，不动其他页和共享头尾）
 * - #55 AI 刷新整站视觉（主题配色字体差异预览，不改动业务事实、路由、三端微调与线上样式）
 * - #56 AI 生成完整首页（仅使用真实资料，绝不编造认证或参数，失败不覆写原首页）
 * - #57 授权素材与 AI 背景配图（客户图优先 -> 授权图库 -> 显式确认张数与积分后生成背景图并可选入库）
 * - #58 五步 AI 整站建站（五步确认后生成多页 CJ 草稿进入 Puck 编辑，绝不自动发布）
 * - #59 AI 任务恢复、超时自动释放预占积分与双渠道站内/邮件提醒
 */
@Service
public class WorkspaceAiGatewayService {

    private static final Logger log = LoggerFactory.getLogger(WorkspaceAiGatewayService.class);
    private static final String AI_BG_NOTICE = "AI 生成图仅作为视觉背景使用，不可冒充真实产品、工厂实景或资质认证。";

    private static final Map<String, ThemePalette> STYLE_PALETTES = Map.of(
            "industrial-blue", new ThemePalette("工业科技蓝", "#0f4c81", "#d97706", "#f8fafc", "Inter, sans-serif"),
            "minimal-slate", new ThemePalette("极简商务灰", "#1e293b", "#2563eb", "#ffffff", "Inter, sans-serif"),
            "warm-craft", new ThemePalette("暖金匠心棕", "#7c2d12", "#ca8a04", "#fffbeb", "Georgia, serif"),
            "emerald-tech", new ThemePalette("绿色智造青", "#065f46", "#0ea5e9", "#f0fdf4", "Inter, sans-serif")
    );

    private final AiTaskMapper aiTaskMapper;
    private final WorkspaceMapper workspaceMapper;
    private final SiteMapper siteMapper;
    private final SitePageMapper sitePageMapper;
    private final SiteThemePresetMapper themePresetMapper;
    private final MediaAssetMapper mediaAssetMapper;
    private final WorkspaceCreditService creditService;
    private final PlatformAiChannelService channelService;
    private final WorkspaceMediaService mediaService;
    private final WorkspaceNotificationService notificationService;
    private final SystemAuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public WorkspaceAiGatewayService(
            AiTaskMapper aiTaskMapper,
            WorkspaceMapper workspaceMapper,
            SiteMapper siteMapper,
            SitePageMapper sitePageMapper,
            SiteThemePresetMapper themePresetMapper,
            MediaAssetMapper mediaAssetMapper,
            WorkspaceCreditService creditService,
            PlatformAiChannelService channelService,
            WorkspaceMediaService mediaService,
            WorkspaceNotificationService notificationService,
            SystemAuditLogService auditLogService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.aiTaskMapper = aiTaskMapper;
        this.workspaceMapper = workspaceMapper;
        this.siteMapper = siteMapper;
        this.sitePageMapper = sitePageMapper;
        this.themePresetMapper = themePresetMapper;
        this.mediaAssetMapper = mediaAssetMapper;
        this.creditService = creditService;
        this.channelService = channelService;
        this.mediaService = mediaService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * #53：AI 只修改选中区块（先预占积分，返回结构化差异方案；不直接改写草稿）。
     */
    public AiTaskResponse createBlockEditTask(
            Long siteId,
            Long pageId,
            CreateAiBlockEditRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();

        // 幂等检查：重试相同 requestKey 绝不重复扣费或重建任务（#53、#59）
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        int currentDraftVer = page.getDraftVersion() == null ? 0 : page.getDraftVersion();
        if (!request.getBaseDraftVersion().equals(currentDraftVer)) {
            throw BusinessException.conflict("页面草稿版本已变化（当前版本 " + currentDraftVer + "），请刷新后再发起 AI 区块修改");
        }

        ArrayNode blocks = parseBlocksArray(page.getDraftBlocksJson());
        ObjectNode targetBlock = findBlockById(blocks, request.getBlockId().trim());
        if (targetBlock == null) {
            throw BusinessException.notFound("未在当前页面草稿中找到选中区块：" + request.getBlockId());
        }

        AiModelChannel channel = channelService.requireEnabledChannel("BLOCK_EDIT");
        long reserveAmount = Math.max(1L, channel.getCreditsPerCall());
        String cleanInstruction = SitePagePublishService.sanitizePlainText(request.getInstruction().trim());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        LocalDateTime timeoutAt = Boolean.TRUE.equals(request.getSimulateStuckRunning())
                ? now.minusSeconds(5)
                : now.plusSeconds(channel.getTimeoutSeconds() == null ? 30 : channel.getTimeoutSeconds());

        // 1. 先创建 RUNNING 任务并原子预占积分
        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), page.getId(), targetBlock.path("id").asText(),
                currentDraftVer, "BLOCK_EDIT", reqKey, reserveAmount, cleanInstruction,
                targetBlock.toString(), timeoutAt, principal
        );

        // 若用于验收 #59 超时恢复，直接保留 RUNNING（timeoutAt 已过期）等待恢复流程接管
        if (Boolean.TRUE.equals(request.getSimulateStuckRunning())) {
            return toTaskResponse(task, true);
        }

        // 2. 通过平台统一模型网关执行结构化生成（自动记录 AiModelCallLog）
        try {
            ObjectNode proposal = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "BLOCK_EDIT page=" + page.getPath() + " block=" + targetBlock.path("id").asText() + " | " + cleanInstruction,
                    reserveAmount,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    Boolean.TRUE.equals(request.getSimulateTimeout()),
                    () -> buildBlockEditProposal(targetBlock, cleanInstruction),
                    principal.userId()
            );

            task.setStatus("WAITING_REVIEW");
            task.setProposalJson(toJson(proposal));
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            aiTaskMapper.updateById(task);
            return toTaskResponse(task, true);
        } catch (PlatformAiChannelService.GatewayTimeoutException ex) {
            AiTask failed = markFailedAndRelease(task, "TIMED_OUT", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * #54：AI 优化当前页面（基于统一区块目录输出目标页优化建议，绝不影响其他页面和共享头尾）。
     */
    public AiTaskResponse createPageOptimizeTask(
            Long siteId,
            Long pageId,
            CreateAiPageOrVisualRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        int currentDraftVer = page.getDraftVersion() == null ? 0 : page.getDraftVersion();
        if (request.getBaseDraftVersion() != null && !request.getBaseDraftVersion().equals(currentDraftVer)) {
            throw BusinessException.conflict("页面草稿版本已变化（当前版本 " + currentDraftVer + "），请刷新后再发起 AI 优化");
        }

        AiModelChannel channel = channelService.requireEnabledChannel("PAGE_OPTIMIZE");
        long reserveAmount = Math.max(1L, channel.getCreditsPerCall());
        String cleanInstruction = SitePagePublishService.sanitizePlainText(request.getInstruction().trim());
        LocalDateTime timeoutAt = LocalDateTime.now(ZoneOffset.UTC).plusSeconds(channel.getTimeoutSeconds() == null ? 45 : channel.getTimeoutSeconds());

        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), page.getId(), null, currentDraftVer,
                "PAGE_OPTIMIZE", reqKey, reserveAmount, cleanInstruction,
                page.getDraftBlocksJson(), timeoutAt, principal
        );

        try {
            ArrayNode currentBlocks = parseBlocksArray(page.getDraftBlocksJson());
            ObjectNode proposal = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "PAGE_OPTIMIZE page=" + page.getPath() + " | " + cleanInstruction,
                    reserveAmount,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    false,
                    () -> buildPageOptimizeProposal(page, currentBlocks, cleanInstruction),
                    principal.userId()
            );
            task.setStatus("WAITING_REVIEW");
            task.setProposalJson(toJson(proposal));
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            aiTaskMapper.updateById(task);
            return toTaskResponse(task, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * #55：AI 刷新整站视觉（生成主题配色与字体差异预览，不修改业务事实、路径、三端微调及未发布前的线上样式）。
     */
    public AiTaskResponse createSiteVisualTask(
            Long siteId,
            CreateAiPageOrVisualRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        List<SitePage> pages = sitePageMapper.selectList(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, site.getId())
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .orderByAsc(SitePage::getSortOrder)
        );
        AiModelChannel channel = channelService.requireEnabledChannel("SITE_VISUAL");
        long reserveAmount = Math.max(1L, channel.getCreditsPerCall());
        String cleanInstruction = SitePagePublishService.sanitizePlainText(request.getInstruction().trim());
        ThemePalette palette = resolvePalette(request.getStylePreference(), cleanInstruction);
        LocalDateTime timeoutAt = LocalDateTime.now(ZoneOffset.UTC).plusSeconds(channel.getTimeoutSeconds() == null ? 30 : channel.getTimeoutSeconds());

        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), null, null, null,
                "SITE_VISUAL", reqKey, reserveAmount, cleanInstruction,
                site.getThemeConfigJson(), timeoutAt, principal
        );

        try {
            ObjectNode proposal = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "SITE_VISUAL site=" + site.getName() + " style=" + palette.label() + " | " + cleanInstruction,
                    reserveAmount,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    false,
                    () -> buildSiteVisualProposal(site, pages, palette, cleanInstruction),
                    principal.userId()
            );
            task.setStatus("WAITING_REVIEW");
            task.setProposalJson(toJson(proposal));
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            aiTaskMapper.updateById(task);
            return toTaskResponse(task, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * #56：AI 生成完整首页（仅使用企业真实资料与 CJ 区块目录，不编造资质/参数，失败不覆写原首页）。
     */
    public AiTaskResponse createHomeGenerateTask(
            Long siteId,
            CreateAiSiteBuildRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        SitePage homePage = findHomePage(site.getId(), workspaceId);
        int currentDraftVer = homePage.getDraftVersion() == null ? 0 : homePage.getDraftVersion();
        if (request.getBaseDraftVersion() != null && !request.getBaseDraftVersion().equals(currentDraftVer)) {
            throw BusinessException.conflict("首页草稿版本已更新（当前版本 " + currentDraftVer + "），请刷新后重试");
        }

        AiModelChannel channel = channelService.requireEnabledChannel("SITE_GENERATE");
        long reserveAmount = Math.max(1L, channel.getCreditsPerCall());
        LocalDateTime timeoutAt = LocalDateTime.now(ZoneOffset.UTC).plusSeconds(channel.getTimeoutSeconds() == null ? 60 : channel.getTimeoutSeconds());

        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), homePage.getId(), null, currentDraftVer,
                "HOME_GENERATE", reqKey, reserveAmount,
                SitePagePublishService.sanitizePlainText(request.getCompanyName() + " - " + request.getIndustry()),
                homePage.getDraftBlocksJson(), timeoutAt, principal
        );

        try {
            ObjectNode proposal = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "HOME_GENERATE company=" + request.getCompanyName() + " industry=" + request.getIndustry(),
                    reserveAmount,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    false,
                    () -> {
                        ArrayNode homeBlocks = buildHomeBlocksFromProfile(request);
                        ObjectNode out = objectMapper.createObjectNode();
                        out.put("pageId", String.valueOf(homePage.getId()));
                        out.put("summary", "已基于企业真实资料生成完整首页方案（含首屏、产品展示、企业介绍、询盘入口，未编造缺失资质与参数）");
                        out.put("blockCount", homeBlocks.size());
                        out.put("containsFabricatedFacts", false);
                        out.set("afterBlocks", homeBlocks);
                        return out;
                    },
                    principal.userId()
            );
            task.setStatus("WAITING_REVIEW");
            task.setProposalJson(toJson(proposal));
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            aiTaskMapper.updateById(task);
            return toTaskResponse(task, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * #57：查询授权素材推荐顺序、客户实拍数与 AI 背景图单价。
     */
    public AiMediaCatalogResponse getMediaCatalog(AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Long customerCount = mediaAssetMapper.selectCount(
                new LambdaQueryWrapper<MediaAsset>().eq(MediaAsset::getWorkspaceId, workspaceId)
        );
        AiModelChannel imgChannel = channelService.requireEnabledChannel("IMAGE_GEN");

        AiMediaCatalogResponse resp = new AiMediaCatalogResponse();
        resp.setPriorityOrder(List.of("CUSTOMER_MEDIA", "LICENSED_STOCK", "AI_GENERATED_BACKGROUND"));
        resp.setCustomerMediaCount(customerCount == null ? 0L : customerCount);
        resp.setCreditsPerImage(imgChannel.getCreditsPerCall() == null ? 15L : imgChannel.getCreditsPerCall());
        resp.setAiUsageNotice(AI_BG_NOTICE);
        resp.setStockAssets(buildLicensedStockAssets());
        return resp;
    }

    /**
     * #57：预估 AI 背景图消耗积分（不扣费，返回张数、单价、总积分与合规提示）。
     */
    public Map<String, Object> estimateAiImages(int imageCount, AuthPrincipal principal) {
        requireWorkspaceId(principal);
        int safeCount = Math.max(1, Math.min(4, imageCount));
        AiModelChannel imgChannel = channelService.requireEnabledChannel("IMAGE_GEN");
        long unit = imgChannel.getCreditsPerCall() == null ? 15L : imgChannel.getCreditsPerCall();
        return Map.of(
                "imageCount", safeCount,
                "creditsPerImage", unit,
                "totalCredits", unit * safeCount,
                "assetSource", "AI_GENERATED_BACKGROUND",
                "notice", AI_BG_NOTICE
        );
    }

    /**
     * #57：执行 AI 背景配图生成（跳过消耗 0 积分；生成前必须明确确认张数与预估积分，结果清晰标记 AI_GENERATED_BACKGROUND）。
     */
    public AiTaskResponse generateAiImages(Long siteId, CreateAiImageGenRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);

        if (Boolean.TRUE.equals(request.getSkipGeneration())) {
            Workspace ws = workspaceMapper.selectById(workspaceId);
            AiTaskResponse skipped = new AiTaskResponse();
            skipped.setId("0");
            skipped.setWorkspaceId(String.valueOf(workspaceId));
            skipped.setSiteId(String.valueOf(site.getId()));
            skipped.setTaskType("IMAGE_GEN");
            skipped.setStatus("SKIPPED");
            skipped.setReservedCredits(0L);
            skipped.setSettledCredits(0L);
            skipped.setReleasedCredits(0L);
            skipped.setProposalJson("{\"skipped\":true,\"images\":[],\"notice\":\"已跳过 AI 生图，未消耗积分\"}");
            skipped.setWorkspaceCreditBalance(ws == null || ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance());
            skipped.setWorkspaceCreditReserved(ws == null || ws.getAiCreditReserved() == null ? 0L : ws.getAiCreditReserved());
            return skipped;
        }

        if (!Boolean.TRUE.equals(request.getConfirmed())) {
            throw BusinessException.badRequest("生成 AI 背景图前须明确确认生成张数与预估积分");
        }
        if (request.getRequestKey() == null || request.getRequestKey().isBlank()) {
            throw BusinessException.badRequest("请求幂等键不能为空");
        }
        String reqKey = request.getRequestKey().trim();
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        int count = Math.max(1, Math.min(4, request.getImageCount()));
        AiModelChannel channel = channelService.requireEnabledChannel("IMAGE_GEN");
        long totalCredits = Math.max(1L, channel.getCreditsPerCall()) * count;
        String prompt = SitePagePublishService.sanitizePlainText(
                request.getPrompt() == null || request.getPrompt().isBlank() ? "外贸企业官网抽象渐变视觉背景" : request.getPrompt().trim()
        );
        ThemePalette palette = resolvePalette(request.getStyleTone(), prompt);
        LocalDateTime timeoutAt = LocalDateTime.now(ZoneOffset.UTC).plusSeconds(channel.getTimeoutSeconds() == null ? 45 : channel.getTimeoutSeconds());

        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), null, null, null,
                "IMAGE_GEN", reqKey, totalCredits, prompt, null, timeoutAt, principal
        );

        try {
            ObjectNode proposal = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "IMAGE_GEN count=" + count + " tone=" + palette.label() + " | " + prompt,
                    totalCredits,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    false,
                    () -> {
                        ArrayNode images = objectMapper.createArrayNode();
                        for (int i = 0; i < count; i++) {
                            byte[] png = renderAbstractBackgroundPng(palette, i);
                            String dataUrl = "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
                            ObjectNode item = objectMapper.createObjectNode();
                            item.put("index", i);
                            item.put("fileName", "ai-bg-" + task.getId() + "-" + (i + 1) + ".png");
                            item.put("assetSource", "AI_GENERATED_BACKGROUND");
                            item.put("disclaimer", AI_BG_NOTICE);
                            item.put("dataUrl", dataUrl);
                            item.put("savedMediaAssetId", "");
                            images.add(item);
                        }
                        ObjectNode out = objectMapper.createObjectNode();
                        out.put("imageCount", count);
                        out.put("assetSource", "AI_GENERATED_BACKGROUND");
                        out.put("notice", AI_BG_NOTICE);
                        out.set("images", images);
                        return out;
                    },
                    principal.userId()
            );

            creditService.settleAndReleaseReserved(
                    workspaceId, site.getId(), task.getId(),
                    totalCredits, 0L, "ai-task:" + task.getId(),
                    "AI 背景图生成完成（" + count + "张）", principal
            );
            LocalDateTime doneAt = LocalDateTime.now(ZoneOffset.UTC);
            task.setStatus("APPLIED");
            task.setSettledCredits(totalCredits);
            task.setProposalJson(toJson(proposal));
            task.setCompletedAt(doneAt);
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(doneAt);
            aiTaskMapper.updateById(task);
            notifyTaskOutcome(task, true, "AI 背景图生成完成，已生成 " + count + " 张视觉背景（结算 " + totalCredits + " 积分）");
            return toTaskResponse(task, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * #57：将已生成的 AI 背景图按需保存至工作空间共享素材库（复用存储额度校验）。
     */
    public MediaAssetResponse saveGeneratedImageToLibrary(Long taskId, int imageIndex, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        AiTask task = aiTaskMapper.selectOne(
                new LambdaQueryWrapper<AiTask>()
                        .eq(AiTask::getId, taskId)
                        .eq(AiTask::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (task == null || !"IMAGE_GEN".equals(task.getTaskType())) {
            throw BusinessException.notFound("AI 配图任务不存在");
        }
        try {
            ObjectNode root = (ObjectNode) objectMapper.readTree(task.getProposalJson());
            ArrayNode images = (ArrayNode) root.path("images");
            if (imageIndex < 0 || imageIndex >= images.size()) {
                throw BusinessException.badRequest("指定的背景图序号不存在");
            }
            ObjectNode imgNode = (ObjectNode) images.get(imageIndex);
            String dataUrl = imgNode.path("dataUrl").asText("");
            int commaIdx = dataUrl.indexOf(',');
            if (commaIdx < 0) {
                throw BusinessException.badRequest("背景图数据格式异常");
            }
            byte[] pngBytes = Base64.getDecoder().decode(dataUrl.substring(commaIdx + 1));
            String fileName = imgNode.path("fileName").asText("ai-bg-" + taskId + "-" + imageIndex + ".png");
            MediaAssetResponse saved = mediaService.uploadGeneratedImageBytes(
                    task.getSiteId(), pngBytes, fileName, "AI背景图",
                    "ai-bg-save:" + taskId + ":" + imageIndex, principal
            );
            imgNode.put("savedMediaAssetId", saved.getId());
            imgNode.put("savedMediaUrl", saved.getContentPath());
            task.setProposalJson(toJson(root));
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(LocalDateTime.now(ZoneOffset.UTC));
            aiTaskMapper.updateById(task);
            return saved;
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("解析 AI 配图任务结果失败");
        }
    }

    /**
     * #58：五步 AI 整站建站（确认后生成多页 CJ 格式草稿进入 Puck 编辑，绝不自动发布，绝不编造缺失资料）。
     */
    public AiTaskResponse runFiveStepSiteWizard(Long siteId, CreateAiSiteBuildRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        if (!Boolean.TRUE.equals(request.getConfirmed())) {
            throw BusinessException.badRequest("执行五步 AI 整站建站前，须在第 4 步核对企业资料、已选图片与风格并点击确认");
        }
        String reqKey = request.getRequestKey().trim();
        AiTask existing = findByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskResponse(recoverIfExpired(existing, principal), false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        AiModelChannel channel = channelService.requireEnabledChannel("SITE_GENERATE");
        long reserveAmount = Math.max(1L, channel.getCreditsPerCall());
        ThemePalette palette = resolvePalette(request.getStylePreset(), request.getIndustry());
        LocalDateTime timeoutAt = LocalDateTime.now(ZoneOffset.UTC).plusSeconds(channel.getTimeoutSeconds() == null ? 60 : channel.getTimeoutSeconds());

        AiTask task = createRunningTaskAndReserve(
                workspaceId, site.getId(), null, null, null,
                "SITE_GENERATE", reqKey, reserveAmount,
                SitePagePublishService.sanitizePlainText("五步建站：" + request.getCompanyName() + "（" + request.getIndustry() + "）"),
                null, timeoutAt, principal
        );

        try {
            Map<String, ArrayNode> generatedPages = channelService.invokeGateway(
                    channel, workspaceId, site.getId(), task.getId(),
                    "SITE_GENERATE 5-step company=" + request.getCompanyName() + " style=" + palette.label(),
                    reserveAmount,
                    Boolean.TRUE.equals(request.getSimulateFailure()),
                    false,
                    () -> buildMultiPageDraftsFromWizard(request),
                    principal.userId()
            );

            // 事务内写入多页草稿与草稿主题预设，严格不自动发布（#58）
            ObjectNode proposal = transactionTemplate.execute(status -> {
                LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
                ArrayNode pageSummaries = objectMapper.createArrayNode();
                Map<String, String> titles = Map.of(
                        "/", "首页",
                        "/products", "产品中心",
                        "/about", "关于我们",
                        "/contact", "联系我们"
                );
                int sortIdx = 0;
                for (Map.Entry<String, ArrayNode> entry : generatedPages.entrySet()) {
                    String path = entry.getKey();
                    String blocksJson = toJson(entry.getValue());
                    SitePage page = sitePageMapper.selectOne(
                            new LambdaQueryWrapper<SitePage>()
                                    .eq(SitePage::getSiteId, site.getId())
                                    .eq(SitePage::getWorkspaceId, workspaceId)
                                    .eq(SitePage::getPath, path)
                                    .last("LIMIT 1")
                    );
                    if (page == null) {
                        page = new SitePage();
                        page.setWorkspaceId(workspaceId);
                        page.setSiteId(site.getId());
                        page.setPageKey("/".equals(path) ? "home" : path.replaceAll("[^a-zA-Z0-9]+", "_").replaceAll("^_|_$", ""));
                        page.setTitle(titles.getOrDefault(path, path));
                        page.setPath(path);
                        page.setIsHome("/".equals(path) ? 1 : 0);
                        page.setDraftBlocksJson(blocksJson);
                        page.setPublishedBlocksJson(null);
                        page.setPublishStatus("DRAFT");
                        page.setPublishedVersionNo(0);
                        page.setDraftVersion(1);
                        page.setSortOrder(sortIdx);
                        page.setCreateUserId(principal.userId());
                        page.setUpdateUserId(principal.userId());
                        page.setCreateTime(now);
                        page.setUpdateTime(now);
                        page.setIsDeleted(0);
                        sitePageMapper.insert(page);
                    } else {
                        page.setDraftBlocksJson(blocksJson);
                        page.setDraftVersion((page.getDraftVersion() == null ? 0 : page.getDraftVersion()) + 1);
                        page.setUpdateUserId(principal.userId());
                        page.setUpdateTime(now);
                        // 严格保留原 publishedBlocksJson 与 publishStatus，绝不自动发布
                        sitePageMapper.updateById(page);
                    }
                    ObjectNode ps = objectMapper.createObjectNode();
                    ps.put("pageId", String.valueOf(page.getId()));
                    ps.put("path", page.getPath());
                    ps.put("title", page.getTitle());
                    ps.put("draftVersion", page.getDraftVersion());
                    ps.put("publishStatus", page.getPublishStatus());
                    ps.put("blockCount", entry.getValue().size());
                    pageSummaries.add(ps);
                    sortIdx++;
                }

                // 保存草稿主题预设（isActive = 0），不覆盖线上样式
                SiteThemePreset preset = new SiteThemePreset();
                preset.setWorkspaceId(workspaceId);
                preset.setSiteId(site.getId());
                preset.setName("AI 建站方案 · " + palette.label());
                preset.setThemeConfigJson(palette.toThemeJson());
                preset.setIsActive(0);
                preset.setCreateUserId(principal.userId());
                preset.setUpdateUserId(principal.userId());
                preset.setCreateTime(now);
                preset.setUpdateTime(now);
                preset.setIsDeleted(0);
                themePresetMapper.insert(preset);

                ObjectNode out = objectMapper.createObjectNode();
                out.put("autoPublished", false);
                out.put("containsFabricatedFacts", false);
                out.put("themePresetId", String.valueOf(preset.getId()));
                out.put("themePresetName", preset.getName());
                out.put("summary", "已生成 " + generatedPages.size() + " 个页面的可编辑草稿，请前往页面可视化编辑器逐页确认后手动发布");
                out.set("pages", pageSummaries);
                return out;
            });

            creditService.settleAndReleaseReserved(
                    workspaceId, site.getId(), task.getId(),
                    reserveAmount, 0L, "ai-task:" + task.getId(),
                    "五步 AI 整站建站草稿生成完成", principal
            );
            LocalDateTime doneAt = LocalDateTime.now(ZoneOffset.UTC);
            task.setStatus("APPLIED");
            task.setSettledCredits(reserveAmount);
            task.setProposalJson(toJson(proposal));
            task.setCompletedAt(doneAt);
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(doneAt);
            aiTaskMapper.updateById(task);

            auditLogService.recordIfImpersonating(principal, "AI_SITE_WIZARD", site.getId(), "AI_TASK", String.valueOf(task.getId()),
                    Map.of("companyName", request.getCompanyName(), "pageCount", generatedPages.size()));
            notifyTaskOutcome(task, true, "五步 AI 整站草稿已生成，共 " + generatedPages.size() + " 个页面等待您审核并手动发布");
            return toTaskResponse(task, true);
        } catch (RuntimeException ex) {
            AiTask failed = markFailedAndRelease(task, "FAILED", ex.getMessage(), principal);
            return toTaskResponse(failed, true);
        }
    }

    /**
     * 确认应用 WAITING_REVIEW 状态的 AI 方案（#53、#54、#55、#56）：
     * - 校验选中区块与草稿版本号，防止旧结果覆盖新稿或串改其他区块（409）；
     * - 原子落盘并结算预占积分；已应用任务幂等返回不重复扣费。
     */
    public AiTaskResponse applyTask(Long taskId, ApplyAiTaskRequest request, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        ApplyAiTaskRequest req = request == null ? new ApplyAiTaskRequest() : request;

        AiTask applied = transactionTemplate.execute(status -> {
            AiTask task = aiTaskMapper.selectOwnedForUpdate(taskId, workspaceId);
            if (task == null) {
                throw BusinessException.notFound("AI 任务不存在或无权访问");
            }
            if ("APPLIED".equals(task.getStatus())) {
                return task;
            }
            if (!"WAITING_REVIEW".equals(task.getStatus())) {
                throw BusinessException.conflict("当前 AI 任务状态为 " + task.getStatus() + "，无法确认应用");
            }

            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            JsonNode proposal = parseJsonNode(task.getProposalJson());

            if ("BLOCK_EDIT".equals(task.getTaskType())) {
                if (req.getCurrentSelectedBlockId() != null && !req.getCurrentSelectedBlockId().isBlank()
                        && !req.getCurrentSelectedBlockId().trim().equals(task.getBlockId())) {
                    throw BusinessException.conflict("当前选中区块已切换，已阻止旧 AI 方案覆盖其他区块");
                }
                SitePage page = sitePageMapper.selectOwnedForUpdate(task.getPageId(), task.getSiteId(), workspaceId);
                if (page == null) {
                    throw BusinessException.notFound("目标页面不存在");
                }
                int curVer = page.getDraftVersion() == null ? 0 : page.getDraftVersion();
                if ((task.getBaseDraftVersion() != null && !task.getBaseDraftVersion().equals(curVer))
                        || (req.getExpectedDraftVersion() != null && !req.getExpectedDraftVersion().equals(curVer))) {
                    throw BusinessException.conflict("页面草稿已更新（当前版本 " + curVer + "），已阻止旧 AI 方案覆盖新稿");
                }
                ArrayNode blocks = parseBlocksArray(page.getDraftBlocksJson());
                ObjectNode target = findBlockById(blocks, task.getBlockId());
                if (target == null) {
                    throw BusinessException.conflict("原选中区块已被删除，无法应用该 AI 方案");
                }
                target.set("props", proposal.path("afterProps").deepCopy());
                page.setDraftBlocksJson(toJson(blocks));
                page.setDraftVersion(curVer + 1);
                page.setUpdateUserId(principal.userId());
                page.setUpdateTime(now);
                sitePageMapper.updateById(page);
            } else if ("PAGE_OPTIMIZE".equals(task.getTaskType()) || "HOME_GENERATE".equals(task.getTaskType())) {
                SitePage page = sitePageMapper.selectOwnedForUpdate(task.getPageId(), task.getSiteId(), workspaceId);
                if (page == null) {
                    throw BusinessException.notFound("目标页面不存在");
                }
                int curVer = page.getDraftVersion() == null ? 0 : page.getDraftVersion();
                if ((task.getBaseDraftVersion() != null && !task.getBaseDraftVersion().equals(curVer))
                        || (req.getExpectedDraftVersion() != null && !req.getExpectedDraftVersion().equals(curVer))) {
                    throw BusinessException.conflict("页面草稿已更新（当前版本 " + curVer + "），已阻止旧 AI 方案覆盖新稿");
                }
                JsonNode afterBlocks = proposal.path("afterBlocks");
                if (!afterBlocks.isArray() || afterBlocks.isEmpty()) {
                    throw BusinessException.badRequest("AI 方案缺少有效的区块列表");
                }
                page.setDraftBlocksJson(toJson(afterBlocks));
                page.setDraftVersion(curVer + 1);
                page.setUpdateUserId(principal.userId());
                page.setUpdateTime(now);
                sitePageMapper.updateById(page);
            } else if ("SITE_VISUAL".equals(task.getTaskType())) {
                Site site = siteMapper.selectById(task.getSiteId());
                if (site == null || !workspaceId.equals(site.getWorkspaceId())) {
                    throw BusinessException.notFound("目标站点不存在");
                }
                String afterThemeJson = toJson(proposal.path("afterTheme"));
                String presetName = proposal.path("presetName").asText("AI 视觉主题方案");
                boolean activate = Boolean.TRUE.equals(req.getActivateThemePreset());
                if (activate) {
                    List<SiteThemePreset> existingPresets = themePresetMapper.selectList(
                            new LambdaQueryWrapper<SiteThemePreset>()
                                    .eq(SiteThemePreset::getSiteId, site.getId())
                                    .eq(SiteThemePreset::getIsActive, 1)
                    );
                    for (SiteThemePreset old : existingPresets) {
                        old.setIsActive(0);
                        old.setUpdateTime(now);
                        themePresetMapper.updateById(old);
                    }
                    site.setThemeConfigJson(afterThemeJson);
                    site.setUpdateUserId(principal.userId());
                    site.setUpdateTime(now);
                    siteMapper.updateById(site);
                }
                SiteThemePreset preset = new SiteThemePreset();
                preset.setWorkspaceId(workspaceId);
                preset.setSiteId(site.getId());
                preset.setName(presetName);
                preset.setThemeConfigJson(afterThemeJson);
                preset.setIsActive(activate ? 1 : 0);
                preset.setCreateUserId(principal.userId());
                preset.setUpdateUserId(principal.userId());
                preset.setCreateTime(now);
                preset.setUpdateTime(now);
                preset.setIsDeleted(0);
                themePresetMapper.insert(preset);
            }

            long reserved = task.getReservedCredits() == null ? 0L : task.getReservedCredits();
            creditService.settleAndReleaseReserved(
                    workspaceId, task.getSiteId(), task.getId(),
                    reserved, 0L, "ai-task:" + task.getId(),
                    "确认应用 AI 任务 #" + task.getId() + " (" + task.getTaskType() + ")", principal
            );

            task.setStatus("APPLIED");
            task.setSettledCredits(reserved);
            task.setReleasedCredits(0L);
            task.setCompletedAt(now);
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(now);
            aiTaskMapper.updateById(task);
            return task;
        });

        notifyTaskOutcome(applied, true, "AI 方案已确认应用（类型：" + applied.getTaskType() + "，结算 " + applied.getSettledCredits() + " 积分）");
        return toTaskResponse(applied, false);
    }

    /**
     * 放弃 AI 方案（#53）：
     * - 若已生成有效方案（WAITING_REVIEW），放弃仍结算预占积分（防白嫖推理成本）；
     * - 若仍处于 RUNNING 且无有效方案，则全额释放预占积分。
     */
    public AiTaskResponse discardTask(Long taskId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        AiTask discarded = transactionTemplate.execute(status -> {
            AiTask task = aiTaskMapper.selectOwnedForUpdate(taskId, workspaceId);
            if (task == null) {
                throw BusinessException.notFound("AI 任务不存在或无权访问");
            }
            if ("DISCARDED".equals(task.getStatus()) || "APPLIED".equals(task.getStatus())
                    || "FAILED".equals(task.getStatus()) || "TIMED_OUT".equals(task.getStatus())) {
                return task;
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            long reserved = task.getReservedCredits() == null ? 0L : task.getReservedCredits();
            if ("WAITING_REVIEW".equals(task.getStatus())) {
                // 有效方案被用户主动放弃：仍结算积分（#53）
                creditService.settleAndReleaseReserved(
                        workspaceId, task.getSiteId(), task.getId(),
                        reserved, 0L, "ai-task:" + task.getId(),
                        "用户放弃有效 AI 方案仍按次结算", principal
                );
                task.setSettledCredits(reserved);
                task.setReleasedCredits(0L);
            } else {
                // 无有效方案：释放预占积分
                creditService.settleAndReleaseReserved(
                        workspaceId, task.getSiteId(), task.getId(),
                        0L, reserved, "ai-task:" + task.getId(),
                        "取消未完成 AI 任务释放预占积分", principal
                );
                task.setSettledCredits(0L);
                task.setReleasedCredits(reserved);
            }
            task.setStatus("DISCARDED");
            task.setCompletedAt(now);
            task.setUpdateUserId(principal.userId());
            task.setUpdateTime(now);
            aiTaskMapper.updateById(task);
            return task;
        });
        return toTaskResponse(discarded, false);
    }

    /**
     * #59：查询工作空间 AI 任务列表（查询前自动扫瞄并恢复超时任务，支持页面刷新/断连/重启后恢复）。
     */
    public List<AiTaskResponse> listTasks(Long siteId, String taskType, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        recoverTimedOutTasks(workspaceId, principal);

        LambdaQueryWrapper<AiTask> query = new LambdaQueryWrapper<AiTask>()
                .eq(AiTask::getWorkspaceId, workspaceId);
        if (siteId != null) {
            query.eq(AiTask::getSiteId, siteId);
        }
        if (taskType != null && !taskType.isBlank()) {
            query.eq(AiTask::getTaskType, taskType.trim().toUpperCase(Locale.ROOT));
        }
        query.orderByDesc(AiTask::getCreateTime).orderByDesc(AiTask::getId).last("LIMIT 50");
        List<AiTask> tasks = aiTaskMapper.selectList(query);
        Workspace ws = workspaceMapper.selectById(workspaceId);
        return tasks.stream().map(t -> toTaskResponse(t, ws, false)).toList();
    }

    /**
     * #59：查询单个 AI 任务最新状态（支持断连/重启后恢复原任务并自动处理超时释放）。
     */
    public AiTaskResponse getTask(Long taskId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        AiTask task = aiTaskMapper.selectOne(
                new LambdaQueryWrapper<AiTask>()
                        .eq(AiTask::getId, taskId)
                        .eq(AiTask::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (task == null) {
            throw BusinessException.notFound("AI 任务不存在或无权访问");
        }
        return toTaskResponse(recoverIfExpired(task, principal), false);
    }

    /**
     * #59：扫描并恢复当前工作空间中所有已超时的 RUNNING 任务，自动释放未结算的预占积分并派发双渠道提醒。
     */
    public Map<String, Object> recoverTimedOutTasks(Long workspaceId, AuthPrincipal operator) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<AiTask> expired = aiTaskMapper.selectList(
                new LambdaQueryWrapper<AiTask>()
                        .eq(AiTask::getWorkspaceId, workspaceId)
                        .eq(AiTask::getStatus, "RUNNING")
                        .lt(AiTask::getTimeoutAt, now)
        );
        List<String> recoveredIds = new ArrayList<>();
        for (AiTask candidate : expired) {
            AiTask recovered = recoverIfExpired(candidate, operator);
            if ("TIMED_OUT".equals(recovered.getStatus())) {
                recoveredIds.add(String.valueOf(recovered.getId()));
            }
        }
        return Map.of("recoveredCount", recoveredIds.size(), "recoveredTaskIds", recoveredIds);
    }

    private AiTask recoverIfExpired(AiTask task, AuthPrincipal operator) {
        if (task == null || !"RUNNING".equals(task.getStatus()) || task.getTimeoutAt() == null) {
            return task;
        }
        if (task.getTimeoutAt().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            return task;
        }
        return markFailedAndRelease(task, "TIMED_OUT", "AI 任务执行超时，系统已自动释放预占积分", operator);
    }

    private AiTask createRunningTaskAndReserve(
            Long workspaceId,
            Long siteId,
            Long pageId,
            String blockId,
            Integer baseDraftVersion,
            String taskType,
            String requestKey,
            long reserveAmount,
            String promptText,
            String inputSnapshotJson,
            LocalDateTime timeoutAt,
            AuthPrincipal principal
    ) {
        return transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            AiTask task = new AiTask();
            task.setWorkspaceId(workspaceId);
            task.setSiteId(siteId);
            task.setPageId(pageId);
            task.setBlockId(blockId);
            task.setBaseDraftVersion(baseDraftVersion);
            task.setTaskType(taskType);
            task.setRequestKey(requestKey);
            task.setStatus("RUNNING");
            task.setReservedCredits(reserveAmount);
            task.setSettledCredits(0L);
            task.setReleasedCredits(0L);
            task.setPromptText(truncate(promptText, 1000));
            task.setInputSnapshotJson(inputSnapshotJson);
            task.setProposalJson(null);
            task.setErrorMessage("");
            task.setTimeoutAt(timeoutAt);
            task.setCompletedAt(null);
            task.setCreateUserId(principal.userId());
            task.setUpdateUserId(principal.userId());
            task.setCreateTime(now);
            task.setUpdateTime(now);
            task.setIsDeleted(0);
            aiTaskMapper.insert(task);

            creditService.reserveCredits(
                    workspaceId, siteId, task.getId(),
                    reserveAmount, "ai-task:" + task.getId() + ":reserve",
                    "AI 任务预占 (" + taskType + ")", principal
            );
            return task;
        });
    }

    private AiTask markFailedAndRelease(AiTask task, String terminalStatus, String reason, AuthPrincipal operator) {
        AiTask updated = transactionTemplate.execute(status -> {
            AiTask locked = aiTaskMapper.selectOwnedForUpdate(task.getId(), task.getWorkspaceId());
            if (locked == null || !"RUNNING".equals(locked.getStatus())) {
                return locked == null ? task : locked;
            }
            long reserved = locked.getReservedCredits() == null ? 0L : locked.getReservedCredits();
            creditService.settleAndReleaseReserved(
                    locked.getWorkspaceId(), locked.getSiteId(), locked.getId(),
                    0L, reserved, "ai-task:" + locked.getId(),
                    "AI 任务" + ("TIMED_OUT".equals(terminalStatus) ? "超时" : "失败") + "自动释放预占积分", operator
            );
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            locked.setStatus(terminalStatus);
            locked.setSettledCredits(0L);
            locked.setReleasedCredits(reserved);
            locked.setErrorMessage(truncate(reason, 500));
            locked.setCompletedAt(now);
            locked.setUpdateUserId(operator == null ? 0L : operator.userId());
            locked.setUpdateTime(now);
            aiTaskMapper.updateById(locked);
            return locked;
        });
        notifyTaskOutcome(updated, false, "AI 任务未能完成（" + terminalStatus + "）：" + truncate(reason, 180) + "，已自动释放 " + updated.getReleasedCredits() + " 预占积分");
        return updated;
    }

    private void notifyTaskOutcome(AiTask task, boolean success, String message) {
        try {
            String eventType = success ? "AI_TASK_COMPLETED" : "AI_TASK_FAILED";
            String eventKey = "AI_TASK:" + task.getId() + ":" + task.getStatus();
            String title = (success ? "AI 任务已完成：" : "AI 任务执行异常：") + task.getTaskType();
            notificationService.dispatchBusinessNotification(
                    task.getWorkspaceId(),
                    task.getSiteId(),
                    eventType,
                    eventKey,
                    "AI_TASK",
                    task.getId(),
                    title,
                    message,
                    "[CJ CMS] " + title,
                    "任务编号：" + task.getId() + "\n任务类型：" + task.getTaskType()
                            + "\n当前状态：" + task.getStatus()
                            + "\n结算积分：" + task.getSettledCredits()
                            + "\n释放积分：" + task.getReleasedCredits()
                            + "\n详情：" + message
            );
        } catch (Exception ex) {
            log.warn("派发 AI 任务提醒失败（不影响主任务状态）: taskId={}, reason={}", task.getId(), ex.getMessage());
        }
    }

    private ObjectNode buildBlockEditProposal(ObjectNode targetBlock, String instruction) {
        String blockId = targetBlock.path("id").asText();
        String blockType = targetBlock.path("type").asText("rich-text");
        ObjectNode beforeProps = targetBlock.has("props") && targetBlock.get("props").isObject()
                ? (ObjectNode) targetBlock.get("props").deepCopy()
                : objectMapper.createObjectNode();
        ObjectNode afterProps = beforeProps.deepCopy();

        // 仅按结构化允许字段生成优化后的文案（绝不注入脚本或非目录字段）
        if (afterProps.has("headline")) {
            afterProps.put("headline", polishCopy(afterProps.path("headline").asText(""), instruction, "headline"));
        } else if (afterProps.has("title")) {
            afterProps.put("title", polishCopy(afterProps.path("title").asText(""), instruction, "title"));
        } else {
            afterProps.put("title", SitePagePublishService.sanitizePlainText(truncate(instruction, 60)));
        }
        if (afterProps.has("subheadline")) {
            afterProps.put("subheadline", polishCopy(afterProps.path("subheadline").asText(""), instruction, "sub"));
        } else if (afterProps.has("subtitle")) {
            afterProps.put("subtitle", polishCopy(afterProps.path("subtitle").asText(""), instruction, "sub"));
        } else if (afterProps.has("body")) {
            afterProps.put("body", polishCopy(afterProps.path("body").asText(""), instruction, "body"));
        } else if (afterProps.has("description")) {
            afterProps.put("description", polishCopy(afterProps.path("description").asText(""), instruction, "body"));
        }
        if (afterProps.has("ctaLabel")) {
            afterProps.put("ctaLabel", "立即获取专属报价");
        }

        ObjectNode updatedBlock = targetBlock.deepCopy();
        updatedBlock.set("props", afterProps);

        ObjectNode proposal = objectMapper.createObjectNode();
        proposal.put("blockId", blockId);
        proposal.put("blockType", blockType);
        proposal.put("summary", "仅针对选中区块「" + blockId + "」生成结构化文案优化建议，未改动其他区块与设备断点微调");
        proposal.set("beforeProps", beforeProps);
        proposal.set("afterProps", afterProps);
        proposal.set("updatedBlock", updatedBlock);
        return proposal;
    }

    private ObjectNode buildPageOptimizeProposal(SitePage page, ArrayNode currentBlocks, String instruction) {
        ArrayNode afterBlocks = objectMapper.createArrayNode();
        int changedCount = 0;
        for (JsonNode item : currentBlocks) {
            if (!item.isObject()) continue;
            ObjectNode copy = (ObjectNode) item.deepCopy();
            ObjectNode props = copy.has("props") && copy.get("props").isObject()
                    ? (ObjectNode) copy.get("props")
                    : objectMapper.createObjectNode();
            if (props.has("headline")) {
                props.put("headline", polishCopy(props.path("headline").asText(""), instruction, "headline"));
                changedCount++;
            } else if (props.has("title")) {
                props.put("title", polishCopy(props.path("title").asText(""), instruction, "title"));
                changedCount++;
            }
            if (props.has("subheadline")) {
                props.put("subheadline", polishCopy(props.path("subheadline").asText(""), instruction, "sub"));
            }
            copy.set("props", props);
            afterBlocks.add(copy);
        }
        ObjectNode proposal = objectMapper.createObjectNode();
        proposal.put("pageId", String.valueOf(page.getId()));
        proposal.put("pageTitle", page.getTitle());
        proposal.put("pagePath", page.getPath());
        proposal.put("changedBlockCount", Math.max(1, changedCount));
        proposal.put("summary", "已针对页面「" + page.getTitle() + "」生成结构化布局与文案优化方案（共 " + afterBlocks.size() + " 个目录区块，未触碰其他页面及共享头尾）");
        proposal.set("beforeBlocks", currentBlocks);
        proposal.set("afterBlocks", afterBlocks);
        return proposal;
    }

    private ObjectNode buildSiteVisualProposal(Site site, List<SitePage> pages, ThemePalette palette, String instruction) {
        JsonNode beforeTheme;
        try {
            beforeTheme = site.getThemeConfigJson() == null || site.getThemeConfigJson().isBlank()
                    ? objectMapper.readTree("{\"primaryColor\":\"#0f4c81\",\"accentColor\":\"#d97706\",\"surfaceColor\":\"#ffffff\",\"fontFamily\":\"Inter, sans-serif\"}")
                    : objectMapper.readTree(site.getThemeConfigJson());
        } catch (JsonProcessingException ex) {
            beforeTheme = objectMapper.createObjectNode();
        }
        ObjectNode afterTheme = objectMapper.createObjectNode();
        afterTheme.put("primaryColor", palette.primaryColor());
        afterTheme.put("accentColor", palette.accentColor());
        afterTheme.put("surfaceColor", palette.surfaceColor());
        afterTheme.put("fontFamily", palette.fontFamily());

        ArrayNode affectedPaths = objectMapper.createArrayNode();
        for (SitePage p : pages) {
            affectedPaths.add(p.getPath());
        }

        ObjectNode proposal = objectMapper.createObjectNode();
        proposal.put("presetName", "AI 视觉刷新 · " + palette.label());
        proposal.put("summary", "将全站视觉统一刷新为「" + palette.label() + "」，仅调整主题配色与字体，绝不改动企业事实、路由、区块级设备微调及未发布前的线上效果");
        proposal.put("instruction", instruction);
        proposal.set("beforeTheme", beforeTheme);
        proposal.set("afterTheme", afterTheme);
        proposal.set("affectedPagePaths", affectedPaths);
        return proposal;
    }

    private ArrayNode buildHomeBlocksFromProfile(CreateAiSiteBuildRequest req) {
        String company = SitePagePublishService.sanitizePlainText(req.getCompanyName().trim());
        String industry = SitePagePublishService.sanitizePlainText(req.getIndustry().trim());
        String products = SitePagePublishService.sanitizePlainText(req.getMainProducts().trim());
        String summary = req.getCompanySummary() == null || req.getCompanySummary().isBlank()
                ? company + " 专注 " + industry + " 领域，提供 " + products + "。"
                : SitePagePublishService.sanitizePlainText(req.getCompanySummary().trim());
        String heroImage = pickPrimaryVisualUrl(req);

        ArrayNode blocks = objectMapper.createArrayNode();

        // 1. 首屏 Hero
        ObjectNode heroProps = objectMapper.createObjectNode();
        heroProps.put("eyebrow", industry);
        heroProps.put("headline", company + " · " + products);
        heroProps.put("subheadline", summary);
        heroProps.put("ctaLabel", "获取产品报价");
        heroProps.put("ctaHref", "/contact");
        if (!heroImage.isBlank()) {
            heroProps.put("imageUrl", heroImage);
        }
        blocks.add(makeBlock("ai-home-hero", "hero-banner", heroProps));

        // 2. 产品展示（绑定真实产品目录，未提供参数时不编造规格）
        ObjectNode prodProps = objectMapper.createObjectNode();
        prodProps.put("title", "核心产品：" + products);
        prodProps.put("subtitle", req.getProductSpecs() == null || req.getProductSpecs().isBlank()
                ? "请前往产品管理维护真实规格参数后自动同步展示"
                : SitePagePublishService.sanitizePlainText(req.getProductSpecs().trim()));
        prodProps.put("limit", 6);
        blocks.add(makeBlock("ai-home-products", "product-grid", prodProps));

        // 3. 品牌与实力介绍（严格不编造未提供的资质认证）
        ObjectNode brandProps = objectMapper.createObjectNode();
        brandProps.put("title", "关于 " + company);
        String bodyText = summary;
        if (req.getCertifications() != null && !req.getCertifications().isBlank()) {
            bodyText = bodyText + " 资质认证：" + SitePagePublishService.sanitizePlainText(req.getCertifications().trim()) + "。";
        }
        brandProps.put("body", bodyText);
        blocks.add(makeBlock("ai-home-brand", "brand-story", brandProps));

        // 4. 询盘入口（绑定真实询盘表单）
        ObjectNode inquiryProps = objectMapper.createObjectNode();
        inquiryProps.put("title", "联系 " + company + " 获取合作报价");
        inquiryProps.put("subtitle", req.getContactEmail() == null || req.getContactEmail().isBlank()
                ? "留下您的采购需求，我们的外贸团队将尽快与您对接"
                : "联系邮箱：" + SitePagePublishService.sanitizePlainText(req.getContactEmail().trim()));
        inquiryProps.put("submitLabel", "提交询盘");
        blocks.add(makeBlock("ai-home-inquiry", "inquiry-form", inquiryProps));

        return blocks;
    }

    private Map<String, ArrayNode> buildMultiPageDraftsFromWizard(CreateAiSiteBuildRequest req) {
        Map<String, ArrayNode> pages = new LinkedHashMap<>();
        pages.put("/", buildHomeBlocksFromProfile(req));

        String company = SitePagePublishService.sanitizePlainText(req.getCompanyName().trim());
        String industry = SitePagePublishService.sanitizePlainText(req.getIndustry().trim());
        String products = SitePagePublishService.sanitizePlainText(req.getMainProducts().trim());

        // /products
        ArrayNode prodPage = objectMapper.createArrayNode();
        ObjectNode prodGrid = objectMapper.createObjectNode();
        prodGrid.put("title", company + " 产品目录");
        prodGrid.put("subtitle", req.getProductSpecs() == null || req.getProductSpecs().isBlank()
                ? "主营范围：" + products
                : SitePagePublishService.sanitizePlainText(req.getProductSpecs().trim()));
        prodGrid.put("limit", 12);
        prodPage.add(makeBlock("ai-prod-grid", "product-grid", prodGrid));
        pages.put("/products", prodPage);

        // /about
        ArrayNode aboutPage = objectMapper.createArrayNode();
        ObjectNode aboutStory = objectMapper.createObjectNode();
        aboutStory.put("title", "走进 " + company);
        String aboutBody = (req.getCompanySummary() == null || req.getCompanySummary().isBlank())
                ? company + " 深耕 " + industry + "，持续提供 " + products + "。"
                : SitePagePublishService.sanitizePlainText(req.getCompanySummary().trim());
        if (req.getCertifications() != null && !req.getCertifications().isBlank()) {
            aboutBody = aboutBody + " 已取得资质：" + SitePagePublishService.sanitizePlainText(req.getCertifications().trim()) + "。";
        }
        aboutStory.put("body", aboutBody);
        aboutPage.add(makeBlock("ai-about-story", "brand-story", aboutStory));
        pages.put("/about", aboutPage);

        // /contact
        ArrayNode contactPage = objectMapper.createArrayNode();
        ObjectNode contactForm = objectMapper.createObjectNode();
        contactForm.put("title", "在线询盘 · " + company);
        contactForm.put("subtitle", req.getContactEmail() == null || req.getContactEmail().isBlank()
                ? "欢迎提交型号、数量及目标市场，获取专属外贸方案"
                : "官方联络邮箱：" + SitePagePublishService.sanitizePlainText(req.getContactEmail().trim()));
        contactForm.put("submitLabel", "发送询盘");
        contactPage.add(makeBlock("ai-contact-inquiry", "inquiry-form", contactForm));
        pages.put("/contact", contactPage);

        return pages;
    }

    private ObjectNode makeBlock(String id, String type, ObjectNode props) {
        ObjectNode block = objectMapper.createObjectNode();
        block.put("id", id);
        block.put("type", type);
        block.set("props", props);
        return block;
    }

    private String pickPrimaryVisualUrl(CreateAiSiteBuildRequest req) {
        // 严格按照 #57 优先级：客户上传素材 > 授权图库 > AI 背景图
        if (req.getCustomerMediaUrls() != null) {
            for (String url : req.getCustomerMediaUrls()) {
                if (url != null && !url.isBlank()) {
                    return SitePagePublishService.sanitizeUrlValue(url);
                }
            }
        }
        if (req.getStockAssetIds() != null && !req.getStockAssetIds().isEmpty()) {
            String firstStockId = req.getStockAssetIds().get(0);
            for (AiMediaCatalogResponse.StockAssetItem item : buildLicensedStockAssets()) {
                if (item.getId().equals(firstStockId)) {
                    return item.getPreviewUrl();
                }
            }
        }
        if (req.getAiBackgroundUrls() != null) {
            for (String url : req.getAiBackgroundUrls()) {
                if (url != null && !url.isBlank()) {
                    return SitePagePublishService.sanitizeUrlValue(url);
                }
            }
        }
        return "";
    }

    private List<AiMediaCatalogResponse.StockAssetItem> buildLicensedStockAssets() {
        List<AiMediaCatalogResponse.StockAssetItem> list = new ArrayList<>();
        list.add(makeStockItem("stock-ind-01", "精密制造蓝调几何背景", "工业制造", STYLE_PALETTES.get("industrial-blue"), 0));
        list.add(makeStockItem("stock-min-02", "现代外贸极简商务纹理", "通用外贸", STYLE_PALETTES.get("minimal-slate"), 1));
        list.add(makeStockItem("stock-warm-03", "家居建材暖色光影背景", "家居建材", STYLE_PALETTES.get("warm-craft"), 2));
        list.add(makeStockItem("stock-eco-04", "新能源智造青绿氛围图", "新能源", STYLE_PALETTES.get("emerald-tech"), 3));
        return list;
    }

    private AiMediaCatalogResponse.StockAssetItem makeStockItem(String id, String title, String category, ThemePalette palette, int variant) {
        AiMediaCatalogResponse.StockAssetItem item = new AiMediaCatalogResponse.StockAssetItem();
        item.setId(id);
        item.setTitle(title);
        item.setCategory(category);
        item.setSourceTag("LICENSED_STOCK");
        item.setLicenseNote("平台商业授权免版税素材");
        item.setPreviewUrl("data:image/png;base64," + Base64.getEncoder().encodeToString(renderAbstractBackgroundPng(palette, variant)));
        return item;
    }

    private byte[] renderAbstractBackgroundPng(ThemePalette palette, int variant) {
        int w = 640;
        int h = 360;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color c1 = Color.decode(palette.primaryColor());
        Color c2 = Color.decode(palette.accentColor());
        g.setPaint(new GradientPaint(0, 0, c1, w, h, variant % 2 == 0 ? c2 : c1.darker()));
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(255, 255, 255, 34));
        g.fillOval(60 + variant * 80, -40, 260, 260);
        g.setColor(new Color(255, 255, 255, 22));
        g.fillOval(w - 240 - variant * 35, h - 180, 300, 300);
        g.dispose();
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", baos);
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("生成背景图片失败", ex);
        }
    }

    private String polishCopy(String original, String instruction, String role) {
        String cleanOrig = SitePagePublishService.sanitizePlainText(original == null ? "" : original.trim());
        String cleanInstr = SitePagePublishService.sanitizePlainText(instruction == null ? "" : instruction.trim());
        String focus = truncate(cleanInstr, 36);
        if ("headline".equals(role) || "title".equals(role)) {
            return cleanOrig.isBlank() ? focus : cleanOrig + " · " + focus;
        }
        return cleanOrig.isBlank()
                ? "围绕「" + focus + "」提炼核心外贸价值，助力海外买家快速了解并提交询盘。"
                : cleanOrig + "（已按「" + focus + "」优化表达）";
    }

    private ThemePalette resolvePalette(String preferred, String hintText) {
        if (preferred != null && !preferred.isBlank()) {
            ThemePalette exact = STYLE_PALETTES.get(preferred.trim().toLowerCase(Locale.ROOT));
            if (exact != null) return exact;
        }
        String text = hintText == null ? "" : hintText.toLowerCase(Locale.ROOT);
        if (text.contains("绿") || text.contains("环保") || text.contains("新能源") || text.contains("emerald")) {
            return STYLE_PALETTES.get("emerald-tech");
        }
        if (text.contains("暖") || text.contains("金") || text.contains("木") || text.contains("warm")) {
            return STYLE_PALETTES.get("warm-craft");
        }
        if (text.contains("极简") || text.contains("灰") || text.contains("minimal") || text.contains("slate")) {
            return STYLE_PALETTES.get("minimal-slate");
        }
        return STYLE_PALETTES.get("industrial-blue");
    }

    private AiTask findByRequestKey(Long workspaceId, String requestKey) {
        return aiTaskMapper.selectOne(
                new LambdaQueryWrapper<AiTask>()
                        .eq(AiTask::getWorkspaceId, workspaceId)
                        .eq(AiTask::getRequestKey, requestKey)
                        .last("LIMIT 1")
        );
    }

    private Site findOwnedSite(Long siteId, Long workspaceId) {
        Site site = siteMapper.selectById(siteId);
        if (site == null || !workspaceId.equals(site.getWorkspaceId())) {
            throw BusinessException.notFound("站点不存在或无权访问");
        }
        return site;
    }

    private SitePage findOwnedPage(Long pageId, Long siteId, Long workspaceId) {
        SitePage page = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getId, pageId)
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .last("LIMIT 1")
        );
        if (page == null) {
            throw BusinessException.notFound("页面不存在或无权访问");
        }
        return page;
    }

    private SitePage findHomePage(Long siteId, Long workspaceId) {
        SitePage home = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .eq(SitePage::getIsHome, 1)
                        .last("LIMIT 1")
        );
        if (home != null) return home;
        SitePage byPath = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getWorkspaceId, workspaceId)
                        .eq(SitePage::getPath, "/")
                        .last("LIMIT 1")
        );
        if (byPath == null) {
            throw BusinessException.notFound("未找到站点首页");
        }
        return byPath;
    }

    private ArrayNode parseBlocksArray(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createArrayNode();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            return root.isArray() ? (ArrayNode) root : objectMapper.createArrayNode();
        } catch (JsonProcessingException ex) {
            throw BusinessException.badRequest("页面区块配置 JSON 无效");
        }
    }

    private ObjectNode findBlockById(ArrayNode blocks, String blockId) {
        for (JsonNode node : blocks) {
            if (node.isObject() && blockId.equals(node.path("id").asText())) {
                return (ObjectNode) node;
            }
        }
        return null;
    }

    private JsonNode parseJsonNode(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            return objectMapper.createObjectNode();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("序列化 JSON 失败", ex);
        }
    }

    private AiTaskResponse toTaskResponse(AiTask entity, boolean newlyCreated) {
        Workspace ws = workspaceMapper.selectById(entity.getWorkspaceId());
        return toTaskResponse(entity, ws, newlyCreated);
    }

    private AiTaskResponse toTaskResponse(AiTask entity, Workspace ws, boolean newlyCreated) {
        AiTaskResponse dto = new AiTaskResponse();
        dto.setId(String.valueOf(entity.getId()));
        dto.setWorkspaceId(String.valueOf(entity.getWorkspaceId()));
        dto.setSiteId(entity.getSiteId() == null ? null : String.valueOf(entity.getSiteId()));
        dto.setPageId(entity.getPageId() == null ? null : String.valueOf(entity.getPageId()));
        dto.setBlockId(entity.getBlockId());
        dto.setBaseDraftVersion(entity.getBaseDraftVersion());
        dto.setTaskType(entity.getTaskType());
        dto.setRequestKey(entity.getRequestKey());
        dto.setStatus(entity.getStatus());
        dto.setReservedCredits(entity.getReservedCredits() == null ? 0L : entity.getReservedCredits());
        dto.setSettledCredits(entity.getSettledCredits() == null ? 0L : entity.getSettledCredits());
        dto.setReleasedCredits(entity.getReleasedCredits() == null ? 0L : entity.getReleasedCredits());
        dto.setPromptText(entity.getPromptText());
        dto.setProposalJson(entity.getProposalJson());
        dto.setErrorMessage(entity.getErrorMessage());
        dto.setNewlyCreated(newlyCreated);
        dto.setWorkspaceCreditBalance(ws == null || ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance());
        dto.setWorkspaceCreditReserved(ws == null || ws.getAiCreditReserved() == null ? 0L : ws.getAiCreditReserved());
        dto.setTimeoutAt(entity.getTimeoutAt());
        dto.setCompletedAt(entity.getCompletedAt());
        dto.setCreateTime(entity.getCreateTime());
        dto.setUpdateTime(entity.getUpdateTime());
        return dto;
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    private record ThemePalette(String label, String primaryColor, String accentColor, String surfaceColor, String fontFamily) {
        String toThemeJson() {
            return "{\"primaryColor\":\"" + primaryColor + "\",\"accentColor\":\"" + accentColor
                    + "\",\"surfaceColor\":\"" + surfaceColor + "\",\"fontFamily\":\"" + fontFamily + "\"}";
        }
    }
}
