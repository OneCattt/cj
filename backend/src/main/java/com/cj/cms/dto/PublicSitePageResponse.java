package com.cj.cms.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 访客公开站点解析响应，仅包含已发布版本的展示数据，绝不返回草稿或未发布页面（Q6、Q49、Q58）。
 */
public class PublicSitePageResponse {

    /** 站点 ID（字符串格式），非空 */
    private String siteId;

    /** 站点名称，非空 */
    private String siteName;

    /** 命中的访问域名（不含端口），非空 */
    private String host;

    /** 站点默认语言代码，如 en */
    private String defaultLanguage;

    /** 站点时区，如 Asia/Shanghai */
    private String timezone;

    /** 站点主题配置 JSON，非空 */
    private String themeConfigJson;

    /** 客户独立站已发布品牌与联系方式快照 JSON，未发布时为空（Q52） */
    private String siteBrandJson;

    /** 页面标识，如 home */
    private String pageKey;

    /** 已发布页面标题，非空 */
    private String title;

    /** 已发布访问路径，如 / */
    private String path;

    /** 已发布版本号，大于等于 1 */
    private int publishedVersionNo;

    /** 已发布区块快照 JSON，非空 */
    private String blocksJson;

    /** 最近发布时间（UTC） */
    private LocalDateTime lastPublishedTime;

    /** 当前站点已发布的导航页面列表（不含未发布页面） */
    private List<NavItem> navPages;

    /** 当前站点已发布产品摘要（供首页推荐产品区块展示，不含草稿产品） */
    private List<PublicProductListResponse.ProductItem> featuredProducts;

    /** 当前站点已发布文章摘要（供文章列表与精选区块展示，不含草稿文章，Issue #39） */
    private List<PublicArticleListResponse.ArticleItem> featuredArticles;

    /** 当前站点已发布的默认联系表单快照（供联系页交互式表单渲染，未发布时为空，Issue #16） */
    private PublicContactFormResponse contactForm;

    /** 当前页面生效的公共页眉配置 JSON（FOLLOW/DETACHED 时有值，HIDDEN 时为空，Issue #31） */
    private String sharedHeaderJson;

    /** 当前页面是否单页隐藏公共页眉（Issue #31） */
    private boolean sharedHeaderHidden;

    /** 当前页面生效的公共页脚配置 JSON（Issue #31） */
    private String sharedFooterJson;

    /** 当前页面是否单页隐藏公共页脚（Issue #31） */
    private boolean sharedFooterHidden;

    /** 当前站点已启用的语言列表（Issue #60） */
    private List<SiteLanguageConfigResponse.LanguageItem> enabledLanguages;

    /** 访客请求的语言编码（Issue #60） */
    private String requestedLanguage;

    /** 实际返回内容所使用的语言编码（缺译时回退站点默认语言，Issue #60） */
    private String resolvedLanguage;

    /** 本次是否触发缺译回退默认语言（Issue #60） */
    private boolean languageFallbackUsed;

    /** 若当前访问的是非主域且开启了跳转主域，此处返回目标主域名，供网关/前端 301 跳转（Issue #63） */
    private String primaryRedirectHost;

    /** 页面规范链接 Canonical URL（Issue #64） */
    private String canonicalUrl;

    /** 页面 SEO 标题（Issue #64） */
    private String seoTitle;

    /** 页面 SEO 描述（Issue #64） */
    private String seoDescription;

    /** 站点社交入口链接 JSON（Issue #64） */
    private String socialLinksJson;

    /** 站点启用的 Google Tag ID（未启用或未配置时为空，绝不串站，Issue #65） */
    private String googleTagId;

    public String getSiteId() {
        return siteId;
    }

    public void setSiteId(String siteId) {
        this.siteId = siteId;
    }

    public String getSiteName() {
        return siteName;
    }

    public void setSiteName(String siteName) {
        this.siteName = siteName;
    }

    public String getHost() {
        return host;
    }

