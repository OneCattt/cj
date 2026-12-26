package com.cj.cms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cj.cms.common.BusinessException;
import com.cj.cms.dto.PageTranslationOverviewResponse;
import com.cj.cms.dto.PublicSitePageResponse;
import com.cj.cms.dto.PublishOrRetryTranslationRequest;
import com.cj.cms.dto.PublishPageResponse;
import com.cj.cms.dto.SiteLanguageConfigResponse;
import com.cj.cms.dto.UpdateManualTranslationRequest;
import com.cj.cms.dto.UpdateSiteLanguagesRequest;
import com.cj.cms.entity.AiModelChannel;
import com.cj.cms.entity.Site;
import com.cj.cms.entity.SiteLanguage;
import com.cj.cms.entity.SitePage;
import com.cj.cms.entity.SitePageTranslation;
import com.cj.cms.entity.SiteTranslationTask;
import com.cj.cms.entity.Workspace;
import com.cj.cms.mapper.SiteLanguageMapper;
import com.cj.cms.mapper.SiteMapper;
import com.cj.cms.mapper.SitePageMapper;
import com.cj.cms.mapper.SitePageTranslationMapper;
import com.cj.cms.mapper.SiteTranslationTaskMapper;
import com.cj.cms.mapper.WorkspaceMapper;
import com.cj.cms.security.AuthPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 站点多语言管理、缺译回退、发布时增量翻译（部分成功结算/失败释放）及人工校订重试服务（Issues #60–#62）。
 */
@Service
public class SiteMultilingualService {

    private static final Logger log = LoggerFactory.getLogger(SiteMultilingualService.class);

    private static final Map<String, String> SUPPORTED_LANGUAGES;
    static {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("en", "English (英语)");
        map.put("es", "Español (西班牙语)");
        map.put("de", "Deutsch (德语)");
        map.put("fr", "Français (法语)");
        map.put("ja", "日本語 (日语)");
        map.put("ar", "العربية (阿拉伯语)");
        map.put("pt", "Português (葡萄牙语)");
        map.put("ru", "Русский (俄语)");
        map.put("ko", "한국어 (韩语)");
        map.put("it", "Italiano (意大利语)");
        map.put("zh", "中文");
        SUPPORTED_LANGUAGES = Collections.unmodifiableMap(map);
    }

    private static final Set<String> TRANSLATABLE_TEXT_KEYS = Set.of(
            "headline", "subheadline", "eyebrow", "title", "subtitle", "body",
            "description", "summary", "ctaLabel", "submitLabel", "submitText", "label", "content"
    );

    private final SiteMapper siteMapper;
    private final WorkspaceMapper workspaceMapper;
    private final SitePageMapper sitePageMapper;
    private final SiteLanguageMapper siteLanguageMapper;
    private final SitePageTranslationMapper translationMapper;
    private final SiteTranslationTaskMapper translationTaskMapper;
    private final SitePagePublishService sitePagePublishService;
    private final WorkspaceCreditService creditService;
    private final PlatformAiChannelService channelService;
    private final WorkspaceNotificationService notificationService;
    private final SiteCacheRevalidationService siteCacheRevalidationService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public SiteMultilingualService(
            SiteMapper siteMapper,
            WorkspaceMapper workspaceMapper,
            SitePageMapper sitePageMapper,
            SiteLanguageMapper siteLanguageMapper,
            SitePageTranslationMapper translationMapper,
            SiteTranslationTaskMapper translationTaskMapper,
            SitePagePublishService sitePagePublishService,
            WorkspaceCreditService creditService,
            PlatformAiChannelService channelService,
            WorkspaceNotificationService notificationService,
            SiteCacheRevalidationService siteCacheRevalidationService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper
    ) {
        this.siteMapper = siteMapper;
        this.workspaceMapper = workspaceMapper;
        this.sitePageMapper = sitePageMapper;
        this.siteLanguageMapper = siteLanguageMapper;
        this.translationMapper = translationMapper;
        this.translationTaskMapper = translationTaskMapper;
        this.sitePagePublishService = sitePagePublishService;
        this.creditService = creditService;
        this.channelService = channelService;
        this.notificationService = notificationService;
        this.siteCacheRevalidationService = siteCacheRevalidationService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    /**
     * #60：查询站点语言配置（首次查询自动初始化默认语言 en）。
     */
    public SiteLanguageConfigResponse getSiteLanguages(Long siteId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        Workspace ws = workspaceMapper.selectById(workspaceId);
        List<SiteLanguage> enabled = ensureDefaultLanguageSeeded(site, principal == null ? 0L : principal.userId());
        return toLanguageConfigResponse(site, ws, enabled);
    }

    /**
     * #60：更新站点启用语言列表（默认英语必选，含默认语言不超过站点语言上限，默认上限 5 种）。
     */
    public SiteLanguageConfigResponse updateSiteLanguages(
            Long siteId,
            UpdateSiteLanguagesRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        Workspace ws = workspaceMapper.selectById(workspaceId);
        String defaultLang = normalizeLangCode(site.getDefaultLanguage());
        int maxAllowed = ws == null || ws.getMaxLanguagesPerSite() == null ? 5 : ws.getMaxLanguagesPerSite();

        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        normalized.add(defaultLang);
        for (String raw : request.getLangCodes()) {
            String code = normalizeLangCode(raw);
            if (!SUPPORTED_LANGUAGES.containsKey(code)) {
                throw BusinessException.badRequest("不支持的语言编码：" + raw);
            }
            normalized.add(code);
        }

        if (normalized.size() > maxAllowed) {
            throw BusinessException.conflict(
                    "单站点启用语言数超过上限（含默认语言最多 " + maxAllowed + " 种，当前选择了 " + normalized.size() + " 种）"
            );
        }

        List<SiteLanguage> saved = transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            List<SiteLanguage> existing = siteLanguageMapper.selectList(
                    new LambdaQueryWrapper<SiteLanguage>()
                            .eq(SiteLanguage::getSiteId, site.getId())
                            .eq(SiteLanguage::getWorkspaceId, workspaceId)
            );
            Map<String, SiteLanguage> existingMap = new LinkedHashMap<>();
            for (SiteLanguage sl : existing) {
                existingMap.put(sl.getLangCode(), sl);
            }

            // 停用未选中的语言
            for (SiteLanguage sl : existing) {
                if (!normalized.contains(sl.getLangCode()) && (sl.getEnabled() == null || sl.getEnabled() == 1)) {
                    sl.setEnabled(0);
                    sl.setUpdateUserId(principal.userId());
                    sl.setUpdateTime(now);
                    siteLanguageMapper.updateById(sl);
                }
            }

            // 启用或插入选中语言
            List<SiteLanguage> result = new ArrayList<>();
            for (String code : normalized) {
                SiteLanguage sl = existingMap.get(code);
                if (sl == null) {
                    sl = new SiteLanguage();
                    sl.setWorkspaceId(workspaceId);
                    sl.setSiteId(site.getId());
                    sl.setLangCode(code);
                    sl.setLangName(SUPPORTED_LANGUAGES.getOrDefault(code, code));
                    sl.setIsDefault(code.equals(defaultLang) ? 1 : 0);
                    sl.setEnabled(1);
                    sl.setCreateUserId(principal.userId());
                    sl.setUpdateUserId(principal.userId());
                    sl.setCreateTime(now);
                    sl.setUpdateTime(now);
                    sl.setIsDeleted(0);
                    siteLanguageMapper.insert(sl);
                } else {
                    sl.setEnabled(1);
                    sl.setIsDefault(code.equals(defaultLang) ? 1 : 0);
                    sl.setUpdateUserId(principal.userId());
                    sl.setUpdateTime(now);
                    siteLanguageMapper.updateById(sl);
                }
                result.add(sl);
            }
            return result;
        });

