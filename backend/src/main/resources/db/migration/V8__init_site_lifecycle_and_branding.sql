-- CJ CMS 1.0 站点生命周期（手工停服/到期宽限/回收站）、手动续期流水及平台与站点品牌配置（Issues #11、#12、#13）
-- 遵循 ADR-0004 状态正交原则、MySQL 审计字段与逻辑删除规范

ALTER TABLE `site` ADD COLUMN `manual_suspended` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '手工停服标记 0：否 1：是' AFTER `service_status`;
ALTER TABLE `site` ADD COLUMN `expired_suspended` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '超宽限期到期停服标记 0：否 1：是' AFTER `manual_suspended`;
ALTER TABLE `site` ADD COLUMN `expire_time` DATETIME(3) DEFAULT NULL COMMENT '站点有效期截止时间（UTC）' AFTER `expired_suspended`;
ALTER TABLE `site` ADD COLUMN `in_recycle_bin` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '回收站软删标记 0：正常 1：回收站' AFTER `expire_time`;
ALTER TABLE `site` ADD COLUMN `deleted_at` DATETIME(3) DEFAULT NULL COMMENT '移入回收站时间（UTC）' AFTER `in_recycle_bin`;
ALTER TABLE `site` ADD COLUMN `brand_draft_json` TEXT DEFAULT NULL COMMENT '站点品牌与联系方式草稿 JSON' AFTER `theme_config_json`;
ALTER TABLE `site` ADD COLUMN `brand_published_json` TEXT DEFAULT NULL COMMENT '站点品牌与联系方式已发布快照 JSON' AFTER `brand_draft_json`;

-- 存量站点若曾以 service_status=MANUAL_SUSPENDED / EXPIRED_SUSPENDED 标记，同步回填正交标记
UPDATE `site` SET `manual_suspended` = 1 WHERE `service_status` = 'MANUAL_SUSPENDED' AND `is_deleted` = 0;
UPDATE `site` SET `expired_suspended` = 1 WHERE `service_status` = 'EXPIRED_SUSPENDED' AND `is_deleted` = 0;

CREATE TABLE IF NOT EXISTS `site_renewal_record` (
    `id` BIGINT NOT NULL COMMENT '主键',
    `workspace_id` BIGINT NOT NULL COMMENT '所属工作空间ID',
    `site_id` BIGINT NOT NULL COMMENT '所属站点ID',
    `request_key` VARCHAR(128) NOT NULL COMMENT '续期幂等请求键（同站点未删除唯一，防重复延长）',
    `period_unit` VARCHAR(16) NOT NULL COMMENT '续期周期单位：MONTH-按月，YEAR-按年',
    `period_count` INT NOT NULL COMMENT '续期周期数量，正整数',
    `previous_expire_time` DATETIME(3) NOT NULL COMMENT '续期前原到期时间（UTC）',
    `renewed_at` DATETIME(3) NOT NULL COMMENT '实际续期时刻（UTC）',
    `base_time_rule` VARCHAR(32) NOT NULL COMMENT '起算规则：FROM_PREVIOUS_EXPIRE、FROM_RENEWED_AT',
    `new_expire_time` DATETIME(3) NOT NULL COMMENT '续期后新到期时间（UTC）',
    `operator_id` BIGINT NOT NULL DEFAULT 0 COMMENT '操作人ID',
    `operator_username` VARCHAR(100) NOT NULL DEFAULT '' COMMENT '操作人账号',
    `remark` VARCHAR(255) DEFAULT '' COMMENT '续期备注',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_site_renewal_req` (`site_id`, `request_key`, `is_deleted`),
    KEY `idx_site_renewal_site_time` (`site_id`, `renewed_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='站点手动续期流水表';

CREATE TABLE IF NOT EXISTS `platform_brand_config` (
    `id` BIGINT NOT NULL COMMENT '主键（固定 1）',
    `platform_name` VARCHAR(128) NOT NULL COMMENT '平台显示名称',
    `logo_url` VARCHAR(512) DEFAULT '' COMMENT '平台 Logo 链接',
    `copyright_text` VARCHAR(255) DEFAULT '' COMMENT '平台版权信息',
    `platform_domain` VARCHAR(160) DEFAULT '' COMMENT '平台主域名',
    `default_admin_locale` VARCHAR(16) NOT NULL DEFAULT 'zh-CN' COMMENT '后台默认语言，默认简体中文',
    `update_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    `create_user_id` BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    `create_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    `update_time` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='平台级品牌集中配置表';

INSERT INTO `platform_brand_config` (
    `id`, `platform_name`, `logo_url`, `copyright_text`, `platform_domain`, `default_admin_locale`,
    `update_user_id`, `create_user_id`, `is_deleted`
) VALUES (
    1, 'CJ CMS', '', '© 2026 CJ CMS. All rights reserved.', 'preview.cj-cms.local', 'zh-CN',
    0, 0, 0
);
