import type { ReactNode } from 'react';
import {
  parseSiteBrandConfig,
  PublicNavItem,
  sanitizeBlockText,
  sanitizeHref,
  SiteThemeConfig,
} from '@cj/shared';

interface PublicSiteShellProps {
  siteId: string;
  siteName: string;
  host: string;
  activePath: string;
  navPages: PublicNavItem[];
  theme: SiteThemeConfig;
  siteBrandJson?: string | null;
  sharedHeaderJson?: string | null;
  sharedHeaderHidden?: boolean;
  sharedFooterJson?: string | null;
  sharedFooterHidden?: boolean;
  footerMeta?: string;
  children: ReactNode;
}

function parseSharedObj(raw?: string | null): Record<string, unknown> {
  if (!raw) return {};
  try {
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : {};
  } catch {
    return {};
  }
}

export function PublicSiteShell({
  siteId,
  siteName,
  host,
  activePath,
  navPages,
  theme,
  siteBrandJson,
  sharedHeaderJson,
  sharedHeaderHidden,
  sharedFooterJson,
  sharedFooterHidden,
  footerMeta,
  children,
}: PublicSiteShellProps) {
  const brandHref = navPages.some((nav) => nav.path === '/') ? '/' : '/products';
  const brand = parseSiteBrandConfig(siteBrandJson);
  const sharedHeader = parseSharedObj(sharedHeaderJson);
  const sharedFooter = parseSharedObj(sharedFooterJson);

  const headerBrandLabel =
    typeof sharedHeader.brandLabel === 'string' && sharedHeader.brandLabel.trim()
      ? sanitizeBlockText(sharedHeader.brandLabel.trim())
      : '';
  const headerAnnouncement =
    typeof sharedHeader.announcement === 'string' && sharedHeader.announcement.trim()
      ? sanitizeBlockText(sharedHeader.announcement.trim())
      : '';
  const headerCtaText =
    typeof sharedHeader.ctaText === 'string' && sharedHeader.ctaText.trim()
      ? sanitizeBlockText(sharedHeader.ctaText.trim())
      : '';
  const headerCtaHref = sanitizeHref(sharedHeader.ctaHref, '/contact');
  const footerCustomNote =
    typeof sharedFooter.footerNote === 'string' && sharedFooter.footerNote.trim()
      ? sanitizeBlockText(sharedFooter.footerNote.trim())
      : '';

  const displayBrandName = headerBrandLabel || brand.brandName || siteName;
  const safeLogoUrl = brand.logoUrl ? sanitizeHref(brand.logoUrl, '') : '';
  const displayCopyright = footerCustomNote || brand.copyrightText || `© ${new Date().getUTCFullYear()} ${displayBrandName}`;
  const hasContacts = Boolean(brand.contactEmail || brand.contactPhone || brand.whatsapp || brand.address);

  return (
    <div
      data-site-id={siteId}
      data-site-host={host}
      data-page-path={activePath}
      data-site-brand={displayBrandName}
      style={{
        minHeight: '100vh',
        display: 'flex',
        flexDirection: 'column',
        fontFamily: theme.fontFamily,
        backgroundColor: theme.surfaceColor,
        color: theme.accentColor,
      }}
    >
      {!sharedHeaderHidden && (
        <header
          data-shared-slot="header"
          style={{
            borderBottom: '1px solid #e2e8f0',
            backgroundColor: theme.surfaceColor,
            position: 'sticky',
            top: 0,
            zIndex: 10,
          }}
        >
          {headerAnnouncement && (
            <div
              style={{
                backgroundColor: theme.accentColor,
                color: '#ffffff',
                fontSize: '0.78rem',
                textAlign: 'center',
                padding: '6px 12px',
              }}
            >
              {headerAnnouncement}
            </div>
          )}
          <div
            className="cj-container"
            style={{
              minHeight: '60px',
              paddingTop: '10px',
              paddingBottom: '10px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '12px',
              flexWrap: 'wrap',
            }}
          >
            <a
              href={brandHref}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '10px',
                fontWeight: 700,
                fontSize: '1.05rem',
                color: theme.accentColor,
                textDecoration: 'none',
                letterSpacing: '-0.01em',
              }}
            >
              {safeLogoUrl && (
                <img
                  src={safeLogoUrl}
                  alt={displayBrandName}
                  style={{ height: '28px', width: 'auto', maxWidth: '140px', objectFit: 'contain', display: 'block' }}
                />
              )}
              <span>{displayBrandName}</span>
            </a>

            <nav aria-label="Primary" style={{ display: 'flex', alignItems: 'center', gap: '16px', flexWrap: 'wrap' }}>
              {navPages.map((nav) => {
                const active =
                  nav.path === activePath ||
                  (nav.path === '/products' && activePath.startsWith('/products/'));
                return (
                  <a
                    key={nav.path}
                    href={sanitizeHref(nav.path, '/')}
                    style={{
                      fontSize: '0.9rem',
                      fontWeight: active ? 600 : 500,
                      color: active ? theme.primaryColor : '#475569',
                      textDecoration: 'none',
                    }}
                  >
                    {nav.title}
                  </a>
                );
              })}
              {headerCtaText && (
                <a
                  href={headerCtaHref}
                  style={{
                    fontSize: '0.82rem',
                    fontWeight: 600,
                    backgroundColor: theme.primaryColor,
                    color: '#ffffff',
                    padding: '6px 14px',
                    borderRadius: '6px',
                    textDecoration: 'none',
                  }}
                >
                  {headerCtaText}
                </a>
              )}
            </nav>
          </div>
        </header>
      )}

      <main style={{ flex: 1 }}>{children}</main>

      {!sharedFooterHidden && (
        <footer
          data-shared-slot="footer"
          style={{
            borderTop: '1px solid #e2e8f0',
            backgroundColor: '#f8fafc',
            padding: '24px 0',
            color: '#64748b',
            fontSize: '0.82rem',
          }}
        >
          <div
            className="cj-container"
            style={{
              display: 'flex',
              flexDirection: 'column',
              gap: '10px',
            }}
          >
            {hasContacts && (
              <div style={{ display: 'flex', gap: '16px', flexWrap: 'wrap', color: '#475569' }}>
                {brand.contactEmail && (
                  <a href={`mailto:${brand.contactEmail}`} style={{ color: '#475569', textDecoration: 'none' }}>
                    Email: {brand.contactEmail}
                  </a>
                )}
                {brand.contactPhone && <span>Tel: {brand.contactPhone}</span>}
                {brand.whatsapp && <span>WhatsApp: {brand.whatsapp}</span>}
                {brand.address && <span>Address: {brand.address}</span>}
              </div>
            )}
            <div
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: '12px',
                flexWrap: 'wrap',
              }}
            >
              <span>{displayCopyright}</span>
              <span>{footerMeta || host}</span>
            </div>
          </div>
        </footer>
      )}
    </div>
  );
}
