-- V16: 自定义域名与证书（#63）、SEO/社交入口（#64）、Google Tag（#65）、逐页访问与来源分析（#66）、询盘转化看板（#67）与按站点时区导出（#68）

ALTER TABLE site ADD COLUMN seo_title_suffix VARCHAR(160) NOT NULL DEFAULT '' COMMENT '站点 SEO 标题后缀';
ALTER TABLE site ADD COLUMN seo_default_description VARCHAR(500) NOT NULL DEFAULT '' COMMENT '站点默认 SEO 描述';
ALTER TABLE site ADD COLUMN social_links_json TEXT NULL COMMENT '社交入口链接 JSON（WhatsApp/LinkedIn 等，不含脚本）';
ALTER TABLE site ADD COLUMN google_tag_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '按站点配置的 Google Tag ID（如 G-XXXX / GTM-XXXX）';
ALTER TABLE site ADD COLUMN google_tag_enabled TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否启用 Google Tag 0：停用 1：启用';

-- 1. 站点自定义域名与证书状态表（#63）
CREATE TABLE site_custom_domain (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    domain_name VARCHAR(255) NOT NULL COMMENT '自定义域名（小写去端口）',
    verification_token VARCHAR(128) NOT NULL COMMENT '域名归属 TXT 校验令牌',
    ownership_verified TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '归属验证 0：未验证 1：已验证',
    dns_status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'DNS 解析状态：PENDING、VERIFIED',
    ssl_status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'HTTPS 证书状态：PENDING、ACTIVE、REVOKED',
    is_primary TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否站点主域名 0：否 1：是',
    redirect_to_primary TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '非主域是否 301 跳转主域 0：否 1：是',
    verified_time DATETIME(3) NULL COMMENT '验证通过时间（UTC）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_custom_domain_name (domain_name, is_deleted),
    KEY idx_custom_domain_site (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点自定义域名与证书配置表';

-- 2. 站点逐页访问与来源分析事件表（#66-#68）
CREATE TABLE site_visit_event (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    visitor_id VARCHAR(128) NOT NULL COMMENT '匿名访客标识（用于跨日 UV 统计）',
    session_id VARCHAR(128) NOT NULL DEFAULT '' COMMENT '会话标识（用于站内跳转保留原始来源）',
    page_path VARCHAR(255) NOT NULL DEFAULT '/' COMMENT '访问页面路径',
    country_region VARCHAR(64) NOT NULL DEFAULT 'UNKNOWN' COMMENT '访客地区代码',
    device_type VARCHAR(32) NOT NULL DEFAULT 'DESKTOP' COMMENT '设备类型：DESKTOP、TABLET、MOBILE',
    referrer_host VARCHAR(255) NOT NULL DEFAULT '' COMMENT '来源域名（站内跳转自动继承首跳来源）',
    traffic_source VARCHAR(32) NOT NULL DEFAULT 'DIRECT' COMMENT '流量来源：DIRECT、SEARCH、SOCIAL、AI_REFERRAL、REFERRAL、CRAWLER',
    is_bot TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否爬虫 0：真实访客 1：爬虫',
    user_agent VARCHAR(512) NOT NULL DEFAULT '' COMMENT '访客 User-Agent',
    occurred_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '访问发生时间点（UTC 精确时间戳）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_visit_site_time (site_id, occurred_at),
    KEY idx_visit_ws_time (workspace_id, occurred_at),
    KEY idx_visit_session (site_id, session_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点访问明细与来源归因表';
