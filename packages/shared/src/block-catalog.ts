import type { PageBlock } from './index.js';

export type BlockCategoryKey =
  | 'navigation'
  | 'hero'
  | 'marketing'
  | 'catalog'
  | 'product-detail'
  | 'articles'
  | 'media'
  | 'brand'
  | 'trust'
  | 'contact';

export interface BlockEditableField {
  key: string;
  label: string;
  multiline?: boolean;
}

export interface BlockCatalogItem {
  type: string;
  category: BlockCategoryKey;
  categoryLabel: string;
  label: string;
  defaultProps: Record<string, unknown>;
  fields: BlockEditableField[];
}

export const BLOCK_CATEGORY_LABELS: Record<BlockCategoryKey, string> = {
  navigation: '导航 (5)',
  hero: '首屏 (6)',
  marketing: '营销推广 (4)',
  catalog: '商品目录 (6)',
  'product-detail': '商品详情 (5)',
  articles: '文章内容 (4)',
  media: '媒体展示 (5)',
  brand: '品牌故事 (5)',
  trust: '信任背书 (5)',
  contact: '表单与联系 (5)',
};

/**
 * CJ CMS 1.0 全量 50 款可视化区块目录（Issues #34–#43 · Q31）。
 * 严禁包含虚构资质、伪造客户评价或编造参数；缺失资料保持中性空态。
 */
