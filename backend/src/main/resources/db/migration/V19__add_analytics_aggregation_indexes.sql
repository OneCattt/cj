-- V19: 站点访问与询盘转化看板数据库聚合索引（Issue #77）
-- 保持单条独立 DDL，兼容 H2 集成测试与 MySQL 8.4 生产环境

CREATE INDEX idx_visit_site_del_bot_time_vis ON site_visit_event (site_id, is_deleted, is_bot, occurred_at, visitor_id);
CREATE INDEX idx_visit_site_del_time_id ON site_visit_event (site_id, is_deleted, occurred_at, id);
