-- V14: AI 共享积分流水扩展（#51）、模型渠道与调用成本日志（#52）、AI 任务持久化与恢复（#53–#59）

ALTER TABLE workspace_credit_ledger ADD COLUMN site_id BIGINT NULL COMMENT '关联站点 ID（可空）';
ALTER TABLE workspace_credit_ledger ADD COLUMN task_id BIGINT NULL COMMENT '关联 AI 任务 ID（可空）';

-- 1. 平台 AI 模型渠道分场景配置表（密钥仅密文/服务端保存，绝不外显，#52）
CREATE TABLE ai_model_channel (
    id BIGINT NOT NULL COMMENT '主键',
    scene_code VARCHAR(64) NOT NULL COMMENT '场景编码：BLOCK_EDIT、PAGE_OPTIMIZE、SITE_VISUAL、SITE_GENERATE、IMAGE_GEN、TRANSLATE',
    name VARCHAR(128) NOT NULL COMMENT '渠道显示名称',
    provider VARCHAR(64) NOT NULL DEFAULT 'PLATFORM_GATEWAY' COMMENT '模型提供方标识',
    model_name VARCHAR(128) NOT NULL COMMENT '模型标识',
    endpoint_url VARCHAR(512) NOT NULL DEFAULT '' COMMENT '上游推理接口地址',
    api_key_secret VARCHAR(512) NOT NULL DEFAULT '' COMMENT '服务端保存的 API 密钥（接口永不返回明文）',
    timeout_seconds INT NOT NULL DEFAULT 30 COMMENT '单次调用超时秒数',
    cost_per_call_usd DECIMAL(10, 4) NOT NULL DEFAULT 0.0020 COMMENT '平台估算实际单次成本（USD）',
    credits_per_call BIGINT NOT NULL DEFAULT 10 COMMENT '向客户扣减的积分单价',
    enabled TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否启用 0：停用 1：启用',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_model_channel_scene (scene_code, is_deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台 AI 模型渠道配置表';

-- 2. AI 模型调用与成本审计日志表（实际成本与客户积分分列，绝不落盘明文密钥，#52）
CREATE TABLE ai_model_call_log (
    id BIGINT NOT NULL COMMENT '主键',
    trace_id VARCHAR(64) NOT NULL COMMENT '链路追踪 ID',
    task_id BIGINT NULL COMMENT '关联 AI 任务 ID（可空）',
    channel_id BIGINT NULL COMMENT '命中模型渠道 ID',
    scene_code VARCHAR(64) NOT NULL COMMENT '调用场景编码',
    workspace_id BIGINT NULL COMMENT '所属工作空间 ID（平台试调用可空）',
    site_id BIGINT NULL COMMENT '关联站点 ID（可空）',
    provider VARCHAR(64) NOT NULL DEFAULT '' COMMENT '模型提供方',
    model_name VARCHAR(128) NOT NULL DEFAULT '' COMMENT '模型名称',
    request_summary VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '脱敏请求摘要',
    response_summary VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '脱敏响应摘要',
    status VARCHAR(32) NOT NULL COMMENT '调用状态：SUCCESS、FAILED、TIMEOUT',
    duration_ms BIGINT NOT NULL DEFAULT 0 COMMENT '调用耗时（毫秒）',
    actual_cost_usd DECIMAL(10, 4) NOT NULL DEFAULT 0.0000 COMMENT '平台实际成本（USD）',
    charged_credits BIGINT NOT NULL DEFAULT 0 COMMENT '客户结算积分',
    error_type VARCHAR(128) NOT NULL DEFAULT '' COMMENT '异常类型',
    error_message VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '脱敏错误信息（不含明文密钥）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_ai_call_log_task (task_id),
    KEY idx_ai_call_log_scene (scene_code, create_time),
    KEY idx_ai_call_log_ws (workspace_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 模型调用与成本日志表';

-- 3. AI 任务持久化表（支持刷新/断连/重启后恢复、超时释放与幂等防重，#53–#59）
CREATE TABLE ai_task (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间 ID',
    site_id BIGINT NULL COMMENT '关联站点 ID（可空）',
    page_id BIGINT NULL COMMENT '关联页面 ID（可空）',
    block_id VARCHAR(128) NULL COMMENT '目标选中区块 ID（可空）',
    base_draft_version INT NULL COMMENT '发起时的页面草稿版本号（用于防旧回调覆盖新稿）',
    task_type VARCHAR(64) NOT NULL COMMENT '任务类型：BLOCK_EDIT、PAGE_OPTIMIZE、SITE_VISUAL、HOME_GENERATE、SITE_GENERATE、IMAGE_GEN',
    request_key VARCHAR(128) NOT NULL COMMENT '工作空间内幂等请求键（重试不重复扣费）',
    status VARCHAR(32) NOT NULL COMMENT '状态：RUNNING、WAITING_REVIEW、APPLIED、DISCARDED、FAILED、TIMED_OUT',
    reserved_credits BIGINT NOT NULL DEFAULT 0 COMMENT '预占积分数',
    settled_credits BIGINT NOT NULL DEFAULT 0 COMMENT '实际结算积分数',
    released_credits BIGINT NOT NULL DEFAULT 0 COMMENT '释放退回积分数',
    prompt_text VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '用户指令',
    input_snapshot_json LONGTEXT NULL COMMENT '发起时的上下文快照 JSON',
    proposal_json LONGTEXT NULL COMMENT '结构化变更建议或生成结果 JSON',
    error_message VARCHAR(512) NOT NULL DEFAULT '' COMMENT '失败或超时说明',
    timeout_at DATETIME(3) NULL COMMENT '任务超时截止时间（UTC）',
    completed_at DATETIME(3) NULL COMMENT '任务终态时间（UTC）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_task_req (workspace_id, request_key, is_deleted),
    KEY idx_ai_task_ws_site (workspace_id, site_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 异步任务与结算记录表';

-- 预置 6 个标准场景默认模型渠道
INSERT INTO ai_model_channel (id, scene_code, name, provider, model_name, endpoint_url, api_key_secret, timeout_seconds, cost_per_call_usd, credits_per_call, enabled) VALUES
(3001, 'BLOCK_EDIT', '区块精修模型渠道', 'PLATFORM_GATEWAY', 'cj-structured-editor-v1', 'https://gateway.cj-cms.internal/v1/block-edit', 'sk-cj-internal-block-0001', 30, 0.0015, 10, 1),
(3002, 'PAGE_OPTIMIZE', '页面布局优化模型渠道', 'PLATFORM_GATEWAY', 'cj-page-architect-v1', 'https://gateway.cj-cms.internal/v1/page-optimize', 'sk-cj-internal-page-0002', 45, 0.0040, 25, 1),
(3003, 'SITE_VISUAL', '整站视觉主题模型渠道', 'PLATFORM_GATEWAY', 'cj-theme-director-v1', 'https://gateway.cj-cms.internal/v1/site-visual', 'sk-cj-internal-theme-0003', 30, 0.0030, 20, 1),
(3004, 'SITE_GENERATE', 'AI 整站建站模型渠道', 'PLATFORM_GATEWAY', 'cj-site-builder-v1', 'https://gateway.cj-cms.internal/v1/site-generate', 'sk-cj-internal-site-0004', 60, 0.0080, 40, 1),
(3005, 'IMAGE_GEN', 'AI 背景配图模型渠道', 'PLATFORM_GATEWAY', 'cj-bg-studio-v1', 'https://gateway.cj-cms.internal/v1/image-gen', 'sk-cj-internal-img-0005', 45, 0.0120, 15, 1),
(3006, 'TRANSLATE', '多语言增量翻译模型渠道', 'PLATFORM_GATEWAY', 'cj-b2b-translator-v1', 'https://gateway.cj-cms.internal/v1/translate', 'sk-cj-internal-trans-0006', 30, 0.0010, 5, 1);