export const BLOCK_CATALOG: BlockCatalogItem[] = [
  // ==================== 1. 导航 5 款（#34） ====================
  {
    type: 'nav-header-classic',
    category: 'navigation',
    categoryLabel: '导航',
    label: '经典顶栏导航',
    defaultProps: { title: 'Site Navigation', ctaText: 'Contact Us', ctaHref: '/contact' },
    fields: [
      { key: 'title', label: '导航标题' },
      { key: 'ctaText', label: '行动按钮' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },
  {
    type: 'nav-header-centered',
    category: 'navigation',
    categoryLabel: '导航',
    label: '居中品牌导航',
    defaultProps: { title: 'Brand Center Header', subtitle: 'Products · About · Contact', ctaHref: '/products' },
    fields: [
      { key: 'title', label: '居中品牌名' },
      { key: 'subtitle', label: '副导航说明' },
      { key: 'ctaHref', label: '跳转路径' },
    ],
  },
  {
    type: 'nav-header-mega',
    category: 'navigation',
    categoryLabel: '导航',
    label: '分类快捷导航栏',
    defaultProps: { title: 'Browse Categories', linksText: 'Products|/products, Articles|/articles, Contact|/contact' },
    fields: [
      { key: 'title', label: '栏目标题' },
      { key: 'linksText', label: '链接列表（名称|路径，逗号分隔）', multiline: true },
    ],
  },
  {
    type: 'nav-breadcrumb',
    category: 'navigation',
    categoryLabel: '导航',
    label: '层级面包屑',
    defaultProps: { homeLabel: 'Home', currentLabel: 'Current Page', parentLabel: 'Products', parentHref: '/products' },
    fields: [
      { key: 'homeLabel', label: '首页文案' },
      { key: 'parentLabel', label: '上级名称' },
      { key: 'parentHref', label: '上级路径' },
      { key: 'currentLabel', label: '当前页文案' },
    ],
  },
  {
    type: 'nav-footer-columns',
    category: 'navigation',
    categoryLabel: '导航',
    label: '多栏页脚导航',
    defaultProps: { title: 'Quick Links', linksText: 'Home|/, Products|/products, Articles|/articles, Contact|/contact', note: '' },
    fields: [
      { key: 'title', label: '页脚标题' },
      { key: 'linksText', label: '链接列表（名称|路径，逗号分隔）', multiline: true },
      { key: 'note', label: '补充说明' },
    ],
  },

  // ==================== 2. 首屏 6 款（#35） ====================
  {
    type: 'hero-banner',
    category: 'hero',
    categoryLabel: '首屏',
    label: '大图渐变首屏',
    defaultProps: {
      headline: 'Industrial Manufacturing Partner',
      subheadline: 'Direct factory supply tailored for global B2B buyers.',
      ctaText: 'Request a Quote',
      ctaHref: '/contact',
    },
    fields: [
      { key: 'headline', label: '主标题' },
      { key: 'subheadline', label: '副标题', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
      { key: 'imageUrl', label: '首屏图片地址' },
    ],
  },
  {
    type: 'hero-split',
    category: 'hero',
    categoryLabel: '首屏',
    label: '左右分栏图文首屏',
    defaultProps: {
      headline: 'Built for Long-Term Global Supply',
      subheadline: 'Explore our latest catalog and request custom samples.',
      ctaText: 'View Products',
      ctaHref: '/products',
      imageUrl: '',
    },
    fields: [
      { key: 'headline', label: '主标题' },
      { key: 'subheadline', label: '副标题', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
      { key: 'imageUrl', label: '右侧主图地址' },
    ],
  },
  {
    type: 'hero-carousel',
    category: 'hero',
    categoryLabel: '首屏',
    label: '多图轮播首屏',
    defaultProps: {
      headline: 'Seasonal Collection Showcase',
      subheadline: 'Browse featured series designed for international markets.',
      slidesText: 'Series A|/products, Series B|/products, Custom OEM|/contact',
      ctaText: 'Explore Series',
      ctaHref: '/products',
    },
    fields: [
      { key: 'headline', label: '轮播主标题' },
      { key: 'subheadline', label: '副标题', multiline: true },
      { key: 'slidesText', label: '轮播帧（标题|路径，逗号分隔）', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },
  {
    type: 'hero-video',
    category: 'hero',
    categoryLabel: '首屏',
    label: '视频展示首屏',
    defaultProps: {
      headline: 'See Our Production Line in Action',
      subheadline: 'Precision machinery and automated inspection from raw material to shipment.',
      videoUrl: '',
      ctaText: 'Book Factory Tour',
      ctaHref: '/contact',
    },
    fields: [
      { key: 'headline', label: '主标题' },
      { key: 'subheadline', label: '副标题', multiline: true },
      { key: 'videoUrl', label: '视频地址（MP4/外链）' },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },
  {
    type: 'hero-centered',
    category: 'hero',
    categoryLabel: '首屏',
    label: '居中极简首屏',
    defaultProps: {
      headline: 'Clean Engineering. Reliable Delivery.',
      subheadline: 'Dedicated export support for distributors and brand owners.',
      ctaText: 'Get Started',
      ctaHref: '/contact',
    },
    fields: [
      { key: 'headline', label: '主标题' },
      { key: 'subheadline', label: '副标题', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },
  {
    type: 'hero-product-focus',
    category: 'hero',
    categoryLabel: '首屏',
    label: '主推新品聚焦首屏',
    defaultProps: {
      eyebrow: 'NEW RELEASE',
      headline: 'Next-Generation Flagship Series',
      subheadline: 'Engineered for high efficiency and easy integration.',
      ctaText: 'Inspect Specifications',
      ctaHref: '/products',
    },
    fields: [
      { key: 'eyebrow', label: '顶部标签' },
      { key: 'headline', label: '主标题' },
      { key: 'subheadline', label: '卖点摘要', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },

  // ==================== 3. 营销推广 4 款（#36） ====================
  {
    type: 'contact-cta',
    category: 'marketing',
    categoryLabel: '营销推广',
    label: '询盘行动引导条',
    defaultProps: { title: 'Ready to Request Bulk Pricing?', buttonText: 'Contact Sales', buttonHref: '/contact' },
    fields: [
      { key: 'title', label: '引导标题' },
      { key: 'buttonText', label: '按钮文案' },
      { key: 'buttonHref', label: '跳转路径' },
    ],
  },
  {
    type: 'promo-banner',
    category: 'marketing',
    categoryLabel: '营销推广',
    label: '全宽推广横幅',
    defaultProps: {
      badge: 'OEM / ODM',
      title: 'Custom Packaging & Private Label Support',
      summary: 'Share your drawings or target specifications with our engineers.',
      buttonText: 'Send Specifications',
      buttonHref: '/contact',
    },
    fields: [
      { key: 'badge', label: '角标文案' },
      { key: 'title', label: '横幅标题' },
      { key: 'summary', label: '说明文案', multiline: true },
      { key: 'buttonText', label: '按钮文案' },
      { key: 'buttonHref', label: '跳转路径' },
    ],
  },
  {
    type: 'promo-dual-cards',
    category: 'marketing',
    categoryLabel: '营销推广',
    label: '双栏营销卡片',
    defaultProps: {
      leftTitle: 'Download Product Catalog',
      leftHref: '/products',
      rightTitle: 'Request Sample Order',
      rightHref: '/contact',
    },
    fields: [
      { key: 'leftTitle', label: '左卡标题' },
      { key: 'leftHref', label: '左卡链接' },
      { key: 'rightTitle', label: '右卡标题' },
      { key: 'rightHref', label: '右卡链接' },
    ],
  },
  {
    type: 'promo-announcement',
    category: 'marketing',
    categoryLabel: '营销推广',
    label: '展会与活动通告条',
    defaultProps: { title: 'Visit our booth or schedule an online meeting', buttonText: 'Book Now', buttonHref: '/contact' },
    fields: [
      { key: 'title', label: '通告内容' },
      { key: 'buttonText', label: '按钮文案' },
      { key: 'buttonHref', label: '跳转路径' },
    ],
  },

  // ==================== 4. 商品目录 6 款（#37） ====================
  {
    type: 'product-grid',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '推荐产品网格',
    defaultProps: { title: 'Featured Products', categoryName: '', limit: 6 },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'categoryName', label: '按分类筛选（留空显示全部已上架）' },
    ],
  },
  {
    type: 'product-catalog',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '完整产品目录',
    defaultProps: { title: 'Product Catalog', categoryName: '', limit: 12 },
    fields: [
      { key: 'title', label: '目录标题' },
      { key: 'categoryName', label: '指定分类（可选）' },
    ],
  },
  {
    type: 'catalog-category-tabs',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '分类标签产品列表',
    defaultProps: { title: 'Shop by Category', categoryName: '', limit: 6 },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'categoryName', label: '默认分类' },
    ],
  },
  {
    type: 'catalog-featured-row',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '横向主推产品行',
    defaultProps: { title: 'Best Sellers', limit: 4 },
    fields: [{ key: 'title', label: '区块标题' }],
  },
  {
    type: 'catalog-compare-cards',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '型号参数对比卡',
    defaultProps: { title: 'Model Comparison', limit: 3 },
    fields: [{ key: 'title', label: '对比标题' }],
  },
  {
    type: 'catalog-category-wall',
    category: 'catalog',
    categoryLabel: '商品目录',
    label: '分类导航卡片墙',
    defaultProps: { title: 'Product Categories', summary: 'Select a category to inspect available models.' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '引导说明', multiline: true },
    ],
  },

  // ==================== 5. 商品详情 5 款（#38） ====================
  {
    type: 'product-detail-gallery',
    category: 'product-detail',
    categoryLabel: '商品详情',
    label: '产品图集与概览',
    defaultProps: { title: 'Product Overview', productSlug: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'productSlug', label: '绑定产品 Slug（留空自动取首个已上架）' },
    ],
  },
  {
    type: 'product-detail-specs',
    category: 'product-detail',
    categoryLabel: '商品详情',
    label: '产品技术参数表',
    defaultProps: { title: 'Technical Specifications', productSlug: '' },
    fields: [
      { key: 'title', label: '参数表标题' },
      { key: 'productSlug', label: '绑定产品 Slug' },
    ],
  },
  {
    type: 'product-detail-features',
    category: 'product-detail',
    categoryLabel: '商品详情',
    label: '核心特性亮点',
    defaultProps: { title: 'Key Engineering Highlights', summary: '', productSlug: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '特性补充说明', multiline: true },
      { key: 'productSlug', label: '绑定产品 Slug' },
    ],
  },
  {
    type: 'product-detail-downloads',
    category: 'product-detail',
    categoryLabel: '商品详情',
    label: '选型与包装说明',
    defaultProps: { title: 'Packaging & Lead Time Notes', summary: '', ctaText: 'Request Datasheet', ctaHref: '/contact' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '说明正文', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },
  {
    type: 'product-detail-related',
    category: 'product-detail',
    categoryLabel: '商品详情',
    label: '关联产品推荐',
    defaultProps: { title: 'Related Products', limit: 3 },
    fields: [{ key: 'title', label: '推荐标题' }],
  },

  // ==================== 6. 文章内容 4 款（#39） ====================
  {
    type: 'article-list-grid',
    category: 'articles',
    categoryLabel: '文章内容',
    label: '文章分类网格',
    defaultProps: { title: 'Latest Insights & Guides', categoryName: '', limit: 6 },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'categoryName', label: '筛选文章分类（留空显示全部）' },
    ],
  },
  {
    type: 'article-featured-split',
    category: 'articles',
    categoryLabel: '文章内容',
    label: '精选头图文章',
    defaultProps: { title: 'Featured Story', categoryName: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'categoryName', label: '文章分类' },
    ],
  },
  {
    type: 'article-detail-body',
    category: 'articles',
    categoryLabel: '文章内容',
    label: '文章正文阅读区',
    defaultProps: { title: 'Technical Note', summary: '' },
    fields: [
      { key: 'title', label: '文章标题' },
      { key: 'summary', label: '正文内容', multiline: true },
    ],
  },
  {
    type: 'article-related-strip',
    category: 'articles',
    categoryLabel: '文章内容',
    label: '相关文章推荐栏',
    defaultProps: { title: 'Recommended Reading', limit: 3 },
    fields: [{ key: 'title', label: '区块标题' }],
  },

  // ==================== 7. 媒体展示 5 款（#40） ====================
  {
    type: 'media-image-wall',
    category: 'media',
    categoryLabel: '媒体展示',
    label: '多图场景拼贴墙',
    defaultProps: { title: 'Application Scenarios', summary: '', imageUrlsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '场景说明', multiline: true },
      { key: 'imageUrlsText', label: '图片地址列表（逗号分隔）', multiline: true },
    ],
  },
  {
    type: 'media-gallery-grid',
    category: 'media',
    categoryLabel: '媒体展示',
    label: '高清画廊网格',
    defaultProps: { title: 'Visual Gallery', imageUrlsText: '' },
    fields: [
      { key: 'title', label: '画廊标题' },
      { key: 'imageUrlsText', label: '图片地址列表（逗号分隔）', multiline: true },
    ],
  },
  {
    type: 'media-video-showcase',
    category: 'media',
    categoryLabel: '媒体展示',
    label: '视频展播区块',
    defaultProps: { title: 'Product & Workshop Video', summary: '', videoUrl: '' },
    fields: [
      { key: 'title', label: '视频标题' },
      { key: 'summary', label: '视频简介', multiline: true },
      { key: 'videoUrl', label: '视频地址' },
    ],
  },
  {
    type: 'media-before-after',
    category: 'media',
    categoryLabel: '媒体展示',
    label: '双图对比展示',
    defaultProps: { title: 'Detail Comparison', leftCaption: 'Standard Finish', rightCaption: 'Custom Finish' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'leftCaption', label: '左图说明' },
      { key: 'rightCaption', label: '右图说明' },
    ],
  },
  {
    type: 'media-lookbook',
    category: 'media',
    categoryLabel: '媒体展示',
    label: '画册系列陈列',
    defaultProps: { title: 'Collection Lookbook', summary: 'Curated lifestyle and project imagery.', ctaText: 'Browse Catalog', ctaHref: '/products' },
    fields: [
      { key: 'title', label: '画册标题' },
      { key: 'summary', label: '画册简介', multiline: true },
      { key: 'ctaText', label: '按钮文案' },
      { key: 'ctaHref', label: '按钮链接' },
    ],
  },

  // ==================== 8. 品牌故事 5 款（#41） ====================
  {
    type: 'brand-story',
    category: 'brand',
    categoryLabel: '品牌故事',
    label: '企业简介图文',
    defaultProps: { title: 'About Our Company', summary: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '企业介绍', multiline: true },
    ],
  },
  {
    type: 'brand-factory-tour',
    category: 'brand',
    categoryLabel: '品牌故事',
    label: '工厂与产线实力',
    defaultProps: { title: 'Manufacturing Facility', summary: '', imageUrl: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '产线说明', multiline: true },
      { key: 'imageUrl', label: '实景图片地址' },
    ],
  },
  {
    type: 'brand-timeline',
    category: 'brand',
    categoryLabel: '品牌故事',
    label: '企业发展历程',
    defaultProps: { title: 'Company Milestones', itemsText: '' },
    fields: [
      { key: 'title', label: '历程标题' },
      { key: 'itemsText', label: '里程碑（年份|事件，换行分隔）', multiline: true },
    ],
  },
  {
    type: 'brand-metrics',
    category: 'brand',
    categoryLabel: '品牌故事',
    label: '核心能力指标条',
    defaultProps: { title: 'Key Capabilities', itemsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'itemsText', label: '指标项（数值|标签，换行分隔；仅填真实数据）', multiline: true },
    ],
  },
  {
    type: 'brand-team-oem',
    category: 'brand',
    categoryLabel: '品牌故事',
    label: 'OEM/ODM 合作流程',
    defaultProps: { title: 'OEM / ODM Workflow', summary: 'Requirement review → Prototyping → Mass Production → Inspection.' },
    fields: [
      { key: 'title', label: '流程标题' },
      { key: 'summary', label: '流程说明', multiline: true },
    ],
  },

  // ==================== 9. 信任背书 5 款（#42） ====================
  {
    type: 'trust-certificates',
    category: 'trust',
    categoryLabel: '信任背书',
    label: '资质证书展示',
    defaultProps: { title: 'Certifications & Compliance', itemsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'itemsText', label: '真实证书清单（每行一项，留空不生成虚构内容）', multiline: true },
    ],
  },
  {
    type: 'trust-testimonials',
    category: 'trust',
    categoryLabel: '信任背书',
    label: '客户评价展示',
    defaultProps: { title: 'Client Feedback', itemsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'itemsText', label: '真实评价（评价|来源，换行分隔；留空不虚构）', multiline: true },
    ],
  },
  {
    type: 'trust-faq',
    category: 'trust',
    categoryLabel: '信任背书',
    label: '常见问题 FAQ',
    defaultProps: { title: 'Frequently Asked Questions', itemsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'itemsText', label: '问答条目（问题|回答，换行分隔）', multiline: true },
    ],
  },
  {
    type: 'trust-partner-logos',
    category: 'trust',
    categoryLabel: '信任背书',
    label: '合作客户与市场',
    defaultProps: { title: 'Markets & Partners', itemsText: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'itemsText', label: '合作市场/伙伴名称（逗号分隔，留空不虚构）', multiline: true },
    ],
  },
  {
    type: 'trust-quality-process',
    category: 'trust',
    categoryLabel: '信任背书',
    label: '质检与交付保障',
    defaultProps: { title: 'Quality Inspection Process', summary: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '质检流程说明', multiline: true },
    ],
  },

  // ==================== 10. 表单与联系 5 款（#43） ====================
  {
    type: 'inquiry-form',
    category: 'contact',
    categoryLabel: '表单与联系',
    label: '标准询盘表单',
    defaultProps: { title: 'Send an Inquiry', submitText: 'Submit Inquiry' },
    fields: [
      { key: 'title', label: '表单标题' },
      { key: 'submitText', label: '提交按钮' },
    ],
  },
  {
    type: 'contact-split-form',
    category: 'contact',
    categoryLabel: '表单与联系',
    label: '左联系右表单分栏',
    defaultProps: { title: 'Contact Our Export Team', summary: 'Response within 1 business day.', submitText: 'Send Message' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'summary', label: '左侧说明', multiline: true },
      { key: 'submitText', label: '提交按钮' },
    ],
  },
  {
    type: 'contact-info-cards',
    category: 'contact',
    categoryLabel: '表单与联系',
    label: '联系方式信息卡',
    defaultProps: { title: 'Direct Contact Channels', email: '', phone: '', whatsapp: '', address: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'email', label: '联系邮箱' },
      { key: 'phone', label: '联系电话' },
      { key: 'whatsapp', label: 'WhatsApp 链接或号码' },
      { key: 'address', label: '工厂/办公地址' },
    ],
  },
  {
    type: 'contact-floating-entry',
    category: 'contact',
    categoryLabel: '表单与联系',
    label: '悬浮社交/WhatsApp入口',
    defaultProps: { label: 'Chat on WhatsApp', whatsappHref: '', emailHref: '' },
    fields: [
      { key: 'label', label: '入口文案' },
      { key: 'whatsappHref', label: 'WhatsApp 外部链接（点击不计询盘）' },
      { key: 'emailHref', label: '邮箱链接（mailto:）' },
    ],
  },
  {
    type: 'contact-office-map',
    category: 'contact',
    categoryLabel: '表单与联系',
    label: '工厂地址与到访指引',
    defaultProps: { title: 'Visit Our Factory', address: '', hours: '' },
    fields: [
      { key: 'title', label: '区块标题' },
      { key: 'address', label: '详细地址', multiline: true },
      { key: 'hours', label: '接待时间' },
    ],
  },
];

export const BLOCK_CATALOG_MAP: Record<string, BlockCatalogItem> = Object.fromEntries(
  BLOCK_CATALOG.map((item) => [item.type, item])
);

export function createBlockFromCatalog(type: string): PageBlock {
  const item = BLOCK_CATALOG_MAP[type];
  const suffix = Math.random().toString(36).slice(2, 8);
  const prefix = type.replace(/[^a-zA-Z0-9]/g, '').slice(0, 10) || 'block';
  return {
    id: `${prefix}-${suffix}`,
    type,
    props: item ? { ...item.defaultProps } : { title: 'New Section', summary: '' },
  };
}
