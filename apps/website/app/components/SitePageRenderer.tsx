import {
  buildResponsiveBlockCss,
  parseBlocksJson,
  parseThemeConfig,
  PublicSitePageResponse,
  sanitizeHref,
} from '@cj/shared';
import { CjBlockView } from '@cj/shared/blocks';
import { ContactFormClient } from './ContactFormClient';
import { PublicSiteShell } from './PublicSiteShell';
import { SiteTrackingClient } from './SiteTrackingClient';

interface SitePageRendererProps {
  page: PublicSitePageResponse;
}

const SOCIAL_LABELS: Record<string, string> = {
  whatsapp: 'WhatsApp',
  linkedin: 'LinkedIn',
  youtube: 'YouTube',
  facebook: 'Facebook',
  instagram: 'Instagram',
  x: 'X',
};

function parseSocialLinks(raw?: string | null): Array<{ key: string; label: string; href: string }> {
  if (!raw) return [];
  try {
    const obj = JSON.parse(raw) as Record<string, unknown>;
    return Object.entries(obj)
      .filter(([, val]) => typeof val === 'string' && val.trim().length > 0)
      .map(([k, val]) => ({
        key: k,
        label: SOCIAL_LABELS[k.toLowerCase()] || k,
        href: sanitizeHref(val, '#'),
      }))
      .filter((item) => item.href !== '#');
  } catch {
    return [];
  }
}

/**
 * 访客端公开页面渲染器（Next.js Server Component）。
 * 直接复用 @cj/shared/blocks 中的 CjBlockView，绝不加载 @puckeditor/core 编辑器代码（#23）。
 * 同步承载多语言切换条（#60）、社交入口（#64，纯外链不生成询盘）、按站点 Google Tag（#65）与访问采集（#66）。
 */
export function SitePageRenderer({ page }: SitePageRendererProps) {
  const theme = parseThemeConfig(page.themeConfigJson);
  const blocks = parseBlocksJson(page.blocksJson);
  const featuredProducts = page.featuredProducts || [];
  const featuredArticles = page.featuredArticles || [];
  const responsiveCss = buildResponsiveBlockCss(blocks);
  const enabledLanguages = page.enabledLanguages || [];
  const resolvedLang = page.resolvedLanguage || page.defaultLanguage || 'en';
  const socialLinks = parseSocialLinks(page.socialLinksJson);

  return (
    <PublicSiteShell
      siteId={page.siteId}
      siteName={page.siteName}
      host={page.host}
      activePath={page.path}
      navPages={page.navPages}
      theme={theme}
      siteBrandJson={page.siteBrandJson}
      sharedHeaderJson={page.sharedHeaderJson}
      sharedHeaderHidden={page.sharedHeaderHidden}
      sharedFooterJson={page.sharedFooterJson}
      sharedFooterHidden={page.sharedFooterHidden}
      footerMeta={`${page.host} · v${page.publishedVersionNo} · ${resolvedLang.toUpperCase()}`}
    >
      {responsiveCss && <style dangerouslySetInnerHTML={{ __html: responsiveCss }} />}
      <SiteTrackingClient siteId={page.siteId} path={page.path} googleTagId={page.googleTagId} />

      {/* 多语言切换栏（仅启用多种语言时展示，#60）与社交入口（纯外链，#64） */}
      {(enabledLanguages.length > 1 || socialLinks.length > 0) && (
        <div
          style={{
            borderBottom: '1px solid #e2e8f0',
            backgroundColor: '#f8fafc',
            padding: '8px 16px',
            fontSize: '12px',
            color: '#475569',
          }}
        >
          <div
            style={{
              maxWidth: '1120px',
              margin: '0 auto',
              display: 'flex',
              flexWrap: 'wrap',
              alignItems: 'center',
              justifyContent: 'space-between',
              gap: '10px',
            }}
          >
            {enabledLanguages.length > 1 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '6px' }}>
                {enabledLanguages.map((lang) => {
                  const active = lang.langCode === resolvedLang;
                  const href = `${page.path}${lang.langCode === page.defaultLanguage ? '' : `?lang=${encodeURIComponent(lang.langCode)}`}`;
                  return (
                    <a
                      key={lang.langCode}
                      href={href}
                      style={{
                        padding: '2px 8px',
                        borderRadius: '999px',
                        textDecoration: 'none',
                        fontWeight: active ? 600 : 400,
                        backgroundColor: active ? theme.primaryColor : '#ffffff',
                        color: active ? '#ffffff' : '#334155',
                        border: '1px solid #cbd5e1',
                      }}
                    >
                      {lang.langCode.toUpperCase()}
                    </a>
                  );
                })}
                {page.languageFallbackUsed && (
                  <span style={{ color: '#64748b' }}>({page.defaultLanguage.toUpperCase()})</span>
                )}
              </div>
            )}

            {socialLinks.length > 0 && (
              <div style={{ display: 'flex', flexWrap: 'wrap', alignItems: 'center', gap: '10px' }}>
                {socialLinks.map((s) => (
                  <a
                    key={s.key}
                    href={s.href}
                    target="_blank"
                    rel="noopener noreferrer"
                    style={{ color: theme.primaryColor, fontWeight: 500, textDecoration: 'none' }}
                  >
                    {s.label} ↗
                  </a>
                ))}
              </div>
            )}
          </div>
        </div>
      )}

      <div data-published-version={page.publishedVersionNo} data-resolved-lang={resolvedLang}>
        {blocks.map((block) => (
          <CjBlockView
            key={block.id}
            block={block}
            theme={theme}
            siteName={page.siteName}
            featuredProducts={featuredProducts}
            featuredArticles={featuredArticles}
            contactForm={page.contactForm}
            mode="public"
            renderInquiryForm={({ title, submitText, primaryColor, contactForm }) => (
              <ContactFormClient
                title={title}
                submitText={submitText}
                primaryColor={primaryColor}
                contactForm={contactForm}
              />
            )}
          />
        ))}
      </div>
    </PublicSiteShell>
  );
}
