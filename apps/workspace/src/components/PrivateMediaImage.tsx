import { useEffect, useState } from 'react';

interface PrivateMediaImageProps {
  contentPath: string;
  token: string;
  alt: string;
  className?: string;
}

/**
 * 通过企业账号 Bearer Token 受控读取私有媒体图片，避免把未授权图片暴露为公开 URL，
 * 并在路径切换或卸载时取消在途请求与释放 ObjectURL，防止切换产品时串图。
 */
export function PrivateMediaImage({ contentPath, token, alt, className = '' }: PrivateMediaImageProps) {
  const [objectUrl, setObjectUrl] = useState<string | null>(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    let createdUrl: string | null = null;
    setObjectUrl(null);
    setFailed(false);

    async function load() {
      try {
        const res = await fetch(contentPath, {
          headers: { Authorization: `Bearer ${token}` },
          signal: controller.signal,
        });
        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }
        const blob = await res.blob();
        if (controller.signal.aborted) return;
        createdUrl = URL.createObjectURL(blob);
        setObjectUrl(createdUrl);
      } catch {
        if (!controller.signal.aborted) {
          setFailed(true);
        }
      }
    }

    void load();

    return () => {
      controller.abort();
      if (createdUrl) {
        URL.revokeObjectURL(createdUrl);
      }
    };
  }, [contentPath, token]);

  if (failed) {
    return (
      <div
        className={`flex items-center justify-center bg-slate-100 text-xs text-slate-400 ${className}`}
        aria-label={alt}
      >
        加载失败
      </div>
    );
  }

  if (!objectUrl) {
    return (
      <div
        className={`flex items-center justify-center bg-slate-100 text-xs text-slate-400 animate-pulse ${className}`}
        aria-label={alt}
      >
        加载中
      </div>
    );
  }

  return <img src={objectUrl} alt={alt} className={className} />;
}
