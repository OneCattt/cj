-- V20: 站点发布缓存版本号、按站静态缓存开关与按需刷新任务表（Issue #79）
-- 保持单列独立 DDL，兼容 H2 集成测试与 MySQL 8.4 生产环境

ALTER TABLE site ADD COLUMN cache_epoch BIGINT NOT NULL DEFAULT 1 COMMENT '站点已发布内容缓存版本号（每次发布/回退/停服/域名变更原子递增）';
ALTER TABLE site ADD COLUMN static_cache_enabled TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '是否启用访客站静态缓存 0：按站降级动态渲染 1：启用';

CREATE TABLE IF NOT EXISTS site_revalidation_task (
    id BIGINT NOT NULL COMMENT '主键',
    workspace_id BIGINT NOT NULL COMMENT '所属工作空间ID',
    site_id BIGINT NOT NULL COMMENT '所属站点ID',
    target_epoch BIGINT NOT NULL COMMENT '本次刷新对应的目标站点缓存版本号',
    trigger_reason VARCHAR(64) NOT NULL COMMENT '触发原因（如 PRODUCT_PUBLISH、WHOLE_SITE_ROLLBACK、SITE_SUSPEND）',
    paths_json TEXT NULL COMMENT '受影响的公开路径列表 JSON',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING、RUNNING、SUCCEEDED、FAILED、SKIPPED_STALE',
    attempt_count INT NOT NULL DEFAULT 0 COMMENT '已执行尝试次数',
    last_error VARCHAR(500) NOT NULL DEFAULT '' COMMENT '最近一次失败或跳过原因',
    timeout_at DATETIME(3) NULL COMMENT '任务执行超时判定时间（UTC）',
    completed_at DATETIME(3) NULL COMMENT '任务终态完成时间（UTC）',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    KEY idx_reval_site_epoch (site_id, target_epoch),
    KEY idx_reval_status_timeout (status, timeout_at, is_deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='访客站按需缓存刷新任务表';
