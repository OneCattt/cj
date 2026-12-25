-- CJ CMS 1.0 工作空间媒体素材与站点产品草稿表（Issue #4 · Q6、Q42、Q48、Q54）
-- 遵循审计字段与逻辑删除规范，唯一索引包含 is_deleted

CREATE TABLE IF NOT EXISTS `media_asset` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT DEFAULT NULL COMMENT '上传来源站点ID，可空',
    `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
    `content_type` VARCHAR(100) NOT NULL COMMENT '文件 MIME 类型',
    `file_size_bytes` BIGINT NOT NULL COMMENT '原始文件大小（字节）',
    `storage_key` VARCHAR(255) NOT NULL COMMENT '底层存储相对路径键',
    `sha256` VARCHAR(64) DEFAULT NULL COMMENT '文件 SHA-256 摘要',
    `is_public` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '公开标记 0：仅工作空间私有 1：允许公开访问',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    KEY `idx_media_asset_workspace` (`workspace_id`, `is_deleted`),
    KEY `idx_media_asset_workspace_site` (`workspace_id`, `site_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作空间媒体素材表';

CREATE TABLE IF NOT EXISTS `site_product` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT NOT NULL COMMENT '所属站点ID',
    `slug` VARCHAR(128) NOT NULL COMMENT '站点内唯一产品路径标识',
    `name` VARCHAR(160) NOT NULL COMMENT '产品名称（草稿态）',
    `model_no` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '产品型号（草稿态）',
    `description` LONGTEXT NOT NULL COMMENT '产品描述（草稿态纯文本）',
    `images_json` TEXT NOT NULL COMMENT '产品草稿图片列表 JSON',
    `publish_status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT-未发布，PUBLISHED-已发布',
    `published_version_no` INT NOT NULL DEFAULT 0 COMMENT '当前线上发布版本号，0 表示尚未发布',
    `published_snapshot_json` LONGTEXT DEFAULT NULL COMMENT '已发布产品快照 JSON，未发布时为空',
    `last_published_time` DATETIME(3) DEFAULT NULL COMMENT '最近一次发布时间（UTC）',
    `create_request_key` VARCHAR(128) DEFAULT NULL COMMENT '创建幂等请求键，可空',
    `version` INT NOT NULL DEFAULT 0 COMMENT '草稿乐观锁版本号',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_product_slug` (`site_id`, `slug`, `is_deleted`),
    UNIQUE KEY `uk_site_product_req_key` (`site_id`, `create_request_key`, `is_deleted`),
    KEY `idx_site_product_ws_site` (`workspace_id`, `site_id`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点产品草稿与发布表';
