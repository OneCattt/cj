-- V15: 站点多语言配置（#60）、发布时增量翻译与部分结算（#61）、人工校订与失败语言重试（#62）

-- 1. 站点启用语言表（默认英语 en，含默认语言默认上限 5 种，按站点隔离，#60）
CREATE TABLE site_language (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    lang_code VARCHAR(16) NOT NULL COMMENT '语言编码：en、es、de、fr、ja、ar、pt、ru、ko、it、zh',
    lang_name VARCHAR(64) NOT NULL COMMENT '语言显示名称',
    is_default TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否站点默认语言 0：否 1：是',
    enabled TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否启用 0：停用 1：启用',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_language (site_id, lang_code, is_deleted),
    KEY idx_site_lang_ws (workspace_id, site_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点多语言启用配置表';

-- 2. 页面多语言译文表（旧版译文在新版未完成时保持可见，支持人工校订与复核提醒，#60-#62）
CREATE TABLE site_page_translation (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    page_id BIGINT NOT NULL COMMENT '所属页面 ID',
    lang_code VARCHAR(16) NOT NULL COMMENT '目标语言编码',
    source_version_no INT NOT NULL DEFAULT 0 COMMENT '当前已上线译文对应的源文发布版本号',
    pending_source_version_no INT NULL COMMENT '待更新/失败重试对应的最新源文发布版本号',
    translated_title VARCHAR(255) NOT NULL DEFAULT '' COMMENT '已上线译文页面标题',
    translated_blocks_json LONGTEXT NULL COMMENT '已上线译文区块 JSON（新版未完成时保留旧版继续对外展示）',
    status VARCHAR(32) NOT NULL DEFAULT 'PUBLISHED' COMMENT '翻译状态：PUBLISHED、FAILED、STALE',
    is_manually_edited TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '是否经过人工校订 0：否 1：是',
    needs_manual_review TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '源文变化后是否需人工复核 0：否 1：是',
    last_error_message VARCHAR(512) NOT NULL DEFAULT '' COMMENT '最近一次翻译失败原因',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_page_translation (site_id, page_id, lang_code, is_deleted),
    KEY idx_page_trans_ws (workspace_id, site_id, page_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点页面多语言译文表';

-- 3. 发布增量翻译与失败重试任务表（按成功语言数部分结算、失败语言释放、幂等防重，#61-#62）
CREATE TABLE site_translation_task (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NOT NULL COMMENT '所属站点 ID',
    page_id BIGINT NOT NULL COMMENT '所属页面 ID',
    source_version_no INT NOT NULL DEFAULT 0 COMMENT '源语言发布版本号',
    request_key VARCHAR(128) NOT NULL COMMENT '工作空间内幂等键',
    task_mode VARCHAR(32) NOT NULL DEFAULT 'PUBLISH_INCREMENTAL' COMMENT '模式：PUBLISH_INCREMENTAL、RETRY_FAILED',
    status VARCHAR(32) NOT NULL COMMENT '状态：COMPLETED、PARTIAL_FAILED、FAILED、SKIPPED_INSUFFICIENT_CREDITS',
    word_count INT NOT NULL DEFAULT 0 COMMENT '源文估算字词数',
    target_lang_count INT NOT NULL DEFAULT 0 COMMENT '目标语言总数',
    succeeded_langs_json VARCHAR(512) NOT NULL DEFAULT '[]' COMMENT '成功翻译语言编码数组 JSON',
    failed_langs_json VARCHAR(512) NOT NULL DEFAULT '[]' COMMENT '失败翻译语言编码数组 JSON',
    reserved_credits BIGINT NOT NULL DEFAULT 0 COMMENT '预占总积分',
    settled_credits BIGINT NOT NULL DEFAULT 0 COMMENT '按成功语言实际结算积分',
    released_credits BIGINT NOT NULL DEFAULT 0 COMMENT '失败语言释放退回积分',
    error_message VARCHAR(512) NOT NULL DEFAULT '' COMMENT '失败或跳过说明',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_trans_task_req (workspace_id, request_key, is_deleted),
    KEY idx_trans_task_page (site_id, page_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='发布增量翻译与重试任务表';
