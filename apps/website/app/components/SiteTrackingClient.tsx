'use client';

import { useEffect } from 'react';
import Script from 'next/script';

interface SiteTrackingClientProps {
  siteId: string;
  path: string;
  googleTagId?: string | null;
}

const VALID_GOOGLE_TAG_RE = /^(G-[A-Z0-9]{6,16}|GTM-[A-Z0-9]{5,12}|AW-[0-9]{6,15})$/;

function getOrCreateId(storage: Storage, key: string, prefix: string): string {
  const existing = storage.getItem(key);
  if (existing) return existing;
  const created =
    typeof crypto !== 'undefined' && crypto.randomUUID
      ? `${prefix}_${crypto.randomUUID().replace(/-/g, '').slice(0, 16)}`
      : `${prefix}_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`;
  storage.setItem(key, created);
  return created;
}

/**
 * 公开站客户端访问采集（#66）与按站点配置的 Google Tag 加载器（#65）：
 * - 仅在服务端下发合法格式测量 ID 时加载官方脚本，拒绝任意脚本注入；
 * - 使用站点隔离的 localStorage visitorId 与 sessionStorage sessionId，确保跨日 UV 与站内跳转来源不丢失。
 */
export function SiteTrackingClient({ siteId, path, googleTagId }: SiteTrackingClientProps) {
  const safeTagId = googleTagId && VALID_GOOGLE_TAG_RE.test(googleTagId) ? googleTagId : null;

  useEffect(() => {
    try {
      const visitorId = getOrCreateId(localStorage, `cj_vid_${siteId}`, 'v');
      const sessionId = getOrCreateId(sessionStorage, `cj_sid_${siteId}`, 's');
      const deviceType =
        window.innerWidth <= 640 ? 'MOBILE' : window.innerWidth <= 1024 ? 'TABLET' : 'DESKTOP';

      void fetch('/api/public/analytics/visit', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        keepalive: true,
        body: JSON.stringify({
          path,
          visitorId,
          sessionId,
          deviceType,
          referrerUrl: document.referrer || '',
        }),
      }).catch(() => undefined);
    } catch {
      // 埋点异常静默忽略，不影响访客浏览
    }
  }, [siteId, path]);

  if (!safeTagId) {
    return null;
  }

  if (safeTagId.startsWith('GTM-')) {
    return (
      <Script
        id={`cj-gtm-${safeTagId}`}
        strategy="afterInteractive"
        src={`https://www.googletagmanager.com/gtm.js?id=${encodeURIComponent(safeTagId)}`}
      />
    );
  }

  return (
    <>
      <Script
        id={`cj-gtag-src-${safeTagId}`}
        strategy="afterInteractive"
        src={`https://www.googletagmanager.com/gtag/js?id=${encodeURIComponent(safeTagId)}`}
      />
      <Script id={`cj-gtag-init-${safeTagId}`} strategy="afterInteractive">
        {`window.dataLayer=window.dataLayer||[];function gtag(){dataLayer.push(arguments);}gtag('js',new Date());gtag('config','${safeTagId}');`}
      </Script>
    </>
  );
}
