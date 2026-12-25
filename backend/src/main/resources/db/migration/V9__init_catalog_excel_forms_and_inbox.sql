-- V9: 产品分类/标签/规格（#14、#15）、自定义联系表单（#16）与跨站询盘箱星标/表单字段快照（#17、#18）

-- 1. 扩展 site_product 草稿态分类、标签与规格字段（逐列 ALTER 兼容 H2 与 MySQL 8.4）
ALTER TABLE site_product ADD COLUMN category_name VARCHAR(128) NOT NULL DEFAULT '' COMMENT '产品分类名称（草稿态）';
ALTER TABLE site_product ADD COLUMN tags_json TEXT NULL COMMENT '产品标签列表 JSON 数组（草稿态）';
ALTER TABLE site_product ADD COLUMN specs_json LONGTEXT NULL COMMENT '产品规格列表 JSON 数组（草稿态）';

-- 2. 扩展 site_product_version 发布版本快照字段
ALTER TABLE site_product_version ADD COLUMN category_name_snapshot VARCHAR(128) NOT NULL DEFAULT '' COMMENT '发布时分类名称快照';
ALTER TABLE site_product_version ADD COLUMN tags_snapshot_json TEXT NULL COMMENT '发布时标签 JSON 快照';
ALTER TABLE site_product_version ADD COLUMN specs_snapshot_json LONGTEXT NULL COMMENT '发布时规格 JSON 快照';

-- 3. 站点产品分类表（支持显式维护分类与识别空分类状态，#14）
CREATE TABLE site_product_category (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    name VARCHAR(128) NOT NULL COMMENT '分类名称',
    slug VARCHAR(128) NOT NULL COMMENT '站点内唯一分类路径标识',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '展示排序号（越小越靠前）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_prod_cat_slug (site_id, slug, is_deleted),
    KEY idx_site_prod_cat_ws_site (workspace_id, site_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点产品分类表';

-- 4. 站点自定义联系表单表（草稿与发布快照隔离，#16）
CREATE TABLE site_contact_form (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    form_key VARCHAR(64) NOT NULL COMMENT '站点内唯一表单标识（默认联系表单为 contact）',
    name VARCHAR(128) NOT NULL COMMENT '表单名称',
    draft_fields_json LONGTEXT NOT NULL COMMENT '表单草稿字段定义 JSON 数组',
    published_fields_json LONGTEXT NULL COMMENT '表单已发布字段定义 JSON 快照，未发布为空',
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT、PUBLISHED',
    published_version_no INT NOT NULL DEFAULT 0 COMMENT '当前已发布版本号，0 表示未发布',
    last_published_time DATETIME(3) NULL COMMENT '最近一次发布时间（UTC）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_contact_form_key (site_id, form_key, is_deleted),
    KEY idx_site_contact_form_ws_site (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点自定义联系表单表';

-- 5. 扩展 site_inquiry 表单快照与星标字段（#16、#17、#18）
ALTER TABLE site_inquiry ADD COLUMN form_id BIGINT NULL COMMENT '关联联系表单 ID，默认产品询盘可空';
ALTER TABLE site_inquiry ADD COLUMN form_key VARCHAR(64) NOT NULL DEFAULT 'product_inquiry' COMMENT '表单标识快照';
ALTER TABLE site_inquiry ADD COLUMN form_name_snapshot VARCHAR(128) NOT NULL DEFAULT '产品询盘表单' COMMENT '提交时表单名称快照';
ALTER TABLE site_inquiry ADD COLUMN form_version_snapshot INT NOT NULL DEFAULT 0 COMMENT '提交时表单版本号快照';
ALTER TABLE site_inquiry ADD COLUMN custom_fields_snapshot_json LONGTEXT NULL COMMENT '提交时自定义字段值快照 JSON';
ALTER TABLE site_inquiry ADD COLUMN starred TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '星标标记 0：未星标 1：已星标';
