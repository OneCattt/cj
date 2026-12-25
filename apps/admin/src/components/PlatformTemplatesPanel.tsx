import { FormEvent, useCallback, useEffect, useState } from 'react';
import { ApiError, apiRequest, formatUtcTime, SiteTemplateResponse } from '@cj/shared';

interface PlatformTemplatesPanelProps {
  token: string;
  onAuthExpired: () => void;
}

export function PlatformTemplatesPanel({ token, onAuthExpired }: PlatformTemplatesPanelProps) {
  const [templates, setTemplates] = useState<SiteTemplateResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const [editing, setEditing] = useState<SiteTemplateResponse | null>(null);
  const [name, setName] = useState('');
  const [industry, setIndustry] = useState('');
  const [description, setDescription] = useState('');
  const [themeJson, setThemeJson] = useState('');
  const [pagesJson, setPagesJson] = useState('');
  const [saving, setSaving] = useState(false);

  const loadTemplates = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiRequest<SiteTemplateResponse[]>('/api/platform/templates', { token });
      setTemplates(res.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载模板列表失败' });
    } finally {
      setLoading(false);
    }
  }, [token, onAuthExpired]);

  useEffect(() => {
    void loadTemplates();
  }, [loadTemplates]);

  function startEdit(tpl: SiteTemplateResponse) {
    setEditing(tpl);
    setName(tpl.name);
    setIndustry(tpl.industry);
    setDescription(tpl.description || '');
    setThemeJson(tpl.themeConfigJson || '{}');
    setPagesJson(tpl.pagesSnapshotJson || '[]');
  }

  async function handleSaveUpdate(e: FormEvent) {
    e.preventDefault();
    if (!editing) return;
    setSaving(true);
    setFeedback(null);
    try {
      const res = await apiRequest<SiteTemplateResponse>(`/api/platform/templates/${editing.id}`, {
        method: 'PUT',
        token,
        body: {
          name: name.trim(),
          industry: industry.trim(),
          description: description.trim(),
          themeConfigJson: themeJson,
          pagesSnapshotJson: pagesJson,
          status: editing.status || 'ACTIVE',
        },
      });
      setEditing(null);
      await loadTemplates();
      setFeedback({
        type: 'success',
        text: `模板「${res.data.name}」已发布 v${res.data.templateVersion}（仅作用于新站，老站不受影响）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '更新模板失败' });
    } finally {
      setSaving(false);
    }
  }

  async function handleToggleStatus(tpl: SiteTemplateResponse) {
    const nextStatus = tpl.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
    try {
      await apiRequest(`/api/platform/templates/${tpl.id}/status`, {
        method: 'PATCH',
        token,
        body: { status: nextStatus },
      });
      await loadTemplates();
      setFeedback({
        type: 'success',
        text: `模板「${tpl.name}」已${nextStatus === 'ACTIVE' ? '上架' : '下架'}`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '切换状态失败' });
    }
  }

  return (
    <div className="space-y-5">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button type="button" onClick={() => setFeedback(null)} className="text-xs opacity-70 cursor-pointer">
            关闭
          </button>
        </div>
      )}

      {editing && (
        <form onSubmit={(e) => void handleSaveUpdate(e)} className="rounded-xl bg-white border border-indigo-200 p-5 space-y-3">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              修订模板「{editing.code}」（当前 v{editing.templateVersion ?? 1} → 将生成新版本）
            </h3>
            <button type="button" onClick={() => setEditing(null)} className="text-xs text-slate-500 cursor-pointer">
              取消
            </button>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-3 text-sm">
            <input type="text" required value={name} onChange={(e) => setName(e.target.value)} placeholder="模板名称" className="rounded border border-slate-300 px-3 py-1.5" />
            <input type="text" required value={industry} onChange={(e) => setIndustry(e.target.value)} placeholder="所属行业" className="rounded border border-slate-300 px-3 py-1.5" />
            <input type="text" value={description} onChange={(e) => setDescription(e.target.value)} placeholder="简介" className="rounded border border-slate-300 px-3 py-1.5" />
          </div>
          <textarea rows={2} value={themeJson} onChange={(e) => setThemeJson(e.target.value)} className="w-full rounded border border-slate-300 px-3 py-1.5 font-mono text-xs" />
          <textarea rows={4} value={pagesJson} onChange={(e) => setPagesJson(e.target.value)} className="w-full rounded border border-slate-300 px-3 py-1.5 font-mono text-xs" />
          <button type="submit" disabled={saving} className="rounded bg-indigo-600 px-4 py-1.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer">
            {saving ? '发布中...' : '发布新版模板'}
          </button>
        </form>
      )}

      <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">建站行业模板（{templates.length}）</h2>
          <button type="button" onClick={() => void loadTemplates()} className="rounded border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer">
            刷新
          </button>
        </div>
        {loading ? (
          <div className="p-8 text-center text-sm text-slate-500">加载模板...</div>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                <tr>
                  <th className="px-5 py-3">模板名称 / 编码</th>
                  <th className="px-5 py-3">行业</th>
                  <th className="px-5 py-3">当前版本</th>
                  <th className="px-5 py-3">状态</th>
                  <th className="px-5 py-3">更新时间</th>
                  <th className="px-5 py-3 text-right">操作</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200">
                {templates.map((tpl) => (
                  <tr key={tpl.id}>
                    <td className="px-5 py-3">
                      <div className="font-medium text-slate-900">
                        {tpl.name}
                        {tpl.defaultTemplate && (
                          <span className="ml-2 rounded bg-indigo-50 px-1.5 py-0.5 text-[11px] text-indigo-700">默认</span>
                        )}
                      </div>
                      <code className="text-xs text-slate-500">{tpl.code}</code>
                    </td>
                    <td className="px-5 py-3 text-slate-700">{tpl.industry}</td>
                    <td className="px-5 py-3 font-mono text-xs text-slate-700">v{tpl.templateVersion ?? 1}</td>
                    <td className="px-5 py-3 text-xs">
                      <span className={`rounded-full px-2 py-0.5 font-medium ${tpl.status === 'ACTIVE' ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-600'}`}>
                        {tpl.status === 'ACTIVE' ? '已上架' : '已下架'}
                      </span>
                    </td>
                    <td className="px-5 py-3 text-xs text-slate-500">{formatUtcTime(tpl.updateTime)}</td>
                    <td className="px-5 py-3 text-right">
                      <div className="inline-flex gap-2">
                        <button type="button" onClick={() => startEdit(tpl)} className="rounded border border-slate-300 px-2.5 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer">
                          修订新版
                        </button>
                        <button type="button" onClick={() => void handleToggleStatus(tpl)} className="rounded border border-slate-300 px-2.5 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer">
                          {tpl.status === 'ACTIVE' ? '下架' : '上架'}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
