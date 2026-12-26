import {
  buildResponsiveBlockCss,
  parseBlocksJson,
  parseThemeConfig,
  PublicSitePageResponse,
} from '@cj/shared';
import { CjBlockView } from '@cj/shared/blocks';
import { ContactFormClient } from './ContactFormClient';
import { PublicSiteShell } from './PublicSiteShell';

interface SitePageRendererProps {
  page: PublicSitePageResponse;
}

/**
 * 访客端公开页面渲染器（Next.js Server Component）。
 * 直接复用 @cj/shared/blocks 中的 CjBlockView，绝不加载 @puckeditor/core 编辑器代码（#23）。
 */
export function SitePageRenderer({ page }: SitePageRendererProps) {
  const theme = parseThemeConfig(page.themeConfigJson);
  const blocks = parseBlocksJson(page.blocksJson);
  const featuredProducts = page.featuredProducts || [];
  const featuredArticles = page.featuredArticles || [];
  const responsiveCss = buildResponsiveBlockCss(blocks);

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
      footerMeta={`${page.host} · v${page.publishedVersionNo}`}
    >
      {responsiveCss && <style dangerouslySetInnerHTML={{ __html: responsiveCss }} />}
      <div data-published-version={page.publishedVersionNo}>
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
