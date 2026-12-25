import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  CopySiteThemeResponse,
  CreateSiteRedirectRequest,
  formatUtcTime,
  parseThemeConfig,
  SaveThemePresetRequest,
  SiteRedirectResponse,
  SiteSummaryResponse,
  SiteThemePresetResponse,
} from '@cj/shared';

interface SiteThemeAndRedirectPanelProps {
  token: string;
  siteId: string;
  siteName: string;
  allSites?: SiteSummaryResponse[];
  onAuthExpired: () => void;
  onThemeActivated: () => Promise<boolean>;
}

const FONT_OPTIONS = [
  { label: 'Inter（现代无衬线）', value: 'Inter, system-ui, -apple-system, sans-serif' },
  { label: 'Plus Jakarta Sans', value: '"Plus Jakarta Sans", system-ui, sans-serif' },
  { label: 'Georgia（经典衬线）', value: 'Georgia, "Times New Roman", serif' },
  { label: 'Roboto / Arial', value: 'Roboto, Arial, Helvetica, sans-serif' },
];

export function SiteThemeAndRedirectPanel({
  token,
  siteId,
  siteName,
  allSites = [],
  onAuthExpired,
  onThemeActivated,
}: SiteThemeAndRedirectPanelProps) {
  const [presets, setPresets] = useState<SiteThemePresetResponse[]>([]);
  const [redirects, setRedirects] = useState<SiteRedirectResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  // 主题预设编辑表单
  const [editingPresetId, setEditingPresetId] = useState<string | null>(null);
  const [presetName, setPresetName] = useState('');
  const [primaryColor, setPrimaryColor] = useState('#1d4ed8');
  const [accentColor, setAccentColor] = useState('#0f172a');
  const [surfaceColor, setSurfaceColor] = useState('#ffffff');
  const [fontFamily, setFontFamily] = useState(FONT_OPTIONS[0].value);
  const [themeSaving, setThemeSaving] = useState(false);
  const [activatingId, setActivatingId] = useState<string | null>(null);

  // 重定向表单
  const [sourcePath, setSourcePath] = useState('');
  const [targetPath, setTargetPath] = useState('');
  const [statusCode, setStatusCode] = useState<301 | 302>(301);
  const [redirectSaving, setRedirectSaving] = useState(false);
  const [deletingRedirectId, setDeletingRedirectId] = useState<string | null>(null);

  // 跨站复制主题状态（#33）
  const otherSites = allSites.filter((s) => s.id !== siteId);
  const [copySourceSiteId, setCopySourceSiteId] = useState<string>(otherSites[0]?.id || '');
  const [copyBusy, setCopyBusy] = useState(false);
  const [copyPrompts, setCopyPrompts] = useState<string[]>([]);

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [themeRes, redirectRes] = await Promise.all([
        apiRequest<SiteThemePresetResponse[]>(`/api/workspace/sites/${siteId}/themes`, { token }),
        apiRequest<SiteRedirectResponse[]>(`/api/workspace/sites/${siteId}/redirects`, { token }),
      ]);
      setPresets(themeRes.data);
      setRedirects(redirectRes.data);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '加载主题与重定向失败' });
    } finally {
      setLoading(false);
    }
  }, [token, siteId, onAuthExpired]);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  function startEditPreset(preset: SiteThemePresetResponse) {
    const cfg = parseThemeConfig(preset.themeConfigJson);
    setEditingPresetId(preset.id);
    setPresetName(preset.name);
    setPrimaryColor(cfg.primaryColor);
    setAccentColor(cfg.accentColor);
    setSurfaceColor(cfg.surfaceColor);
    setFontFamily(cfg.fontFamily);
  }

  function resetPresetForm() {
    setEditingPresetId(null);
    setPresetName('');
    setPrimaryColor('#1d4ed8');
    setAccentColor('#0f172a');
    setSurfaceColor('#ffffff');
    setFontFamily(FONT_OPTIONS[0].value);
  }

  async function handleSavePreset(activateAfterSave: boolean) {
    if (!presetName.trim()) {
      setFeedback({ type: 'error', text: '请输入主题预设名称' });
      return;
    }
    setThemeSaving(true);
    setFeedback(null);
    try {
      const payload: SaveThemePresetRequest = {
        name: presetName.trim(),
        themeConfigJson: JSON.stringify({
          primaryColor,
          accentColor,
          surfaceColor,
          fontFamily,
        }),
      };
      let saved: SiteThemePresetResponse;
      if (editingPresetId) {
        const res = await apiRequest<SiteThemePresetResponse>(
          `/api/workspace/sites/${siteId}/themes/${editingPresetId}`,
          { method: 'PUT', token, body: payload }
        );
        saved = res.data;
      } else {
        const res = await apiRequest<SiteThemePresetResponse>(
          `/api/workspace/sites/${siteId}/themes`,
          { method: 'POST', token, body: payload }
        );
        saved = res.data;
      }

      if (activateAfterSave) {
        await apiRequest<SiteThemePresetResponse>(
          `/api/workspace/sites/${siteId}/themes/${saved.id}/activate`,
          { method: 'POST', token }
        );
        await onThemeActivated();
      }
      await loadAll();
      resetPresetForm();
      setFeedback({
        type: 'success',
        text: activateAfterSave
          ? `主题「${saved.name}」已启用，站点所有关联页面同步生效`
          : `主题预设「${saved.name}」已保存（未启用，不影响线上访客）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '保存主题预设失败' });
    } finally {
      setThemeSaving(false);
    }
  }

  async function handleActivatePreset(preset: SiteThemePresetResponse) {
    setActivatingId(preset.id);
    setFeedback(null);
    try {
      await apiRequest<SiteThemePresetResponse>(
        `/api/workspace/sites/${siteId}/themes/${preset.id}/activate`,
        { method: 'POST', token }
      );
      await onThemeActivated();
      await loadAll();
      setFeedback({
        type: 'success',
        text: `已启用主题「${preset.name}」，页面草稿完整保留`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '启用主题失败' });
    } finally {
      setActivatingId(null);
    }
  }

  async function handleCreateRedirect(e: FormEvent) {
    e.preventDefault();
    setRedirectSaving(true);
    setFeedback(null);
    try {
      const payload: CreateSiteRedirectRequest = {
        sourcePath: sourcePath.trim(),
        targetPath: targetPath.trim(),
        statusCode,
      };
      await apiRequest<SiteRedirectResponse>(`/api/workspace/sites/${siteId}/redirects`, {
        method: 'POST',
        token,
        body: payload,
      });
      setSourcePath('');
      setTargetPath('');
      setStatusCode(301);
      await loadAll();
      setFeedback({ type: 'success', text: '重定向规则已添加' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '创建重定向失败' });
    } finally {
      setRedirectSaving(false);
    }
  }

  async function handleCopyThemeFromSite() {
    if (!copySourceSiteId) return;
    setCopyBusy(true);
    setFeedback(null);
    setCopyPrompts([]);
    try {
      const res = await apiRequest<CopySiteThemeResponse>(
        `/api/workspace/sites/${siteId}/themes/copy-from`,
        {
          method: 'POST',
          token,
          body: { sourceSiteId: Number(copySourceSiteId), activateImmediately: false },
        }
      );
      setCopyPrompts(res.data.rebindPrompts || []);
      await loadAll();
      setFeedback({
        type: 'success',
        text: `已跨站复制主题预设「${res.data.createdPreset.name}」（原域名 ${res.data.targetDomainPreserved} 未被覆盖）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '跨站复制主题失败' });
    } finally {
      setCopyBusy(false);
    }
  }

  async function handleDeleteRedirect(redirectId: string) {
    setDeletingRedirectId(redirectId);
    setFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${siteId}/redirects/${redirectId}`, {
        method: 'DELETE',
        token,
      });
      await loadAll();
      setFeedback({ type: 'success', text: '重定向规则已删除' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        onAuthExpired();
        return;
      }
      setFeedback({ type: 'error', text: err instanceof Error ? err.message : '删除重定向失败' });
    } finally {
      setDeletingRedirectId(null);
    }
  }

  if (loading) {
    return (
      <div className="rounded-xl bg-white border border-slate-200 p-10 text-center text-sm text-slate-500">
        加载主题预设与重定向配置...
      </div>
    );
  }

  return (
    <div className="space-y-6">
      {feedback && (
        <div
          className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
            feedback.type === 'success'
              ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
              : 'bg-red-50 border-red-200 text-red-700'
          }`}
        >
          <span>{feedback.text}</span>
          <button
            type="button"
            onClick={() => setFeedback(null)}
            className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
          >
            关闭
          </button>
        </div>
      )}

      {/* 1. 主题预设（Issue #26） */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-5">
        <div className="lg:col-span-5 rounded-xl bg-white border border-slate-200 p-5 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">
              {editingPresetId ? '编辑主题预设' : '新建主题预设'}
            </h2>
            {editingPresetId && (
              <button
                type="button"
                onClick={resetPresetForm}
                className="text-xs text-slate-500 hover:text-slate-700 cursor-pointer"
              >
                取消编辑
              </button>
            )}
          </div>

          <div className="space-y-3 text-sm">
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">预设名称</label>
              <input
                type="text"
                value={presetName}
                onChange={(e) => setPresetName(e.target.value)}
                placeholder="例如：深海工业蓝 / 极简暖白"
                className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm"
              />
            </div>

            <div className="grid grid-cols-3 gap-3">
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">主色</label>
                <input
                  type="color"
                  value={primaryColor}
                  onChange={(e) => setPrimaryColor(e.target.value)}
                  className="h-9 w-full rounded border border-slate-300 cursor-pointer"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">强调色</label>
                <input
                  type="color"
                  value={accentColor}
                  onChange={(e) => setAccentColor(e.target.value)}
                  className="h-9 w-full rounded border border-slate-300 cursor-pointer"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-700 mb-1">背景色</label>
                <input
                  type="color"
                  value={surfaceColor}
                  onChange={(e) => setSurfaceColor(e.target.value)}
                  className="h-9 w-full rounded border border-slate-300 cursor-pointer"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">字体族</label>
              <select
                value={fontFamily}
                onChange={(e) => setFontFamily(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-1.5 text-sm bg-white"
              >
                {FONT_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            {/* 主题即时预览卡片 */}
            <div
              className="rounded-lg border border-slate-200 overflow-hidden"
              style={{ fontFamily, backgroundColor: surfaceColor, color: accentColor }}
            >
              <div
                className="px-4 py-4 text-white"
                style={{ background: `linear-gradient(135deg, ${accentColor} 0%, ${primaryColor} 100%)` }}
              >
                <div className="text-sm font-bold">{siteName}</div>
                <div className="text-xs opacity-85 mt-1">主题预览效果</div>
              </div>
              <div className="p-3 flex items-center justify-between text-xs">
                <span>正文配色示例</span>
                <span
                  className="rounded px-2.5 py-1 text-white font-medium"
                  style={{ backgroundColor: primaryColor }}
                >
                  按钮主色
                </span>
              </div>
            </div>

            <div className="flex flex-wrap gap-2 pt-1">
              <button
                type="button"
                disabled={themeSaving}
                onClick={() => void handleSavePreset(false)}
                className="rounded-md border border-slate-300 bg-white px-3.5 py-1.5 text-xs font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50 cursor-pointer"
              >
                {themeSaving ? '保存中...' : '仅保存预设'}
              </button>
              <button
                type="button"
                disabled={themeSaving}
                onClick={() => void handleSavePreset(true)}
                className="rounded-md bg-blue-600 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
              >
                保存并启用
              </button>
            </div>
          </div>
        </div>

        <div className="lg:col-span-7 rounded-xl bg-white border border-slate-200 p-5 space-y-4">
          <h2 className="text-base font-semibold text-slate-900">主题预设列表（{presets.length}）</h2>
          <div className="space-y-3">
            {presets.map((preset) => {
              const cfg = parseThemeConfig(preset.themeConfigJson);
              return (
                <div
                  key={preset.id}
                  className={`rounded-lg border p-3.5 flex flex-wrap items-center justify-between gap-3 ${
                    preset.active ? 'border-emerald-300 bg-emerald-50/40' : 'border-slate-200'
                  }`}
                >
                  <div className="flex items-center gap-3 min-w-0">
                    <div className="flex items-center gap-1 shrink-0">
                      <span
                        className="h-5 w-5 rounded-full border border-slate-200"
                        style={{ backgroundColor: cfg.primaryColor }}
                        title={cfg.primaryColor}
                      />
                      <span
                        className="h-5 w-5 rounded-full border border-slate-200"
                        style={{ backgroundColor: cfg.accentColor }}
                        title={cfg.accentColor}
                      />
                      <span
                        className="h-5 w-5 rounded-full border border-slate-200"
                        style={{ backgroundColor: cfg.surfaceColor }}
                        title={cfg.surfaceColor}
                      />
                    </div>
                    <div className="min-w-0">
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-semibold text-slate-900 truncate">
                          {preset.name}
                        </span>
                        {preset.active && (
                          <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[11px] font-medium text-emerald-800">
                            当前启用
                          </span>
                        )}
                      </div>
                      <div className="text-xs text-slate-500 truncate">{cfg.fontFamily}</div>
                    </div>
                  </div>

                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      onClick={() => startEditPreset(preset)}
                      className="rounded border border-slate-300 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                    >
                      编辑
                    </button>
                    {!preset.active && (
                      <button
                        type="button"
                        disabled={activatingId === preset.id}
                        onClick={() => void handleActivatePreset(preset)}
                        className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                      >
                        {activatingId === preset.id ? '启用中...' : '启用主题'}
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      </div>

      {/* 跨站复制主题（Issue #33） */}
      {otherSites.length > 0 && (
        <div className="rounded-xl bg-white border border-slate-200 p-5 space-y-3">
          <h2 className="text-base font-semibold text-slate-900">从其他站点复制主题样式</h2>
          <div className="flex flex-wrap items-center gap-3">
            <select
              value={copySourceSiteId || otherSites[0]?.id || ''}
              onChange={(e) => setCopySourceSiteId(e.target.value)}
              className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm"
            >
              {otherSites.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.testDomain})
                </option>
              ))}
            </select>
            <button
              type="button"
              disabled={copyBusy}
              onClick={() => void handleCopyThemeFromSite()}
              className="rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-50 cursor-pointer"
            >
              {copyBusy ? '复制中...' : '复制为本站点预设'}
            </button>
          </div>
          {copyPrompts.length > 0 && (
            <ul className="list-disc pl-5 text-xs text-slate-600 space-y-1">
              {copyPrompts.map((p, i) => (
                <li key={i}>{p}</li>
              ))}
            </ul>
          )}
        </div>
      )}

      {/* 2. 页面路径重定向 301 / 302（Issue #27） */}
      <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
        <div className="px-6 py-4 border-b border-slate-200">
          <h2 className="text-base font-semibold text-slate-900">路径重定向（301 / 302）</h2>
        </div>

        <form
          onSubmit={(e) => void handleCreateRedirect(e)}
          className="px-6 py-4 bg-slate-50/70 border-b border-slate-200 grid grid-cols-1 md:grid-cols-12 gap-3 items-end"
        >
          <div className="md:col-span-4">
            <label className="block text-xs font-medium text-slate-700 mb-1">源路径</label>
            <input
              type="text"
              required
              value={sourcePath}
              onChange={(e) => setSourcePath(e.target.value)}
              placeholder="/old-catalog"
              className="w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-mono"
            />
          </div>
          <div className="md:col-span-4">
            <label className="block text-xs font-medium text-slate-700 mb-1">目标路径</label>
            <input
              type="text"
              required
              value={targetPath}
              onChange={(e) => setTargetPath(e.target.value)}
              placeholder="/products"
              className="w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-mono"
            />
          </div>
          <div className="md:col-span-2">
            <label className="block text-xs font-medium text-slate-700 mb-1">状态码</label>
            <select
              value={statusCode}
              onChange={(e) => setStatusCode(Number(e.target.value) as 301 | 302)}
              className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm"
            >
              <option value={301}>301 永久</option>
              <option value={302}>302 临时</option>
            </select>
          </div>
          <div className="md:col-span-2">
            <button
              type="submit"
              disabled={redirectSaving}
              className="w-full rounded-md bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {redirectSaving ? '添加中...' : '添加规则'}
            </button>
          </div>
        </form>

        <div className="overflow-x-auto">
          <table className="min-w-full divide-y divide-slate-200 text-sm">
            <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
              <tr>
                <th className="px-6 py-3">源路径</th>
                <th className="px-6 py-3">目标路径</th>
                <th className="px-6 py-3">状态码</th>
                <th className="px-6 py-3">创建时间</th>
                <th className="px-6 py-3 text-right">操作</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white">
              {redirects.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-6 py-8 text-center text-xs text-slate-400">
                    暂无重定向规则
                  </td>
                </tr>
              ) : (
                redirects.map((rule) => (
                  <tr key={rule.id}>
                    <td className="px-6 py-3 font-mono text-xs text-slate-800">{rule.sourcePath}</td>
                    <td className="px-6 py-3 font-mono text-xs text-blue-700">{rule.targetPath}</td>
                    <td className="px-6 py-3 text-xs">
                      <span
                        className={`rounded-full px-2 py-0.5 font-medium ${
                          rule.statusCode === 301
                            ? 'bg-indigo-50 text-indigo-700'
                            : 'bg-amber-50 text-amber-700'
                        }`}
                      >
                        {rule.statusCode}
                      </span>
                    </td>
                    <td className="px-6 py-3 text-xs text-slate-500">{formatUtcTime(rule.createTime)}</td>
                    <td className="px-6 py-3 text-right">
                      <button
                        type="button"
                        disabled={deletingRedirectId === rule.id}
                        onClick={() => void handleDeleteRedirect(rule.id)}
                        className="rounded border border-rose-300 px-2.5 py-1 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50 cursor-pointer"
                      >
                        删除
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
