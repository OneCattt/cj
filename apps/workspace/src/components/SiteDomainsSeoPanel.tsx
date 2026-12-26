import { FormEvent, useCallback, useEffect, useState } from 'react';
import { ApiError, apiRequest } from '@cj/shared';

interface SiteDomainsSeoPanelProps {
  token: string;
  siteId: string;
  onAuthExpired: () => void;
  onSiteChanged: () => Promise<boolean>;
}

interface CustomDomainItem {
  id: string;
  domainName: string;
  verificationToken: string;
  ownershipVerified: boolean;
  dnsStatus: string;
  sslStatus: string;
  primary: boolean;
  redirectToPrimary: boolean;
}

interface DomainsResponse {
  testDomain: string;
  maxDomainsPerSite: number;
  usedDomains: number;
  domains: CustomDomainItem[];
}

interface SeoTrackingResponse {
  timezone: string;
  seoTitleSuffix: string;
  seoDefaultDescription: string;
  socialLinksJson: string;
  googleTagId: string;
  googleTagEnabled: boolean;
}

const TIMEZONE_OPTIONS = [
  'Asia/Shanghai',
  'UTC',
  'America/New_York',
  'America/Los_Angeles',
  'Europe/London',
  'Europe/Berlin',
  'Asia/Tokyo',
  'Asia/Dubai',
];

