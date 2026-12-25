package com.cj.cms.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * CJ CMS 平台核心配置属性。
 */
@Component
@ConfigurationProperties(prefix = "cj")
public class CjProperties {

    /** 平台品牌配置 */
    private Brand brand = new Brand();

    /** 站点默认配置 */
    private SiteConfig site = new SiteConfig();

    /** 安全与令牌配置 */
    private Security security = new Security();

    /** 首次启动默认平台管理员初始化配置 */
    private Bootstrap bootstrap = new Bootstrap();

    /** 新工作空间默认资源额度配置（Q53） */
    private WorkspaceDefaults workspaceDefaults = new WorkspaceDefaults();

    /** 媒体文件本地存储配置（后续可平滑切换至对象存储） */
    private Storage storage = new Storage();

    /** 邮件提醒发送配置（Q57） */
    private Mail mail = new Mail();

    public Brand getBrand() {
        return brand;
    }

    public void setBrand(Brand brand) {
        this.brand = brand;
    }

    public SiteConfig getSite() {
        return site;
    }

    public void setSite(SiteConfig site) {
        this.site = site;
    }

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public Bootstrap getBootstrap() {
        return bootstrap;
    }

    public void setBootstrap(Bootstrap bootstrap) {
        this.bootstrap = bootstrap;
    }

    public WorkspaceDefaults getWorkspaceDefaults() {
        return workspaceDefaults;
    }

    public void setWorkspaceDefaults(WorkspaceDefaults workspaceDefaults) {
        this.workspaceDefaults = workspaceDefaults;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Mail getMail() {
        return mail;
    }

    public void setMail(Mail mail) {
        this.mail = mail;
    }

    /**
     * 平台品牌配置（Q52）。
     */
    public static class Brand {
        /** 平台显示名称，非空 */
        private String name = "CJ CMS";

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /**
     * 站点默认域名与运行配置（Q58）。
     */
    public static class SiteConfig {
        /** 平台免费测试子域名后缀，非空 */
        private String testDomainSuffix = "preview.cj-cms.local";

        public String getTestDomainSuffix() {
            return testDomainSuffix;
        }

        public void setTestDomainSuffix(String testDomainSuffix) {
            this.testDomainSuffix = testDomainSuffix;
        }
    }

    /**
     * 安全与 JWT 配置。
     */
    public static class Security {
        /** JWT 签名密钥，生产环境必须通过环境变量覆盖且不少于 32 字节 */
        private String jwtSecret = "cj-cms-dev-jwt-secret-key-please-override-in-production-2026";

        /** JWT 过期时长，单位：秒，默认 7 天 */
        private long jwtExpirationSeconds = 604800L;

        /** 允许跨域的前端源列表，逗号分隔 */
        private String corsAllowedOrigins = "http://localhost:5173,http://localhost:5174,http://localhost:3000";

        public String getJwtSecret() {
            return jwtSecret;
        }

        public void setJwtSecret(String jwtSecret) {
            this.jwtSecret = jwtSecret;
        }

        public long getJwtExpirationSeconds() {
            return jwtExpirationSeconds;
        }

        public void setJwtExpirationSeconds(long jwtExpirationSeconds) {
            this.jwtExpirationSeconds = jwtExpirationSeconds;
        }

        public String getCorsAllowedOrigins() {
            return corsAllowedOrigins;
        }

        public void setCorsAllowedOrigins(String corsAllowedOrigins) {
            this.corsAllowedOrigins = corsAllowedOrigins;
        }

        public List<String> getCorsAllowedOriginList() {
            return Arrays.stream(corsAllowedOrigins.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .toList();
        }
    }

    /**
     * 默认平台管理员引导配置。
     */
    public static class Bootstrap {
        /** 默认平台管理员登录名 */
        private String adminUsername = "admin";

        /** 默认平台管理员初始密码 */
        private String adminPassword = "Admin@123456";

        /** 默认平台管理员显示名称 */
        private String adminDisplayName = "平台管理员";

        public String getAdminUsername() {
            return adminUsername;
        }

        public void setAdminUsername(String adminUsername) {
            this.adminUsername = adminUsername;
        }

        public String getAdminPassword() {
            return adminPassword;
        }

        public void setAdminPassword(String adminPassword) {
            this.adminPassword = adminPassword;
        }

        public String getAdminDisplayName() {
            return adminDisplayName;
        }

        public void setAdminDisplayName(String adminDisplayName) {
            this.adminDisplayName = adminDisplayName;
        }
    }

    /**
     * 新工作空间默认额度（Q53）。
     */
    public static class WorkspaceDefaults {
        /** 默认最大站点数，单位：个 */
        private int maxSites = 1;

        /** 默认共享存储上限，单位：字节（默认 5 GB） */
        private long maxStorageBytes = 5368709120L;

        /** 单站最大域名数，单位：个 */
        private int maxDomainsPerSite = 3;

        /** 单站可启用语言数（含默认语言），单位：种 */
        private int maxLanguagesPerSite = 5;

        /** 新工作空间首次赠送 AI 积分，单位：积分 */
        private long initialAiCredits = 1000L;

        public int getMaxSites() {
            return maxSites;
        }

        public void setMaxSites(int maxSites) {
            this.maxSites = maxSites;
        }

        public long getMaxStorageBytes() {
            return maxStorageBytes;
        }

        public void setMaxStorageBytes(long maxStorageBytes) {
            this.maxStorageBytes = maxStorageBytes;
        }

        public int getMaxDomainsPerSite() {
            return maxDomainsPerSite;
        }

        public void setMaxDomainsPerSite(int maxDomainsPerSite) {
            this.maxDomainsPerSite = maxDomainsPerSite;
        }

        public int getMaxLanguagesPerSite() {
            return maxLanguagesPerSite;
        }

        public void setMaxLanguagesPerSite(int maxLanguagesPerSite) {
            this.maxLanguagesPerSite = maxLanguagesPerSite;
        }

        public long getInitialAiCredits() {
            return initialAiCredits;
        }

        public void setInitialAiCredits(long initialAiCredits) {
            this.initialAiCredits = initialAiCredits;
        }
    }

    /**
     * 媒体文件存储与上传校验配置。
     */
    public static class Storage {
        /** 本地媒体存储根目录，非空 */
        private String localDir = "./.local-data/media";

        /** 单张图片最大允许字节数，单位：字节，默认 10 MB */
        private long maxImageSizeBytes = 10L * 1024 * 1024;

        public String getLocalDir() {
            return localDir;
        }

        public void setLocalDir(String localDir) {
            this.localDir = localDir;
        }

        public long getMaxImageSizeBytes() {
            return maxImageSizeBytes;
        }

        public void setMaxImageSizeBytes(long maxImageSizeBytes) {
            this.maxImageSizeBytes = maxImageSizeBytes;
        }
    }

    /**
     * SMTP 邮件通知配置（Q57）。
     */
    public static class Mail {
        /** 是否启用真实 SMTP 邮件投递，未启用时投递标记失败并保留可重试任务 */
        private boolean enabled = false;

        /** 发件人邮箱地址 */
        private String from = "no-reply@cj-cms.local";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }
    }
}
