import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  formatUtcTime,
  PlatformBrandResponse,
  UpdatePlatformBrandRequest,
} from '@cj/shared';

interface PlatformBrandPanelProps {
  token: string;
  onAuthExpired: () => void;
  onUpdated: (brand: PlatformBrandResponse) => void;
  onFeedback: (feedback: { type: 'success' | 'error'; text: string }) => void;
}

export function PlatformBrandPanel({
  token,
  onAuthExpired,
  onUpdated,
  onFeedback,
}: PlatformBrandPanelProps) {
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [platformName, setPlatformName] = useState('CJ CMS');
  const [logoUrl, setLogoUrl] = useState('');
  const [copyrightText, setCopyrightText] = useState('');
  const [platformDomain, setPlatformDomain] = useState('');
  const [defaultAdminLocale, setDefaultAdminLocale] = useState('zh-CN');
  const [updateTime, setUpdateTime] = useState<string | null | undefined>(null);

  const loadBrand = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiRequest<PlatformBrandResponse>('/api/platform/brand', { token });
      setPlatformName(res.data.platformName);
      setLogoUrl(res.data.logoUrl || '');
      setCopyrightText(res.data.copyrightText || '');
      setPlatformDomain(res.data.platformDomain || '');
      setDefaultAdminLocale(res.data.defaultAdminLocale || 'zh-CN');
      setUpdateTime(res.data.updateTime);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载平台品牌设置失败' });
    } finally {
      setLoading(false);
    }
  }, [token, onAuthExpired, onFeedback]);

  useEffect(() => {
    void loadBrand();
  }, [loadBrand]);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setSaving(true);
    try {
      const payload: UpdatePlatformBrandRequest = {
        platformName: platformName.trim(),
        logoUrl: logoUrl.trim(),
        copyrightText: copyrightText.trim(),
        platformDomain: platformDomain.trim(),
      };
      const res = await apiRequest<PlatformBrandResponse>('/api/platform/brand', {
        method: 'PUT',
        token,
        body: payload,
      });
      setUpdateTime(res.data.updateTime);
      onUpdated(res.data);
      onFeedback({
        type: 'success',
        text: `平台品牌已更新为「${res.data.platformName}」（不影响任何客户独立站品牌）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存平台品牌设置失败' });
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="rounded-xl bg-white border border-slate-200 p-6 max-w-2xl">
      <div className="flex items-center justify-between mb-5">
        <h2 className="text-base font-semibold text-slate-900">平台品牌设置</h2>
        <span className="text-xs text-slate-500">
          后台语言：{defaultAdminLocale} · 更新于 {formatUtcTime(updateTime)}
        </span>
      </div>

      {loading ? (
        <div className="py-10 text-center text-sm text-slate-500">加载中...</div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-1">平台名称 *</label>
            <input
              type="text"
              required
              maxLength={128}
              value={platformName}
              onChange={(e) => setPlatformName(e.target.value)}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-1">平台 Logo 地址</label>
            <input
              type="text"
              maxLength={512}
              value={logoUrl}
              onChange={(e) => setLogoUrl(e.target.value)}
              placeholder="https://... 或 /assets/logo.png"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-1">平台主域名</label>
            <input
              type="text"
              maxLength={160}
              value={platformDomain}
              onChange={(e) => setPlatformDomain(e.target.value)}
              placeholder="preview.cj.local"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono focus:border-indigo-500 focus:outline-none"
            />
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700 mb-1">平台版权声明</label>
            <input
              type="text"
              maxLength={255}
              value={copyrightText}
              onChange={(e) => setCopyrightText(e.target.value)}
              placeholder="© 2026 CJ CMS"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
            />
          </div>
          <div className="pt-2">
            <button
              type="submit"
              disabled={saving}
              className="rounded-lg bg-indigo-600 px-5 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
            >
              {saving ? '保存中...' : '保存平台品牌'}
            </button>
          </div>
        </form>
      )}
    </section>
  );
}
