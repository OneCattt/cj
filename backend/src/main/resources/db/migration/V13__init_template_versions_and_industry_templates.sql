-- V13: 建站模板版本化上架隔离（#44）与 6 套差异化行业模板（#45–#50）

ALTER TABLE site_template ADD COLUMN template_version INT NOT NULL DEFAULT 1 COMMENT '模板当前版本号，每次更新递增';

CREATE TABLE site_template_version (
    id BIGINT NOT NULL COMMENT '主键',
    template_id BIGINT NOT NULL COMMENT '所属模板 ID',
    version_no INT NOT NULL COMMENT '模板版本号，从 1 递增',
    name VARCHAR(128) NOT NULL COMMENT '该版本模板名称快照',
    industry VARCHAR(64) NOT NULL COMMENT '所属行业快照',
    description VARCHAR(512) NULL COMMENT '该版本简介快照',
    theme_config_json LONGTEXT NOT NULL COMMENT '该版本主题配色与字体 JSON',
    pages_snapshot_json LONGTEXT NOT NULL COMMENT '该版本页面与区块快照 JSON',
    update_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '修改用户ID',
    create_user_id BIGINT UNSIGNED DEFAULT '0' COMMENT '新增用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '修改时间',
    is_deleted TINYINT UNSIGNED NOT NULL DEFAULT '0' COMMENT '删除标记 0：未删除 1：删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_site_template_ver (template_id, version_no, is_deleted),
    KEY idx_site_template_ver_tpl (template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='建站模板不可变版本快照表';

-- 同步现有默认模板（通用外贸模板 #50）版本快照
INSERT INTO site_template_version (
    id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json
)
SELECT 100001, id, 1, name, industry, description, theme_config_json, pages_snapshot_json
FROM site_template WHERE code = 'default-export' AND is_deleted = 0;

-- 1. 家具家居模板（#45）：大图与生活场景驱动，从画册场景到产品选型再询价
INSERT INTO site_template (
    id, code, name, industry, description, is_default, template_version, theme_config_json, pages_snapshot_json, status
) VALUES (
    2001,
    'furniture-living',
    '家具家居模板',
    '家具家居',
    '以生活空间大图、场景画册与分类系列为主线，适合家具、软装与家居用品外贸品牌。',
    0,
    1,
    '{"primaryColor":"#9a3412","accentColor":"#292524","surfaceColor":"#fafaf9","fontFamily":"Georgia, \"Times New Roman\", serif"}',
    '[{"pageKey":"home","title":"Living Spaces","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"furn-hero","type":"hero-split","props":{"headline":"Timeless Furniture Crafted for Modern Living","subheadline":"Explore OEM/ODM indoor and hospitality collections ready for container shipment.","ctaText":"Explore Lookbook","ctaHref":"/collections"}},{"id":"furn-lookbook","type":"media-lookbook","props":{"title":"2026 Living Room & Dining Scenarios","summary":"Warm natural timber, durable upholstery, and flat-pack export packaging.","ctaText":"View All Collections","ctaHref":"/products"}},{"id":"furn-tabs","type":"catalog-category-tabs","props":{"title":"Shop by Space","limit":6}},{"id":"furn-wall","type":"media-image-wall","props":{"title":"Hospitality & Residential Projects","summary":"Custom dimensions and fabrics available for bulk orders."}},{"id":"furn-contact","type":"contact-split-form","props":{"title":"Request Swatches & Wholesale Catalog","summary":"Tell us your target market and MOQ.","submitText":"Request Quote"}}]},{"pageKey":"collections","title":"Collections","path":"/collections","isHome":false,"sortOrder":2,"blocks":[{"id":"furn-bc","type":"nav-breadcrumb","props":{"homeLabel":"Home","parentLabel":"Collections","parentHref":"/collections","currentLabel":"Lookbook"}},{"id":"furn-gal","type":"media-gallery-grid","props":{"title":"Material & Finish Gallery"}},{"id":"furn-detail","type":"product-detail-gallery","props":{"title":"Featured Craftsmanship"}}]},{"pageKey":"products","title":"Products","path":"/products","isHome":false,"sortOrder":3,"blocks":[{"id":"furn-cat","type":"product-catalog","props":{"title":"Furniture Catalog"}}]},{"pageKey":"contact","title":"Contact","path":"/contact","isHome":false,"sortOrder":4,"blocks":[{"id":"furn-form","type":"inquiry-form","props":{"title":"Wholesale Inquiry","submitText":"Submit Inquiry"}}]}]',
    'ACTIVE'
);

-- 2. 机械设备模板（#46）：制造实力与技术规格驱动，参数对比后询盘
INSERT INTO site_template (
    id, code, name, industry, description, is_default, template_version, theme_config_json, pages_snapshot_json, status
) VALUES (
    2002,
    'industrial-machinery',
    '机械设备模板',
    '机械设备',
    '突出产线视频、制造能力指标、设备型号对比与技术参数表，适合重工与自动化设备出口企业。',
    0,
    1,
    '{"primaryColor":"#b45309","accentColor":"#0f172a","surfaceColor":"#ffffff","fontFamily":"Roboto, Arial, Helvetica, sans-serif"}',
    '[{"pageKey":"home","title":"Industrial Machinery","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"mach-hero","type":"hero-video","props":{"headline":"High-Precision CNC & Industrial Equipment","subheadline":"Turnkey production lines backed by factory engineering and on-site commissioning.","ctaText":"Inspect Models","ctaHref":"/products"}},{"id":"mach-metrics","type":"brand-metrics","props":{"title":"Manufacturing Capacity"}},{"id":"mach-compare","type":"catalog-compare-cards","props":{"title":"Core Equipment Comparison","limit":3}},{"id":"mach-specs","type":"product-detail-specs","props":{"title":"Flagship Machine Specifications"}},{"id":"mach-qc","type":"trust-quality-process","props":{"title":"Factory Testing & Pre-Shipment Inspection","summary":"Every machine undergoes continuous load verification prior to export crating."}},{"id":"mach-cta","type":"contact-cta","props":{"title":"Need Custom Voltage or Production Line Layout?","buttonText":"Consult Engineers","buttonHref":"/contact"}}]},{"pageKey":"capabilities","title":"Capabilities","path":"/capabilities","isHome":false,"sortOrder":2,"blocks":[{"id":"mach-tour","type":"brand-factory-tour","props":{"title":"Machining & Assembly Workshop","summary":"End-to-end machining, assembly, and calibration under one roof."}},{"id":"mach-dl","type":"product-detail-downloads","props":{"title":"Technical Documentation & Shipping Specs","ctaText":"Request Datasheet","ctaHref":"/contact"}}]},{"pageKey":"products","title":"Equipment","path":"/products","isHome":false,"sortOrder":3,"blocks":[{"id":"mach-cat","type":"product-catalog","props":{"title":"Equipment Catalog"}}]},{"pageKey":"contact","title":"Contact","path":"/contact","isHome":false,"sortOrder":4,"blocks":[{"id":"mach-form","type":"inquiry-form","props":{"title":"Request Technical Proposal","submitText":"Submit Inquiry"}}]}]',
    'ACTIVE'
);

-- 3. 五金建材模板（#47）：分类入口墙、工厂历程与大宗供应信息
INSERT INTO site_template (
    id, code, name, industry, description, is_default, template_version, theme_config_json, pages_snapshot_json, status
) VALUES (
    2003,
    'hardware-building',
    '五金建材模板',
    '五金建材',
    '按建材分类墙快速选型，融合工厂历程、合规背书与多渠道联系信息卡，适合紧固件、管件与建材出口。',
    0,
    1,
    '{"primaryColor":"#15803d","accentColor":"#1e293b","surfaceColor":"#f8fafc","fontFamily":"Inter, system-ui, -apple-system, sans-serif"}',
    '[{"pageKey":"home","title":"Hardware & Building Materials","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"hw-hero","type":"hero-banner","props":{"headline":"Reliable Hardware & Building Supply Direct from Factory","subheadline":"Consistent batch quality, full-container consolidation, and export documentation.","ctaText":"Browse Categories","ctaHref":"/products"}},{"id":"hw-wall","type":"catalog-category-wall","props":{"title":"Supply Categories","summary":"Select your target material line for specifications and packaging."}},{"id":"hw-grid","type":"product-grid","props":{"title":"Popular Export SKUs","limit":6}},{"id":"hw-timeline","type":"brand-timeline","props":{"title":"Manufacturing Track Record"}},{"id":"hw-cert","type":"trust-certificates","props":{"title":"Compliance & Quality Standards"}},{"id":"hw-info","type":"contact-info-cards","props":{"title":"Export Sales Desk"}}]},{"pageKey":"factory","title":"Factory","path":"/factory","isHome":false,"sortOrder":2,"blocks":[{"id":"hw-tour","type":"brand-factory-tour","props":{"title":"Warehouse & Container Loading"}},{"id":"hw-map","type":"contact-office-map","props":{"title":"Factory Location"}}]},{"pageKey":"products","title":"Catalog","path":"/products","isHome":false,"sortOrder":3,"blocks":[{"id":"hw-cat","type":"product-catalog","props":{"title":"Hardware Catalog"}}]},{"pageKey":"contact","title":"Contact","path":"/contact","isHome":false,"sortOrder":4,"blocks":[{"id":"hw-form","type":"inquiry-form","props":{"title":"Request Container Quote","submitText":"Send Inquiry"}}]}]',
    'ACTIVE'
);

-- 4. 电子科技模板（#48）：主推新品聚焦、特性亮点与 FAQ 悬浮咨询
INSERT INTO site_template (
    id, code, name, industry, description, is_default, template_version, theme_config_json, pages_snapshot_json, status
) VALUES (
    2004,
    'electronics-tech',
    '电子科技模板',
    '电子科技',
    '聚焦旗舰产品特性、规格参数、横向对比与常见问题 FAQ，适合消费电子、物联网与光电模块出口。',
    0,
    1,
    '{"primaryColor":"#2563eb","accentColor":"#020617","surfaceColor":"#ffffff","fontFamily":"\"Plus Jakarta Sans\", system-ui, sans-serif"}',
    '[{"pageKey":"home","title":"Smart Electronics","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"elec-hero","type":"hero-product-focus","props":{"eyebrow":"HARDWARE PLATFORM","headline":"Smart Electronics Engineered for Global Brands","subheadline":"Rapid firmware customization, stable BOM sourcing, and scalable SMT production.","ctaText":"Explore Specs","ctaHref":"/products"}},{"id":"elec-feat","type":"product-detail-features","props":{"title":"Core Hardware Architecture","summary":"Modular design built for reliability across global certifications."}},{"id":"elec-row","type":"catalog-featured-row","props":{"title":"Flagship Product Lineup","limit":4}},{"id":"elec-specs","type":"product-detail-specs","props":{"title":"Key Technical Parameters"}},{"id":"elec-faq","type":"trust-faq","props":{"title":"OEM & Certification FAQ"}},{"id":"elec-float","type":"contact-floating-entry","props":{"label":"Talk to Engineering"}}]},{"pageKey":"products","title":"Products","path":"/products","isHome":false,"sortOrder":2,"blocks":[{"id":"elec-cat","type":"product-catalog","props":{"title":"All Devices"}}]},{"pageKey":"contact","title":"Contact","path":"/contact","isHome":false,"sortOrder":3,"blocks":[{"id":"elec-form","type":"contact-split-form","props":{"title":"Start Your OEM Project","summary":"Share target specs and annual forecast.","submitText":"Submit Inquiry"}}]}]',
    'ACTIVE'
);

-- 5. 服装纺织模板（#49）：多图轮播、系列画廊与 OEM 柔性快反流程
INSERT INTO site_template (
    id, code, name, industry, description, is_default, template_version, theme_config_json, pages_snapshot_json, status
) VALUES (
    2005,
    'apparel-textile',
    '服装纺织模板',
    '服装纺织',
    '采用系列轮播、高清画廊与 OEM 打样流程布局，兼顾手机端优雅排版，适合服装与家纺外贸。',
    0,
    1,
    '{"primaryColor":"#be185d","accentColor":"#18181b","surfaceColor":"#ffffff","fontFamily":"Georgia, \"Times New Roman\", serif"}',
    '[{"pageKey":"home","title":"Apparel & Textiles","path":"/","isHome":true,"sortOrder":1,"blocks":[{"id":"app-hero","type":"hero-carousel","props":{"headline":"Private Label Apparel & Sustainable Fabrics","subheadline":"Low-MOQ sampling, pattern development, and global retail compliance.","slidesText":"Spring Collection|/products, Activewear|/products, Custom OEM|/contact","ctaText":"View Lookbook","ctaHref":"/lookbook"}},{"id":"app-gal","type":"media-gallery-grid","props":{"title":"Seasonal Fabric & Garment Gallery"}},{"id":"app-grid","type":"product-grid","props":{"title":"Ready-to-Customize Styles","limit":6}},{"id":"app-oem","type":"brand-team-oem","props":{"title":"From Tech Pack to Bulk Delivery","summary":"Design consultation → Fabric sourcing → Sample approval → Bulk sewing & QC."}},{"id":"app-promo","type":"promo-dual-cards","props":{"leftTitle":"Browse Garment Series","leftHref":"/products","rightTitle":"Request Fabric Swatches","rightHref":"/contact"}}]},{"pageKey":"lookbook","title":"Lookbook","path":"/lookbook","isHome":false,"sortOrder":2,"blocks":[{"id":"app-lb","type":"media-lookbook","props":{"title":"Collection Lookbook","summary":"Mobile-optimized editorial display of key seasonal silhouettes.","ctaText":"Inquire Now","ctaHref":"/contact"}}]},{"pageKey":"products","title":"Styles","path":"/products","isHome":false,"sortOrder":3,"blocks":[{"id":"app-cat","type":"product-catalog","props":{"title":"Apparel Catalog"}}]},{"pageKey":"contact","title":"Contact","path":"/contact","isHome":false,"sortOrder":4,"blocks":[{"id":"app-form","type":"inquiry-form","props":{"title":"Sampling & Bulk Inquiry","submitText":"Send Inquiry"}}]}]',
    'ACTIVE'
);

-- 为 5 套新行业模板写入初始版本快照 v1
INSERT INTO site_template_version (id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json)
SELECT 100002, id, 1, name, industry, description, theme_config_json, pages_snapshot_json FROM site_template WHERE code = 'furniture-living' AND is_deleted = 0;
INSERT INTO site_template_version (id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json)
SELECT 100003, id, 1, name, industry, description, theme_config_json, pages_snapshot_json FROM site_template WHERE code = 'industrial-machinery' AND is_deleted = 0;
INSERT INTO site_template_version (id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json)
SELECT 100004, id, 1, name, industry, description, theme_config_json, pages_snapshot_json FROM site_template WHERE code = 'hardware-building' AND is_deleted = 0;
INSERT INTO site_template_version (id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json)
SELECT 100005, id, 1, name, industry, description, theme_config_json, pages_snapshot_json FROM site_template WHERE code = 'electronics-tech' AND is_deleted = 0;
INSERT INTO site_template_version (id, template_id, version_no, name, industry, description, theme_config_json, pages_snapshot_json)
SELECT 100006, id, 1, name, industry, description, theme_config_json, pages_snapshot_json FROM site_template WHERE code = 'apparel-textile' AND is_deleted = 0;
