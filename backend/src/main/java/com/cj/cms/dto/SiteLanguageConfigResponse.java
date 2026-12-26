package com.cj.cms.dto;

import java.util.List;

/**
 * 站点启用语言配置与支持目录视图响应（Issue #60 · Q18、Q25、Q53）。
 */
public class SiteLanguageConfigResponse {

    /** 站点 ID */
    private String siteId;
    /** 站点默认语言编码（默认 en） */
    private String defaultLanguage;
    /** 当前工作空间允许每站启用的最大语言数（含默认语言，默认 5） */
    private int maxLanguagesPerSite;
    /** 当前已启用的语言列表 */
    private List<LanguageItem> enabledLanguages;
    /** 平台支持的可选语言目录 */
    private List<LanguageItem> supportedCatalog;

    public String getSiteId() { return siteId; }
    public void setSiteId(String siteId) { this.siteId = siteId; }
    public String getDefaultLanguage() { return defaultLanguage; }
    public void setDefaultLanguage(String defaultLanguage) { this.defaultLanguage = defaultLanguage; }
    public int getMaxLanguagesPerSite() { return maxLanguagesPerSite; }
    public void setMaxLanguagesPerSite(int maxLanguagesPerSite) { this.maxLanguagesPerSite = maxLanguagesPerSite; }
    public List<LanguageItem> getEnabledLanguages() { return enabledLanguages; }
    public void setEnabledLanguages(List<LanguageItem> enabledLanguages) { this.enabledLanguages = enabledLanguages; }
    public List<LanguageItem> getSupportedCatalog() { return supportedCatalog; }
    public void setSupportedCatalog(List<LanguageItem> supportedCatalog) { this.supportedCatalog = supportedCatalog; }

    /** 单项语言元数据 */
    public static class LanguageItem {
        /** 语言编码 */
        private String langCode;
        /** 语言显示名称 */
        private String langName;
        /** 是否站点默认语言 */
        private boolean isDefault;

        public LanguageItem() {}

        public LanguageItem(String langCode, String langName, boolean isDefault) {
            this.langCode = langCode;
            this.langName = langName;
            this.isDefault = isDefault;
        }

        public String getLangCode() { return langCode; }
        public void setLangCode(String langCode) { this.langCode = langCode; }
        public String getLangName() { return langName; }
        public void setLangName(String langName) { this.langName = langName; }
        public boolean isDefault() { return isDefault; }
        public void setDefault(boolean isDefault) { this.isDefault = isDefault; }
    }
}
