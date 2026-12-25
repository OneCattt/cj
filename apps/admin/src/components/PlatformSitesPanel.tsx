import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  EnterpriseOnboardingResponse,
  ExpiryScanResultResponse,
  formatUtcTime,
  PlatformSiteItem,
  RenewSiteRequest,
  SiteRenewalRecordResponse,
} from '@cj/shared';

interface PlatformSitesPanelProps {
  token: string;
  enterprises: EnterpriseOnboardingResponse[];
  onAuthExpired: () => void;
  onFeedback: (feedback: { type: 'success' | 'error'; text: string }) => void;
  onSitesChanged?: () => void;
}

const SERVICE_STATUS_META: Record<string, { label: string; cls: string }> = {
  ACTIVE: { label: '运行中', cls: 'bg-emerald-50 text-emerald-700' },
  MANUAL_SUSPENDED: { label: '手工停服', cls: 'bg-rose-50 text-rose-700' },
  EXPIRED_SUSPENDED: { label: '到期停服', cls: 'bg-amber-50 text-amber-800' },
  RECYCLED: { label: '回收站', cls: 'bg-slate-200 text-slate-700' },
};

function generateRenewalKey(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `renew_${crypto.randomUUID().slice(0, 12)}`;
  }
  return `renew_${Date.now()}`;
}