export function SiteDomainsSeoPanel({
  token,
  siteId,
  onAuthExpired,
  onSiteChanged,
}: SiteDomainsSeoPanelProps) {
  const [domainsData, setDomainsData] = useState<DomainsResponse | null>(null);
  const [newDomain, setNewDomain] = useState('');
  const [busy, setBusy] = useState(false);

  const [timezone, setTimezone] = useState('Asia/Shanghai');
  const [seoTitleSuffix, setSeoTitleSuffix] = useState('');
  const [seoDefaultDescription, setSeoDefaultDescription] = useState('');
  const [whatsapp, setWhatsapp] = useState('');
  const [linkedin, setLinkedin] = useState('');
  const [youtube, setYoutube] = useState('');
  const [googleTagId, setGoogleTagId] = useState('');
  const [googleTagEnabled, setGoogleTagEnabled] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadAll = useCallback(async () => {
    try {
      const [domRes, seoRes] = await Promise.all([
        apiRequest<DomainsResponse>(`/api/workspace/sites/${siteId}/domains`, { token }),
        apiRequest<SeoTrackingResponse>(`/api/workspace/sites/${siteId}/seo-tracking`, { token }),
      ]);
      setDomainsData(domRes.data);
      setTimezone(seoRes.data.timezone || 'Asia/Shanghai');
      setSeoTitleSuffix(seoRes.data.seoTitleSuffix || '');
      setSeoDefaultDescription(seoRes.data.seoDefaultDescription || '');
      setGoogleTagId(seoRes.data.googleTagId || '');
      setGoogleTagEnabled(Boolean(seoRes.data.googleTagEnabled));
      try {
        const social = JSON.parse(seoRes.data.socialLinksJson || '{}') as Record<string, string>;
        setWhatsapp(social.whatsapp || '');
        setLinkedin(social.linkedin || '');
        setYoutube(social.youtube || '');
      } catch {
        // ignore
      }
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }, [token, siteId, onAuthExpired]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  async function handleAddDomain(e: FormEvent) {
    e.preventDefault();
    if (!newDomain.trim()) return;
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/domains`, {
        method: 'POST',
        token,
        body: { domainName: newDomain.trim() },
      });
      setNewDomain('');
      await loadAll();
      setFeedback({ type: 'success', text: '已添加域名，请按 TXT 令牌完成验证' });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '添加域名失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleVerify(domain: CustomDomainItem) {
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/domains/${domain.id}/verify`, {
        method: 'POST',
        token,
        body: { verificationToken: domain.verificationToken, dnsResolved: true },
      });
      await loadAll();
      setFeedback({ type: 'success', text: `域名 ${domain.domainName} 验证通过，HTTPS 证书已就绪` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '域名验证失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleSetPrimary(domainId: string) {
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/domains/${domainId}/primary`, {
        method: 'POST',
        token,
        body: { redirectOthersToPrimary: true },
      });
      await loadAll();
      setFeedback({ type: 'success', text: '已设为主域名，其他自定义域名将 301 跳转主域' });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '设置主域失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleUnbind(domain: CustomDomainItem) {
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/domains/${domain.id}`, {
        method: 'DELETE',
        token,
      });
      await loadAll();
      setFeedback({ type: 'success', text: `已解绑域名 ${domain.domainName}` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '解绑失败' });
    } finally {
      setBusy(false);
    }
  }

  async function handleSaveSeo(e: FormEvent) {
    e.preventDefault();
    setBusy(true);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/seo-tracking`, {
        method: 'PUT',
        token,
        body: {
          timezone,
          seoTitleSuffix,
          seoDefaultDescription,
          socialLinks: { whatsapp, linkedin, youtube },
          googleTagId,
          googleTagEnabled,
        },
      });
      await loadAll();
      await onSiteChanged();
      setFeedback({ type: 'success', text: '已保存站点 SEO、社交入口、Google Tag 与时区配置' });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存失败' });
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-xs border ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          {feedback.text}
        </div>
      )}

      {/* #63 自定义域名与证书 */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-base font-semibold text-slate-900">自定义域名与 HTTPS 证书</h2>
            {domainsData && (
              <div className="text-xs text-slate-500 mt-0.5">
                测试域名：<code className="text-slate-700">{domainsData.testDomain}</code> · 配额：
                <b>
                  {domainsData.usedDomains} / {domainsData.maxDomainsPerSite}
                </b>
              </div>
            )}
          </div>
          <form onSubmit={handleAddDomain} className="flex gap-2 text-xs">
            <input
              type="text"
              value={newDomain}
              onChange={(e) => setNewDomain(e.target.value)}
              placeholder="www.yourbrand.com"
              className="rounded border border-slate-300 px-3 py-1.5 w-56"
            />
            <button
              type="submit"
              disabled={busy}
              className="rounded bg-blue-600 px-3.5 py-1.5 font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              添加域名
            </button>
          </form>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">域名</th>
                <th className="py-2 pr-3">归属 TXT 令牌</th>
                <th className="py-2 pr-3">DNS / 证书</th>
                <th className="py-2 pr-3">主域策略</th>
                <th className="py-2">操作</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(domainsData?.domains || []).map((d) => (
                <tr key={d.id}>
                  <td className="py-2.5 pr-3 font-mono font-medium text-slate-900">{d.domainName}</td>
                  <td className="py-2.5 pr-3 font-mono text-[11px] text-slate-600">{d.verificationToken}</td>
                  <td className="py-2.5 pr-3">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                        d.sslStatus === 'ACTIVE' ? 'bg-emerald-50 text-emerald-700' : 'bg-amber-50 text-amber-800'
                      }`}
                    >
                      DNS:{d.dnsStatus} / SSL:{d.sslStatus}
                    </span>
                  </td>
                  <td className="py-2.5 pr-3">
                    {d.primary ? (
                      <span className="rounded bg-blue-50 px-2 py-0.5 text-blue-700 font-medium">主域名</span>
                    ) : d.redirectToPrimary ? (
                      <span className="text-slate-500">301 跳转主域</span>
                    ) : (
                      <span className="text-slate-400">独立解析</span>
                    )}
                  </td>
                  <td className="py-2.5 space-x-2 whitespace-nowrap">
                    {!d.ownershipVerified && (
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleVerify(d)}
                        className="rounded border border-blue-300 bg-blue-50 px-2.5 py-1 text-blue-700 cursor-pointer"
                      >
                        校验 DNS 与证书
                      </button>
                    )}
                    {d.ownershipVerified && !d.primary && (
                      <button
                        type="button"
                        disabled={busy}
                        onClick={() => void handleSetPrimary(d.id)}
                        className="rounded border border-slate-300 px-2.5 py-1 text-slate-700 cursor-pointer"
                      >
                        设为主域
                      </button>
                    )}
                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleUnbind(d)}
                      className="rounded border border-rose-200 px-2.5 py-1 text-rose-600 cursor-pointer"
                    >
                      解绑
                    </button>
                  </td>
                </tr>
              ))}
              {(!domainsData || domainsData.domains.length === 0) && (
                <tr>
                  <td colSpan={5} className="py-6 text-center text-slate-400">
                    尚未绑定自定义域名
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </section>

      {/* #64 SEO、社交入口、#65 Google Tag 与 #68 站点时区 */}
      <section className="rounded-xl bg-white border border-slate-200 p-6">
        <h2 className="text-base font-semibold text-slate-900 mb-4">SEO、社交入口、Google Tag 与站点时区</h2>
        <form onSubmit={handleSaveSeo} className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
          <label className="space-y-1">
            <span className="font-medium text-slate-700">SEO 标题后缀</span>
            <input
              type="text"
              value={seoTitleSuffix}
              onChange={(e) => setSeoTitleSuffix(e.target.value)}
              placeholder="如 Alpha Valve Manufacturer"
              className="w-full rounded border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="space-y-1">
            <span className="font-medium text-slate-700">站点统计时区（影响访问筛选与导出）</span>
            <select
              value={timezone}
              onChange={(e) => setTimezone(e.target.value)}
              className="w-full rounded border border-slate-300 bg-white px-3 py-2"
            >
              {TIMEZONE_OPTIONS.map((tz) => (
                <option key={tz} value={tz}>
                  {tz}
                </option>
              ))}
            </select>
          </label>
          <label className="space-y-1 md:col-span-2">
            <span className="font-medium text-slate-700">默认 SEO 描述</span>
            <input
              type="text"
              value={seoDefaultDescription}
              onChange={(e) => setSeoDefaultDescription(e.target.value)}
              className="w-full rounded border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="space-y-1">
            <span className="font-medium text-slate-700">WhatsApp（手机号或 wa.me 链接，仅外链不建询盘）</span>
            <input
              type="text"
              value={whatsapp}
              onChange={(e) => setWhatsapp(e.target.value)}
              placeholder="+8613800138000"
              className="w-full rounded border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="space-y-1">
            <span className="font-medium text-slate-700">LinkedIn 链接</span>
            <input
              type="url"
              value={linkedin}
              onChange={(e) => setLinkedin(e.target.value)}
              placeholder="https://linkedin.com/company/..."
              className="w-full rounded border border-slate-300 px-3 py-2"
            />
          </label>
          <label className="space-y-1">
            <span className="font-medium text-slate-700">YouTube 链接</span>
            <input
              type="url"
              value={youtube}
              onChange={(e) => setYoutube(e.target.value)}
              placeholder="https://youtube.com/@..."
              className="w-full rounded border border-slate-300 px-3 py-2"
            />
          </label>
          <div className="space-y-1">
            <span className="font-medium text-slate-700">Google Tag ID（仅允许 G- / GTM- / AW-，禁止脚本）</span>
            <div className="flex items-center gap-3">
              <input
                type="text"
                value={googleTagId}
                onChange={(e) => setGoogleTagId(e.target.value)}
                placeholder="G-XXXXXXXXXX"
                className="flex-1 rounded border border-slate-300 px-3 py-2 font-mono"
              />
              <label className="inline-flex items-center gap-1.5 whitespace-nowrap">
                <input
                  type="checkbox"
                  checked={googleTagEnabled}
                  onChange={(e) => setGoogleTagEnabled(e.target.checked)}
                />
                <span>启用</span>
              </label>
            </div>
          </div>
          <div className="md:col-span-2 flex justify-end">
            <button
              type="submit"
              disabled={busy}
              className="rounded bg-blue-600 px-5 py-2 font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {busy ? '保存中...' : '保存配置'}
            </button>
          </div>
        </form>
      </section>
    </div>
  );
}
