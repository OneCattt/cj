import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  AiModelCallLogItem,
  AiModelCallLogResponse,
  AiModelChannelResponse,
  ApiError,
  apiRequest,
  formatUtcTime,
  SaveAiModelChannelRequest,
} from '@cj/shared';

interface PlatformAiChannelsPanelProps {
  token: string;
  onAuthExpired: () => void;
}

const SCENE_LABELS: Record<string, string> = {
  BLOCK_EDIT: '区块精修',
  PAGE_OPTIMIZE: '页面优化',
  SITE_VISUAL: '整站视觉',
  SITE_GENERATE: 'AI 整站建站',
  IMAGE_GEN: 'AI 背景配图',
  TRANSLATE: '多语言翻译',
};

export function PlatformAiChannelsPanel({ token, onAuthExpired }: PlatformAiChannelsPanelProps) {
  const [channels, setChannels] = useState<AiModelChannelResponse[]>([]);
  const [logs, setLogs] = useState<AiModelCallLogResponse | null>(null);
  const [loading, setLoading] = useState(false);
  const [editing, setEditing] = useState<AiModelChannelResponse | null>(null);
  const [form, setForm] = useState<SaveAiModelChannelRequest | null>(null);
  const [saving, setSaving] = useState(false);
  const [testingScene, setTestingScene] = useState<string | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [chRes, logRes] = await Promise.all([
        apiRequest<AiModelChannelResponse[]>('/api/platform/ai/channels', { token }),
        apiRequest<AiModelCallLogResponse>('/api/platform/ai/call-logs?limit=50', { token }),
      ]);
      setChannels(chRes.data);
      setLogs(logRes.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载模型渠道失败' });
    } finally {
      setLoading(false);
    }
  }, [token, onAuthExpired]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  function openEdit(ch: AiModelChannelResponse) {
    setEditing(ch);
    setForm({
      name: ch.name,
      provider: ch.provider,
      modelName: ch.modelName,
      endpointUrl: ch.endpointUrl,
      apiKeySecret: '',
      timeoutSeconds: ch.timeoutSeconds,
      costPerCallUsd: ch.costPerCallUsd,
      creditsPerCall: ch.creditsPerCall,
      enabled: ch.enabled,
    });
  }

  async function handleSave(e: FormEvent) {
    e.preventDefault();
    if (!editing || !form) return;
    setSaving(true);
    setFeedback(null);
    try {
      await apiRequest<AiModelChannelResponse>(`/api/platform/ai/channels/${editing.sceneCode}`, {
        method: 'PUT',
        token,
        body: form,
      });
      setEditing(null);
      setForm(null);
      await loadAll();
      setFeedback({ type: 'success', text: `已保存 ${editing.sceneCode} 渠道配置` });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存失败' });
    } finally {
      setSaving(false);
    }
  }

  async function handleTest(sceneCode: string, simulateFailure = false) {
    setTestingScene(sceneCode);
    setFeedback(null);
    try {
      const res = await apiRequest<AiModelCallLogItem>(`/api/platform/ai/channels/${sceneCode}/test`, {
        method: 'POST',
        token,
        body: {
          prompt: `平台渠道试调用 ${sceneCode}`,
          simulateFailure,
        },
      });
      await loadAll();
      setFeedback({
        type: res.data.status === 'SUCCESS' ? 'success' : 'error',
        text:
          res.data.status === 'SUCCESS'
            ? `试调用成功（traceId: ${res.data.traceId}，耗时 ${res.data.durationMs}ms）`
            : `试调用失败已落盘（traceId: ${res.data.traceId}，原因：${res.data.errorMessage}）`,
      });
    } catch (err) {
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '试调用失败' });
    } finally {
      setTestingScene(null);
    }
  }

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          {feedback.text}
        </div>
      )}

      {/* 渠道列表 */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">分场景 AI 模型渠道（密钥仅服务端保存）</h2>
          <button
            type="button"
            onClick={() => void loadAll()}
            disabled={loading}
            className="rounded-md border border-slate-300 px-3 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
          >
            {loading ? '刷新中...' : '刷新'}
          </button>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">场景</th>
                <th className="py-2 pr-3">模型 / 提供方</th>
                <th className="py-2 pr-3">密钥掩码</th>
                <th className="py-2 pr-3">超时</th>
                <th className="py-2 pr-3">实际成本 (USD)</th>
                <th className="py-2 pr-3">客户单价 (积分)</th>
                <th className="py-2 pr-3">状态</th>
                <th className="py-2">操作</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {channels.map((ch) => (
                <tr key={ch.sceneCode}>
                  <td className="py-2.5 pr-3">
                    <div className="font-medium text-slate-900">{SCENE_LABELS[ch.sceneCode] || ch.sceneCode}</div>
                    <div className="text-[11px] text-slate-400">{ch.sceneCode}</div>
                  </td>
                  <td className="py-2.5 pr-3">
                    <div className="text-slate-900">{ch.modelName}</div>
                    <div className="text-[11px] text-slate-400">{ch.provider}</div>
                  </td>
                  <td className="py-2.5 pr-3 font-mono text-slate-600">{ch.apiKeyMasked || '未配置'}</td>
                  <td className="py-2.5 pr-3 text-slate-700">{ch.timeoutSeconds}s</td>
                  <td className="py-2.5 pr-3 font-mono text-slate-800">${Number(ch.costPerCallUsd).toFixed(4)}</td>
                  <td className="py-2.5 pr-3 font-semibold text-indigo-700">{ch.creditsPerCall}</td>
                  <td className="py-2.5 pr-3">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                        ch.enabled ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-200 text-slate-600'
                      }`}
                    >
                      {ch.enabled ? '启用' : '停用'}
                    </span>
                  </td>
                  <td className="py-2.5 space-x-2 whitespace-nowrap">
                    <button
                      type="button"
                      onClick={() => openEdit(ch)}
                      className="rounded border border-slate-300 px-2 py-1 text-slate-700 hover:bg-slate-50 cursor-pointer"
                    >
                      配置
                    </button>
                    <button
                      type="button"
                      disabled={testingScene === ch.sceneCode}
                      onClick={() => void handleTest(ch.sceneCode, false)}
                      className="rounded border border-indigo-200 bg-indigo-50 px-2 py-1 text-indigo-700 hover:bg-indigo-100 cursor-pointer"
                    >
                      {testingScene === ch.sceneCode ? '调用中...' : '试调用'}
                    </button>
                    <button
                      type="button"
                      disabled={testingScene === ch.sceneCode}
                      onClick={() => void handleTest(ch.sceneCode, true)}
                      className="rounded border border-rose-200 bg-rose-50 px-2 py-1 text-rose-700 hover:bg-rose-100 cursor-pointer"
                    >
                      演练失败
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* 编辑渠道表单 */}
      {editing && form && (
        <section className="rounded-xl bg-white border border-indigo-200 p-6">
          <h3 className="text-sm font-semibold text-slate-900 mb-4">编辑渠道：{editing.sceneCode}</h3>
          <form onSubmit={handleSave} className="grid grid-cols-1 md:grid-cols-3 gap-4 text-xs">
            <label className="space-y-1">
              <span className="text-slate-600">渠道名称</span>
              <input
                type="text"
                required
                value={form.name}
                onChange={(e) => setForm({ ...form, name: e.target.value })}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="space-y-1">
              <span className="text-slate-600">模型标识</span>
              <input
                type="text"
                required
                value={form.modelName}
                onChange={(e) => setForm({ ...form, modelName: e.target.value })}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="space-y-1">
              <span className="text-slate-600">新 API 密钥（留空保留原密钥）</span>
              <input
                type="password"
                value={form.apiKeySecret || ''}
                onChange={(e) => setForm({ ...form, apiKeySecret: e.target.value })}
                placeholder={`当前：${editing.apiKeyMasked || '未配置'}`}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="space-y-1">
              <span className="text-slate-600">超时秒数</span>
              <input
                type="number"
                min={5}
                max={300}
                required
                value={form.timeoutSeconds}
                onChange={(e) => setForm({ ...form, timeoutSeconds: Number(e.target.value) })}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="space-y-1">
              <span className="text-slate-600">平台实际成本 (USD)</span>
              <input
                type="number"
                step="0.0001"
                min={0}
                required
                value={form.costPerCallUsd}
                onChange={(e) => setForm({ ...form, costPerCallUsd: Number(e.target.value) })}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="space-y-1">
              <span className="text-slate-600">客户扣减积分</span>
              <input
                type="number"
                min={0}
                required
                value={form.creditsPerCall}
                onChange={(e) => setForm({ ...form, creditsPerCall: Number(e.target.value) })}
                className="w-full rounded border border-slate-300 px-2.5 py-1.5"
              />
            </label>
            <label className="flex items-center gap-2 md:col-span-3">
              <input
                type="checkbox"
                checked={form.enabled}
                onChange={(e) => setForm({ ...form, enabled: e.target.checked })}
              />
              <span>启用该渠道</span>
            </label>
            <div className="md:col-span-3 flex gap-2">
              <button
                type="submit"
                disabled={saving}
                className="rounded bg-indigo-600 px-4 py-1.5 text-white font-medium hover:bg-indigo-700 cursor-pointer"
              >
                {saving ? '保存中...' : '保存配置'}
              </button>
              <button
                type="button"
                onClick={() => {
                  setEditing(null);
                  setForm(null);
                }}
                className="rounded border border-slate-300 px-4 py-1.5 text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                取消
              </button>
            </div>
          </form>
        </section>
      )}

      {/* 调用成本与失败定位日志 */}
      <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-4">
        <div className="flex flex-wrap items-center justify-between gap-4">
          <h2 className="text-base font-semibold text-slate-900">模型调用与成本日志</h2>
          {logs && (
            <div className="flex flex-wrap gap-4 text-xs">
              <span>总调用：<b>{logs.totalCalls}</b></span>
              <span>异常：<b className="text-rose-600">{logs.failedCalls}</b></span>
              <span>平台实际成本：<b className="font-mono">${Number(logs.totalActualCostUsd).toFixed(4)}</b></span>
              <span>客户结算积分：<b className="text-indigo-700">{logs.totalChargedCredits}</b></span>
            </div>
          )}
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead>
              <tr className="border-b border-slate-200 text-slate-500">
                <th className="py-2 pr-3">时间</th>
                <th className="py-2 pr-3">Trace / Task</th>
                <th className="py-2 pr-3">场景 / 模型</th>
                <th className="py-2 pr-3">状态</th>
                <th className="py-2 pr-3">耗时</th>
                <th className="py-2 pr-3">实际成本 (USD)</th>
                <th className="py-2 pr-3">客户积分</th>
                <th className="py-2">摘要 / 脱敏错误</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {(logs?.items || []).map((item) => (
                <tr key={item.id}>
                  <td className="py-2 pr-3 whitespace-nowrap text-slate-500">{formatUtcTime(item.createTime)}</td>
                  <td className="py-2 pr-3 font-mono text-[11px]">
                    <div>{item.traceId}</div>
                    {item.taskId && <div className="text-slate-400">Task #{item.taskId}</div>}
                  </td>
                  <td className="py-2 pr-3">
                    <div>{item.sceneCode}</div>
                    <div className="text-[11px] text-slate-400">{item.modelName}</div>
                  </td>
                  <td className="py-2 pr-3">
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                        item.status === 'SUCCESS'
                          ? 'bg-emerald-50 text-emerald-700'
                          : 'bg-rose-50 text-rose-700'
                      }`}
                    >
                      {item.status}
                    </span>
                  </td>
                  <td className="py-2 pr-3 whitespace-nowrap">{item.durationMs}ms</td>
                  <td className="py-2 pr-3 font-mono">${Number(item.actualCostUsd).toFixed(4)}</td>
                  <td className="py-2 pr-3 font-medium text-indigo-700">{item.chargedCredits}</td>
                  <td className="py-2 max-w-xs truncate text-slate-600" title={item.errorMessage || item.responseSummary}>
                    {item.status === 'SUCCESS' ? item.responseSummary : item.errorMessage}
                  </td>
                </tr>
              ))}
              {(!logs || logs.items.length === 0) && (
                <tr>
                  <td colSpan={8} className="py-8 text-center text-slate-400">
                    暂无模型调用记录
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