    public void setHost(String host) {
        this.host = host;
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    public void setDefaultLanguage(String defaultLanguage) {
        this.defaultLanguage = defaultLanguage;
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getThemeConfigJson() {
        return themeConfigJson;
    }

    public void setThemeConfigJson(String themeConfigJson) {
        this.themeConfigJson = themeConfigJson;
    }

    public String getSiteBrandJson() {
        return siteBrandJson;
    }

    public void setSiteBrandJson(String siteBrandJson) {
        this.siteBrandJson = siteBrandJson;
    }

    public String getPageKey() {
        return pageKey;
    }

    public void setPageKey(String pageKey) {
        this.pageKey = pageKey;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public int getPublishedVersionNo() {
        return publishedVersionNo;
    }

    public void setPublishedVersionNo(int publishedVersionNo) {
        this.publishedVersionNo = publishedVersionNo;
    }

    public String getBlocksJson() {
        return blocksJson;
    }

    public void setBlocksJson(String blocksJson) {
        this.blocksJson = blocksJson;
    }

    public LocalDateTime getLastPublishedTime() {
        return lastPublishedTime;
    }

    public void setLastPublishedTime(LocalDateTime lastPublishedTime) {
        this.lastPublishedTime = lastPublishedTime;
    }

    public List<NavItem> getNavPages() {
        return navPages;
    }

    public void setNavPages(List<NavItem> navPages) {
        this.navPages = navPages;
    }

    public List<PublicProductListResponse.ProductItem> getFeaturedProducts() {
        return featuredProducts;
    }

    public void setFeaturedProducts(List<PublicProductListResponse.ProductItem> featuredProducts) {
        this.featuredProducts = featuredProducts;
    }

    public List<PublicArticleListResponse.ArticleItem> getFeaturedArticles() {
        return featuredArticles;
    }

    public void setFeaturedArticles(List<PublicArticleListResponse.ArticleItem> featuredArticles) {
        this.featuredArticles = featuredArticles;
    }

    public PublicContactFormResponse getContactForm() {
        return contactForm;
    }

    public void setContactForm(PublicContactFormResponse contactForm) {
        this.contactForm = contactForm;
    }

    public String getSharedHeaderJson() {
        return sharedHeaderJson;
    }

    public void setSharedHeaderJson(String sharedHeaderJson) {
        this.sharedHeaderJson = sharedHeaderJson;
    }

    public boolean isSharedHeaderHidden() {
        return sharedHeaderHidden;
    }

    public void setSharedHeaderHidden(boolean sharedHeaderHidden) {
        this.sharedHeaderHidden = sharedHeaderHidden;
    }

    public String getSharedFooterJson() {
        return sharedFooterJson;
    }

    public void setSharedFooterJson(String sharedFooterJson) {
        this.sharedFooterJson = sharedFooterJson;
    }

    public boolean isSharedFooterHidden() {
        return sharedFooterHidden;
    }

    public void setSharedFooterHidden(boolean sharedFooterHidden) {
        this.sharedFooterHidden = sharedFooterHidden;
    }

    public List<SiteLanguageConfigResponse.LanguageItem> getEnabledLanguages() {
        return enabledLanguages;
    }

    public void setEnabledLanguages(List<SiteLanguageConfigResponse.LanguageItem> enabledLanguages) {
        this.enabledLanguages = enabledLanguages;
    }

    public String getRequestedLanguage() {
        return requestedLanguage;
    }

    public void setRequestedLanguage(String requestedLanguage) {
        this.requestedLanguage = requestedLanguage;
    }

    public String getResolvedLanguage() {
        return resolvedLanguage;
    }

    public void setResolvedLanguage(String resolvedLanguage) {
        this.resolvedLanguage = resolvedLanguage;
    }

    public boolean isLanguageFallbackUsed() {
        return languageFallbackUsed;
    }

    public void setLanguageFallbackUsed(boolean languageFallbackUsed) {
        this.languageFallbackUsed = languageFallbackUsed;
    }

    public String getPrimaryRedirectHost() {
        return primaryRedirectHost;
    }

    public void setPrimaryRedirectHost(String primaryRedirectHost) {
        this.primaryRedirectHost = primaryRedirectHost;
    }

    public String getCanonicalUrl() {
        return canonicalUrl;
    }

    public void setCanonicalUrl(String canonicalUrl) {
        this.canonicalUrl = canonicalUrl;
    }

    public String getSeoTitle() {
        return seoTitle;
    }

    public void setSeoTitle(String seoTitle) {
        this.seoTitle = seoTitle;
    }

    public String getSeoDescription() {
        return seoDescription;
    }

    public void setSeoDescription(String seoDescription) {
        this.seoDescription = seoDescription;
    }

    public String getSocialLinksJson() {
        return socialLinksJson;
    }

    public void setSocialLinksJson(String socialLinksJson) {
        this.socialLinksJson = socialLinksJson;
    }

    public String getGoogleTagId() {
        return googleTagId;
    }

    public void setGoogleTagId(String googleTagId) {
        this.googleTagId = googleTagId;
    }

    /**
     * 公开站点导航项（仅已发布页面）。
     */
    public static class NavItem {

        /** 已发布页面标题，非空 */
        private String title;

        /** 页面路径，非空 */
        private String path;

        public NavItem() {
        }

        public NavItem(String title, String path) {
            this.title = title;
            this.path = path;
        }

        public String getTitle() {
            return title;
        }

        public void setTitle(String title) {
            this.title = title;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }
}
