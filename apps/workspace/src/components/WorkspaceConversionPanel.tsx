import { useCallback, useEffect, useState } from 'react';
import { ApiError, apiRequest, SiteSummaryResponse } from '@cj/shared';

interface WorkspaceConversionPanelProps {
  token: string;
  sites: SiteSummaryResponse[];
  onAuthExpired: () => void;
}

interface ConversionResponse {
  selectedSiteCount: number;
  totalPv: number;
  totalUv: number;
  totalInquiries: number;
  inquiryVisitorCount: number;
  conversionRatePercent: number;
  sites: Array<{
    siteId: string;
    siteName: string;
    pv: number;
    uv: number;
    inquiryCount: number;
    inquiryVisitorCount: number;
    conversionRatePercent: number;
  }>;
}

export function WorkspaceConversionPanel({
  token,
  sites,
  onAuthExpired,
}: WorkspaceConversionPanelProps) {
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [data, setData] = useState<ConversionResponse | null>(null);

  const loadData = useCallback(async () => {
    try {
      const qs = new URLSearchParams();
      for (const id of selectedIds) qs.append('siteIds', id);
      const res = await apiRequest<ConversionResponse>(`/api/workspace/analytics/conversion?${qs.toString()}`, {
        token,
      });
      setData(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) onAuthExpired();
    }
  }, [token, selectedIds, onAuthExpired]);

  useEffect(() => {
    void loadData();
  }, [loadData]);

  return (
    <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-base font-semibold text-slate-900">工作空间询盘转化看板</h2>
        <div className="flex flex-wrap gap-2 text-xs">
          {sites.map((s) => {
            const active = selectedIds.includes(s.id);
            return (
              <button
                key={s.id}
                type="button"
                onClick={() =>
                  setSelectedIds((prev) =>
                    prev.includes(s.id) ? prev.filter((x) => x !== s.id) : [...prev, s.id]
                  )
                }
                className={`rounded-full border px-3 py-1 cursor-pointer ${
                  active ? 'border-blue-600 bg-blue-50 text-blue-700 font-medium' : 'border-slate-300 text-slate-600'
                }`}
              >
                {s.name}
              </button>
            );
          })}
          {selectedIds.length > 0 && (
            <button
              type="button"
              onClick={() => setSelectedIds([])}
              className="text-blue-600 underline cursor-pointer"
            >
              全部站点
            </button>
          )}
        </div>
      </div>

      {data && (
        <div className="grid grid-cols-2 md:grid-cols-4 gap-4 text-xs">
          <div className="rounded-lg bg-slate-50 border border-slate-200 p-4">
            <div className="text-slate-500">汇总 UV（按站累加）</div>
            <div className="text-2xl font-bold text-slate-900 mt-1">{data.totalUv}</div>
          </div>
          <div className="rounded-lg bg-slate-50 border border-slate-200 p-4">
            <div className="text-slate-500">询盘访客数（同站去重）</div>
            <div className="text-2xl font-bold text-blue-700 mt-1">{data.inquiryVisitorCount}</div>
          </div>
          <div className="rounded-lg bg-slate-50 border border-slate-200 p-4">
            <div className="text-slate-500">询盘转化率</div>
            <div className="text-2xl font-bold text-emerald-700 mt-1">{Number(data.conversionRatePercent).toFixed(2)}%</div>
          </div>
          <div className="rounded-lg bg-slate-50 border border-slate-200 p-4">
            <div className="text-slate-500">询盘总条数</div>
            <div className="text-2xl font-bold text-slate-700 mt-1">{data.totalInquiries}</div>
          </div>
        </div>
      )}

      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-slate-200 text-slate-500">
              <th className="py-2 pr-3">站点</th>
              <th className="py-2 pr-3">PV</th>
              <th className="py-2 pr-3">UV</th>
              <th className="py-2 pr-3">询盘条数</th>
              <th className="py-2 pr-3">询盘访客数</th>
              <th className="py-2">转化率</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {(data?.sites || []).map((s) => (
              <tr key={s.siteId}>
                <td className="py-2 pr-3 font-medium text-slate-900">{s.siteName}</td>
                <td className="py-2 pr-3">{s.pv}</td>
                <td className="py-2 pr-3 font-semibold">{s.uv}</td>
                <td className="py-2 pr-3">{s.inquiryCount}</td>
                <td className="py-2 pr-3 text-blue-700 font-semibold">{s.inquiryVisitorCount}</td>
                <td className="py-2 text-emerald-700 font-semibold">{Number(s.conversionRatePercent).toFixed(2)}%</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}
