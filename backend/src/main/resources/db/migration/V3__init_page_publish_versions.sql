-- CJ CMS 1.0 页面发布版本快照与已发布字段（Issue #3 · Q6、Q49、Q58）
-- 遵循审计字段与逻辑删除规范，唯一索引包含 is_deleted

ALTER TABLE `site_page` ADD COLUMN `published_title` VARCHAR(128) DEFAULT NULL COMMENT '已发布页面标题快照，未发布时为空' AFTER `title`;
ALTER TABLE `site_page` ADD COLUMN `published_version_no` INT NOT NULL DEFAULT 0 COMMENT '当前线上发布版本号，0 表示尚未发布' AFTER `publish_status`;
ALTER TABLE `site_page` ADD COLUMN `last_published_time` DATETIME(3) DEFAULT NULL COMMENT '最近一次发布时间（UTC）' AFTER `published_version_no`;

CREATE TABLE IF NOT EXISTS `site_page_version` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT NOT NULL COMMENT '所属站点ID',
    `page_id` BIGINT NOT NULL COMMENT '所属页面ID',
    `version_no` INT NOT NULL COMMENT '递增发布版本号，从 1 开始',
    `title_snapshot` VARCHAR(128) NOT NULL COMMENT '发布时的页面标题快照',
    `path_snapshot` VARCHAR(128) NOT NULL COMMENT '发布时的访问路径快照',
    `theme_config_snapshot_json` TEXT NOT NULL COMMENT '发布时的站点主题配置快照 JSON',
    `blocks_snapshot_json` LONGTEXT NOT NULL COMMENT '发布时的区块内容快照 JSON',
    `publisher_id` BIGINT NOT NULL DEFAULT 0 COMMENT '发布人ID',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_page_version` (`page_id`, `version_no`, `is_deleted`),
    KEY `idx_site_page_version_site_page` (`workspace_id`, `site_id`, `page_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点页面发布版本快照表';
