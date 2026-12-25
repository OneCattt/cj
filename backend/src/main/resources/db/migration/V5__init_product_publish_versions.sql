-- CJ CMS 1.0 产品发布版本快照表（Issue #5 · Q6、Q11、Q49）
-- 遵循审计字段与逻辑删除规范，唯一索引包含 is_deleted

CREATE TABLE IF NOT EXISTS `site_product_version` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT NOT NULL COMMENT '所属站点ID',
    `product_id` BIGINT NOT NULL COMMENT '所属产品ID',
    `version_no` INT NOT NULL COMMENT '递增发布版本号，从 1 开始',
    `slug_snapshot` VARCHAR(128) NOT NULL COMMENT '发布时的产品路径标识快照',
    `name_snapshot` VARCHAR(160) NOT NULL COMMENT '发布时的产品名称快照',
    `model_no_snapshot` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '发布时的产品型号快照',
    `description_snapshot` LONGTEXT NOT NULL COMMENT '发布时的产品描述快照',
    `images_snapshot_json` TEXT NOT NULL COMMENT '发布时的产品图片快照 JSON',
    `publisher_id` BIGINT NOT NULL DEFAULT 0 COMMENT '发布人ID',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_product_version` (`product_id`, `version_no`, `is_deleted`),
    KEY `idx_site_product_version_ws_site` (`workspace_id`, `site_id`, `product_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点产品发布版本快照表';
