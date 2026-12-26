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

    /** Next.js 访客站按需缓存刷新回调配置（Issue #79） */
    private Website website = new Website();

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

    public Website getWebsite() {
        return website;
    }

    public void setWebsite(Website website) {
        this.website = website;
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
     * 媒体文件存储与上传校验配置（支持本地与私有 Cloudflare R2 / S3 兼容对象存储 + 公开展示图 CDN 分离，Issue #78）。
     */
    public static class Storage {
        /** 存储模式：local（默认本地磁盘）或 r2（私有 R2 桶 + 独立已发布展示图桶/CDN） */
        private String mode = "local";

        /** 本地媒体存储根目录，非空 */
        private String localDir = "./.local-data/media";

        /** 单张图片最大允许字节数，单位：字节，默认 10 MB */
        private long maxImageSizeBytes = 10L * 1024 * 1024;

        /** R2 / S3 兼容终端地址，例如 https://<account>.r2.cloudflarestorage.com */
        private String r2Endpoint = "";

        /** S3 SigV4 签名区域（Cloudflare R2 固定为 auto） */
        private String r2Region = "auto";

        /** R2 访问密钥 ID（严禁明文打印至日志） */
        private String r2AccessKeyId = "";

        /** R2 访问密钥 Secret（严禁明文打印至日志） */
        private String r2SecretAccessKey = "";

        /** 私有原图与草稿派生图桶名称（永不公开） */
        private String r2PrivateBucket = "cj-private-media";

        /** 独立已发布展示图桶名称（仅存放按站点与不可变版本发布的派生展示图） */
        private String r2PublicBucket = "cj-published-display";

        /** 已发布展示图 CDN 域名基址（仅绑定 r2PublicBucket，例如 https://cdn.example.com） */
        private String cdnBaseUrl = "";

        /** 试点启用 CDN 分发的站点 ID 列表（逗号分隔；留空表示 r2+cdnBaseUrl 启用时覆盖全部站点） */
        private String cdnPilotSiteIds = "";

        /** 是否已落实撤图/停服/换绑后的 CDN 失效保障（false 时继续受控回源，绝不绕过鉴权） */
        private boolean cdnRevocationGuaranteed = false;

        /** R2 模式下是否同步保留本地副本，确保切回 local 模式后新上传图片仍立即可读 */
        private boolean dualWriteLocalOnR2 = true;

        /** R2 单次 HTTP 调用超时时间，单位：毫秒 */
        private long r2TimeoutMs = 5000L;

        /** R2 写入/读取网络或 5xx 失败最大重试次数 */
        private int r2MaxRetries = 2;

        public String getMode() {
            return mode;
        }

        public void setMode(String mode) {
            this.mode = mode;
        }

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

        public String getR2Endpoint() {
            return r2Endpoint;
        }

        public void setR2Endpoint(String r2Endpoint) {
            this.r2Endpoint = r2Endpoint;
        }

        public String getR2Region() {
            return r2Region;
        }

        public void setR2Region(String r2Region) {
            this.r2Region = r2Region;
        }

        public String getR2AccessKeyId() {
            return r2AccessKeyId;
        }

        public void setR2AccessKeyId(String r2AccessKeyId) {
            this.r2AccessKeyId = r2AccessKeyId;
        }

        public String getR2SecretAccessKey() {
            return r2SecretAccessKey;
        }

        public void setR2SecretAccessKey(String r2SecretAccessKey) {
            this.r2SecretAccessKey = r2SecretAccessKey;
        }

        public String getR2PrivateBucket() {
            return r2PrivateBucket;
        }

        public void setR2PrivateBucket(String r2PrivateBucket) {
            this.r2PrivateBucket = r2PrivateBucket;
        }

        public String getR2PublicBucket() {
            return r2PublicBucket;
        }

        public void setR2PublicBucket(String r2PublicBucket) {
            this.r2PublicBucket = r2PublicBucket;
        }

        public String getCdnBaseUrl() {
            return cdnBaseUrl;
        }

        public void setCdnBaseUrl(String cdnBaseUrl) {
            this.cdnBaseUrl = cdnBaseUrl;
        }

        public String getCdnPilotSiteIds() {
            return cdnPilotSiteIds;
        }

        public void setCdnPilotSiteIds(String cdnPilotSiteIds) {
            this.cdnPilotSiteIds = cdnPilotSiteIds;
        }

        public boolean isCdnRevocationGuaranteed() {
            return cdnRevocationGuaranteed;
        }

        public void setCdnRevocationGuaranteed(boolean cdnRevocationGuaranteed) {
            this.cdnRevocationGuaranteed = cdnRevocationGuaranteed;
        }

        public boolean isDualWriteLocalOnR2() {
            return dualWriteLocalOnR2;
        }

        public void setDualWriteLocalOnR2(boolean dualWriteLocalOnR2) {
            this.dualWriteLocalOnR2 = dualWriteLocalOnR2;
        }

        public long getR2TimeoutMs() {
            return r2TimeoutMs;
        }

        public void setR2TimeoutMs(long r2TimeoutMs) {
            this.r2TimeoutMs = r2TimeoutMs;
        }

        public int getR2MaxRetries() {
            return r2MaxRetries;
        }

        public void setR2MaxRetries(int r2MaxRetries) {
            this.r2MaxRetries = r2MaxRetries;
        }

        /** 是否处于 R2 远端对象存储模式 */
        public boolean isR2Mode() {
            return "r2".equalsIgnoreCase(mode) && r2Endpoint != null && !r2Endpoint.isBlank();
        }

        /** 判断指定站点是否在 CDN 试点范围内 */
        public boolean isSiteInCdnPilot(Long siteId) {
            if (siteId == null) {
                return false;
            }
            if (cdnPilotSiteIds == null || cdnPilotSiteIds.isBlank()) {
                return true;
            }
            String target = String.valueOf(siteId);
            return Arrays.stream(cdnPilotSiteIds.split(","))
                    .map(String::trim)
                    .anyMatch(target::equals);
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

    /**
     * Next.js 访客站内部按需刷新（Revalidate）配置（Issue #79）。
     */
    public static class Website {
        /** 访客站内部回调基址（留空时不主动推送 HTTP 回调，仍通过 cacheEpoch 原子切换） */
        private String internalUrl = "";

        /** 内部按需刷新鉴权密钥（通过 X-Revalidate-Secret 请求头传递，严禁明文入日志） */
        private String revalidateSecret = "cj-revalidate-dev-secret";

        /** 单次按需刷新回调超时时间，单位：毫秒 */
        private long revalidateTimeoutMs = 3000L;

        public String getInternalUrl() {
            return internalUrl;
        }

        public void setInternalUrl(String internalUrl) {
            this.internalUrl = internalUrl;
        }

        public String getRevalidateSecret() {
            return revalidateSecret;
        }

        public void setRevalidateSecret(String revalidateSecret) {
            this.revalidateSecret = revalidateSecret;
        }

        public long getRevalidateTimeoutMs() {
            return revalidateTimeoutMs;
        }

        public void setRevalidateTimeoutMs(long revalidateTimeoutMs) {
            this.revalidateTimeoutMs = revalidateTimeoutMs;
        }
    }
}
