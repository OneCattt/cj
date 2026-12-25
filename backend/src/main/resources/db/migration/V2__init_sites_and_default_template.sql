-- CJ CMS 1.0 建站模板、站点与站点页面草稿表（Issue #2 · Q5、Q25、Q53、Q58、Q59、ADR-0005）
-- 遵循审计字段与逻辑删除规范，唯一索引包含 is_deleted

CREATE TABLE IF NOT EXISTS `site_template` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `code` VARCHAR(64) NOT NULL COMMENT '模板唯一编码',
    `name` VARCHAR(100) NOT NULL COMMENT '模板名称',
    `industry` VARCHAR(64) NOT NULL COMMENT '所属行业',
    `description` VARCHAR(255) DEFAULT '' COMMENT '模板简介',
    `is_default` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否默认模板 0：否 1：是',
    `theme_config_json` TEXT NOT NULL COMMENT '主题预设样式 JSON',
    `pages_snapshot_json` LONGTEXT NOT NULL COMMENT '模板预设页面与区块快照 JSON（建站时复制为独立副本）',
    `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE-启用，DISABLED-停用',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_template_code` (`code`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='建站模板表';

CREATE TABLE IF NOT EXISTS `site` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `name` VARCHAR(128) NOT NULL COMMENT '站点名称',
    `slug` VARCHAR(64) NOT NULL COMMENT '站点唯一标识（用于测试子域名）',
    `test_domain` VARCHAR(160) NOT NULL COMMENT '平台分配的免费测试子域名',
    `template_id` BIGINT DEFAULT NULL COMMENT '来源模板ID（仅记录来源，不随模板更新联动）',
    `template_code` VARCHAR(64) DEFAULT '' COMMENT '来源模板编码快照',
    `default_language` VARCHAR(16) NOT NULL DEFAULT 'en' COMMENT '访客站默认语言，默认英文',
    `timezone` VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai' COMMENT '站点时区，默认北京时间',
    `theme_config_json` TEXT NOT NULL COMMENT '站点独立主题配置副本 JSON',
    `service_status` VARCHAR(24) NOT NULL DEFAULT 'ACTIVE' COMMENT '服务状态：ACTIVE-正常，MANUAL_SUSPENDED-手工停服，EXPIRED_SUSPENDED-到期停服',
    `publish_status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT-未发布，PUBLISHED-已发布',
    `create_request_key` VARCHAR(128) DEFAULT NULL COMMENT '建站幂等请求键，可空',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_slug` (`slug`, `is_deleted`),
    UNIQUE KEY `uk_site_test_domain` (`test_domain`, `is_deleted`),
    UNIQUE KEY `uk_site_workspace_request_key` (`workspace_id`, `create_request_key`, `is_deleted`),
    KEY `idx_site_workspace` (`workspace_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外贸企业独立站点表';

CREATE TABLE IF NOT EXISTS `site_page` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT NOT NULL COMMENT '所属站点ID',
    `page_key` VARCHAR(64) NOT NULL COMMENT '页面标识，如 home、products、about、contact',
    `title` VARCHAR(128) NOT NULL COMMENT '页面标题',
    `path` VARCHAR(128) NOT NULL COMMENT '访问路径，如 /、/products',
    `is_home` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否首页 0：否 1：是',
    `draft_blocks_json` LONGTEXT NOT NULL COMMENT '草稿区块配置 JSON',
    `published_blocks_json` LONGTEXT DEFAULT NULL COMMENT '已发布区块快照 JSON，未发布时为空',
    `publish_status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT-未发布，PUBLISHED-已发布',
    `sort_order` INT NOT NULL DEFAULT 0 COMMENT '页面展示排序',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_page_path` (`site_id`, `path`, `is_deleted`),
    KEY `idx_site_page_workspace_site` (`workspace_id`, `site_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点页面草稿与发布快照表';

-- 预置默认建站模板（通用外贸默认模板）
INSERT INTO `site_template` (
    `id`, `code`, `name`, `industry`, `description`, `is_default`,
    `theme_config_json`, `pages_snapshot_json`, `status`,
    `update_user_id`, `create_user_id`, `is_deleted`
) VALUES (
    100001,
    'default-export',
    '通用外贸默认模板',
    '通用外贸',
    '包含首页、产品中心、关于我们与联系询盘四个基础页面，适合快速上线外贸独立站。',
    1,
    '{"primaryColor":"#1d4ed8","accentColor":"#0f172a","fontFamily":"Inter, sans-serif","surfaceColor":"#ffffff"}',
    '[{"pageKey":"home","title":"Home","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"hero-1","type":"hero-banner","props":{"headline":"Global Manufacturing Partner","subheadline":"Factory-direct supply with reliable quality and on-time delivery.","ctaText":"Request a Quote","ctaHref":"/contact"}},{"id":"featured-products-1","type":"product-grid","props":{"title":"Featured Products","limit":6}},{"id":"company-intro-1","type":"brand-story","props":{"title":"About Our Factory","summary":"ISO-certified production lines serving global B2B buyers."}},{"id":"inquiry-cta-1","type":"contact-cta","props":{"title":"Ready to source?","buttonText":"Send Inquiry"}}]},{"pageKey":"products","title":"Products","path":"/products","isHome":false,"sortOrder":2,"blocks":[{"id":"catalog-1","type":"product-catalog","props":{"title":"All Products","columnsDesktop":4,"columnsTablet":2,"columnsMobile":1}}]},{"pageKey":"about","title":"About Us","path":"/about","isHome":false,"sortOrder":3,"blocks":[{"id":"about-story-1","type":"brand-story","props":{"title":"Who We Are","summary":"Dedicated to quality export manufacturing and responsive service."}}]},{"pageKey":"contact","title":"Contact Us","path":"/contact","isHome":false,"sortOrder":4,"blocks":[{"id":"contact-form-1","type":"inquiry-form","props":{"title":"Send Us an Inquiry","submitText":"Submit Inquiry"}}]}]',
    'ACTIVE',
    0,
    0,
    0
);
