package com.cj.cms.controller;

import com.cj.cms.common.ApiResponse;
import com.cj.cms.dto.PageTranslationOverviewResponse;
import com.cj.cms.dto.PublishOrRetryTranslationRequest;
import com.cj.cms.dto.SiteLanguageConfigResponse;
import com.cj.cms.dto.UpdateManualTranslationRequest;
import com.cj.cms.dto.UpdateSiteLanguagesRequest;
import com.cj.cms.security.AuthPrincipal;
import com.cj.cms.service.SiteMultilingualService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作空间多语言配置、发布增量翻译、人工校订与失败重试接口（Issues #60–#62）。
 */
@RestController
@RequestMapping("/api/workspace/sites/{siteId}")
public class WorkspaceMultilingualController {

    private final SiteMultilingualService multilingualService;

    public WorkspaceMultilingualController(SiteMultilingualService multilingualService) {
        this.multilingualService = multilingualService;
    }

    /** #60：查询站点启用语言与上限 */
    @GetMapping("/languages")
    public ApiResponse<SiteLanguageConfigResponse> getSiteLanguages(
            @PathVariable Long siteId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(multilingualService.getSiteLanguages(siteId, principal));
    }

    /** #60：更新站点启用语言列表（默认英语必选，不超过上限） */
    @PutMapping("/languages")
    public ApiResponse<SiteLanguageConfigResponse> updateSiteLanguages(
            @PathVariable Long siteId,
            @Valid @RequestBody UpdateSiteLanguagesRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("站点语言配置已保存", multilingualService.updateSiteLanguages(siteId, request, principal));
    }

    /** #61：获取页面发布前字词与积分预估及当前各语种译文状态 */
    @GetMapping("/pages/{pageId}/translations")
    public ApiResponse<PageTranslationOverviewResponse> getPageTranslations(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok(multilingualService.getPageTranslationOverview(siteId, pageId, principal));
    }

    /** #61：源语言先发布并逐语言增量翻译（仅结算成功语种，余额不足不阻止源文上线） */
    @PostMapping("/pages/{pageId}/publish-with-translation")
    public ApiResponse<PageTranslationOverviewResponse.TaskItem> publishWithTranslation(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody PublishOrRetryTranslationRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("源语言发布与增量翻译已处理", multilingualService.publishAndTranslate(siteId, pageId, request, principal));
    }

    /** #62：仅重试失败语言（不改已成功译文，源文变化后旧重试 409 防覆盖且不扣费） */
    @PostMapping("/pages/{pageId}/translations/retry")
    public ApiResponse<PageTranslationOverviewResponse.TaskItem> retryFailedLanguages(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @Valid @RequestBody PublishOrRetryTranslationRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("失败语言重试已执行", multilingualService.retryFailedLanguages(siteId, pageId, request, principal));
    }

    /** #62：人工校订指定语种译文（标记人工校订并清除待复核提醒） */
    @PutMapping("/pages/{pageId}/translations/{langCode}")
    public ApiResponse<PageTranslationOverviewResponse.TranslationItem> saveManualTranslation(
            @PathVariable Long siteId,
            @PathVariable Long pageId,
            @PathVariable String langCode,
            @Valid @RequestBody UpdateManualTranslationRequest request,
            @AuthenticationPrincipal AuthPrincipal principal
    ) {
        return ApiResponse.ok("译文校订已保存上线", multilingualService.saveManualTranslation(siteId, pageId, langCode, request, principal));
    }
}
