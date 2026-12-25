import type { ReactNode } from 'react';
import { PublicNavItem, sanitizeHref, SiteThemeConfig } from '@cj/shared';

interface PublicSiteShellProps {
  siteId: string;
  siteName: string;
  host: string;
  activePath: string;
  navPages: PublicNavItem[];
  theme: SiteThemeConfig;
  footerMeta?: string;
  children: ReactNode;
}

export function PublicSiteShell({
  siteId,
  siteName,
  host,
  activePath,
  navPages,
  theme,
  footerMeta,
  children,
}: PublicSiteShellProps) {
  const brandHref = navPages.some((nav) => nav.path === '/') ? '/' : '/products';

  return (
    <div
      data-site-id={siteId}
      data-site-host={host}
      data-page-path={activePath}
      style={{
        minHeight: '100vh',
        display: 'flex',
        flexDirection: 'column',
        fontFamily: theme.fontFamily,
        backgroundColor: theme.surfaceColor,
        color: theme.accentColor,
      }}
    >
      <header
        style={{
          borderBottom: '1px solid #e2e8f0',
          backgroundColor: theme.surfaceColor,
          position: 'sticky',
          top: 0,
          zIndex: 10,
        }}
      >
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
              fontWeight: 700,
              fontSize: '1.05rem',
              color: theme.accentColor,
              textDecoration: 'none',
              letterSpacing: '-0.01em',
            }}
          >
            {siteName}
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
          </nav>
        </div>
      </header>

      <main style={{ flex: 1 }}>{children}</main>

      <footer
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
            justifyContent: 'space-between',
            alignItems: 'center',
            gap: '12px',
            flexWrap: 'wrap',
          }}
        >
          <span>© {new Date().getUTCFullYear()} {siteName}</span>
          <span>{footerMeta || host}</span>
        </div>
      </footer>
    </div>
  );
}
