import {
  PageBlock,
  parseBlocksJson,
  parseThemeConfig,
  PublicProductSummaryItem,
  PublicSitePageResponse,
  sanitizeHref,
  SiteThemeConfig,
} from '@cj/shared';
import { PublicSiteShell } from './PublicSiteShell';

interface SitePageRendererProps {
  page: PublicSitePageResponse;
}

function asString(value: unknown, fallback = ''): string {
  return typeof value === 'string' && value.trim() ? value : fallback;
}

function asPositiveInt(value: unknown, fallback: number): number {
  const num = Number(value);
  return Number.isFinite(num) && num > 0 ? Math.min(Math.floor(num), 12) : fallback;
}

function renderBlock(
  block: PageBlock,
  theme: SiteThemeConfig,
  siteName: string,
  featuredProducts: PublicProductSummaryItem[]
) {
  const props = block.props || {};

  switch (block.type) {
    case 'hero-banner': {
      const headline = asString(props.headline, siteName);
      const subheadline = asString(props.subheadline);
      const ctaText = asString(props.ctaText);
      const ctaHref = sanitizeHref(props.ctaHref, '#contact');

      return (
        <section
          key={block.id}
          data-block-type="hero-banner"
          style={{
            background: `linear-gradient(135deg, ${theme.accentColor} 0%, ${theme.primaryColor} 100%)`,
            color: '#ffffff',
            padding: '80px 24px',
          }}
        >
          <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
            <h1
              style={{
                margin: 0,
                fontSize: 'clamp(2rem, 4vw, 3.25rem)',
                lineHeight: 1.15,
                fontWeight: 700,
                letterSpacing: '-0.02em',
                maxWidth: '760px',
              }}
            >
              {headline}
            </h1>
            {subheadline && (
              <p
                style={{
                  marginTop: '20px',
                  marginBottom: 0,
                  fontSize: '1.125rem',
                  lineHeight: 1.65,
                  color: 'rgba(255,255,255,0.88)',
                  maxWidth: '640px',
                }}
              >
                {subheadline}
              </p>
            )}
            {ctaText && (
              <div style={{ marginTop: '32px' }}>
                <a
                  href={ctaHref}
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
        </section>
      );
    }

    case 'product-grid':
    case 'product-catalog': {
      const title = asString(props.title, 'Products');
      const limit = block.type === 'product-grid' ? Math.min(asPositiveInt(props.limit, 6), 12) : 12;
      const itemsToShow = featuredProducts.slice(0, limit);

      return (
        <section
          key={block.id}
          data-block-type={block.type}
          style={{
            padding: '56px 0',
            backgroundColor: theme.surfaceColor,
            borderBottom: '1px solid #e2e8f0',
          }}
        >
          <div className="cj-container">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'baseline', gap: '16px', flexWrap: 'wrap' }}>
              <h2 style={{ margin: 0, fontSize: '1.65rem', fontWeight: 700, color: theme.accentColor }}>
                {title}
              </h2>
              {itemsToShow.length > 0 && (
                <a
                  href="/products"
                  style={{ fontSize: '0.88rem', fontWeight: 600, color: theme.primaryColor, textDecoration: 'none' }}
                >
                  All Products →
                </a>
              )}
            </div>

            {itemsToShow.length > 0 ? (
              <div className="cj-product-grid" style={{ marginTop: '24px' }}>
                {itemsToShow.map((prod) => (
                  <a
                    key={prod.id}
                    href={`/products/${encodeURIComponent(prod.slug)}`}
                    className="cj-product-card"
                    data-product-slug={prod.slug}
                    data-published-version={prod.publishedVersionNo}
                  >
                    <div style={{ aspectRatio: '4 / 3', backgroundColor: '#f8fafc', overflow: 'hidden' }}>
                      {prod.coverImageUrl ? (
                        <img
                          src={prod.coverImageUrl}
                          alt={prod.name}
                          style={{ width: '100%', height: '100%', objectFit: 'cover', display: 'block' }}
                        />
                      ) : (
                        <div style={{ width: '100%', height: '100%', display: 'grid', placeItems: 'center', color: '#94a3b8', fontSize: '0.85rem' }}>
                          {prod.modelNo || 'Product'}
                        </div>
                      )}
                    </div>
                    <div style={{ padding: '16px' }}>
                      <div style={{ fontWeight: 600, color: theme.accentColor, fontSize: '0.98rem' }}>
                        {prod.name}
                      </div>
                      {prod.modelNo && (
                        <div style={{ marginTop: '4px', fontFamily: 'monospace', color: '#64748b', fontSize: '0.8rem' }}>
                          {prod.modelNo}
                        </div>
                      )}
                    </div>
                  </a>
                ))}
              </div>
            ) : (
              <div style={{ marginTop: '20px', color: '#64748b', fontSize: '0.92rem' }}>
                Product catalog coming soon.
              </div>
            )}
          </div>
        </section>
      );
    }

    case 'brand-story': {
      const title = asString(props.title, `About ${siteName}`);
      const summary = asString(props.summary);

      return (
        <section
          key={block.id}
          data-block-type="brand-story"
          style={{
            padding: '64px 24px',
            backgroundColor: '#f8fafc',
            borderBottom: '1px solid #e2e8f0',
          }}
        >
          <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
            <div style={{ maxWidth: '720px' }}>
              <h2 style={{ margin: 0, fontSize: '1.75rem', fontWeight: 700, color: theme.accentColor }}>
                {title}
              </h2>
              {summary && (
                <p style={{ marginTop: '16px', marginBottom: 0, fontSize: '1.05rem', lineHeight: 1.75, color: '#334155' }}>
                  {summary}
                </p>
              )}
            </div>
          </div>
        </section>
      );
    }

    case 'contact-cta': {
      const title = asString(props.title, 'Ready to get started?');
      const buttonText = asString(props.buttonText, 'Contact Us');
      const buttonHref = sanitizeHref(props.buttonHref, '/contact');

      return (
        <section
          key={block.id}
          data-block-type="contact-cta"
          style={{
            padding: '56px 24px',
            backgroundColor: theme.surfaceColor,
          }}
        >
          <div
            style={{
              maxWidth: '1080px',
              margin: '0 auto',
              borderRadius: '16px',
              backgroundColor: theme.accentColor,
              color: '#ffffff',
              padding: '40px 32px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '24px',
              flexWrap: 'wrap',
            }}
          >
            <h2 style={{ margin: 0, fontSize: '1.5rem', fontWeight: 700 }}>{title}</h2>
            <a
              href={buttonHref}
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

    case 'inquiry-form': {
      const title = asString(props.title, 'Send an Inquiry');
      const submitText = asString(props.submitText, 'Submit Inquiry');

      return (
        <section
          key={block.id}
          data-block-type="inquiry-form"
          style={{
            padding: '64px 24px',
            backgroundColor: theme.surfaceColor,
          }}
        >
          <div style={{ maxWidth: '640px', margin: '0 auto' }}>
            <h2 style={{ margin: 0, fontSize: '1.75rem', fontWeight: 700, color: theme.accentColor }}>
              {title}
            </h2>
            <div
              style={{
                marginTop: '24px',
                border: '1px solid #e2e8f0',
                borderRadius: '12px',
                padding: '24px',
                backgroundColor: '#f8fafc',
                display: 'grid',
                gap: '14px',
              }}
            >
              <div style={{ fontSize: '0.875rem', color: '#475569' }}>Name / Company</div>
              <div style={{ height: '40px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff' }} />
              <div style={{ fontSize: '0.875rem', color: '#475569' }}>Email</div>
              <div style={{ height: '40px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff' }} />
              <div style={{ fontSize: '0.875rem', color: '#475569' }}>Message</div>
              <div style={{ height: '96px', borderRadius: '8px', border: '1px solid #cbd5e1', background: '#ffffff' }} />
              <div>
                <span
                  style={{
                    display: 'inline-block',
                    backgroundColor: theme.primaryColor,
                    color: '#ffffff',
                    padding: '10px 20px',
                    borderRadius: '8px',
                    fontSize: '0.9rem',
                    fontWeight: 600,
                  }}
                >
                  {submitText}
                </span>
              </div>
            </div>
          </div>
        </section>
      );
    }

    default: {
      const fallbackTitle = asString(props.title, block.type);
      const fallbackText = asString(props.summary || props.description);
      return (
        <section
          key={block.id}
          data-block-type={block.type}
          style={{ padding: '48px 24px', borderBottom: '1px solid #e2e8f0' }}
        >
          <div style={{ maxWidth: '1080px', margin: '0 auto' }}>
            <h2 style={{ margin: 0, fontSize: '1.4rem', fontWeight: 600, color: theme.accentColor }}>
              {fallbackTitle}
            </h2>
            {fallbackText && (
              <p style={{ marginTop: '12px', marginBottom: 0, color: '#475569', lineHeight: 1.65 }}>
                {fallbackText}
              </p>
            )}
          </div>
        </section>
      );
    }
  }
}

export function SitePageRenderer({ page }: SitePageRendererProps) {
  const theme = parseThemeConfig(page.themeConfigJson);
  const blocks = parseBlocksJson(page.blocksJson);
  const featuredProducts = page.featuredProducts || [];

  return (
    <PublicSiteShell
      siteId={page.siteId}
      siteName={page.siteName}
      host={page.host}
      activePath={page.path}
      navPages={page.navPages}
      theme={theme}
      siteBrandJson={page.siteBrandJson}
      footerMeta={`${page.host} · v${page.publishedVersionNo}`}
    >
      <div data-published-version={page.publishedVersionNo}>
        {blocks.map((block) => renderBlock(block, theme, page.siteName, featuredProducts))}
      </div>
    </PublicSiteShell>
  );
}
