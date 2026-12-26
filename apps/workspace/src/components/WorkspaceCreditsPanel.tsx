import { useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  CreditLedgerPageResponse,
  formatUtcTime,
} from '@cj/shared';

interface WorkspaceCreditsPanelProps {
  token: string;
  onAuthExpired: () => void;
}

const CHANGE_TYPE_LABELS: Record<string, string> = {
  INITIAL_GRANT: '开户赠送',
  ADMIN_RECHARGE: '平台充值',
  ADMIN_ADJUST: '平台调整',
  RESERVE: '任务预占',
  SETTLE: '任务结算',
  RELEASE: '预占释放',
};

export function WorkspaceCreditsPanel({ token, onAuthExpired }: WorkspaceCreditsPanelProps) {
  const [data, setData] = useState<CreditLedgerPageResponse | null>(null);
  const [page, setPage] = useState(1);
  const [changeType, setChangeType] = useState('');
  const [loading, setLoading] = useState(false);
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadLedgers = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const qs = new URLSearchParams({ page: String(page), pageSize: '15' });
      if (changeType) qs.set('changeType', changeType);
      const res = await apiRequest<CreditLedgerPageResponse>(`/api/workspace/credits/ledgers?${qs.toString()}`, {
        token,
      });
      setData(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setError(err instanceof Error ? err.message : '加载积分流水失败');
    } finally {
      setLoading(false);
    }
  }, [token, page, changeType, onAuthExpired]);

  useEffect(() => {
    void loadLedgers();
  }, [loadLedgers]);

  async function handleExportExcel() {
    setExporting(true);
    setError(null);
    try {
      const qs = new URLSearchParams();
      if (changeType) qs.set('changeType', changeType);
      const resp = await fetch(`/api/workspace/credits/ledgers/export?${qs.toString()}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!resp.ok) {
        throw new Error('导出积分流水失败');
      }
      const blob = await resp.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'credit-ledgers.xlsx';
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof Error ? err.message : '导出失败');
    } finally {
      setExporting(false);
    }
  }

  const totalPages = data ? Math.max(1, Math.ceil(data.total / data.pageSize)) : 1;

  return (
    <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h2 className="text-base font-semibold text-slate-900">共享 AI 积分对账</h2>
          {data && (
            <div className="mt-1 flex gap-4 text-xs text-slate-600">
              <span>可用积分：<b className="text-blue-700 text-sm">{data.aiCreditBalance}</b></span>
              <span>任务预占：<b className="text-amber-700">{data.aiCreditReserved}</b></span>
              <span>流水总条数：<b>{data.total}</b></span>
            </div>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2 text-xs">
          <select
            value={changeType}
            onChange={(e) => {
              setChangeType(e.target.value);
              setPage(1);
            }}
            className="rounded border border-slate-300 bg-white px-2.5 py-1.5"
          >
            <option value="">全部变动类型</option>
            {Object.entries(CHANGE_TYPE_LABELS).map(([k, v]) => (
              <option key={k} value={k}>
                {v}
              </option>
            ))}
          </select>
          <button
            type="button"
            onClick={() => void handleExportExcel()}
            disabled={exporting}
            className="rounded bg-blue-600 px-3 py-1.5 font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
          >
            {exporting ? '导出中...' : '导出全量 Excel'}
          </button>
        </div>
      </div>

      {error && (
        <div className="rounded-lg bg-red-50 border border-red-200 px-3 py-2 text-xs text-red-700">{error}</div>
      )}

      <div className="overflow-x-auto">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-slate-200 text-slate-500">
              <th className="py-2 pr-3">时间</th>
              <th className="py-2 pr-3">类型</th>
              <th className="py-2 pr-3">变动</th>
              <th className="py-2 pr-3">变动前 → 变动后</th>
              <th className="py-2 pr-3">任务 / 站点</th>
              <th className="py-2 pr-3">操作人</th>
              <th className="py-2">备注</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {(data?.items || []).map((item) => (
              <tr key={item.id}>
                <td className="py-2 pr-3 whitespace-nowrap text-slate-500">{formatUtcTime(item.createTime)}</td>
                <td className="py-2 pr-3 font-medium text-slate-800">
                  {CHANGE_TYPE_LABELS[item.changeType] || item.changeType}
                </td>
                <td
                  className={`py-2 pr-3 font-semibold ${
                    item.deltaCredits > 0 ? 'text-emerald-700' : item.deltaCredits < 0 ? 'text-rose-700' : 'text-slate-600'
                  }`}
                >
                  {item.deltaCredits > 0 ? `+${item.deltaCredits}` : item.deltaCredits}
                </td>
                <td className="py-2 pr-3 font-mono text-slate-700">
                  {item.balanceBefore} → {item.balanceAfter}
                </td>
                <td className="py-2 pr-3 text-slate-500">
                  {item.taskId ? `Task #${item.taskId}` : '-'}
                  {item.siteId ? ` / Site #${item.siteId}` : ''}
                </td>
                <td className="py-2 pr-3 text-slate-600">{item.operatorType}</td>
                <td className="py-2 text-slate-600">{item.remark}</td>
              </tr>
            ))}
            {!loading && (!data || data.items.length === 0) && (
              <tr>
                <td colSpan={7} className="py-8 text-center text-slate-400">
                  暂无积分流水
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {data && data.total > data.pageSize && (
        <div className="flex items-center justify-between text-xs text-slate-600 pt-2">
          <span>
            第 {data.page} / {totalPages} 页
          </span>
          <div className="space-x-2">
            <button
              type="button"
              disabled={page <= 1}
              onClick={() => setPage((p) => Math.max(1, p - 1))}
              className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 cursor-pointer"
            >
              上一页
            </button>
            <button
              type="button"
              disabled={page >= totalPages}
              onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
              className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 cursor-pointer"
            >
              下一页
            </button>
          </div>
        </div>
      )}
    </section>
  );
}
