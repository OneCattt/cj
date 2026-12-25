import type { Metadata } from 'next';
import { notFound } from 'next/navigation';
import { parseSiteBrandConfig, parseThemeConfig } from '@cj/shared';
import { PublicSiteShell } from '../../components/PublicSiteShell';
import { fetchPublicArticleDetail, resolveRequestHost } from '../../lib/public-site';

export const dynamic = 'force-dynamic';
export const revalidate = 0;

interface ArticleDetailPageProps {
  params: Promise<{ slug: string }>;
}

export async function generateMetadata({ params }: ArticleDetailPageProps): Promise<Metadata> {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const result = await fetchPublicArticleDetail(host, slug);
  if (result.status !== 'ok') {
    return { title: 'Page Not Found', robots: { index: false, follow: false } };
  }
  const brand = parseSiteBrandConfig(result.data.siteBrandJson);
  return {
    title: `${result.data.title} | ${brand.brandName || result.data.siteName}`,
  };
}

export default async function PublicArticleDetailPage({ params }: ArticleDetailPageProps) {
  const { slug } = await params;
  const host = await resolveRequestHost();
  const result = await fetchPublicArticleDetail(host, slug);

  if (result.status === 'not_found') {
    notFound();
  }
  if (result.status === 'error') {
    return (
      <main style={{ minHeight: '100vh', display: 'grid', placeItems: 'center', padding: '24px' }}>
        <div style={{ textAlign: 'center', maxWidth: '420px' }}>
          <h1 style={{ margin: 0, fontSize: '1.25rem', fontWeight: 600 }}>Service Temporarily Unavailable</h1>
          <p style={{ marginTop: '10px', fontSize: '0.9rem', color: '#64748b' }}>{result.message}</p>
        </div>
      </main>
    );
  }

  const article = result.data;
  const theme = parseThemeConfig(article.themeConfigJson);

  return (
    <PublicSiteShell
      siteId={article.siteId}
      siteName={article.siteName}
      host={article.host}
      activePath={`/articles/${article.slug}`}
      navPages={article.navPages}
      theme={theme}
      siteBrandJson={article.siteBrandJson}
      footerMeta={`${article.host} · v${article.publishedVersionNo}`}
    >
      <article
        data-article-id={article.articleId}
        data-article-slug={article.slug}
        data-published-version={article.publishedVersionNo}
        style={{ padding: '28px 0 64px' }}
      >
        <div style={{ maxWidth: '780px', margin: '0 auto', padding: '0 16px' }}>
          <div style={{ marginBottom: '18px' }}>
            <a
              href="/articles"
              style={{ fontSize: '0.88rem', color: theme.primaryColor, textDecoration: 'none', fontWeight: 500 }}
            >
              ← All Articles
            </a>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap', marginBottom: '10px' }}>
            {article.categoryName && (
              <a
                href={`/articles?category=${encodeURIComponent(article.categoryName)}`}
                style={{
                  borderRadius: '6px',
                  backgroundColor: '#eff6ff',
                  color: theme.primaryColor,
                  padding: '3px 10px',
                  fontSize: '0.78rem',
                  fontWeight: 600,
                  textDecoration: 'none',
                }}
              >
                {article.categoryName}
              </a>
            )}
            <span style={{ fontSize: '0.76rem', color: '#64748b' }}>v{article.publishedVersionNo}</span>
          </div>

          <h1 style={{ margin: 0, fontSize: 'clamp(1.6rem, 4vw, 2.3rem)', lineHeight: 1.25, fontWeight: 700 }}>
            {article.title}
          </h1>

          {article.summary && (
            <p style={{ marginTop: '14px', fontSize: '1.05rem', color: '#475569', lineHeight: 1.65 }}>
              {article.summary}
            </p>
          )}

          {article.tags.length > 0 && (
            <div style={{ marginTop: '12px', display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
              {article.tags.map((tag) => (
                <a
                  key={tag}
                  href={`/articles?tag=${encodeURIComponent(tag)}`}
                  style={{
                    borderRadius: '6px',
                    backgroundColor: '#f8fafc',
                    border: '1px solid #e2e8f0',
                    padding: '2px 8px',
                    fontSize: '0.75rem',
                    color: '#475569',
                    textDecoration: 'none',
                  }}
                >
                  #{tag}
                </a>
              ))}
            </div>
          )}

          {article.coverImageUrl && (
            <div style={{ marginTop: '24px', borderRadius: '12px', overflow: 'hidden', border: '1px solid #e2e8f0' }}>
              <img
                src={article.coverImageUrl}
                alt={article.title}
                style={{ width: '100%', height: 'auto', display: 'block' }}
              />
            </div>
          )}

          <div
            style={{
              marginTop: '28px',
              fontSize: '1rem',
              lineHeight: 1.85,
              color: '#1e293b',
              whiteSpace: 'pre-wrap',
              wordBreak: 'break-word',
            }}
          >
            {article.bodyContent}
          </div>

          {article.bodyImageUrls.length > 0 && (
            <div style={{ marginTop: '24px', display: 'grid', gap: '16px' }}>
              {article.bodyImageUrls.map((url, idx) => (
                <img
                  key={`${url}-${idx}`}
                  src={url}
                  alt={`${article.title} ${idx + 1}`}
                  style={{ width: '100%', borderRadius: '10px', border: '1px solid #e2e8f0', display: 'block' }}
                />
              ))}
            </div>
          )}
        </div>
      </article>
    </PublicSiteShell>
  );
}