        return toLanguageConfigResponse(site, ws, saved);
    }

    /**
     * #60：为公开页面响应应用目标语言译文（缺译时自动回退站点默认语言，严格按 siteId + pageId + langCode 隔离，绝不跨站串读）。
     */
    public void applyPublicLanguageOverlay(PublicSitePageResponse response, String requestedRawLang) {
        if (response == null || response.getSiteId() == null) {
            return;
        }
        Long siteId = Long.parseLong(response.getSiteId());
        Site site = siteMapper.selectById(siteId);
        if (site == null) return;

        String defaultLang = normalizeLangCode(site.getDefaultLanguage());
        List<SiteLanguage> enabledLangs = ensureDefaultLanguageSeeded(site, 0L);
        List<SiteLanguageConfigResponse.LanguageItem> langItems = enabledLangs.stream()
                .map(l -> new SiteLanguageConfigResponse.LanguageItem(l.getLangCode(), l.getLangName(), l.getIsDefault() != null && l.getIsDefault() == 1))
                .toList();
        response.setEnabledLanguages(langItems);

        String requested = (requestedRawLang == null || requestedRawLang.isBlank())
                ? defaultLang
                : normalizeLangCode(requestedRawLang);
        response.setRequestedLanguage(requested);

        boolean langEnabledOnSite = enabledLangs.stream().anyMatch(l -> l.getLangCode().equals(requested));
        if (requested.equals(defaultLang) || !langEnabledOnSite) {
            response.setResolvedLanguage(defaultLang);
            response.setLanguageFallbackUsed(!requested.equals(defaultLang));
            return;
        }

        // 查找该站该页的译文（仅匹配当前 siteId，绝不跨站读取）
        SitePage page = sitePageMapper.selectOne(
                new LambdaQueryWrapper<SitePage>()
                        .eq(SitePage::getSiteId, siteId)
                        .eq(SitePage::getPath, response.getPath())
                        .last("LIMIT 1")
        );
        if (page == null) {
            response.setResolvedLanguage(defaultLang);
            response.setLanguageFallbackUsed(true);
            return;
        }

        SitePageTranslation trans = translationMapper.selectOne(
                new LambdaQueryWrapper<SitePageTranslation>()
                        .eq(SitePageTranslation::getSiteId, siteId)
                        .eq(SitePageTranslation::getPageId, page.getId())
                        .eq(SitePageTranslation::getLangCode, requested)
                        .last("LIMIT 1")
        );

        // #60 缺译展示默认语言；#62 旧版译文在新版本未完成/失败时继续可见
        if (trans == null || trans.getTranslatedBlocksJson() == null || trans.getTranslatedBlocksJson().isBlank()) {
            response.setResolvedLanguage(defaultLang);
            response.setLanguageFallbackUsed(true);
            return;
        }

        if (trans.getTranslatedTitle() != null && !trans.getTranslatedTitle().isBlank()) {
            response.setTitle(trans.getTranslatedTitle());
        }
        response.setBlocksJson(trans.getTranslatedBlocksJson());
        response.setResolvedLanguage(requested);
        response.setLanguageFallbackUsed(false);
    }

    /**
     * #61：发布前预估页面字词数、目标语言及所需积分，并展示当前译文与历史任务。
     */
    public PageTranslationOverviewResponse getPageTranslationOverview(Long siteId, Long pageId, AuthPrincipal principal) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        Workspace ws = workspaceMapper.selectById(workspaceId);
        AiModelChannel channel = channelService.requireEnabledChannel("TRANSLATE");
        long unitCredits = Math.max(1L, channel.getCreditsPerCall());

        List<SiteLanguage> enabled = ensureDefaultLanguageSeeded(site, principal.userId());
        String defaultLang = normalizeLangCode(site.getDefaultLanguage());
        List<String> targetLangs = enabled.stream()
                .map(SiteLanguage::getLangCode)
                .filter(c -> !c.equals(defaultLang))
                .toList();

        String contentSource = (page.getDraftBlocksJson() != null && !page.getDraftBlocksJson().isBlank())
                ? page.getDraftBlocksJson()
                : page.getPublishedBlocksJson();
        int wordCount = estimateWordCount(page.getTitle(), contentSource);

        List<SitePageTranslation> translations = translationMapper.selectList(
                new LambdaQueryWrapper<SitePageTranslation>()
                        .eq(SitePageTranslation::getSiteId, site.getId())
                        .eq(SitePageTranslation::getPageId, page.getId())
                        .orderByAsc(SitePageTranslation::getLangCode)
        );
        List<SiteTranslationTask> tasks = translationTaskMapper.selectList(
                new LambdaQueryWrapper<SiteTranslationTask>()
                        .eq(SiteTranslationTask::getSiteId, site.getId())
                        .eq(SiteTranslationTask::getPageId, page.getId())
                        .orderByDesc(SiteTranslationTask::getCreateTime)
                        .orderByDesc(SiteTranslationTask::getId)
                        .last("LIMIT 20")
        );

        PageTranslationOverviewResponse resp = new PageTranslationOverviewResponse();
        resp.setPageId(String.valueOf(page.getId()));
        resp.setPublishedVersionNo(page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo());
        resp.setEstimatedWordCount(wordCount);
        resp.setCreditsPerLanguage(unitCredits);
        resp.setTotalEstimatedCredits(unitCredits * targetLangs.size());
        resp.setAvailableCredits(ws == null || ws.getAiCreditBalance() == null ? 0L : ws.getAiCreditBalance());
        resp.setTargetLanguages(targetLangs);
        resp.setTranslations(translations.stream().map(this::toTranslationItem).toList());
        resp.setRecentTasks(tasks.stream().map(t -> toTaskItem(t, false, true)).toList());
        return resp;
    }

    /**
     * #61：源语言先发布上线，再逐语言增量翻译：
     * - 积分不足时绝不阻止源语言上线；
     * - 部分成功部分失败（如 5 语 3 成 2 败）只结算成功语言积分，失败语言预占积分自动释放；
     * - 相同 requestKey 重复提交绝不重复扣费。
     */
    public PageTranslationOverviewResponse.TaskItem publishAndTranslate(
            Long siteId,
            Long pageId,
            PublishOrRetryTranslationRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();

        // 幂等检查：重复提交同一 requestKey 直接返回原任务，绝不重复扣费（#61）
        SiteTranslationTask existing = findTaskByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskItem(existing, false, true);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        // 1. 源语言优先发布上线（即使后续积分不足或翻译失败，源语言也已成功上线，#61）
        PublishPageResponse published = sitePagePublishService.publishPage(siteId, pageId, principal);
        SitePage latestPage = findOwnedPage(pageId, site.getId(), workspaceId);
        int publishedVer = published.getPublishedVersionNo();

        String defaultLang = normalizeLangCode(site.getDefaultLanguage());
        List<SiteLanguage> enabled = ensureDefaultLanguageSeeded(site, principal.userId());
        Set<String> enabledNonDefault = new LinkedHashSet<>();
        for (SiteLanguage sl : enabled) {
            if (!sl.getLangCode().equals(defaultLang)) {
                enabledNonDefault.add(sl.getLangCode());
            }
        }

        List<String> targetLangs = resolveTargetLanguages(request.getTargetLanguages(), enabledNonDefault);
        int wordCount = estimateWordCount(latestPage.getPublishedTitle(), latestPage.getPublishedBlocksJson());

        if (targetLangs.isEmpty()) {
            SiteTranslationTask noTargetTask = persistTask(
                    workspaceId, site.getId(), latestPage.getId(), publishedVer, reqKey,
                    "PUBLISH_INCREMENTAL", "COMPLETED", wordCount, 0,
                    List.of(), List.of(), 0L, 0L, 0L,
                    "源语言已发布上线（当前未启用其他目标语言）", principal.userId()
            );
            return toTaskItem(noTargetTask, true, true);
        }

        return executeTranslationBatch(
                site, latestPage, publishedVer, reqKey, "PUBLISH_INCREMENTAL",
                targetLangs, wordCount, request.getSimulateFailedLanguages(), true, principal
        );
    }

    /**
     * #62：仅重试失败语言（不改动已成功译文）；若源语言已发布更新版本则 409 拒绝覆盖且不扣费；幂等防重。
     */
    public PageTranslationOverviewResponse.TaskItem retryFailedLanguages(
            Long siteId,
            Long pageId,
            PublishOrRetryTranslationRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        String reqKey = request.getRequestKey().trim();

        SiteTranslationTask existing = findTaskByRequestKey(workspaceId, reqKey);
        if (existing != null) {
            return toTaskItem(existing, false, false);
        }

        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        int currentPublishedVer = page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo();
        if (currentPublishedVer <= 0 || page.getPublishedBlocksJson() == null) {
            throw BusinessException.conflict("源语言页面尚未发布，无法执行翻译重试");
        }
        if (request.getExpectedSourceVersionNo() != null && !request.getExpectedSourceVersionNo().equals(currentPublishedVer)) {
            throw BusinessException.conflict(
                    "源语言已更新至版本 v" + currentPublishedVer + "（旧翻译任务基于 v" + request.getExpectedSourceVersionNo()
                            + "），已阻止旧结果覆盖且未产生扣费"
            );
        }

        // 严格只筛选状态为 FAILED 的语言进行重试，绝不改动已成功的译文（#62）
        List<SitePageTranslation> failedRows = translationMapper.selectList(
                new LambdaQueryWrapper<SitePageTranslation>()
                        .eq(SitePageTranslation::getSiteId, site.getId())
                        .eq(SitePageTranslation::getPageId, page.getId())
                        .eq(SitePageTranslation::getStatus, "FAILED")
                        .orderByAsc(SitePageTranslation::getLangCode)
        );
        List<String> failedLangs = failedRows.stream().map(SitePageTranslation::getLangCode).toList();
        if (failedLangs.isEmpty()) {
            throw BusinessException.badRequest("当前页面没有待重试的失败语言");
        }

        int wordCount = estimateWordCount(page.getPublishedTitle(), page.getPublishedBlocksJson());
        return executeTranslationBatch(
                site, page, currentPublishedVer, reqKey, "RETRY_FAILED",
                failedLangs, wordCount, request.getSimulateFailedLanguages(), false, principal
        );
    }

    /**
     * #62：人工校订指定语言译文（标记 isManuallyEdited=1、清除待复核提醒并立即更新该语言线上译文）。
     */
    public PageTranslationOverviewResponse.TranslationItem saveManualTranslation(
            Long siteId,
            Long pageId,
            String rawLangCode,
            UpdateManualTranslationRequest request,
            AuthPrincipal principal
    ) {
        Long workspaceId = requireWorkspaceId(principal);
        Site site = findOwnedSite(siteId, workspaceId);
        SitePage page = findOwnedPage(pageId, site.getId(), workspaceId);
        String langCode = normalizeLangCode(rawLangCode);
        if (!SUPPORTED_LANGUAGES.containsKey(langCode)) {
            throw BusinessException.badRequest("不支持的语言编码：" + rawLangCode);
        }
        String cleanTitle = SitePagePublishService.sanitizePlainText(request.getTranslatedTitle().trim());
        String cleanBlocks = sitePagePublishService.validateAndNormalizeBlocksJson(request.getTranslatedBlocksJson());

        SitePageTranslation saved = transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SitePageTranslation entity = translationMapper.selectOne(
                    new LambdaQueryWrapper<SitePageTranslation>()
                            .eq(SitePageTranslation::getSiteId, site.getId())
                            .eq(SitePageTranslation::getPageId, page.getId())
                            .eq(SitePageTranslation::getLangCode, langCode)
                            .last("LIMIT 1")
            );
            int curPubVer = page.getPublishedVersionNo() == null ? 0 : page.getPublishedVersionNo();
            if (entity == null) {
                entity = new SitePageTranslation();
                entity.setWorkspaceId(workspaceId);
                entity.setSiteId(site.getId());
                entity.setPageId(page.getId());
                entity.setLangCode(langCode);
                entity.setSourceVersionNo(curPubVer);
                entity.setPendingSourceVersionNo(curPubVer);
                entity.setTranslatedTitle(cleanTitle);
                entity.setTranslatedBlocksJson(cleanBlocks);
                entity.setStatus("PUBLISHED");
                entity.setIsManuallyEdited(1);
                entity.setNeedsManualReview(0);
                entity.setLastErrorMessage("");
                entity.setCreateUserId(principal.userId());
                entity.setUpdateUserId(principal.userId());
                entity.setCreateTime(now);
                entity.setUpdateTime(now);
                entity.setIsDeleted(0);
                translationMapper.insert(entity);
            } else {
                entity.setSourceVersionNo(curPubVer);
                entity.setPendingSourceVersionNo(curPubVer);
                entity.setTranslatedTitle(cleanTitle);
                entity.setTranslatedBlocksJson(cleanBlocks);
                entity.setStatus("PUBLISHED");
                entity.setIsManuallyEdited(1);
                entity.setNeedsManualReview(0);
                entity.setLastErrorMessage("");
                entity.setUpdateUserId(principal.userId());
                entity.setUpdateTime(now);
                translationMapper.updateById(entity);
            }
            siteCacheRevalidationService.bumpSiteCacheEpoch(workspaceId, site.getId(), "TRANSLATION_SAVED", List.of(page.getPath(), "/"));
            return entity;
        });

        return toTranslationItem(saved);
    }

    private PageTranslationOverviewResponse.TaskItem executeTranslationBatch(
            Site site,
            SitePage page,
            int publishedVer,
            String reqKey,
            String taskMode,
            List<String> targetLangs,
            int wordCount,
            List<String> simulateFailedLanguages,
            boolean sourcePublished,
            AuthPrincipal principal
    ) {
        Long workspaceId = site.getWorkspaceId();
        AiModelChannel channel = channelService.requireEnabledChannel("TRANSLATE");
        long unitCredits = Math.max(1L, channel.getCreditsPerCall());
        long totalReserve = unitCredits * targetLangs.size();

        // 先尝试预占积分；余额不足时不阻断已发布的源语言（#61）
        try {
            creditService.reserveCredits(
                    workspaceId, site.getId(), null, totalReserve,
                    "trans-batch:" + reqKey + ":reserve",
                    "多语言增量翻译预占（" + targetLangs.size() + " 语种）", principal
            );
        } catch (BusinessException ex) {
            if (ex.getHttpStatus().value() == 409 && "PUBLISH_INCREMENTAL".equals(taskMode)) {
                SiteTranslationTask skipped = persistTask(
                        workspaceId, site.getId(), page.getId(), publishedVer, reqKey,
                        taskMode, "SKIPPED_INSUFFICIENT_CREDITS", wordCount, targetLangs.size(),
                        List.of(), targetLangs, 0L, 0L, 0L,
                        "源语言已上线；可用 AI 积分不足，本次增量翻译已跳过（需 " + totalReserve + " 积分）", principal.userId()
                );
                return toTaskItem(skipped, true, true);
            }
            throw ex;
        }

        Set<String> simFailSet = new HashSet<>();
        if (simulateFailedLanguages != null) {
            for (String f : simulateFailedLanguages) {
                if (f != null && !f.isBlank()) simFailSet.add(normalizeLangCode(f));
            }
        }

        List<String> succeeded = new ArrayList<>();
        List<String> failed = new ArrayList<>();
        String sourceTitle = page.getPublishedTitle() != null ? page.getPublishedTitle() : page.getTitle();
        String sourceBlocks = page.getPublishedBlocksJson();

        for (String lang : targetLangs) {
            boolean shouldFail = simFailSet.contains(lang);
            try {
                TranslatedContent translated = channelService.invokeGateway(
                        channel, workspaceId, site.getId(), null,
                        "TRANSLATE page=" + page.getPath() + " v" + publishedVer + " -> " + lang,
                        unitCredits, shouldFail, false,
                        () -> new TranslatedContent(
                                translateSingleText(sourceTitle, lang),
                                translateBlocksJson(sourceBlocks, lang)
                        ),
                        principal.userId()
                );
                upsertSucceededTranslation(site, page, lang, publishedVer, translated, principal.userId());
                succeeded.add(lang);
            } catch (RuntimeException ex) {
                // 失败时绝不清空旧版已上线译文，确保旧版译文继续可见（#62）
                upsertFailedTranslationPreserveOld(site, page, lang, publishedVer, ex.getMessage(), principal.userId());
                failed.add(lang);
            }
        }

        long settleCredits = succeeded.size() * unitCredits;
        long releaseCredits = failed.size() * unitCredits;
        creditService.settleAndReleaseReserved(
                workspaceId, site.getId(), null,
                settleCredits, releaseCredits, "trans-batch:" + reqKey,
                "增量翻译结算：成功 " + succeeded.size() + " 语，失败释放 " + failed.size() + " 语", principal
        );

        String status = failed.isEmpty() ? "COMPLETED" : (succeeded.isEmpty() ? "FAILED" : "PARTIAL_FAILED");
        String errMsg = failed.isEmpty() ? "" : "以下语言翻译失败（已释放对应积分，可单独重试）：" + String.join(", ", failed);
        SiteTranslationTask task = persistTask(
                workspaceId, site.getId(), page.getId(), publishedVer, reqKey,
                taskMode, status, wordCount, targetLangs.size(),
                succeeded, failed, totalReserve, settleCredits, releaseCredits,
                errMsg, principal.userId()
        );

        // 通知工作空间翻译完成或部分失败
        try {
            notificationService.dispatchBusinessNotification(
                    workspaceId, site.getId(),
                    failed.isEmpty() ? "TRANSLATION_COMPLETED" : "TRANSLATION_PARTIAL_FAILED",
                    "TRANS_TASK:" + task.getId(), "TRANSLATION_TASK", task.getId(),
                    "多语言翻译" + (failed.isEmpty() ? "完成" : "存在失败项") + "：" + page.getTitle(),
                    "成功 " + succeeded.size() + " 语（结算 " + settleCredits + " 分），失败 " + failed.size() + " 语（释放 " + releaseCredits + " 分）",
                    "[CJ CMS] 页面多语言翻译结果 - " + page.getTitle(),
                    "页面：" + page.getPath() + " (v" + publishedVer + ")\n成功语言：" + succeeded + "\n失败语言：" + failed
            );
        } catch (Exception ignored) {
        }

        return toTaskItem(task, true, sourcePublished);
    }

    private void upsertSucceededTranslation(
            Site site,
            SitePage page,
            String langCode,
            int publishedVer,
            TranslatedContent translated,
            Long userId
    ) {
        transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SitePageTranslation existing = translationMapper.selectOne(
                    new LambdaQueryWrapper<SitePageTranslation>()
                            .eq(SitePageTranslation::getSiteId, site.getId())
                            .eq(SitePageTranslation::getPageId, page.getId())
                            .eq(SitePageTranslation::getLangCode, langCode)
                            .last("LIMIT 1")
            );
            if (existing == null) {
                SitePageTranslation entity = new SitePageTranslation();
                entity.setWorkspaceId(site.getWorkspaceId());
                entity.setSiteId(site.getId());
                entity.setPageId(page.getId());
                entity.setLangCode(langCode);
                entity.setSourceVersionNo(publishedVer);
                entity.setPendingSourceVersionNo(publishedVer);
                entity.setTranslatedTitle(translated.title());
                entity.setTranslatedBlocksJson(translated.blocksJson());
                entity.setStatus("PUBLISHED");
                entity.setIsManuallyEdited(0);
                entity.setNeedsManualReview(0);
                entity.setLastErrorMessage("");
                entity.setCreateUserId(userId);
                entity.setUpdateUserId(userId);
                entity.setCreateTime(now);
                entity.setUpdateTime(now);
                entity.setIsDeleted(0);
                translationMapper.insert(entity);
            } else {
                // 若此前经过人工校订且源文升级了，标记待人工复核（#62）
                boolean wasManual = existing.getIsManuallyEdited() != null && existing.getIsManuallyEdited() == 1;
                boolean sourceChanged = existing.getSourceVersionNo() != null && existing.getSourceVersionNo() != publishedVer;
                existing.setSourceVersionNo(publishedVer);
                existing.setPendingSourceVersionNo(publishedVer);
                existing.setTranslatedTitle(translated.title());
                existing.setTranslatedBlocksJson(translated.blocksJson());
                existing.setStatus("PUBLISHED");
                existing.setNeedsManualReview((wasManual && sourceChanged) ? 1 : 0);
                existing.setLastErrorMessage("");
                existing.setUpdateUserId(userId);
                existing.setUpdateTime(now);
                translationMapper.updateById(existing);
            }
        });
    }

    private void upsertFailedTranslationPreserveOld(
            Site site,
            SitePage page,
            String langCode,
            int publishedVer,
            String errorMsg,
            Long userId
    ) {
        transactionTemplate.executeWithoutResult(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SitePageTranslation existing = translationMapper.selectOne(
                    new LambdaQueryWrapper<SitePageTranslation>()
                            .eq(SitePageTranslation::getSiteId, site.getId())
                            .eq(SitePageTranslation::getPageId, page.getId())
                            .eq(SitePageTranslation::getLangCode, langCode)
                            .last("LIMIT 1")
            );
            String safeErr = errorMsg == null ? "翻译失败" : (errorMsg.length() > 500 ? errorMsg.substring(0, 500) : errorMsg);
            if (existing == null) {
                SitePageTranslation entity = new SitePageTranslation();
                entity.setWorkspaceId(site.getWorkspaceId());
                entity.setSiteId(site.getId());
                entity.setPageId(page.getId());
                entity.setLangCode(langCode);
                entity.setSourceVersionNo(0);
                entity.setPendingSourceVersionNo(publishedVer);
                entity.setTranslatedTitle("");
                entity.setTranslatedBlocksJson(null);
                entity.setStatus("FAILED");
                entity.setIsManuallyEdited(0);
                entity.setNeedsManualReview(0);
                entity.setLastErrorMessage(safeErr);
                entity.setCreateUserId(userId);
                entity.setUpdateUserId(userId);
                entity.setCreateTime(now);
                entity.setUpdateTime(now);
                entity.setIsDeleted(0);
                translationMapper.insert(entity);
            } else {
                // 严格保留既有 translatedTitle 和 translatedBlocksJson（旧版译文继续可见，#62）
                existing.setPendingSourceVersionNo(publishedVer);
                existing.setStatus("FAILED");
                if (existing.getIsManuallyEdited() != null && existing.getIsManuallyEdited() == 1) {
                    existing.setNeedsManualReview(1);
                }
                existing.setLastErrorMessage(safeErr);
                existing.setUpdateUserId(userId);
                existing.setUpdateTime(now);
                translationMapper.updateById(existing);
            }
        });
    }

    private String translateBlocksJson(String sourceBlocksJson, String langCode) {
        if (sourceBlocksJson == null || sourceBlocksJson.isBlank()) {
            return "[]";
        }
        try {
            JsonNode root = objectMapper.readTree(sourceBlocksJson);
            if (!root.isArray()) return sourceBlocksJson;
            ArrayNode out = objectMapper.createArrayNode();
            for (JsonNode block : root) {
                if (!block.isObject()) {
                    out.add(block);
                    continue;
                }
                ObjectNode copy = (ObjectNode) block.deepCopy();
                if (copy.has("props") && copy.get("props").isObject()) {
                    copy.set("props", translatePropsObject((ObjectNode) copy.get("props"), langCode));
                }
                out.add(copy);
            }
            return objectMapper.writeValueAsString(out);
        } catch (JsonProcessingException ex) {
            return sourceBlocksJson;
        }
    }

    private ObjectNode translatePropsObject(ObjectNode props, String langCode) {
        ObjectNode out = objectMapper.createObjectNode();
        Iterator<Map.Entry<String, JsonNode>> it = props.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            String key = entry.getKey();
            JsonNode val = entry.getValue();
            if (val.isTextual() && TRANSLATABLE_TEXT_KEYS.contains(key) && !val.asText().isBlank()) {
                out.put(key, translateSingleText(val.asText(), langCode));
            } else if (val.isObject()) {
                out.set(key, translatePropsObject((ObjectNode) val, langCode));
            } else if (val.isArray()) {
                ArrayNode arr = objectMapper.createArrayNode();
                for (JsonNode child : val) {
                    if (child.isObject()) {
                        arr.add(translatePropsObject((ObjectNode) child, langCode));
                    } else {
                        arr.add(child);
                    }
                }
                out.set(key, arr);
            } else {
                out.set(key, val);
            }
        }
        return out;
    }

    private String translateSingleText(String raw, String langCode) {
        if (raw == null || raw.isBlank()) return "";
        String prefix = "[" + langCode.toUpperCase(Locale.ROOT) + "] ";
        String stripped = raw.replaceFirst("^\\[[A-Z]{2,5}\\]\\s*", "");
        return prefix + SitePagePublishService.sanitizePlainText(stripped);
    }

    private int estimateWordCount(String title, String blocksJson) {
        StringBuilder sb = new StringBuilder();
        if (title != null) sb.append(title).append(' ');
        if (blocksJson != null) {
            try {
                JsonNode root = objectMapper.readTree(blocksJson);
                collectText(root, sb);
            } catch (JsonProcessingException ignored) {
            }
        }
        String text = sb.toString().trim();
        if (text.isEmpty()) return 0;
        String[] tokens = text.split("\\s+");
        return Math.max(tokens.length, text.length() / 4);
    }

    private void collectText(JsonNode node, StringBuilder out) {
        if (node == null) return;
        if (node.isTextual()) {
            out.append(node.asText()).append(' ');
        } else if (node.isArray()) {
            for (JsonNode c : node) collectText(c, out);
        } else if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> e = fields.next();
                if (TRANSLATABLE_TEXT_KEYS.contains(e.getKey()) || e.getValue().isContainerNode()) {
                    collectText(e.getValue(), out);
                }
            }
        }
    }

    private List<SiteLanguage> ensureDefaultLanguageSeeded(Site site, Long userId) {
        List<SiteLanguage> enabled = siteLanguageMapper.selectList(
                new LambdaQueryWrapper<SiteLanguage>()
                        .eq(SiteLanguage::getSiteId, site.getId())
                        .eq(SiteLanguage::getEnabled, 1)
                        .orderByDesc(SiteLanguage::getIsDefault)
                        .orderByAsc(SiteLanguage::getLangCode)
        );
        if (!enabled.isEmpty()) {
            return enabled;
        }
        String def = normalizeLangCode(site.getDefaultLanguage());
        SiteLanguage seeded = transactionTemplate.execute(status -> {
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            SiteLanguage existing = siteLanguageMapper.selectOne(
                    new LambdaQueryWrapper<SiteLanguage>()
                            .eq(SiteLanguage::getSiteId, site.getId())
                            .eq(SiteLanguage::getLangCode, def)
                            .last("LIMIT 1")
            );
            if (existing != null) {
                existing.setEnabled(1);
                existing.setIsDefault(1);
                existing.setUpdateTime(now);
                siteLanguageMapper.updateById(existing);
                return existing;
            }
            SiteLanguage sl = new SiteLanguage();
            sl.setWorkspaceId(site.getWorkspaceId());
            sl.setSiteId(site.getId());
            sl.setLangCode(def);
            sl.setLangName(SUPPORTED_LANGUAGES.getOrDefault(def, def));
            sl.setIsDefault(1);
            sl.setEnabled(1);
            sl.setCreateUserId(userId);
            sl.setUpdateUserId(userId);
            sl.setCreateTime(now);
            sl.setUpdateTime(now);
            sl.setIsDeleted(0);
            siteLanguageMapper.insert(sl);
            return sl;
        });
        return List.of(seeded);
    }

    private List<String> resolveTargetLanguages(List<String> requested, Set<String> enabledNonDefault) {
        if (requested == null || requested.isEmpty()) {
            return new ArrayList<>(enabledNonDefault);
        }
        List<String> out = new ArrayList<>();
        for (String r : requested) {
            String code = normalizeLangCode(r);
            if (enabledNonDefault.contains(code) && !out.contains(code)) {
                out.add(code);
            }
        }
        return out;
    }

    private SiteTranslationTask persistTask(
            Long workspaceId, Long siteId, Long pageId, int sourceVer, String reqKey,
            String taskMode, String status, int wordCount, int targetLangCount,
            List<String> succeeded, List<String> failed,
            long reserved, long settled, long released, String errorMsg, Long userId
    ) {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        SiteTranslationTask entity = new SiteTranslationTask();
        entity.setWorkspaceId(workspaceId);
        entity.setSiteId(siteId);
        entity.setPageId(pageId);
        entity.setSourceVersionNo(sourceVer);
        entity.setRequestKey(reqKey);
        entity.setTaskMode(taskMode);
        entity.setStatus(status);
        entity.setWordCount(wordCount);
        entity.setTargetLangCount(targetLangCount);
        entity.setSucceededLangsJson(toJson(succeeded));
        entity.setFailedLangsJson(toJson(failed));
        entity.setReservedCredits(reserved);
        entity.setSettledCredits(settled);
        entity.setReleasedCredits(released);
        entity.setErrorMessage(errorMsg == null ? "" : (errorMsg.length() > 500 ? errorMsg.substring(0, 500) : errorMsg));
        entity.setCreateUserId(userId);
        entity.setUpdateUserId(userId);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        entity.setIsDeleted(0);
        translationTaskMapper.insert(entity);
        return entity;
    }

    private SiteTranslationTask findTaskByRequestKey(Long workspaceId, String reqKey) {
        return translationTaskMapper.selectOne(
                new LambdaQueryWrapper<SiteTranslationTask>()
                        .eq(SiteTranslationTask::getWorkspaceId, workspaceId)
                        .eq(SiteTranslationTask::getRequestKey, reqKey)
                        .last("LIMIT 1")
        );
    }

    private SiteLanguageConfigResponse toLanguageConfigResponse(Site site, Workspace ws, List<SiteLanguage> enabled) {
        String defaultLang = normalizeLangCode(site.getDefaultLanguage());
        SiteLanguageConfigResponse resp = new SiteLanguageConfigResponse();
        resp.setSiteId(String.valueOf(site.getId()));
        resp.setDefaultLanguage(defaultLang);
        resp.setMaxLanguagesPerSite(ws == null || ws.getMaxLanguagesPerSite() == null ? 5 : ws.getMaxLanguagesPerSite());
        resp.setEnabledLanguages(enabled.stream()
                .map(l -> new SiteLanguageConfigResponse.LanguageItem(l.getLangCode(), l.getLangName(), l.getIsDefault() != null && l.getIsDefault() == 1))
                .toList());
        resp.setSupportedCatalog(SUPPORTED_LANGUAGES.entrySet().stream()
                .map(e -> new SiteLanguageConfigResponse.LanguageItem(e.getKey(), e.getValue(), e.getKey().equals(defaultLang)))
                .toList());
        return resp;
    }

    private PageTranslationOverviewResponse.TranslationItem toTranslationItem(SitePageTranslation entity) {
        PageTranslationOverviewResponse.TranslationItem dto = new PageTranslationOverviewResponse.TranslationItem();
        dto.setId(String.valueOf(entity.getId()));
        dto.setLangCode(entity.getLangCode());
        dto.setSourceVersionNo(entity.getSourceVersionNo() == null ? 0 : entity.getSourceVersionNo());
        dto.setPendingSourceVersionNo(entity.getPendingSourceVersionNo());
        dto.setTranslatedTitle(entity.getTranslatedTitle());
        dto.setTranslatedBlocksJson(entity.getTranslatedBlocksJson());
        dto.setStatus(entity.getStatus());
        dto.setManuallyEdited(entity.getIsManuallyEdited() != null && entity.getIsManuallyEdited() == 1);
        dto.setNeedsManualReview(entity.getNeedsManualReview() != null && entity.getNeedsManualReview() == 1);
        dto.setLastErrorMessage(entity.getLastErrorMessage());
        dto.setUpdateTime(entity.getUpdateTime());
        return dto;
    }

    private PageTranslationOverviewResponse.TaskItem toTaskItem(SiteTranslationTask entity, boolean newlyCreated, boolean sourcePublished) {
        PageTranslationOverviewResponse.TaskItem dto = new PageTranslationOverviewResponse.TaskItem();
        dto.setId(String.valueOf(entity.getId()));
        dto.setSourceVersionNo(entity.getSourceVersionNo() == null ? 0 : entity.getSourceVersionNo());
        dto.setRequestKey(entity.getRequestKey());
        dto.setTaskMode(entity.getTaskMode());
        dto.setStatus(entity.getStatus());
        dto.setWordCount(entity.getWordCount() == null ? 0 : entity.getWordCount());
        dto.setTargetLangCount(entity.getTargetLangCount() == null ? 0 : entity.getTargetLangCount());
        dto.setSucceededLanguages(parseStringList(entity.getSucceededLangsJson()));
        dto.setFailedLanguages(parseStringList(entity.getFailedLangsJson()));
        dto.setReservedCredits(entity.getReservedCredits() == null ? 0L : entity.getReservedCredits());
        dto.setSettledCredits(entity.getSettledCredits() == null ? 0L : entity.getSettledCredits());
        dto.setReleasedCredits(entity.getReleasedCredits() == null ? 0L : entity.getReleasedCredits());
        dto.setErrorMessage(entity.getErrorMessage());
        dto.setNewlyCreated(newlyCreated);
        dto.setSourcePublished(sourcePublished);
        dto.setCreateTime(entity.getCreateTime());
        return dto;
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private String toJson(Object val) {
        try {
            return objectMapper.writeValueAsString(val);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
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

    private String normalizeLangCode(String raw) {
        if (raw == null || raw.isBlank()) return "en";
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    private Long requireWorkspaceId(AuthPrincipal principal) {
        if (principal == null || principal.workspaceId() == null) {
            throw BusinessException.forbidden("当前账号未绑定工作空间");
        }
        return principal.workspaceId();
    }

    private record TranslatedContent(String title, String blocksJson) {}
}