export function PlatformSitesPanel({
  token,
  enterprises,
  onAuthExpired,
  onFeedback,
  onSitesChanged,
}: PlatformSitesPanelProps) {
  const [sites, setSites] = useState<PlatformSiteItem[]>([]);
  const [filterWorkspaceId, setFilterWorkspaceId] = useState('');
  const [loading, setLoading] = useState(false);
  const [busySiteId, setBusySiteId] = useState<string | null>(null);
  const [scanning, setScanning] = useState(false);

  // 续期面板状态
  const [renewTarget, setRenewTarget] = useState<PlatformSiteItem | null>(null);
  const [periodUnit, setPeriodUnit] = useState<'MONTH' | 'YEAR'>('YEAR');
  const [periodCount, setPeriodCount] = useState('1');
  const [renewRemark, setRenewRemark] = useState('');
  const [renewKey, setRenewKey] = useState<string>(() => generateRenewalKey());
  const [renewSaving, setRenewSaving] = useState(false);

  // 续期流水面板状态
  const [historySite, setHistorySite] = useState<PlatformSiteItem | null>(null);
  const [renewalRecords, setRenewalRecords] = useState<SiteRenewalRecordResponse[]>([]);
  const [historyLoading, setHistoryLoading] = useState(false);

  const loadSites = useCallback(async () => {
    setLoading(true);
    try {
      const qs = filterWorkspaceId ? `?workspaceId=${encodeURIComponent(filterWorkspaceId)}` : '';
      const res = await apiRequest<PlatformSiteItem[]>(`/api/platform/sites${qs}`, { token });
      setSites(res.data);
      return true;
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return false;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载站点列表失败' });
      return false;
    } finally {
      setLoading(false);
    }
  }, [token, filterWorkspaceId, onAuthExpired, onFeedback]);

  useEffect(() => {
    void loadSites();
  }, [loadSites]);

  const loadHistory = useCallback(
    async (site: PlatformSiteItem) => {
      setHistorySite(site);
      setHistoryLoading(true);
      try {
        const res = await apiRequest<SiteRenewalRecordResponse[]>(
          `/api/platform/sites/${site.siteId}/renewals`,
          { token }
        );
        setRenewalRecords(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          onAuthExpired();
          return;
        }
        onFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载续期流水失败' });
      } finally {
        setHistoryLoading(false);
      }
    },
    [token, onAuthExpired, onFeedback]
  );

  async function handleToggleSuspend(site: PlatformSiteItem) {
    const isManualSuspended = Boolean(site.manualSuspended);
    const endpoint = isManualSuspended
      ? `/api/platform/sites/${site.siteId}/resume`
      : `/api/platform/sites/${site.siteId}/suspend`;
    setBusySiteId(site.siteId);
    try {
      await apiRequest(endpoint, {
        method: 'POST',
        token,
        body: { reason: isManualSuspended ? '平台管理员恢复站点服务' : '平台管理员手工停服' },
      });
      const ok = await loadSites();
      onSitesChanged?.();
      onFeedback({
        type: 'success',
        text: ok
          ? `站点「${site.siteName}」已${isManualSuspended ? '恢复服务' : '手工停服'}`
          : `操作已提交；列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '变更站点停服状态失败' });
    } finally {
      setBusySiteId(null);
    }
  }

  async function handleToggleRecycle(site: PlatformSiteItem) {
    const inRecycleBin = Boolean(site.inRecycleBin);
    const endpoint = inRecycleBin
      ? `/api/platform/sites/${site.siteId}/restore`
      : `/api/platform/sites/${site.siteId}/recycle`;
    setBusySiteId(site.siteId);
    try {
      await apiRequest(endpoint, {
        method: 'POST',
        token,
        body: { reason: inRecycleBin ? '平台管理员从回收站恢复' : '平台管理员移入回收站' },
      });
      const ok = await loadSites();
      onSitesChanged?.();
      onFeedback({
        type: 'success',
        text: ok
          ? `站点「${site.siteName}」已${inRecycleBin ? '从回收站恢复' : '移入回收站'}`
          : `操作已提交；列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '操作回收站失败' });
    } finally {
      setBusySiteId(null);
    }
  }

  async function handleRenewSubmit(e: FormEvent) {
    e.preventDefault();
    if (!renewTarget) return;
    const countNum = Number(periodCount);
    if (!Number.isInteger(countNum) || countNum < 1) {
      onFeedback({ type: 'error', text: '续期数量必须为正整数' });
      return;
    }
    setRenewSaving(true);
    try {
      const payload: RenewSiteRequest = {
        requestKey: renewKey.trim(),
        periodUnit,
        periodCount: countNum,
        remark: renewRemark.trim() || undefined,
      };
      const res = await apiRequest<SiteRenewalRecordResponse>(
        `/api/platform/sites/${renewTarget.siteId}/renew`,
        { method: 'POST', token, body: payload }
      );
      const ok = await loadSites();
      if (historySite?.siteId === renewTarget.siteId) {
        await loadHistory(renewTarget);
      }
      const msg = res.data.newlyCreated
        ? `站点「${renewTarget.siteName}」续期成功，新到期时间：${formatUtcTime(res.data.newExpireTime)}`
        : `命中幂等防重：续期请求 ${res.data.requestKey} 已入账，未重复延长`;
      onFeedback({
        type: 'success',
        text: ok ? msg : `${msg}；列表刷新失败，请手动刷新`,
      });
      setRenewTarget(null);
      setRenewRemark('');
      setRenewKey(generateRenewalKey());
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '站点续期失败' });
    } finally {
      setRenewSaving(false);
    }
  }

  async function handleRunExpiryScan() {
    setScanning(true);
    try {
      const res = await apiRequest<ExpiryScanResultResponse>('/api/platform/sites/expiry-scan', {
        method: 'POST',
        token,
      });
      const ok = await loadSites();
      const r = res.data;
      const summary = `巡检完成：检查 ${r.checkedSites} 站 · 30天提醒 ${r.reminded30dCount} · 7天强提醒 ${r.reminded7dCount} · 超宽限期停服 ${r.expiredSuspendedCount}`;
      onFeedback({ type: 'success', text: ok ? summary : `${summary}；列表刷新失败` });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      onFeedback({ type: 'error', text: err instanceof Error ? err.message : '执行到期巡检失败' });
    } finally {
      setScanning(false);
    }
  }

  return (
    <div className="space-y-4">
      {renewTarget && (
        <form
          onSubmit={handleRenewSubmit}
          className="rounded-xl bg-white border border-indigo-200 p-5 space-y-4"
        >
          <div className="flex items-center justify-between">
            <div className="text-sm font-semibold text-slate-900">
              手动续期：{renewTarget.siteName}（当前到期：{formatUtcTime(renewTarget.expireTime)}）
            </div>
            <button
              type="button"
              onClick={() => setRenewTarget(null)}
              className="text-xs text-slate-500 hover:text-slate-800 cursor-pointer"
            >
              取消
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-5 gap-3 items-end">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">周期单位</label>
              <select
                value={periodUnit}
                onChange={(e) => setPeriodUnit(e.target.value as 'MONTH' | 'YEAR')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              >
                <option value="MONTH">按月</option>
                <option value="YEAR">按年</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">数量</label>
              <input
                type="number"
                min={1}
                max={120}
                required
                value={periodCount}
                onChange={(e) => setPeriodCount(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">幂等请求键</label>
              <input
                type="text"
                required
                value={renewKey}
                onChange={(e) => setRenewKey(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">备注（选填）</label>
              <input
                type="text"
                maxLength={255}
                value={renewRemark}
                onChange={(e) => setRenewRemark(e.target.value)}
                placeholder="例如：线下已收款"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <button
              type="submit"
              disabled={renewSaving}
              className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
            >
              {renewSaving ? '提交中...' : '确认续期'}
            </button>
          </div>
        </form>
      )}

      {historySite && (
        <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
          <div className="px-5 py-3 border-b border-slate-200 flex items-center justify-between">
            <div className="text-sm font-semibold text-slate-900">
              续期流水：{historySite.siteName}
            </div>
            <button
              type="button"
              onClick={() => setHistorySite(null)}
              className="text-xs text-slate-500 hover:text-slate-800 cursor-pointer"
            >
              关闭
            </button>
          </div>
          {historyLoading ? (
            <div className="py-8 text-center text-xs text-slate-500">加载中...</div>
          ) : renewalRecords.length === 0 ? (
            <div className="py-8 text-center text-xs text-slate-500">暂无续期记录</div>
          ) : (
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-xs">
                <thead className="bg-slate-50 text-left text-slate-500">
                  <tr>
                    <th className="px-4 py-2.5">续期时刻</th>
                    <th className="px-4 py-2.5">周期</th>
                    <th className="px-4 py-2.5">起算规则</th>
                    <th className="px-4 py-2.5">原到期 → 新到期</th>
                    <th className="px-4 py-2.5">幂等键 / 备注</th>
                    <th className="px-4 py-2.5">操作人</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200">
                  {renewalRecords.map((rec) => (
                    <tr key={rec.id}>
                      <td className="px-4 py-2.5 text-slate-600">{formatUtcTime(rec.renewedAt)}</td>
                      <td className="px-4 py-2.5 font-medium text-slate-900">
                        +{rec.periodCount} {rec.periodUnit === 'YEAR' ? '年' : '月'}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">
                        {rec.baseTimeRule === 'FROM_PREVIOUS_EXPIRE' ? '按原到期日顺延' : '按续期日起算'}
                      </td>
                      <td className="px-4 py-2.5 text-slate-700">
                        {formatUtcTime(rec.previousExpireTime)} → {formatUtcTime(rec.newExpireTime)}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">
                        <span className="font-mono text-[11px]">{rec.requestKey}</span>
                        {rec.remark ? ` · ${rec.remark}` : ''}
                      </td>
                      <td className="px-4 py-2.5 text-slate-600">{rec.operatorUsername}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}

      <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-semibold text-slate-900">全平台站点（{sites.length}）</h2>
          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label="按外贸企业筛选站点"
              value={filterWorkspaceId}
              onChange={(e) => setFilterWorkspaceId(e.target.value)}
              className="rounded-md border border-slate-300 px-2.5 py-1 text-xs text-slate-700"
            >
              <option value="">全部企业</option>
              {enterprises.map((e) => (
                <option key={e.workspaceId} value={e.workspaceId}>
                  {e.enterpriseName}
                </option>
              ))}
            </select>
            <button
              type="button"
              onClick={() => void handleRunExpiryScan()}
              disabled={scanning}
              className="rounded-md border border-indigo-300 px-3 py-1 text-xs font-medium text-indigo-700 hover:bg-indigo-50 disabled:opacity-50 cursor-pointer"
            >
              {scanning ? '巡检中...' : '执行到期巡检'}
            </button>
            <button
              type="button"
              onClick={() => void loadSites()}
              disabled={loading}
              className="rounded-md border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              刷新
            </button>
          </div>
        </div>

        {sites.length === 0 ? (
          <div className="py-12 text-center text-sm text-slate-500">暂无站点记录</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                <tr>
                  <th className="px-5 py-3">站点</th>
                  <th className="px-5 py-3">归属企业</th>
                  <th className="px-5 py-3">服务状态</th>
                  <th className="px-5 py-3">到期时间</th>
                  <th className="px-5 py-3 text-right">生命周期操作</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {sites.map((s) => {
                  const meta = SERVICE_STATUS_META[s.serviceStatus] || {
                    label: s.serviceStatus,
                    cls: 'bg-slate-100 text-slate-700',
                  };
                  const isBusy = busySiteId === s.siteId;
                  return (
                    <tr key={s.siteId}>
                      <td className="px-5 py-3.5">
                        <div className="font-medium text-slate-900">{s.siteName}</div>
                        <div className="font-mono text-xs text-slate-500">{s.testDomain}</div>
                      </td>
                      <td className="px-5 py-3.5 text-xs">
                        <div className="text-slate-900">{s.enterpriseName}</div>
                        <div className="font-mono text-slate-400">{s.workspaceCode}</div>
                      </td>
                      <td className="px-5 py-3.5 text-xs">
                        <div className="flex flex-wrap gap-1">
                          <span className={`rounded-full px-2 py-0.5 font-medium ${meta.cls}`}>
                            {meta.label}
                          </span>
                          {s.inRecycleBin && s.manualSuspended && (
                            <span className="rounded-full bg-rose-50 px-2 py-0.5 text-rose-700">
                              含手工停服
                            </span>
                          )}
                          {s.serviceStatus !== 'EXPIRED_SUSPENDED' && s.expiredSuspended && (
                            <span className="rounded-full bg-amber-50 px-2 py-0.5 text-amber-800">
                              含到期停服
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="px-5 py-3.5 text-xs text-slate-600 whitespace-nowrap">
                        {formatUtcTime(s.expireTime)}
                      </td>
                      <td className="px-5 py-3.5 text-right whitespace-nowrap">
                        <div className="inline-flex items-center gap-1.5">
                          <button
                            type="button"
                            disabled={isBusy}
                            onClick={() => void handleToggleSuspend(s)}
                            className={`rounded border px-2 py-1 text-xs cursor-pointer disabled:opacity-50 ${
                              s.manualSuspended
                                ? 'border-emerald-300 text-emerald-700 hover:bg-emerald-50'
                                : 'border-rose-300 text-rose-700 hover:bg-rose-50'
                            }`}
                          >
                            {s.manualSuspended ? '恢复服务' : '手工停服'}
                          </button>
                          <button
                            type="button"
                            onClick={() => {
                              setRenewTarget(s);
                              setRenewKey(generateRenewalKey());
                              setPeriodUnit('YEAR');
                              setPeriodCount('1');
                              setRenewRemark('');
                            }}
                            className="rounded border border-indigo-300 px-2 py-1 text-xs text-indigo-700 hover:bg-indigo-50 cursor-pointer"
                          >
                            续期
                          </button>
                          <button
                            type="button"
                            onClick={() => void loadHistory(s)}
                            className="rounded border border-slate-300 px-2 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
                          >
                            流水
                          </button>
                          <button
                            type="button"
                            disabled={isBusy}
                            onClick={() => void handleToggleRecycle(s)}
                            className="rounded border border-slate-300 px-2 py-1 text-xs text-slate-700 hover:bg-slate-100 disabled:opacity-50 cursor-pointer"
                          >
                            {s.inRecycleBin ? '恢复站点' : '移入回收站'}
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
