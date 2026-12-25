-- V12: 整站发布快照与回退（#28、#29）、全站公共区块（#31）、工作空间我的区块库（#32）

-- 1. 整站发布快照表（支持整站发布记录与整站原子回退，不影响询盘/积分/账号）
CREATE TABLE site_release_snapshot (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    release_no INT NOT NULL COMMENT '整站递增发布版本号',
    release_note VARCHAR(255) NOT NULL DEFAULT '' COMMENT '发布或回退备注',
    theme_config_snapshot_json LONGTEXT NOT NULL COMMENT '发布时站点主题配置快照 JSON',
    brand_snapshot_json LONGTEXT NULL COMMENT '发布时站点品牌快照 JSON',
    pages_snapshot_json LONGTEXT NOT NULL COMMENT '发布时全站已发布页面快照 JSON',
    products_snapshot_json LONGTEXT NOT NULL COMMENT '发布时全站已发布产品快照 JSON',
    articles_snapshot_json LONGTEXT NOT NULL COMMENT '发布时全站已发布文章快照 JSON',
    shared_blocks_snapshot_json LONGTEXT NOT NULL COMMENT '发布时全站公共区块快照 JSON',
    publisher_id BIGINT UNSIGNED DEFAULT '0' COMMENT '发布操作人 ID',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_release_no (site_id, release_no, is_deleted),
    KEY idx_site_release_ws_site (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='整站发布版本快照表';

-- 2. 全站公共区块表（共享页眉 header / 页脚 footer，发布后关联页同步，#31）
CREATE TABLE site_shared_block (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    slot_key VARCHAR(32) NOT NULL COMMENT '插槽类型：header 或 footer',
    name VARCHAR(128) NOT NULL COMMENT '公共区块名称',
    draft_config_json LONGTEXT NOT NULL COMMENT '草稿配置 JSON',
    published_config_json LONGTEXT NULL COMMENT '已发布配置快照 JSON',
    publish_status VARCHAR(32) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态：DRAFT、PUBLISHED',
    published_version_no INT NOT NULL DEFAULT 0 COMMENT '已发布版本号',
    last_published_time DATETIME(3) NULL COMMENT '最近发布时间（UTC）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_shared_block_slot (site_id, slot_key, is_deleted),
    KEY idx_site_shared_block_ws (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点全站公共区块表';

-- 3. 单页公共区块覆盖策略表（FOLLOW 跟随 / HIDDEN 隐藏 / DETACHED 解除关联独立编辑，#31）
CREATE TABLE site_page_shared_override (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    page_id BIGINT NOT NULL COMMENT '所属页面 ID',
    slot_key VARCHAR(32) NOT NULL COMMENT '插槽类型：header 或 footer',
    override_mode VARCHAR(32) NOT NULL DEFAULT 'FOLLOW' COMMENT '模式：FOLLOW、HIDDEN、DETACHED',
    detached_config_json LONGTEXT NULL COMMENT '解除关联后的单页独立配置 JSON',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_page_shared_override (page_id, slot_key, is_deleted),
    KEY idx_page_shared_override_site (workspace_id, site_id, page_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='单页公共区块覆盖配置表';

-- 4. 工作空间“我的区块”共享设计库表（仅本工作空间可见，#32）
CREATE TABLE workspace_saved_block (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    source_site_id BIGINT NULL COMMENT '来源站点 ID（用于判断是否跨站插入需重新绑定业务数据）',
    name VARCHAR(128) NOT NULL COMMENT '设计名称',
    category VARCHAR(64) NOT NULL DEFAULT 'custom' COMMENT '分类标签',
    block_type VARCHAR(64) NOT NULL COMMENT '区块类型',
    block_json LONGTEXT NOT NULL COMMENT '区块模板结构 JSON',
    preview_summary VARCHAR(255) NOT NULL DEFAULT '' COMMENT '预览摘要文案',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_ws_saved_block_ws (workspace_id, block_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作空间我的区块设计库表';
