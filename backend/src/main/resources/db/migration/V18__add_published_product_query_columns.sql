-- V18: 产品列表已发布查询物化列与分页复合索引（Issue #76）
-- 仅在发布/回退/下架时维护，草稿编辑绝不触碰这些列，确保数据库层筛选与分页严格基于已发布内容。

ALTER TABLE site_product ADD COLUMN published_name VARCHAR(255) NOT NULL DEFAULT '' COMMENT '已发布产品名称（仅发布/回退同步）';
ALTER TABLE site_product ADD COLUMN published_model_no VARCHAR(128) NOT NULL DEFAULT '' COMMENT '已发布产品型号';
ALTER TABLE site_product ADD COLUMN published_category_name VARCHAR(128) NOT NULL DEFAULT '' COMMENT '已发布产品分类名称';
ALTER TABLE site_product ADD COLUMN published_category_slug VARCHAR(128) NOT NULL DEFAULT '' COMMENT '已发布产品分类 Slug';
ALTER TABLE site_product ADD COLUMN published_tags_json TEXT NULL COMMENT '已发布产品标签 JSON 数组';
ALTER TABLE site_product ADD COLUMN published_summary VARCHAR(255) NOT NULL DEFAULT '' COMMENT '已发布产品摘要（最多 143 字符）';
ALTER TABLE site_product ADD COLUMN published_cover_asset_id BIGINT NULL COMMENT '已发布封面图素材 ID';
ALTER TABLE site_product ADD COLUMN published_image_count INT NOT NULL DEFAULT 0 COMMENT '已发布图片张数';

CREATE INDEX idx_site_product_pub_page ON site_product (site_id, publish_status, is_deleted, last_published_time, id);
CREATE INDEX idx_site_product_pub_cat ON site_product (site_id, publish_status, is_deleted, published_category_slug, last_published_time, id);
