-- V11: 页面草稿乐观锁版本（#24）、多页面主题预设（#26）与页面路径重定向（#27）

-- 1. 扩展 site_page 草稿乐观锁版本号（防止旧窗口/延迟请求覆盖较新修改）
ALTER TABLE site_page ADD COLUMN draft_version INT NOT NULL DEFAULT 0 COMMENT '草稿乐观锁版本号，每次保存递增';

-- 2. 站点主题预设表（仅保存预设不影响访客，启用后多页一致且不丢草稿，#26）
CREATE TABLE site_theme_preset (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    name VARCHAR(128) NOT NULL COMMENT '主题预设名称',
    theme_config_json LONGTEXT NOT NULL COMMENT '主题字体、配色与圆角配置 JSON',
    is_active TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否当前启用主题 0：否 1：是',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_site_theme_preset_ws_site (workspace_id, site_id, is_active)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点主题预设表';

-- 3. 站点页面路径重定向表（支持 301/302，同站点防重防环，跨站点互不影响，#27）
CREATE TABLE site_redirect (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    source_path VARCHAR(255) NOT NULL COMMENT '源路径（以 / 开头，同站点未删除唯一）',
    target_path VARCHAR(255) NOT NULL COMMENT '目标路径（以 / 开头或安全外部链接）',
    status_code INT NOT NULL DEFAULT 301 COMMENT 'HTTP 重定向状态码：301 或 302',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_redirect_src (site_id, source_path, is_deleted),
    KEY idx_site_redirect_ws_site (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点路径重定向表';
