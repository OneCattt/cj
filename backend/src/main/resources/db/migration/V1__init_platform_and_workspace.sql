-- CJ CMS 1.0 初始结构：平台管理员、工作空间、外贸企业账号、AI 积分流水
-- 遵循审计字段与逻辑删除规范，唯一索引包含 is_deleted

CREATE TABLE IF NOT EXISTS `platform_admin` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `username` VARCHAR(64) NOT NULL COMMENT '管理员登录账号',
    `display_name` VARCHAR(100) NOT NULL COMMENT '管理员显示名称',
    `password_hash` VARCHAR(255) NOT NULL COMMENT 'BCrypt 密码哈希',
    `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE-启用，DISABLED-停用',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_platform_admin_username` (`username`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台管理员表';

CREATE TABLE IF NOT EXISTS `workspace` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `enterprise_name` VARCHAR(128) NOT NULL COMMENT '外贸企业名称',
    `code` VARCHAR(64) NOT NULL COMMENT '工作空间唯一编码',
    `max_sites` INT NOT NULL DEFAULT 1 COMMENT '最大站点数，默认 1',
    `max_storage_bytes` BIGINT NOT NULL DEFAULT 5368709120 COMMENT '共享存储上限（字节），默认 5 GB',
    `used_storage_bytes` BIGINT NOT NULL DEFAULT 0 COMMENT '已用共享存储（字节）',
    `max_domains_per_site` INT NOT NULL DEFAULT 3 COMMENT '单站最大域名数，默认 3',
    `max_languages_per_site` INT NOT NULL DEFAULT 5 COMMENT '单站可启用语言数（含默认语言），默认 5',
    `ai_credit_balance` BIGINT NOT NULL DEFAULT 0 COMMENT '可用 AI 积分余额',
    `ai_credit_reserved` BIGINT NOT NULL DEFAULT 0 COMMENT '预占 AI 积分',
    `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE-正常，DISABLED-停用',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_workspace_code` (`code`, `is_deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外贸企业独立工作空间表';

CREATE TABLE IF NOT EXISTS `enterprise_account` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `username` VARCHAR(100) NOT NULL COMMENT '外贸企业登录账号（邮箱或用户名）',
    `display_name` VARCHAR(100) NOT NULL COMMENT '账号显示名称',
    `password_hash` VARCHAR(255) NOT NULL COMMENT 'BCrypt 密码哈希',
    `status` VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '账号状态：ACTIVE-启用，DISABLED-停用',
    `onboarding_request_key` VARCHAR(128) DEFAULT NULL COMMENT '开户幂等键，重复开户防重',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_enterprise_account_username` (`username`, `is_deleted`),
    UNIQUE KEY `uk_enterprise_account_request_key` (`onboarding_request_key`, `is_deleted`),
    KEY `idx_enterprise_account_workspace` (`workspace_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='外贸企业账号表';

CREATE TABLE IF NOT EXISTS `workspace_credit_ledger` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `change_type` VARCHAR(32) NOT NULL COMMENT '变动类型：INITIAL_GRANT-开户初始赠送，ADMIN_RECHARGE-充值，ADMIN_ADJUST-调整，RESERVE-预占，SETTLE-扣减，RELEASE-释放',
    `delta_credits` BIGINT NOT NULL COMMENT '变动积分数，正数增加，负数扣减',
    `balance_before` BIGINT NOT NULL COMMENT '变动前可用积分',
    `balance_after` BIGINT NOT NULL COMMENT '变动后可用积分',
    `idempotency_key` VARCHAR(128) NOT NULL COMMENT '工作空间内幂等键，防止重复入账或重复扣减',
    `operator_type` VARCHAR(20) NOT NULL COMMENT '操作人类型：PLATFORM_ADMIN，SYSTEM，ENTERPRISE_ACCOUNT',
    `operator_id` BIGINT NOT NULL DEFAULT 0 COMMENT '操作人ID',
    `remark` VARCHAR(255) DEFAULT '' COMMENT '变动说明',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_credit_ledger_idempotency` (`workspace_id`, `idempotency_key`, `is_deleted`),
    KEY `idx_credit_ledger_workspace_time` (`workspace_id`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='工作空间 AI 积分流水表';
