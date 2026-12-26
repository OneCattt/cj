import type { CSSProperties, ReactNode } from 'react';
import {
  EditorDevice,
  PageBlock,
  PublicArticleSummaryItem,
  PublicContactFormResponse,
  PublicProductSummaryItem,
  resolveBlockDeviceStyle,
  sanitizeBlockText,
  sanitizeHref,
  SiteThemeConfig,
} from './index.js';

export interface CjBlockViewProps {
  block: PageBlock;
  theme: SiteThemeConfig;
  siteName: string;
  featuredProducts?: PublicProductSummaryItem[];
  featuredArticles?: PublicArticleSummaryItem[];
  contactForm?: PublicContactFormResponse | null;
  /** 'public' 使用 buildResponsiveBlockCss 媒体查询；'editor' 在 Puck 画布中按 activeDevice 实时应用三端样式 */
  mode?: 'public' | 'editor';
  activeDevice?: EditorDevice;
  /** 公开展示站传入真实可提交表单组件；编辑器画布未传入时展示表单结构预览 */
  renderInquiryForm?: (opts: {
    title: string;
    submitText: string;
    primaryColor: string;
    contactForm?: PublicContactFormResponse | null;
  }) => ReactNode;
}

function asString(value: unknown, fallback = ''): string {
  const clean = sanitizeBlockText(value).trim();
  return clean ? clean : fallback;
}

function asPositiveInt(value: unknown, fallback: number): number {
  const num = Number(value);
  return Number.isFinite(num) && num > 0 ? Math.min(Math.floor(num), 12) : fallback;
}

function safeBlockAttrId(id: string): string {
  return id.replace(/[^a-zA-Z0-9_-]/g, '');
}

function parsePairs(raw: unknown, sep: RegExp): Array<[string, string]> {
  const text = asString(raw);
  if (!text) return [];
  return text
    .split(sep)
    .map((s) => s.trim())
    .filter(Boolean)
    .map((entry) => {
      const idx = entry.indexOf('|');
      if (idx < 0) return [entry, ''] as [string, string];
      return [entry.slice(0, idx).trim(), entry.slice(idx + 1).trim()] as [string, string];
    });
}

function parseLines(raw: unknown): string[] {
  const text = asString(raw);
  if (!text) return [];
  return text
    .split(/\r?\n/)
    .map((l) => l.trim())
    .filter(Boolean);
}

const DEVICE_LABELS: Record<EditorDevice, string> = {
  desktop: '桌面端',
  tablet: '平板端',
  mobile: '手机端',
};

/**
 * CJ CMS 50 款区块的唯一共享渲染组件（@cj/shared/blocks，零编辑器依赖）。
 * 供 Next.js 公开展示站与工作台 Puck 画布直接复用，确保同版本预览与线上渲染完全一致（#23、#25、#34–#43）。
 */
