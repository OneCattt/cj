-- V17: 公开媒体有效发布引用索引表（Issue #75）
-- 消除每张公开图片请求全量扫描全站产品/文章发布快照的 O(N) 开销，改为按 (site_id, asset_id, is_deleted) O(1) 精确授权查询。

CREATE TABLE site_public_media_ref (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    asset_id BIGINT NOT NULL COMMENT '媒体素材 ID',
    source_type VARCHAR(32) NOT NULL COMMENT '发布来源类型：PRODUCT、ARTICLE',
    source_id BIGINT NOT NULL COMMENT '来源实体 ID（产品 ID 或文章 ID）',
    published_version_no INT NOT NULL DEFAULT 1 COMMENT '来源当前已发布版本号',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_public_media_lookup (site_id, asset_id, is_deleted),
    KEY idx_public_media_source (site_id, source_type, source_id, is_deleted),
    KEY idx_public_media_ws (workspace_id, site_id, is_deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点公开媒体有效发布引用索引表';
