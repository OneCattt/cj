import { useCallback, useEffect, useState } from 'react';
import { ApiError, apiRequest } from '@cj/shared';

interface SiteAnalyticsPanelProps {
  token: string;
  siteId: string;
  onAuthExpired: () => void;
}

interface AnalyticsSummary {
  timezone: string;
  pv: number;
  uv: number;
  aiReferralPv: number;
  crawlerHits: number;
  byPage: Array<{ path: string; pv: number; uv: number }>;
  bySource: Record<string, number>;
  byDevice: Record<string, number>;
  byRegion: Record<string, number>;
}

interface VisitPageResponse {
  timezone: string;
  total: number;
  page: number;
  pageSize: number;
  items: Array<{
    id: string;
    visitorId: string;
    pagePath: string;
    countryRegion: string;
    deviceType: string;
    referrerHost: string;
    trafficSource: string;
    isBot: boolean;
    occurredAtUtc: string;
    occurredAtLocal: string;
  }>;
}

export function SiteAnalyticsPanel({ token, siteId, onAuthExpired }: SiteAnalyticsPanelProps) {
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(1);
  const [summary, setSummary] = useState<AnalyticsSummary | null>(null);
  const [visits, setVisits] = useState<VisitPageResponse | null>(null);
  const [exporting, setExporting] = useState(false);

  const loadData = useCallback(async () => {
    try {
      const qs = new URLSearchParams();
      if (startDate) qs.set('startDate', startDate);
      if (endDate) qs.set('endDate', endDate);
      const visitQs = new URLSearchParams(qs);
      visitQs.set('page', String(page));
      visitQs.set('pageSize', '15');

      const [sumRes, visRes] = await Promise.all([
        apiRequest<AnalyticsSummary>(`/api/workspace/sites/${siteId}/analytics/summary?${qs.toString()}`, { token }),
        apiRequest<VisitPageResponse>(`/api/workspace/sites/${siteId}/analytics/visits?${visitQs.toString()}`, { token }),
      ]);
      setSummary(sumRes.data);
      setVisits(visRes.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }, [token, siteId, startDate, endDate, page, onAuthExpired]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  async function handleExport() {
    setExporting(true);
    try {
      const qs = new URLSearchParams();
      if (startDate) qs.set('startDate', startDate);
      if (endDate) qs.set('endDate', endDate);
      const resp = await fetch(`/api/workspace/sites/${siteId}/analytics/visits/export?${qs.toString()}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!resp.ok) throw new Error('导出失败');
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'site-visits.xlsx';
      a.click();
      URL.revokeObjectURL(url);
    } finally {
      setExporting(false);
    }
  }

  return (
    <div className="space-y-6">
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">逐页访问与来源分析</h2>
            <div className="text-xs text-slate-500 mt-0.5">
              当前统计时区：<b>{summary?.timezone || 'Asia/Shanghai'}</b>（可在「域名与SEO」中切换）
            </div>
          </div>
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <input
              type="date"
              value={startDate}
              onChange={(e) => {
                setStartDate(e.target.value);
                setPage(1);
              }}
              className="rounded border border-slate-300 px-2.5 py-1.5"
            />
            <span>至</span>
            <input
              type="date"
              value={endDate}
              onChange={(e) => {
                setEndDate(e.target.value);
                setPage(1);
              }}
              className="rounded border border-slate-300 px-2.5 py-1.5"
            />
            <button
              type="button"
              disabled={exporting}
              onClick={() => void handleExport()}
              className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {exporting ? '导出中...' : '按站点时区全量导出 Excel'}
            </button>
          </div>
        </div>

        {summary && (
          <div className="grid grid-cols-2 md:grid-cols-4 gap-3 text-xs">
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-3">
              <div className="text-slate-500">真实访问 PV</div>
              <div className="text-xl font-bold text-slate-900 mt-1">{summary.pv}</div>
            </div>
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-3">
              <div className="text-slate-500">独立访客 UV</div>
              <div className="text-xl font-bold text-blue-700 mt-1">{summary.uv}</div>
            </div>
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-3">
              <div className="text-slate-500">AI 引荐访客 PV</div>
              <div className="text-xl font-bold text-emerald-700 mt-1">{summary.aiReferralPv}</div>
            </div>
            <div className="rounded-lg bg-slate-50 border border-slate-200 p-3">
              <div className="text-slate-500">爬虫抓取（独立统计）</div>
              <div className="text-xl font-bold text-amber-700 mt-1">{summary.crawlerHits}</div>
            </div>
          </div>
        )}

        {summary && summary.byPage.length > 0 && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
            <div className="rounded-lg border border-slate-200 p-3 space-y-1.5">
              <div className="font-semibold text-slate-800">逐页 PV / UV</div>
              {summary.byPage.map((p) => (
                <div key={p.path} className="flex justify-between">
                  <span className="font-mono text-slate-700">{p.path}</span>
                  <span>
                    PV <b>{p.pv}</b> / UV <b>{p.uv}</b>
                  </span>
                </div>
              ))}
            </div>
            <div className="rounded-lg border border-slate-200 p-3 space-y-1.5">
              <div className="font-semibold text-slate-800">来源与设备分布</div>
              <div className="flex flex-wrap gap-2">
                {Object.entries(summary.bySource).map(([k, v]) => (
                  <span key={k} className="rounded bg-slate-100 px-2 py-0.5">
                    {k}: <b>{v}</b>
                  </span>
                ))}
              </div>
              <div className="flex flex-wrap gap-2 pt-1">
                {Object.entries(summary.byDevice).map(([k, v]) => (
                  <span key={k} className="rounded bg-blue-50 text-blue-800 px-2 py-0.5">
                    {k}: <b>{v}</b>
                  </span>
                ))}
              </div>
            </div>
          </div>
        )}

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">当地时间 ({visits?.timezone || 'UTC'})</th>
                <th className="py-2 pr-3">路径</th>
                <th className="py-2 pr-3">来源</th>
                <th className="py-2 pr-3">地区 / 设备</th>
                <th className="py-2">访客 / 爬虫</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(visits?.items || []).map((v) => (
                <tr key={v.id}>
                  <td className="py-2 pr-3 whitespace-nowrap font-mono text-slate-700">{v.occurredAtLocal}</td>
                  <td className="py-2 pr-3 font-mono">{v.pagePath}</td>
                  <td className="py-2 pr-3">
                    {v.trafficSource} {v.referrerHost ? `(${v.referrerHost})` : ''}
                  </td>
                  <td className="py-2 pr-3">
                    {v.countryRegion} / {v.deviceType}
                  </td>
                  <td className="py-2 font-mono text-slate-500">
                    {v.isBot ? '爬虫' : v.visitorId}
                  </td>
                </tr>
              ))}
              {(!visits || visits.items.length === 0) && (
                <tr>
                  <td colSpan={5} className="py-6 text-center text-slate-400">
                    暂无访问记录
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