export function CjBlockView({
  block,
  theme,
  siteName,
  featuredProducts = [],
  featuredArticles = [],
  contactForm,
  mode = 'public',
  activeDevice = 'desktop',
  renderInquiryForm,
}: CjBlockViewProps) {
  const props = block.props || {};
  const attrId = safeBlockAttrId(block.id);
  const isEditor = mode === 'editor';
  const resolved = resolveBlockDeviceStyle(block, activeDevice);

  // 在 Puck 画布中，单端隐藏的区块显示半透明占位条，便于作者随时点选恢复显示且不影响内容与其他设备（#25）
  if (isEditor && resolved.hidden) {
    return (
      <div
        data-block-id={attrId}
        data-block-type={block.type}
        data-hidden-on-device={activeDevice}
        style={{
          padding: '14px 20px',
          backgroundColor: '#f1f5f9',
          border: '1px dashed #94a3b8',
          color: '#475569',
          fontSize: '12px',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          gap: '8px',
        }}
      >
        <span>
          区块「{block.type}」在{DEVICE_LABELS[activeDevice]}已隐藏（其余设备仍正常显示，可在右侧样式面板取消隐藏）
        </span>
        <code style={{ color: '#64748b' }}>{block.id}</code>
      </div>
    );
  }

  const sectionSpacingStyle: CSSProperties = isEditor
    ? { paddingTop: `${resolved.paddingY}px`, paddingBottom: `${resolved.paddingY}px` }
    : {};
  const headingStyle: CSSProperties = isEditor ? { fontSize: `${resolved.fontSize}px` } : {};
  const gridStyle: CSSProperties = isEditor
    ? { gridTemplateColumns: `repeat(${resolved.columns}, minmax(0, 1fr))` }
    : {};
  const mediaStyle: CSSProperties = isEditor
    ? { aspectRatio: resolved.aspectRatio === 'auto' ? '4 / 3' : resolved.aspectRatio }
    : {};

  // 编辑器内防止点击链接跳离工作台
  const linkHref = (raw: unknown, fallback = '/') => (isEditor ? undefined : sanitizeHref(raw, fallback));

  // ==================== 1. 导航 5 款（#34） ====================
  if (block.type === 'nav-breadcrumb') {
    const homeLabel = asString(props.homeLabel, 'Home');
    const parentLabel = asString(props.parentLabel);
    const parentHref = linkHref(props.parentHref, '/products');
    const currentLabel = asString(props.currentLabel, siteName);
    return (
      <nav
        data-block-id={attrId}
        data-block-type={block.type}
        aria-label="Breadcrumb"
        style={{
          ...sectionSpacingStyle,
          backgroundColor: '#f8fafc',
          borderBottom: '1px solid #e2e8f0',
          paddingLeft: '24px',
          paddingRight: '24px',
        }}
      >
        <div
          style={{
            maxWidth: '1080px',
            margin: '0 auto',
            fontSize: '0.85rem',
            color: '#64748b',
            display: 'flex',
            gap: '8px',
            flexWrap: 'wrap',
          }}
        >
          <a href={isEditor ? undefined : '/'} style={{ color: theme.primaryColor, textDecoration: 'none' }}>
            {homeLabel}
          </a>
          {parentLabel && (
            <>
              <span>/</span>
              <a href={parentHref} style={{ color: theme.primaryColor, textDecoration: 'none' }}>
                {parentLabel}
              </a>
            </>
          )}
          <span>/</span>
          <span style={{ color: theme.accentColor, fontWeight: 600 }}>{currentLabel}</span>
        </div>
      </nav>
    );
  }

  if (block.type.startsWith('nav-')) {
    const title = asString(props.title, siteName);
    const links = parsePairs(props.linksText, /,/);
    const ctaText = asString(props.ctaText);
    const ctaHref = linkHref(props.ctaHref, '/contact');
    const note = asString(props.note || props.subtitle);
    const isCentered = block.type === 'nav-header-centered';
    const isFooterCols = block.type === 'nav-footer-columns';

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          backgroundColor: isFooterCols ? '#f8fafc' : theme.surfaceColor,
          borderBottom: '1px solid #e2e8f0',
          paddingLeft: '24px',
          paddingRight: '24px',
        }}
      >
        <div
          style={{
            maxWidth: '1080px',
            margin: '0 auto',
            display: 'flex',
            flexDirection: isCentered ? 'column' : 'row',
            justifyContent: isCentered ? 'center' : 'space-between',
            alignItems: 'center',
            textAlign: isCentered ? 'center' : 'left',
            gap: '16px',
            flexWrap: 'wrap',
          }}
        >
          <div>
            <div data-block-heading="" style={{ ...headingStyle, fontWeight: 700, color: theme.accentColor }}>
              {title}
            </div>
            {note && <div style={{ marginTop: '4px', fontSize: '0.88rem', color: '#64748b' }}>{note}</div>}
          </div>
          <div style={{ display: 'flex', gap: '16px', alignItems: 'center', flexWrap: 'wrap' }}>
            {links.map(([label, href], i) => (
              <a
                key={i}
                href={linkHref(href, '/')}
                data-nav-href={sanitizeHref(href, '/')}
                style={{ color: theme.primaryColor, textDecoration: 'none', fontSize: '0.9rem', fontWeight: 500 }}
              >
                {label}
              </a>
            ))}
            {ctaText && (
              <a
                href={ctaHref}
                data-nav-href={sanitizeHref(props.ctaHref, '/contact')}
                style={{
                  backgroundColor: theme.primaryColor,
                  color: '#ffffff',
                  padding: '8px 16px',
                  borderRadius: '6px',
                  fontSize: '0.88rem',
                  fontWeight: 600,
                  textDecoration: 'none',
                }}
              >
                {ctaText}
              </a>
            )}
          </div>
        </div>
      </section>
    );
  }

  // ==================== 2. 首屏 6 款（#35） ====================
  if (
    block.type === 'hero-banner' ||
    block.type === 'hero-centered' ||
    block.type === 'hero-product-focus' ||
    block.type === 'hero-carousel' ||
    block.type === 'hero-video' ||
    block.type === 'hero-split'
  ) {
    const eyebrow = asString(props.eyebrow);
    const headline = asString(props.headline, siteName);
    const subheadline = asString(props.subheadline);
    const ctaText = asString(props.ctaText);
    const ctaHref = linkHref(props.ctaHref, '#contact');
    const imageUrl = sanitizeHref(props.imageUrl, '');
    const videoUrl = sanitizeHref(props.videoUrl, '');
    const slides = block.type === 'hero-carousel' ? parsePairs(props.slidesText, /,/) : [];
    const isCentered = block.type === 'hero-centered';
    const isSplit = block.type === 'hero-split' || block.type === 'hero-video';

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          background:
            imageUrl && imageUrl !== '#' && block.type === 'hero-banner'
              ? `linear-gradient(135deg, rgba(15,23,42,0.78), rgba(15,23,42,0.55)), url(${imageUrl}) center/cover no-repeat`
              : `linear-gradient(135deg, ${theme.accentColor} 0%, ${theme.primaryColor} 100%)`,
          color: '#ffffff',
          paddingLeft: '24px',
          paddingRight: '24px',
        }}
      >
        <div
          style={{
            maxWidth: '1080px',
            margin: '0 auto',
            textAlign: isCentered ? 'center' : 'left',
            display: isSplit ? 'grid' : 'block',
            gridTemplateColumns: isSplit ? 'repeat(auto-fit, minmax(260px, 1fr))' : undefined,
            gap: isSplit ? '32px' : undefined,
            alignItems: 'center',
          }}
        >
          <div>
            {eyebrow && (
              <div style={{ fontSize: '0.78rem', fontWeight: 700, letterSpacing: '0.1em', opacity: 0.85, marginBottom: '12px' }}>
                {eyebrow}
              </div>
            )}
            <h1
              data-block-heading=""
              style={{
                ...headingStyle,
                margin: 0,
                lineHeight: 1.15,
                fontWeight: 700,
                letterSpacing: '-0.02em',
                maxWidth: isCentered ? '760px' : '680px',
                marginLeft: isCentered ? 'auto' : undefined,
                marginRight: isCentered ? 'auto' : undefined,
              }}
            >
              {headline}
            </h1>
            {subheadline && (
              <p
                style={{
                  marginTop: '18px',
                  marginBottom: 0,
                  fontSize: '1.08rem',
                  lineHeight: 1.65,
                  color: 'rgba(255,255,255,0.88)',
                  maxWidth: '640px',
                  marginLeft: isCentered ? 'auto' : undefined,
                  marginRight: isCentered ? 'auto' : undefined,
                }}
              >
                {subheadline}
              </p>
            )}
            {slides.length > 0 && (
              <div style={{ marginTop: '20px', display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
                {slides.map(([label, href], i) => (
                  <a
                    key={i}
                    href={linkHref(href, '/products')}
                    style={{
                      backgroundColor: 'rgba(255,255,255,0.16)',
                      color: '#ffffff',
                      padding: '6px 14px',
                      borderRadius: '999px',
                      fontSize: '0.84rem',
                      textDecoration: 'none',
                    }}
                  >
                    {label}
                  </a>
                ))}
              </div>
            )}
            {ctaText && (
              <div style={{ marginTop: '28px' }}>
                <a
                  href={ctaHref}
                  data-href={sanitizeHref(props.ctaHref, '#contact')}
                  style={{
                    display: 'inline-block',
                    backgroundColor: '#ffffff',
                    color: theme.accentColor,
                    padding: '12px 24px',
                    borderRadius: '8px',
                    fontWeight: 600,
                    fontSize: '0.95rem',
                    textDecoration: 'none',
                  }}
                >
                  {ctaText}
                </a>
              </div>
            )}
          </div>

          {isSplit && (
            <div
              style={{
                borderRadius: '14px',
                overflow: 'hidden',
                backgroundColor: 'rgba(255,255,255,0.12)',
                minHeight: '220px',
                display: 'grid',
                placeItems: 'center',
              }}
            >
              {block.type === 'hero-video' && videoUrl && videoUrl !== '#' ? (
                <video src={videoUrl} controls style={{ width: '100%', maxHeight: '320px', display: 'block' }} />
              ) : imageUrl && imageUrl !== '#' ? (
                <img
                  src={imageUrl}
                  alt={headline}
                  style={{ width: '100%', height: '100%', maxHeight: '340px', objectFit: 'cover', display: 'block' }}
                />
              ) : (
                <div style={{ padding: '24px', textAlign: 'center', fontSize: '0.9rem', opacity: 0.85 }}>
                  {block.type === 'hero-video' ? 'Production Showcase Video' : siteName}
                </div>
              )}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 3. 营销推广 4 款（#36） ====================
  if (block.type === 'contact-cta' || block.type === 'promo-banner' || block.type === 'promo-announcement') {
    const title = asString(props.title, 'Ready to get started?');
    const badge = asString(props.badge);
    const summary = asString(props.summary);
    const buttonText = asString(props.buttonText, 'Contact Us');
    const buttonHref = linkHref(props.buttonHref, '/contact');
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{ ...sectionSpacingStyle, paddingLeft: '24px', paddingRight: '24px', backgroundColor: theme.surfaceColor }}
      >
        <div
          style={{
            maxWidth: '1080px',
            margin: '0 auto',
            borderRadius: '16px',
            backgroundColor: theme.accentColor,
            color: '#ffffff',
            padding: '36px 32px',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '24px',
            flexWrap: 'wrap',
          }}
        >
          <div style={{ maxWidth: '680px' }}>
            {badge && <div style={{ fontSize: '0.75rem', fontWeight: 700, opacity: 0.8, marginBottom: '6px' }}>{badge}</div>}
            <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700 }}>
              {title}
            </h2>
            {summary && <p style={{ marginTop: '10px', marginBottom: 0, opacity: 0.88, fontSize: '0.98rem' }}>{summary}</p>}
          </div>
          <a
            href={buttonHref}
            data-href={sanitizeHref(props.buttonHref, '/contact')}
            style={{
              display: 'inline-block',
              backgroundColor: theme.primaryColor,
              color: '#ffffff',
              padding: '12px 24px',
              borderRadius: '8px',
              fontWeight: 600,
              fontSize: '0.95rem',
              textDecoration: 'none',
            }}
          >
            {buttonText}
          </a>
        </div>
      </section>
    );
  }

  if (block.type === 'promo-dual-cards') {
    const leftTitle = asString(props.leftTitle, 'View Products');
    const leftHref = linkHref(props.leftHref, '/products');
    const rightTitle = asString(props.rightTitle, 'Request Quote');
    const rightHref = linkHref(props.rightHref, '/contact');
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{ ...sectionSpacingStyle, paddingLeft: '24px', paddingRight: '24px', backgroundColor: theme.surfaceColor }}
      >
        <div
          style={{
            maxWidth: '1080px',
            margin: '0 auto',
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))',
            gap: '20px',
          }}
        >
          <a
            href={leftHref}
            data-href={sanitizeHref(props.leftHref, '/products')}
            style={{
              borderRadius: '14px',
              padding: '28px',
              backgroundColor: '#f8fafc',
              border: '1px solid #e2e8f0',
              textDecoration: 'none',
              color: theme.accentColor,
            }}
          >
            <div data-block-heading="" style={{ ...headingStyle, fontWeight: 700 }}>
              {leftTitle} →
            </div>
          </a>
          <a
            href={rightHref}
            data-href={sanitizeHref(props.rightHref, '/contact')}
            style={{
              borderRadius: '14px',
              padding: '28px',
              backgroundColor: theme.primaryColor,
              textDecoration: 'none',
              color: '#ffffff',
            }}
          >
            <div data-block-heading="" style={{ ...headingStyle, fontWeight: 700 }}>
              {rightTitle} →
            </div>
          </a>
        </div>
      </section>
    );
  }

  // ==================== 4. 商品目录 6 款（#37） ====================
  if (
    block.type === 'product-grid' ||
    block.type === 'product-catalog' ||
    block.type === 'catalog-category-tabs' ||
    block.type === 'catalog-featured-row' ||
    block.type === 'catalog-compare-cards' ||
    block.type === 'catalog-category-wall' ||
    block.type === 'product-detail-related'
  ) {
    const title = asString(props.title, 'Products');
    const summary = asString(props.summary);
    const categoryFilter = asString(props.categoryName).toLowerCase();
    const limit = Math.min(asPositiveInt(props.limit, block.type === 'product-catalog' ? 12 : 6), 12);
    const filtered = categoryFilter
      ? featuredProducts.filter((p) => (p.categoryName || '').toLowerCase() === categoryFilter)
      : featuredProducts;
    const itemsToShow = filtered.slice(0, limit);

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          backgroundColor: theme.surfaceColor,
          borderBottom: '1px solid #e2e8f0',
          paddingLeft: '24px',
          paddingRight: '24px',
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: '16px', flexWrap: 'wrap' }}>
            <div>
              <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
                {title}
              </h2>
              {summary && <p style={{ marginTop: '6px', marginBottom: 0, fontSize: '0.9rem', color: '#64748b' }}>{summary}</p>}
            </div>
            {itemsToShow.length > 0 && (
              <a
                href={isEditor ? undefined : '/products'}
                style={{ fontSize: '0.88rem', fontWeight: 600, color: theme.primaryColor, textDecoration: 'none' }}
              >
                All Products →
              </a>
            )}
          </div>
          {itemsToShow.length > 0 ? (
            <div data-block-grid="" style={{ ...gridStyle, marginTop: '24px', display: 'grid', gap: '20px' }}>
              {itemsToShow.map((prod) => (
                <a
                  key={prod.id}
                  href={isEditor ? undefined : `/products/${encodeURIComponent(prod.slug)}`}
                  data-product-slug={prod.slug}
                  data-published-version={prod.publishedVersionNo}
                  style={{
                    borderRadius: '10px',
                    border: '1px solid #e2e8f0',
                    overflow: 'hidden',
                    backgroundColor: '#ffffff',
                    textDecoration: 'none',
                    color: theme.accentColor,
                    display: 'block',
                  }}
                >
                  <div data-block-media="" style={{ ...mediaStyle, backgroundColor: '#f8fafc', overflow: 'hidden' }}>
                    {prod.coverImageUrl ? (
                      <img
                        src={prod.coverImageUrl}
                        alt={prod.name}
                        style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
                      />
                    ) : (
                      <div style={{ width: '100%', height: '100%', display: 'grid', placeItems: 'center', color: '#94a3b8', fontSize: '0.85rem', minHeight: '140px' }}>
                        {prod.modelNo || 'Product'}
                      </div>
                    )}
                  </div>
                  <div style={{ padding: '16px' }}>
                    <div style={{ fontWeight: 600, color: theme.accentColor, fontSize: '0.98rem' }}>{prod.name}</div>
                    {prod.modelNo && (
                      <div style={{ marginTop: '4px', fontFamily: 'monospace', color: '#64748b', fontSize: '0.8rem' }}>{prod.modelNo}</div>
                    )}
                    {prod.categoryName && (
                      <div style={{ marginTop: '4px', color: theme.primaryColor, fontSize: '0.78rem' }}>{prod.categoryName}</div>
                    )}
                  </div>
                </a>
              ))}
            </div>
          ) : (
            <div style={{ marginTop: '20px', color: '#64748b', fontSize: '0.92rem' }}>
              {isEditor ? '当前站点暂无已上架产品（发布产品后自动展示在此区块）' : 'Product catalog coming soon.'}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 5. 商品详情 5 款（#38） ====================
  if (block.type.startsWith('product-detail-')) {
    const title = asString(props.title, 'Product Details');
    const targetSlug = asString(props.productSlug);
    const bound = (targetSlug ? featuredProducts.find((p) => p.slug === targetSlug) : featuredProducts[0]) || null;
    const summary = asString(props.summary, bound?.summary || '');
    const ctaText = asString(props.ctaText);
    const ctaHref = linkHref(props.ctaHref, bound ? `/products/${encodeURIComponent(bound.slug)}` : '/contact');

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          paddingLeft: '24px',
          paddingRight: '24px',
          borderBottom: '1px solid #e2e8f0',
          backgroundColor: theme.surfaceColor,
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
            {title}
          </h2>
          {bound ? (
            <div
              style={{
                marginTop: '20px',
                display: 'grid',
                gridTemplateColumns: 'repeat(auto-fit, minmax(260px, 1fr))',
                gap: '24px',
                alignItems: 'center',
              }}
            >
              {bound.coverImageUrl && (
                <img
                  src={bound.coverImageUrl}
                  alt={bound.name}
                  style={{ width: '100%', maxHeight: '300px', objectFit: 'cover', borderRadius: '10px', border: '1px solid #e2e8f0' }}
                />
              )}
              <div>
                <div style={{ fontWeight: 700, fontSize: '1.15rem', color: theme.accentColor }}>{bound.name}</div>
                {bound.modelNo && (
                  <div style={{ marginTop: '4px', fontFamily: 'monospace', color: '#64748b', fontSize: '0.88rem' }}>
                    Model: {bound.modelNo}
                  </div>
                )}
                {summary && <p style={{ marginTop: '12px', color: '#334155', lineHeight: 1.7 }}>{summary}</p>}
                <div style={{ marginTop: '16px' }}>
                  <a
                    href={isEditor ? undefined : `/products/${encodeURIComponent(bound.slug)}`}
                    style={{ color: theme.primaryColor, fontWeight: 600, textDecoration: 'none', fontSize: '0.92rem' }}
                  >
                    {ctaText || 'Inspect Full Specifications →'}
                  </a>
                </div>
              </div>
            </div>
          ) : (
            <div style={{ marginTop: '14px', color: '#64748b', fontSize: '0.92rem' }}>
              {summary || (isEditor ? '尚未绑定当前站已上架产品，请在右侧属性栏选择产品 Slug' : 'No published product bound yet.')}
              {ctaText && (
                <div style={{ marginTop: '12px' }}>
                  <a href={ctaHref} style={{ color: theme.primaryColor, fontWeight: 600, textDecoration: 'none' }}>
                    {ctaText} →
                  </a>
                </div>
              )}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 6. 文章内容 4 款（#39） ====================
  if (block.type.startsWith('article-')) {
    const title = asString(props.title, 'Articles');
    const catFilter = asString(props.categoryName).toLowerCase();
    const limit = Math.min(asPositiveInt(props.limit, 6), 12);
    const items = (catFilter
      ? featuredArticles.filter((a) => (a.categoryName || '').toLowerCase() === catFilter)
      : featuredArticles
    ).slice(0, limit);

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          paddingLeft: '24px',
          paddingRight: '24px',
          borderBottom: '1px solid #e2e8f0',
          backgroundColor: theme.surfaceColor,
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: '16px', flexWrap: 'wrap' }}>
            <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
              {title}
            </h2>
            {items.length > 0 && (
              <a href={isEditor ? undefined : '/articles'} style={{ fontSize: '0.88rem', fontWeight: 600, color: theme.primaryColor, textDecoration: 'none' }}>
                All Articles →
              </a>
            )}
          </div>
          {block.type === 'article-detail-body' ? (
            <p style={{ marginTop: '16px', color: '#334155', lineHeight: 1.75 }}>{asString(props.summary)}</p>
          ) : items.length > 0 ? (
            <div data-block-grid="" style={{ ...gridStyle, marginTop: '20px', display: 'grid', gap: '20px' }}>
              {items.map((art) => (
                <a
                  key={art.id}
                  href={isEditor ? undefined : `/articles/${encodeURIComponent(art.slug)}`}
                  style={{
                    borderRadius: '10px',
                    border: '1px solid #e2e8f0',
                    padding: '18px',
                    textDecoration: 'none',
                    color: theme.accentColor,
                    backgroundColor: '#ffffff',
                  }}
                >
                  {art.categoryName && <div style={{ fontSize: '0.75rem', color: theme.primaryColor, fontWeight: 600 }}>{art.categoryName}</div>}
                  <div style={{ marginTop: '6px', fontWeight: 700, fontSize: '1rem' }}>{art.title}</div>
                  {art.summary && (
                    <p style={{ marginTop: '8px', marginBottom: 0, fontSize: '0.88rem', color: '#475569', lineHeight: 1.6 }}>
                      {art.summary}
                    </p>
                  )}
                </a>
              ))}
            </div>
          ) : (
            <div style={{ marginTop: '14px', color: '#64748b', fontSize: '0.92rem' }}>
              {isEditor ? '当前站点暂无已发布文章' : 'No published articles yet.'}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 7. 媒体展示 5 款（#40） ====================
  if (block.type.startsWith('media-')) {
    const title = asString(props.title, 'Gallery');
    const summary = asString(props.summary);
    const urls = asString(props.imageUrlsText)
      .split(',')
      .map((u) => sanitizeHref(u.trim(), ''))
      .filter((u) => u && u !== '#');
    const videoUrl = sanitizeHref(props.videoUrl, '');
    const ctaText = asString(props.ctaText);
    const ctaHref = linkHref(props.ctaHref, '/products');

    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          paddingLeft: '24px',
          paddingRight: '24px',
          borderBottom: '1px solid #e2e8f0',
          backgroundColor: '#f8fafc',
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
            {title}
          </h2>
          {summary && <p style={{ marginTop: '12px', color: '#475569', lineHeight: 1.7 }}>{summary}</p>}
          {block.type === 'media-video-showcase' && videoUrl && videoUrl !== '#' ? (
            <div style={{ marginTop: '20px' }}>
              <video src={videoUrl} controls style={{ width: '100%', maxHeight: '420px', borderRadius: '12px' }} />
            </div>
          ) : urls.length > 0 ? (
            <div data-block-grid="" style={{ ...gridStyle, marginTop: '20px', display: 'grid', gap: '16px' }}>
              {urls.map((src, i) => (
                <div
                  key={i}
                  data-block-media=""
                  style={{ ...mediaStyle, borderRadius: '10px', overflow: 'hidden', border: '1px solid #e2e8f0', backgroundColor: '#ffffff' }}
                >
                  <img src={src} alt={`${title} ${i + 1}`} style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }} />
                </div>
              ))}
            </div>
          ) : block.type === 'media-before-after' ? (
            <div style={{ marginTop: '18px', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '16px' }}>
              <div style={{ borderRadius: '10px', border: '1px solid #e2e8f0', backgroundColor: '#ffffff', padding: '20px', textAlign: 'center', fontSize: '0.88rem', color: '#475569' }}>
                {asString(props.leftCaption, 'Before')}
              </div>
              <div style={{ borderRadius: '10px', border: '1px solid #e2e8f0', backgroundColor: '#ffffff', padding: '20px', textAlign: 'center', fontSize: '0.88rem', color: '#475569' }}>
                {asString(props.rightCaption, 'After')}
              </div>
            </div>
          ) : null}
          {ctaText && (
            <div style={{ marginTop: '20px' }}>
              <a href={ctaHref} style={{ color: theme.primaryColor, fontWeight: 600, textDecoration: 'none' }}>
                {ctaText} →
              </a>
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 8 & 9. 品牌故事 5 款 & 信任背书 5 款（#41、#42，不生成虚构内容） ====================
  if (block.type.startsWith('brand-') || block.type.startsWith('trust-')) {
    const title = asString(props.title, `About ${siteName}`);
    const summary = asString(props.summary);
    const lines = parseLines(props.itemsText);
    const imageUrl = sanitizeHref(props.imageUrl, '');
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          paddingLeft: '24px',
          paddingRight: '24px',
          backgroundColor: '#f8fafc',
          borderBottom: '1px solid #e2e8f0',
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
            {title}
          </h2>
          {summary && (
            <p style={{ marginTop: '14px', marginBottom: 0, fontSize: '1.02rem', lineHeight: 1.75, color: '#334155', maxWidth: '760px' }}>
              {summary}
            </p>
          )}
          {imageUrl && imageUrl !== '#' && (
            <img
              src={imageUrl}
              alt={title}
              style={{ marginTop: '18px', width: '100%', maxHeight: '340px', objectFit: 'cover', borderRadius: '10px', border: '1px solid #e2e8f0' }}
            />
          )}
          {lines.length > 0 && (
            <div style={{ marginTop: '20px', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '14px' }}>
              {lines.map((line, i) => {
                const idx = line.indexOf('|');
                const k = idx >= 0 ? line.slice(0, idx).trim() : line;
                const v = idx >= 0 ? line.slice(idx + 1).trim() : '';
                return (
                  <div key={i} style={{ backgroundColor: '#ffffff', border: '1px solid #e2e8f0', borderRadius: '10px', padding: '16px' }}>
                    <div style={{ fontWeight: 700, color: theme.accentColor }}>{k}</div>
                    {v && <div style={{ marginTop: '6px', color: '#475569', fontSize: '0.9rem', lineHeight: 1.6 }}>{v}</div>}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>
    );
  }

  // ==================== 10. 表单与联系 5 款（#43，外链点击不产生询盘） ====================
  if (block.type === 'inquiry-form' || block.type === 'contact-split-form') {
    const title = asString(props.title, 'Send an Inquiry');
    const summary = asString(props.summary);
    const submitText = asString(props.submitText, 'Submit Inquiry');
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{ ...sectionSpacingStyle, paddingLeft: '16px', paddingRight: '16px', backgroundColor: theme.surfaceColor }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          {summary && <p style={{ textAlign: 'center', color: '#475569', marginBottom: '16px' }}>{summary}</p>}
          {renderInquiryForm ? (
            renderInquiryForm({ title, submitText, primaryColor: theme.primaryColor, contactForm })
          ) : (
            <div
              style={{
                maxWidth: '580px',
                margin: '0 auto',
                borderRadius: '12px',
                border: '1px solid #e2e8f0',
                padding: '24px',
                backgroundColor: '#ffffff',
              }}
            >
              <h3 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
                {title}
              </h3>
              <div style={{ marginTop: '14px', display: 'grid', gap: '10px', fontSize: '0.85rem', color: '#64748b' }}>
                {(contactForm?.fields || [
                  { key: 'buyerName', label: 'Your Name' },
                  { key: 'buyerEmail', label: 'Business Email' },
                  { key: 'message', label: 'Message' },
                ]).map((f) => (
                  <div key={f.key} style={{ border: '1px solid #cbd5e1', borderRadius: '6px', padding: '8px 10px', backgroundColor: '#f8fafc' }}>
                    {f.label}
                  </div>
                ))}
                <div>
                  <span
                    style={{
                      display: 'inline-block',
                      backgroundColor: theme.primaryColor,
                      color: '#ffffff',
                      padding: '8px 18px',
                      borderRadius: '8px',
                      fontWeight: 600,
                    }}
                  >
                    {submitText}
                  </span>
                </div>
              </div>
            </div>
          )}
        </div>
      </section>
    );
  }

  if (block.type === 'contact-floating-entry') {
    const label = asString(props.label, 'Chat on WhatsApp');
    const waHref = linkHref(props.whatsappHref, '');
    const emailHref = linkHref(props.emailHref, '');
    const hasWa = Boolean(sanitizeHref(props.whatsappHref, '') && sanitizeHref(props.whatsappHref, '') !== '#');
    const hasEmail = Boolean(sanitizeHref(props.emailHref, '') && sanitizeHref(props.emailHref, '') !== '#');
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{ ...sectionSpacingStyle, paddingLeft: '24px', paddingRight: '24px', backgroundColor: theme.surfaceColor }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto', display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
          {(hasWa || isEditor) && (
            <a
              href={waHref}
              target={isEditor ? undefined : '_blank'}
              rel={isEditor ? undefined : 'noreferrer'}
              data-external-contact="whatsapp"
              style={{
                backgroundColor: '#16a34a',
                color: '#ffffff',
                padding: '10px 18px',
                borderRadius: '999px',
                fontWeight: 600,
                textDecoration: 'none',
                fontSize: '0.9rem',
              }}
            >
              {label}
            </a>
          )}
          {hasEmail && (
            <a
              href={emailHref}
              data-external-contact="email"
              style={{
                border: `1px solid ${theme.primaryColor}`,
                color: theme.primaryColor,
                padding: '10px 18px',
                borderRadius: '999px',
                fontWeight: 600,
                textDecoration: 'none',
                fontSize: '0.9rem',
              }}
            >
              Email Us
            </a>
          )}
        </div>
      </section>
    );
  }

  if (block.type === 'contact-info-cards' || block.type === 'contact-office-map') {
    const title = asString(props.title, 'Contact Information');
    const items = [
      ['Email', asString(props.email)],
      ['Phone', asString(props.phone)],
      ['WhatsApp', asString(props.whatsapp)],
      ['Address', asString(props.address)],
      ['Hours', asString(props.hours)],
    ].filter(([, val]) => Boolean(val));
    return (
      <section
        data-block-id={attrId}
        data-block-type={block.type}
        style={{
          ...sectionSpacingStyle,
          paddingLeft: '24px',
          paddingRight: '24px',
          borderBottom: '1px solid #e2e8f0',
          backgroundColor: theme.surfaceColor,
        }}
      >
        <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
          <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 700, color: theme.accentColor }}>
            {title}
          </h2>
          {items.length > 0 && (
            <div style={{ marginTop: '18px', display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(220px, 1fr))', gap: '14px' }}>
              {items.map(([k, v], i) => (
                <div key={i} style={{ border: '1px solid #e2e8f0', borderRadius: '10px', padding: '14px', backgroundColor: '#f8fafc' }}>
                  <div style={{ fontSize: '0.78rem', color: '#64748b', fontWeight: 600 }}>{k}</div>
                  <div style={{ marginTop: '4px', color: theme.accentColor, fontWeight: 500 }}>{v}</div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>
    );
  }

  // Fallback：历史未知或未适配区块（原样保真渲染）
  const fallbackTitle = asString(props.title || props.headline, block.type);
  const fallbackText = asString(props.summary || props.description);
  return (
    <section
      data-block-id={attrId}
      data-block-type={block.type}
      style={{ ...sectionSpacingStyle, paddingLeft: '24px', paddingRight: '24px', borderBottom: '1px solid #e2e8f0' }}
    >
      <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
        <h2 data-block-heading="" style={{ ...headingStyle, margin: 0, fontWeight: 600, color: theme.accentColor }}>
          {fallbackTitle}
        </h2>
        {fallbackText && <p style={{ marginTop: '12px', marginBottom: 0, color: '#475569', lineHeight: 1.65 }}>{fallbackText}</p>}
      </div>
    </section>
  );
}
