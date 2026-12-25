-- V10: 工作空间共享素材库/派生压缩图（#19、#20、#21）与文章内容管理（#22）

-- 1. 扩展 media_asset：文件夹、上传幂等键、原图尺寸、裁剪参数与派生压缩图（逐列 ALTER 兼容 H2 与 MySQL 8.4）
ALTER TABLE media_asset ADD COLUMN folder_name VARCHAR(128) NOT NULL DEFAULT '' COMMENT '文件夹名称（空串为根目录）';
ALTER TABLE media_asset ADD COLUMN upload_request_key VARCHAR(128) NULL COMMENT '上传幂等请求键（重试防重）';
ALTER TABLE media_asset ADD COLUMN compressed_storage_key VARCHAR(512) NULL COMMENT '派生压缩图存储键（不计入工作空间额度）';
ALTER TABLE media_asset ADD COLUMN compressed_content_type VARCHAR(64) NULL COMMENT '派生压缩图 MIME 类型';
ALTER TABLE media_asset ADD COLUMN compressed_size_bytes BIGINT NOT NULL DEFAULT 0 COMMENT '派生压缩图大小（字节，不计入额度）';
ALTER TABLE media_asset ADD COLUMN width INT NULL COMMENT '原图宽度（像素）';
ALTER TABLE media_asset ADD COLUMN height INT NULL COMMENT '原图高度（像素）';
ALTER TABLE media_asset ADD COLUMN crop_json VARCHAR(512) NULL COMMENT '裁剪参数快照 JSON（保留原图）';

CREATE UNIQUE INDEX uk_media_upload_req ON media_asset (workspace_id, upload_request_key, is_deleted);

-- 2. 站点文章分类表（#22）
CREATE TABLE site_article_category (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    name VARCHAR(128) NOT NULL COMMENT '文章分类名称',
    slug VARCHAR(128) NOT NULL COMMENT '站点内唯一分类路径标识',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '展示排序号（越小越靠前）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_art_cat_slug (site_id, slug, is_deleted),
    KEY idx_site_art_cat_ws_site (workspace_id, site_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点文章分类表';

-- 3. 站点文章表（草稿与已发布快照隔离，#22）
CREATE TABLE site_article (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    slug VARCHAR(128) NOT NULL COMMENT '站点内唯一文章路径标识',
    title VARCHAR(200) NOT NULL COMMENT '文章标题（草稿态）',
    summary VARCHAR(500) NOT NULL DEFAULT '' COMMENT '文章摘要（草稿态）',
    category_name VARCHAR(128) NOT NULL DEFAULT '' COMMENT '文章分类名称（草稿态）',
    tags_json TEXT NULL COMMENT '文章标签列表 JSON 数组（草稿态）',
    cover_image_asset_id BIGINT NULL COMMENT '封面图片素材 ID（草稿态）',
    body_content LONGTEXT NOT NULL COMMENT '文章正文内容（草稿态）',
    body_media_asset_ids_json TEXT NULL COMMENT '正文引用图片素材 ID 列表 JSON（草稿态）',
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT、PUBLISHED',
    published_version_no INT NOT NULL DEFAULT 0 COMMENT '当前线上发布版本号，0 表示未发布',
    published_snapshot_json LONGTEXT NULL COMMENT '已发布文章快照 JSON，未发布为空',
    last_published_time DATETIME(3) NULL COMMENT '最近一次发布时间（UTC）',
    create_request_key VARCHAR(128) NULL COMMENT '创建幂等请求键',
    version INT NOT NULL DEFAULT 0 COMMENT '草稿乐观锁版本号',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_article_slug (site_id, slug, is_deleted),
    KEY idx_site_article_ws_site (workspace_id, site_id, publish_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点文章表';

-- 4. 站点文章不可变发布版本表（#22）
CREATE TABLE site_article_version (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    article_id BIGINT NOT NULL COMMENT '所属文章 ID',
    version_no INT NOT NULL COMMENT '递增发布版本号',
    slug_snapshot VARCHAR(128) NOT NULL COMMENT '发布时路径标识快照',
    title_snapshot VARCHAR(200) NOT NULL COMMENT '发布时标题快照',
    summary_snapshot VARCHAR(500) NOT NULL DEFAULT '' COMMENT '发布时摘要快照',
    category_name_snapshot VARCHAR(128) NOT NULL DEFAULT '' COMMENT '发布时分类快照',
    tags_snapshot_json TEXT NULL COMMENT '发布时标签 JSON 快照',
    cover_image_asset_id BIGINT NULL COMMENT '发布时封面图片素材 ID',
    body_snapshot LONGTEXT NOT NULL COMMENT '发布时正文快照',
    publisher_id BIGINT UNSIGNED DEFAULT '0' COMMENT '发布人 ID',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_art_ver (article_id, version_no, is_deleted),
    KEY idx_site_art_ver_site (site_id, article_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点文章发布版本表';
