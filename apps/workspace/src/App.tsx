import { FormEvent, useCallback, useEffect, useRef, useState } from 'react';
import {
  ApiError,
  apiRequest,
  buildSitePublicUrl,
  CreateSitePageRequest,
  CreateSiteRequest,
  formatBytes,
  formatUtcTime,
  LoginResponse,
  PlatformBrandResponse,
  PublishPageResponse,
  sanitizeHref,
  SiteDetailResponse,
  SitePageDraftResponse,
  SiteSummaryResponse,
  SiteTemplateResponse,
  WorkspaceDashboardResponse,
} from '@cj/shared';
import { InquiryInboxPanel } from './components/InquiryInboxPanel';
import { MediaLibraryPanel } from './components/MediaLibraryPanel';
import { NotificationCenterPanel } from './components/NotificationCenterPanel';
import { PageDraftPanel } from './components/PageDraftPanel';
import { SiteAiWizardPanel } from './components/SiteAiWizardPanel';
import { SiteAnalyticsPanel } from './components/SiteAnalyticsPanel';
import { SiteArticlesPanel } from './components/SiteArticlesPanel';
import { SiteBrandPanel } from './components/SiteBrandPanel';
import { SiteDomainsSeoPanel } from './components/SiteDomainsSeoPanel';
import { SiteFormsPanel } from './components/SiteFormsPanel';
import { SiteMultilingualPanel } from './components/SiteMultilingualPanel';
import { SiteProductsPanel } from './components/SiteProductsPanel';
import { SiteReleaseAndSharedPanel } from './components/SiteReleaseAndSharedPanel';
import { SiteThemeAndRedirectPanel } from './components/SiteThemeAndRedirectPanel';
import { WorkspaceConversionPanel } from './components/WorkspaceConversionPanel';
import { WorkspaceCreditsPanel } from './components/WorkspaceCreditsPanel';

const TOKEN_STORAGE_KEY = 'cj_workspace_token';
const IMPERSONATION_TOKEN_KEY = 'cj_workspace_impersonation_token';
const ACTIVE_SITE_STORAGE_KEY = 'cj_workspace_active_site_id';

function readInitialToken(): string | null {
  if (typeof window !== 'undefined') {
    const hash = window.location.hash || '';
    if (hash.startsWith('#impersonation=')) {
      const impToken = decodeURIComponent(hash.slice('#impersonation='.length)).trim();
      if (impToken) {
        sessionStorage.setItem(IMPERSONATION_TOKEN_KEY, impToken);
        localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
        window.history.replaceState(null, '', window.location.pathname + window.location.search);
        return impToken;
      }
    }
    const existingImp = sessionStorage.getItem(IMPERSONATION_TOKEN_KEY);
    if (existingImp) {
      return existingImp;
    }
  }
  return localStorage.getItem(TOKEN_STORAGE_KEY);
}

const LEDGER_TYPE_LABEL: Record<string, string> = {
  INITIAL_GRANT: '开户初始赠送',
  ADMIN_RECHARGE: '平台充值',
  ADMIN_ADJUST: '平台调整',
  RESERVE: '任务预占',
  SETTLE: '任务扣减',
  RELEASE: '预占释放',
};

const PUBLISH_STATUS_LABEL: Record<string, string> = {
  DRAFT: '草稿未发布',
  PUBLISHED: '已发布',
};

const SERVICE_STATUS_META: Record<string, { label: string; cls: string }> = {
  ACTIVE: { label: '运行中', cls: 'bg-emerald-50 text-emerald-700' },
  MANUAL_SUSPENDED: { label: '手工停服', cls: 'bg-rose-50 text-rose-700' },
  EXPIRED_SUSPENDED: { label: '到期停服', cls: 'bg-amber-50 text-amber-800' },
  RECYCLED: { label: '回收站', cls: 'bg-slate-200 text-slate-700' },
};

function generateSiteRequestKey(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `site_${crypto.randomUUID().slice(0, 12)}`;
  }
  return `site_${Date.now()}`;
}

export default function App() {
  const [token, setToken] = useState<string | null>(() => readInitialToken());

  // 登录表单状态
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [loginLoading, setLoginLoading] = useState(false);
  const [loginError, setLoginError] = useState<string | null>(null);

  // 工作空间总览与模板
  const [dashboard, setDashboard] = useState<WorkspaceDashboardResponse | null>(null);
  const [templates, setTemplates] = useState<SiteTemplateResponse[]>([]);
  const [recycledSites, setRecycledSites] = useState<SiteSummaryResponse[]>([]);
  const [recycleBusyId, setRecycleBusyId] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [platformBrand, setPlatformBrand] = useState<PlatformBrandResponse>({
    platformName: 'CJ CMS',
    logoUrl: '',
    copyrightText: '',
    platformDomain: '',
    defaultAdminLocale: 'zh-CN',
  });

  // 工作空间总览标签：overview | conversion | credits | media | inquiries | notifications | recycleBin
  const [workspaceTab, setWorkspaceTab] = useState<'overview' | 'conversion' | 'credits' | 'media' | 'inquiries' | 'notifications' | 'recycleBin'>('overview');

  // 当前选中的站点（null 表示工作空间总览视图）
  const [activeSiteId, setActiveSiteId] = useState<string | null>(() =>
    localStorage.getItem(ACTIVE_SITE_STORAGE_KEY)
  );
  const [siteDetail, setSiteDetail] = useState<SiteDetailResponse | null>(null);
  const [siteDetailLoading, setSiteDetailLoading] = useState(false);
  const [siteDetailError, setSiteDetailError] = useState<string | null>(null);
  const [siteSectionTab, setSiteSectionTab] = useState<'pages' | 'aiWizard' | 'languages' | 'domainsSeo' | 'analytics' | 'release' | 'themes' | 'products' | 'articles' | 'forms' | 'inquiries' | 'brand'>('pages');
  const [editingPageId, setEditingPageId] = useState<string | null>(null);
  const [publishingPageId, setPublishingPageId] = useState<string | null>(null);
  const [showNewPageForm, setShowNewPageForm] = useState(false);
  const [newPageTitle, setNewPageTitle] = useState('');
  const [newPagePath, setNewPagePath] = useState('');
  const [creatingPage, setCreatingPage] = useState(false);
  const [editingPathPageId, setEditingPathPageId] = useState<string | null>(null);
  const [editingPathValue, setEditingPathValue] = useState('');
  const [savingPath, setSavingPath] = useState(false);
  const [pageActionFeedback, setPageActionFeedback] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);
  const latestSiteRequestRef = useRef(0);

  // 建站表单状态
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [siteName, setSiteName] = useState('');
  const [selectedTemplateCode, setSelectedTemplateCode] = useState('default-export');
  const [siteRequestKey, setSiteRequestKey] = useState<string>(() => generateSiteRequestKey());
  const [createLoading, setCreateLoading] = useState(false);
  const [createFeedback, setCreateFeedback] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);

  const handleLogout = useCallback(() => {
    sessionStorage.removeItem(IMPERSONATION_TOKEN_KEY);
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
    setToken(null);
    setDashboard(null);
    setTemplates([]);
    setActiveSiteId(null);
    setSiteDetail(null);
    setEditingPageId(null);
    setPageActionFeedback(null);
    setLoadError(null);
    setCreateFeedback(null);
  }, []);

  const handleEndImpersonation = useCallback(async () => {
    if (token) {
      try {
        await apiRequest('/api/workspace/impersonation/end', { method: 'POST', token });
      } catch {
        // 即使会话已失效也清理本地令牌
      }
    }
    sessionStorage.removeItem(IMPERSONATION_TOKEN_KEY);
    localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
    setToken(localStorage.getItem(TOKEN_STORAGE_KEY));
    setDashboard(null);
    setActiveSiteId(null);
    setSiteDetail(null);
    setEditingPageId(null);
  }, [token]);

  const selectSite = useCallback((siteId: string | null) => {
    latestSiteRequestRef.current += 1;
    setActiveSiteId(siteId);
    setSiteDetail(null);
    setSiteDetailError(null);
    setSiteSectionTab('pages');
    setEditingPageId(null);
    setPageActionFeedback(null);
    if (siteId) {
      localStorage.setItem(ACTIVE_SITE_STORAGE_KEY, siteId);
    } else {
      localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
    }
  }, []);

  const loadWorkspaceData = useCallback(
    async (activeToken: string) => {
      setLoading(true);
      setLoadError(null);
      try {
        const [dashRes, tplRes, recycleRes] = await Promise.all([
          apiRequest<WorkspaceDashboardResponse>('/api/workspace/dashboard', { token: activeToken }),
          apiRequest<SiteTemplateResponse[]>('/api/workspace/templates', { token: activeToken }),
          apiRequest<SiteSummaryResponse[]>('/api/workspace/sites/recycle-bin', { token: activeToken }),
        ]);
        setDashboard(dashRes.data);
        setTemplates(tplRes.data);
        setRecycledSites(recycleRes.data);
        const defaultTpl = tplRes.data.find((t) => t.defaultTemplate) || tplRes.data[0];
        if (defaultTpl) {
          setSelectedTemplateCode((prev) => prev || defaultTpl.code);
        }
        // 若本地记忆的站点不属于当前工作空间，回退至工作空间总览，防止跨账号残留
        setActiveSiteId((prev) => {
          if (prev && !dashRes.data.sites.some((s) => s.id === prev)) {
            localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
            return null;
          }
          return prev;
        });
        return true;
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          handleLogout();
          return false;
        }
        setLoadError(err instanceof Error ? err.message : '加载工作空间数据失败');
        return false;
      } finally {
        setLoading(false);
      }
    },
    [handleLogout]
  );

  const loadSiteDetail = useCallback(
    async (activeToken: string, siteId: string): Promise<boolean> => {
      const requestId = ++latestSiteRequestRef.current;
      setSiteDetailLoading(true);
      setSiteDetailError(null);
      try {
        const res = await apiRequest<SiteDetailResponse>(`/api/workspace/sites/${siteId}`, {
          token: activeToken,
        });
        if (requestId !== latestSiteRequestRef.current) return false;
        setSiteDetail(res.data);
        return true;
      } catch (err) {
        if (requestId !== latestSiteRequestRef.current) return false;
        if (err instanceof ApiError && err.status === 401) {
          handleLogout();
          return false;
        }
        if (err instanceof ApiError && err.status === 404) {
          selectSite(null);
        }
        setSiteDetailError(err instanceof Error ? err.message : '加载站点详情失败');
        return false;
      } finally {
        if (requestId === latestSiteRequestRef.current) {
          setSiteDetailLoading(false);
        }
      }
    },
    [handleLogout, selectSite]
  );

  const refreshActiveSiteAndWorkspace = useCallback(async (): Promise<boolean> => {
    if (!token || !activeSiteId) return false;
    const [siteOk, wsOk] = await Promise.all([
      loadSiteDetail(token, activeSiteId),
      loadWorkspaceData(token),
    ]);
    return siteOk && wsOk;
  }, [token, activeSiteId, loadSiteDetail, loadWorkspaceData]);

  async function handleCreateCustomPage(e: FormEvent) {
    e.preventDefault();
    if (!token || !activeSiteId) return;
    setCreatingPage(true);
    setPageActionFeedback(null);
    try {
      const payload: CreateSitePageRequest = {
        title: newPageTitle.trim(),
        path: newPagePath.trim(),
      };
      const res = await apiRequest<SitePageDraftResponse>(
        `/api/workspace/sites/${activeSiteId}/pages`,
        { method: 'POST', token, body: payload }
      );
      setNewPageTitle('');
      setNewPagePath('');
      setShowNewPageForm(false);
      await refreshActiveSiteAndWorkspace();
      setPageActionFeedback({
        type: 'success',
        text: `页面「${res.data.title}」（${res.data.path}）已创建`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setPageActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '新建页面失败',
      });
    } finally {
      setCreatingPage(false);
    }
  }

  async function handleSavePagePath(pageId: string) {
    if (!token || !activeSiteId) return;
    setSavingPath(true);
    setPageActionFeedback(null);
    try {
      const res = await apiRequest<SitePageDraftResponse>(
        `/api/workspace/sites/${activeSiteId}/pages/${pageId}/path`,
        { method: 'PATCH', token, body: { path: editingPathValue.trim() } }
      );
      setEditingPathPageId(null);
      setEditingPathValue('');
      await refreshActiveSiteAndWorkspace();
      setPageActionFeedback({
        type: 'success',
        text: `页面路径已更新为 ${res.data.path}`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setPageActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '更新页面路径失败',
      });
    } finally {
      setSavingPath(false);
    }
  }

  async function handleDeletePage(pageId: string, pageTitle: string) {
    if (!token || !activeSiteId) return;
    setPageActionFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${activeSiteId}/pages/${pageId}`, {
        method: 'DELETE',
        token,
      });
      await refreshActiveSiteAndWorkspace();
      setPageActionFeedback({
        type: 'success',
        text: `页面「${pageTitle}」已删除`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setPageActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '删除页面失败',
      });
    }
  }

  async function handleQuickPublishPage(pageId: string, pageTitle: string) {
    if (!token || !activeSiteId) return;
    setPublishingPageId(pageId);
    setPageActionFeedback(null);
    try {
      const res = await apiRequest<PublishPageResponse>(
        `/api/workspace/sites/${activeSiteId}/pages/${pageId}/publish`,
        { method: 'POST', token }
      );
      const refreshed = await refreshActiveSiteAndWorkspace();
      const publicUrl = buildSitePublicUrl(res.data.testDomain, res.data.path);
      setPageActionFeedback({
        type: 'success',
        text: refreshed
          ? `「${pageTitle}」已发布 v${res.data.publishedVersionNo}（${publicUrl}）`
          : `「${pageTitle}」已发布 v${res.data.publishedVersionNo}；页面列表刷新失败，请手动刷新，勿重复提交`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setPageActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '页面发布失败',
      });
    } finally {
      setPublishingPageId(null);
    }
  }

  async function handleMoveToRecycleBin(site: SiteSummaryResponse) {
    if (!token) return;
    setRecycleBusyId(site.id);
    setCreateFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${site.id}/recycle`, {
        method: 'POST',
        token,
        body: { reason: '企业工作台移入回收站' },
      });
      if (activeSiteId === site.id) {
        selectSite(null);
      }
      const refreshed = await loadWorkspaceData(token);
      setCreateFeedback({
        type: 'success',
        text: refreshed
          ? `站点「${site.name}」已移入回收站并立即停止对外访问`
          : `站点已移入回收站；列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setCreateFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '移入回收站失败',
      });
    } finally {
      setRecycleBusyId(null);
    }
  }

  async function handleRestoreFromRecycleBin(site: SiteSummaryResponse) {
    if (!token) return;
    setRecycleBusyId(site.id);
    setCreateFeedback(null);
    try {
      await apiRequest(`/api/workspace/sites/${site.id}/restore`, {
        method: 'POST',
        token,
        body: { reason: '企业工作台从回收站恢复' },
      });
      const refreshed = await loadWorkspaceData(token);
      setCreateFeedback({
        type: 'success',
        text: refreshed
          ? `站点「${site.name}」已从回收站恢复`
          : `站点已恢复；列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setCreateFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '恢复站点失败',
      });
    } finally {
      setRecycleBusyId(null);
    }
  }

  useEffect(() => {
    void apiRequest<PlatformBrandResponse>('/api/public/platform-brand')
      .then((res) => setPlatformBrand(res.data))
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    if (token) {
      void loadWorkspaceData(token);
    }
  }, [token, loadWorkspaceData]);

  useEffect(() => {
    if (token && activeSiteId) {
      void loadSiteDetail(token, activeSiteId);
    }
  }, [token, activeSiteId, loadSiteDetail]);

  async function handleLogin(e: FormEvent) {
    e.preventDefault();
    setLoginLoading(true);
    setLoginError(null);
    try {
      const res = await apiRequest<LoginResponse>('/api/workspace/auth/login', {
        method: 'POST',
        body: { username: username.trim(), password },
      });
      localStorage.removeItem(ACTIVE_SITE_STORAGE_KEY);
      sessionStorage.removeItem(IMPERSONATION_TOKEN_KEY);
      localStorage.setItem(TOKEN_STORAGE_KEY, res.data.accessToken);
      setActiveSiteId(null);
      setToken(res.data.accessToken);
      setPassword('');
    } catch (err) {
      setLoginError(err instanceof Error ? err.message : '登录失败');
    } finally {
      setLoginLoading(false);
    }
  }

  async function handleCreateSite(e: FormEvent) {
    e.preventDefault();
    if (!token) return;
    setCreateLoading(true);
    setCreateFeedback(null);
    try {
      const payload: CreateSiteRequest = {
        name: siteName.trim(),
        templateCode: selectedTemplateCode || undefined,
        requestKey: siteRequestKey,
      };
      const res = await apiRequest<SiteSummaryResponse>('/api/workspace/sites', {
        method: 'POST',
        token,
        body: payload,
      });

      const baseMsg = res.data.newlyCreated
        ? `站点「${res.data.name}」已创建（测试域名 ${res.data.testDomain}）`
        : `站点「${res.data.name}」已创建，未重复占用名额`;

      const refreshed = await loadWorkspaceData(token);
      setCreateFeedback({
        type: 'success',
        text: refreshed ? baseMsg : `${baseMsg}；工作空间列表刷新失败，请手动刷新，勿重复提交`,
      });
      setSiteName('');
      setSiteRequestKey(generateSiteRequestKey());
      setShowCreateForm(false);
      selectSite(res.data.id);
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setCreateFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '创建站点失败',
      });
    } finally {
      setCreateLoading(false);
    }
  }

  const safeBrandLogo = platformBrand.logoUrl ? sanitizeHref(platformBrand.logoUrl, '') : '';

  if (!token) {
    return (
      <div className="min-h-screen flex items-center justify-center p-4 bg-slate-100">
        <div className="w-full max-w-sm rounded-xl bg-white p-8 shadow-sm border border-slate-200">
          <div className="mb-6">
            <div className="flex items-center gap-2">
              {safeBrandLogo && (
                <img src={safeBrandLogo} alt={platformBrand.platformName} className="h-6 w-auto object-contain" />
              )}
              <div className="text-xs font-semibold uppercase tracking-wider text-blue-600">
                {platformBrand.platformName}
              </div>
            </div>
            <h1 className="mt-1 text-xl font-semibold text-slate-900">客户工作台登录</h1>
          </div>

          <form onSubmit={handleLogin} className="space-y-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">企业账号</label>
              <input
                type="text"
                required
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-2 focus:ring-blue-100"
                placeholder="请输入平台开通的账号"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">密码</label>
              <input
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-blue-500 focus:outline-none focus:ring-2 focus:ring-blue-100"
                placeholder="请输入密码"
              />
            </div>

            {loginError && (
              <div className="rounded-lg bg-red-50 border border-red-200 px-3 py-2 text-sm text-red-700">
                {loginError}
              </div>
            )}

            <button
              type="submit"
              disabled={loginLoading}
              className="w-full rounded-lg bg-blue-600 px-4 py-2.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
            >
              {loginLoading ? '登录中...' : '登录'}
            </button>
          </form>
        </div>
      </div>
    );
  }

  const quotaReached = dashboard ? dashboard.siteCount >= dashboard.maxSites : false;

  return (
    <div className="min-h-screen bg-slate-50">
      {dashboard?.impersonation && (
        <div className="bg-amber-500 text-amber-950 text-xs font-medium">
          <div className="mx-auto max-w-6xl px-6 py-2 flex flex-wrap items-center justify-between gap-2">
            <div>
              代运营模式 · 实际操作人：{dashboard.impersonation.adminDisplayName}（
              {dashboard.impersonation.adminUsername}） · 原因：{dashboard.impersonation.reason} · 隐私权限：
              {dashboard.impersonation.allowPrivacyAccess ? '已授权' : '未授权（不可读询盘）'}
            </div>
            <button
              type="button"
              onClick={() => void handleEndImpersonation()}
              className="rounded bg-amber-950 px-2.5 py-1 text-white hover:bg-amber-900 cursor-pointer"
            >
              结束代运营
            </button>
          </div>
        </div>
      )}
      <header className="bg-white border-b border-slate-200">
        <div className="mx-auto max-w-6xl px-6 h-14 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => selectSite(null)}
              className="inline-flex items-center gap-2 font-semibold text-slate-900 hover:text-blue-600 cursor-pointer shrink-0"
            >
              {safeBrandLogo && (
                <img src={safeBrandLogo} alt={platformBrand.platformName} className="h-6 w-auto object-contain" />
              )}
              <span>{platformBrand.platformName}</span>
            </button>
            <span className="text-slate-300">/</span>
            <span className="text-sm font-medium text-slate-700 truncate">
              {dashboard?.enterpriseName || '客户工作台'}
            </span>

            {dashboard && (
              <select
                aria-label="切换站点"
                value={activeSiteId || ''}
                onChange={(e) => selectSite(e.target.value || null)}
                className="ml-2 rounded-lg border border-slate-300 bg-slate-50 px-2.5 py-1 text-sm text-slate-800 focus:border-blue-500 focus:outline-none"
              >
                <option value="">工作空间总览</option>
                {dashboard.sites.map((site) => (
                  <option key={site.id} value={site.id}>
                    站点：{site.name}
                  </option>
                ))}
              </select>
            )}
          </div>

          <div className="flex items-center gap-4 text-sm shrink-0">
            <span className="text-slate-600">{dashboard?.displayName || dashboard?.username}</span>
            <button
              type="button"
              onClick={handleLogout}
              className="rounded-md border border-slate-300 px-3 py-1 text-slate-700 hover:bg-slate-50 cursor-pointer"
            >
              退出登录
            </button>
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-6xl px-6 py-8 space-y-6">
        {loadError && (
          <div className="rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700 flex items-center justify-between">
            <span>{loadError}</span>
            <button
              type="button"
              onClick={() => token && void loadWorkspaceData(token)}
              className="rounded border border-red-300 px-2.5 py-1 text-xs font-medium hover:bg-red-100 cursor-pointer"
            >
              重试
            </button>
          </div>
        )}

        {createFeedback && (
          <div
            className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
              createFeedback.type === 'success'
                ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
                : 'bg-red-50 border-red-200 text-red-700'
            }`}
          >
            <span>{createFeedback.text}</span>
            <button
              type="button"
              onClick={() => setCreateFeedback(null)}
              className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
            >
              关闭
            </button>
          </div>
        )}

        {loading && !dashboard ? (
          <div className="py-16 text-center text-sm text-slate-500">加载工作空间...</div>
        ) : activeSiteId ? (
          <section className="space-y-6">
            <div className="flex items-center justify-between">
              <button
                type="button"
                onClick={() => selectSite(null)}
                className="text-sm text-blue-600 hover:text-blue-700 cursor-pointer"
              >
                ← 返回工作空间总览
              </button>
              <button
                type="button"
                onClick={() => token && void loadSiteDetail(token, activeSiteId)}
                disabled={siteDetailLoading}
                className="rounded-md border border-slate-300 bg-white px-3 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                {siteDetailLoading ? '刷新中...' : '刷新站点'}
              </button>
            </div>

            {siteDetailError && (
              <div className="rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700">
                {siteDetailError}
              </div>
            )}

            {siteDetailLoading && !siteDetail ? (
              <div className="rounded-xl bg-white border border-slate-200 py-14 text-center text-sm text-slate-500">
                加载站点管理视图...
              </div>
            ) : siteDetail && editingPageId && token ? (
              <PageDraftPanel
                key={`${siteDetail.site.id}-${editingPageId}`}
                token={token}
                siteId={siteDetail.site.id}
                pageId={editingPageId}
                sitePages={siteDetail.pages}
                onSelectPage={(nextId) => setEditingPageId(nextId)}
                onClose={() => setEditingPageId(null)}
                onAuthExpired={handleLogout}
                onChanged={refreshActiveSiteAndWorkspace}
              />
            ) : siteDetail ? (
              <>
                <div className="rounded-xl bg-white border border-slate-200 p-6">
                  <div className="flex flex-wrap items-start justify-between gap-4">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <h1 className="text-xl font-semibold text-slate-900">{siteDetail.site.name}</h1>
                        <span
                          className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
                            (SERVICE_STATUS_META[siteDetail.site.serviceStatus] || SERVICE_STATUS_META.ACTIVE).cls
                          }`}
                        >
                          {(SERVICE_STATUS_META[siteDetail.site.serviceStatus] || SERVICE_STATUS_META.ACTIVE).label}
                        </span>
                        <span
                          className={`rounded-full px-2.5 py-0.5 text-xs font-medium ${
                            siteDetail.site.publishStatus === 'PUBLISHED'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-amber-50 text-amber-700'
                          }`}
                        >
                          {PUBLISH_STATUS_LABEL[siteDetail.site.publishStatus] || siteDetail.site.publishStatus}
                        </span>
                      </div>
                      <div className="mt-2 flex flex-wrap gap-x-6 gap-y-1 text-xs text-slate-500">
                        <span>
                          测试域名：<code className="text-slate-700">{siteDetail.site.testDomain}</code>
                        </span>
                        <span>到期时间：{formatUtcTime(siteDetail.site.expireTime)}</span>
                        <span>模板副本：{siteDetail.site.templateCode || '-'}</span>
                        <span>默认语言：{siteDetail.site.defaultLanguage}</span>
                        <span>时区：{siteDetail.site.timezone}</span>
                      </div>
                    </div>

                    <div className="flex items-center gap-2">
                      {siteDetail.site.publishStatus === 'PUBLISHED' &&
                        siteDetail.site.serviceStatus === 'ACTIVE' && (
                          <a
                            href={buildSitePublicUrl(siteDetail.site.testDomain, '/')}
                            target="_blank"
                            rel="noreferrer"
                            className="rounded-md bg-slate-900 px-3.5 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
                          >
                            打开测试域名 ↗
                          </a>
                        )}
                      <button
                        type="button"
                        disabled={recycleBusyId === siteDetail.site.id}
                        onClick={() => void handleMoveToRecycleBin(siteDetail.site)}
                        className="rounded-md border border-rose-300 px-3 py-1.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:opacity-50 cursor-pointer"
                      >
                        移入回收站
                      </button>
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-2 border-b border-slate-200">
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('pages')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'pages'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    站点页面（{siteDetail.pages.length}）
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('aiWizard')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'aiWizard'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    AI 建站与配图
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('languages')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'languages'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    多语言翻译
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('domainsSeo')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'domainsSeo'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    域名与SEO
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('analytics')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'analytics'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    访问分析
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('release')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'release'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    整站发布与公共区块
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('themes')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'themes'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    主题与重定向
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('products')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'products'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    产品管理
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('articles')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'articles'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    文章管理
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('forms')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'forms'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    联系表单
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('inquiries')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'inquiries'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    站点询盘
                  </button>
                  <button
                    type="button"
                    onClick={() => setSiteSectionTab('brand')}
                    className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                      siteSectionTab === 'brand'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    品牌与联系
                  </button>
                </div>

                {siteSectionTab === 'aiWizard' && token ? (
                  <SiteAiWizardPanel
                    key={`site-ai-wizard-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    siteName={siteDetail.site.name}
                    onAuthExpired={handleLogout}
                    onSiteChanged={refreshActiveSiteAndWorkspace}
                    onOpenPageEditor={(pid) => {
                      setSiteSectionTab('pages');
                      setEditingPageId(pid);
                    }}
                  />
                ) : siteSectionTab === 'languages' && token ? (
                  <SiteMultilingualPanel
                    key={`site-langs-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    pages={siteDetail.pages}
                    onAuthExpired={handleLogout}
                    onSiteChanged={refreshActiveSiteAndWorkspace}
                  />
                ) : siteSectionTab === 'domainsSeo' && token ? (
                  <SiteDomainsSeoPanel
                    key={`site-domains-seo-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                    onSiteChanged={refreshActiveSiteAndWorkspace}
                  />
                ) : siteSectionTab === 'analytics' && token ? (
                  <SiteAnalyticsPanel
                    key={`site-analytics-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                  />
                ) : siteSectionTab === 'release' && token ? (
                  <SiteReleaseAndSharedPanel
                    key={`site-release-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                    onSiteChanged={refreshActiveSiteAndWorkspace}
                  />
                ) : siteSectionTab === 'themes' && token ? (
                  <SiteThemeAndRedirectPanel
                    key={`site-themes-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    siteName={siteDetail.site.name}
                    allSites={dashboard?.sites || []}
                    onAuthExpired={handleLogout}
                    onThemeActivated={refreshActiveSiteAndWorkspace}
                  />
                ) : siteSectionTab === 'articles' && token ? (
                  <SiteArticlesPanel
                    key={`site-articles-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    testDomain={siteDetail.site.testDomain}
                    onAuthExpired={handleLogout}
                  />
                ) : siteSectionTab === 'forms' && token ? (
                  <SiteFormsPanel
                    key={`site-forms-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                  />
                ) : siteSectionTab === 'brand' && token ? (
                  <SiteBrandPanel
                    key={`site-brand-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                    onChanged={refreshActiveSiteAndWorkspace}
                  />
                ) : siteSectionTab === 'inquiries' && token ? (
                  <InquiryInboxPanel
                    key={`site-inq-${siteDetail.site.id}`}
                    token={token}
                    sites={dashboard?.sites || []}
                    fixedSiteId={siteDetail.site.id}
                    onAuthExpired={handleLogout}
                  />
                ) : siteSectionTab === 'products' && token ? (
                  <SiteProductsPanel
                    key={`site-prod-${siteDetail.site.id}`}
                    token={token}
                    siteId={siteDetail.site.id}
                    siteName={siteDetail.site.name}
                    testDomain={siteDetail.site.testDomain}
                    themeConfigJson={siteDetail.themeConfigJson}
                    onAuthExpired={handleLogout}
                    onStorageChanged={() => loadWorkspaceData(token)}
                  />
                ) : (
                  <>
                    {pageActionFeedback && (
                      <div
                        className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
                          pageActionFeedback.type === 'success'
                            ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
                            : 'bg-red-50 border-red-200 text-red-700'
                        }`}
                      >
                        <span>{pageActionFeedback.text}</span>
                        <button
                          type="button"
                          onClick={() => setPageActionFeedback(null)}
                          className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
                        >
                          关闭
                        </button>
                      </div>
                    )}

                    <div className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                      <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                        <h2 className="text-base font-semibold text-slate-900">
                          站点页面（{siteDetail.pages.length}）
                        </h2>
                        <button
                          type="button"
                          onClick={() => setShowNewPageForm((v) => !v)}
                          className="rounded-md bg-blue-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-blue-700 cursor-pointer"
                        >
                          {showNewPageForm ? '收起' : '+ 新增页面'}
                        </button>
                      </div>
                      {showNewPageForm && (
                        <form
                          onSubmit={(e) => void handleCreateCustomPage(e)}
                          className="px-6 py-4 bg-slate-50 border-b border-slate-200 grid grid-cols-1 md:grid-cols-12 gap-3 items-end"
                        >
                          <div className="md:col-span-5">
                            <label className="block text-xs font-medium text-slate-700 mb-1">页面标题</label>
                            <input
                              type="text"
                              required
                              value={newPageTitle}
                              onChange={(e) => setNewPageTitle(e.target.value)}
                              placeholder="例如：OEM Factory Tour"
                              className="w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm"
                            />
                          </div>
                          <div className="md:col-span-5">
                            <label className="block text-xs font-medium text-slate-700 mb-1">访问路径</label>
                            <input
                              type="text"
                              required
                              value={newPagePath}
                              onChange={(e) => setNewPagePath(e.target.value)}
                              placeholder="/oem-factory"
                              className="w-full rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-mono"
                            />
                          </div>
                          <div className="md:col-span-2">
                            <button
                              type="submit"
                              disabled={creatingPage}
                              className="w-full rounded-md bg-blue-600 px-3 py-1.5 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                            >
                              {creatingPage ? '创建中...' : '创建草稿'}
                            </button>
                          </div>
                        </form>
                      )}
                      <div className="overflow-x-auto">
                        <table className="min-w-full divide-y divide-slate-200 text-sm">
                          <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                            <tr>
                              <th className="px-6 py-3">页面名称</th>
                              <th className="px-6 py-3">路径</th>
                              <th className="px-6 py-3">草稿区块</th>
                              <th className="px-6 py-3">发布状态</th>
                              <th className="px-6 py-3">最近发布</th>
                              <th className="px-6 py-3 text-right">操作</th>
                            </tr>
                          </thead>
                          <tbody className="divide-y divide-slate-200 bg-white">
                            {siteDetail.pages.map((page) => {
                              const isPublished = page.publishStatus === 'PUBLISHED';
                              const pagePublicUrl = buildSitePublicUrl(siteDetail.site.testDomain, page.path);
                              const isEditingPath = editingPathPageId === page.id;
                              return (
                                <tr key={page.id}>
                                  <td className="px-6 py-3.5 font-medium text-slate-900">
                                    {page.title}
                                    {page.home && (
                                      <span className="ml-2 rounded bg-blue-50 px-1.5 py-0.5 text-xs text-blue-700">
                                        首页
                                      </span>
                                    )}
                                  </td>
                                  <td className="px-6 py-3.5 font-mono text-xs text-slate-600">
                                    {isEditingPath ? (
                                      <div className="flex items-center gap-1.5">
                                        <input
                                          type="text"
                                          value={editingPathValue}
                                          onChange={(e) => setEditingPathValue(e.target.value)}
                                          className="w-36 rounded border border-slate-300 px-2 py-1 text-xs font-mono"
                                        />
                                        <button
                                          type="button"
                                          disabled={savingPath}
                                          onClick={() => void handleSavePagePath(page.id)}
                                          className="rounded bg-blue-600 px-2 py-1 text-[11px] text-white cursor-pointer"
                                        >
                                          保存
                                        </button>
                                        <button
                                          type="button"
                                          onClick={() => setEditingPathPageId(null)}
                                          className="rounded border border-slate-300 px-2 py-1 text-[11px] text-slate-600 cursor-pointer"
                                        >
                                          取消
                                        </button>
                                      </div>
                                    ) : (
                                      <span className="inline-flex items-center gap-2">
                                        {page.path}
                                        {!page.home && (
                                          <button
                                            type="button"
                                            onClick={() => {
                                              setEditingPathPageId(page.id);
                                              setEditingPathValue(page.path);
                                            }}
                                            className="text-[11px] text-blue-600 hover:underline font-sans cursor-pointer"
                                          >
                                            改路径
                                          </button>
                                        )}
                                      </span>
                                    )}
                                  </td>
                                  <td className="px-6 py-3.5 text-slate-700">{page.draftBlockCount} 个区块</td>
                                  <td className="px-6 py-3.5 text-xs">
                                    <span
                                      className={`rounded-full px-2 py-0.5 font-medium ${
                                        isPublished
                                          ? 'bg-emerald-50 text-emerald-700'
                                          : 'bg-amber-50 text-amber-700'
                                      }`}
                                    >
                                      {isPublished ? `已发布 v${page.publishedVersionNo}` : '草稿未发布'}
                                    </span>
                                  </td>
                                  <td className="px-6 py-3.5 text-xs text-slate-500">
                                    {formatUtcTime(page.lastPublishedTime)}
                                  </td>
                                  <td className="px-6 py-3.5 text-right">
                                    <div className="inline-flex items-center gap-2">
                                      <button
                                        type="button"
                                        onClick={() => setEditingPageId(page.id)}
                                        className="rounded border border-slate-300 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                                      >
                                        编辑草稿
                                      </button>
                                      <button
                                        type="button"
                                        disabled={publishingPageId === page.id}
                                        onClick={() => void handleQuickPublishPage(page.id, page.title)}
                                        className="rounded bg-blue-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                                      >
                                        {publishingPageId === page.id ? '发布中...' : '发布'}
                                      </button>
                                      {isPublished && (
                                        <a
                                          href={pagePublicUrl}
                                          target="_blank"
                                          rel="noreferrer"
                                          className="rounded border border-emerald-300 px-2.5 py-1 text-xs font-medium text-emerald-700 hover:bg-emerald-50"
                                        >
                                          访问 ↗
                                        </a>
                                      )}
                                      {!page.home && (
                                        <button
                                          type="button"
                                          onClick={() => void handleDeletePage(page.id, page.title)}
                                          className="rounded border border-rose-200 px-2 py-1 text-xs font-medium text-rose-600 hover:bg-rose-50 cursor-pointer"
                                        >
                                          删除
                                        </button>
                                      )}
                                    </div>
                                  </td>
                                </tr>
                              );
                            })}
                          </tbody>
                        </table>
                      </div>
                    </div>
                  </>
                )}
              </>
            ) : null}
          </section>
        ) : dashboard ? (
          <>
            <div className="flex items-center gap-2 border-b border-slate-200">
              <button
                type="button"
                onClick={() => setWorkspaceTab('overview')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'overview'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                工作空间总览
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('credits')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'credits'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                积分对账
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('conversion')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'conversion'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                转化看板
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('media')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'media'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                共享素材库
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('inquiries')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'inquiries'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                我的询盘
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('notifications')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'notifications'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                通知与提醒
              </button>
              <button
                type="button"
                onClick={() => setWorkspaceTab('recycleBin')}
                className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                  workspaceTab === 'recycleBin'
                    ? 'border-blue-600 text-blue-600'
                    : 'border-transparent text-slate-600 hover:text-slate-900'
                }`}
              >
                回收站（{recycledSites.length}）
              </button>
            </div>

            {workspaceTab === 'conversion' && token ? (
              <WorkspaceConversionPanel
                token={token}
                sites={dashboard.sites}
                onAuthExpired={handleLogout}
              />
            ) : workspaceTab === 'credits' && token ? (
              <WorkspaceCreditsPanel token={token} onAuthExpired={handleLogout} />
            ) : workspaceTab === 'media' && token ? (
              <MediaLibraryPanel
                token={token}
                sites={dashboard.sites}
                onAuthExpired={handleLogout}
                onStorageChanged={() => loadWorkspaceData(token)}
              />
            ) : workspaceTab === 'recycleBin' ? (
              <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
                <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                  <h2 className="text-base font-semibold text-slate-900">
                    站点回收站（{recycledSites.length}）
                  </h2>
                  <button
                    type="button"
                    onClick={() => token && void loadWorkspaceData(token)}
                    className="rounded-md border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
                  >
                    刷新
                  </button>
                </div>
                {recycledSites.length === 0 ? (
                  <div className="py-12 text-center text-sm text-slate-500">回收站暂无站点</div>
                ) : (
                  <div className="overflow-x-auto">
                    <table className="min-w-full divide-y divide-slate-200 text-sm">
                      <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                        <tr>
                          <th className="px-6 py-3">站点名称</th>
                          <th className="px-6 py-3">测试域名</th>
                          <th className="px-6 py-3">原有限制</th>
                          <th className="px-6 py-3">移入时间</th>
                          <th className="px-6 py-3 text-right">操作</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-200 bg-white">
                        {recycledSites.map((site) => (
                          <tr key={site.id}>
                            <td className="px-6 py-3.5 font-medium text-slate-900">{site.name}</td>
                            <td className="px-6 py-3.5 font-mono text-xs text-slate-600">{site.testDomain}</td>
                            <td className="px-6 py-3.5 text-xs">
                              {site.manualSuspended ? (
                                <span className="rounded-full bg-rose-50 px-2 py-0.5 text-rose-700">
                                  含手工停服
                                </span>
                              ) : site.expiredSuspended ? (
                                <span className="rounded-full bg-amber-50 px-2 py-0.5 text-amber-800">
                                  含到期停服
                                </span>
                              ) : (
                                <span className="text-slate-500">无</span>
                              )}
                            </td>
                            <td className="px-6 py-3.5 text-xs text-slate-500">
                              {formatUtcTime(site.deletedAt)}
                            </td>
                            <td className="px-6 py-3.5 text-right">
                              <button
                                type="button"
                                disabled={recycleBusyId === site.id}
                                onClick={() => void handleRestoreFromRecycleBin(site)}
                                className="rounded-md bg-blue-600 px-3 py-1 text-xs font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                              >
                                {recycleBusyId === site.id ? '恢复中...' : '从回收站恢复'}
                              </button>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </section>
            ) : workspaceTab === 'notifications' && token ? (
              <NotificationCenterPanel
                token={token}
                onAuthExpired={handleLogout}
                onOpenInquiry={() => setWorkspaceTab('inquiries')}
              />
            ) : workspaceTab === 'inquiries' && token ? (
              <InquiryInboxPanel
                token={token}
                sites={dashboard.sites}
                onAuthExpired={handleLogout}
              />
            ) : (
              <>
                <section className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              <div className="rounded-xl bg-white p-5 border border-slate-200">
                <div className="text-xs font-medium text-slate-500">我的站点</div>
                <div className="mt-2 text-2xl font-semibold text-slate-900">
                  {dashboard.siteCount} / {dashboard.maxSites}
                </div>
              </div>

              <div className="rounded-xl bg-white p-5 border border-slate-200">
                <div className="text-xs font-medium text-slate-500">可用 AI 积分</div>
                <div className="mt-2 text-2xl font-semibold text-blue-600">
                  {dashboard.aiCreditBalance.toLocaleString()}
                </div>
                {dashboard.aiCreditReserved > 0 && (
                  <div className="mt-1 text-xs text-slate-500">
                    预占 {dashboard.aiCreditReserved.toLocaleString()}
                  </div>
                )}
              </div>

              <div className="rounded-xl bg-white p-5 border border-slate-200">
                <div className="text-xs font-medium text-slate-500">共享存储</div>
                <div className="mt-2 text-2xl font-semibold text-slate-900">
                  {formatBytes(dashboard.usedStorageBytes)}{' '}
                  <span className="text-sm font-normal text-slate-400">
                    / {formatBytes(dashboard.maxStorageBytes)}
                  </span>
                </div>
              </div>

              <div className="rounded-xl bg-white p-5 border border-slate-200">
                <div className="text-xs font-medium text-slate-500">单站配额</div>
                <div className="mt-2 text-lg font-semibold text-slate-900">
                  {dashboard.maxDomainsPerSite} 域名 · {dashboard.maxLanguagesPerSite} 语言
                </div>
              </div>
            </section>

            <section className="rounded-xl bg-white border border-slate-200 p-6 space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <h2 className="text-base font-semibold text-slate-900">我的站点</h2>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    onClick={() => token && void loadWorkspaceData(token)}
                    className="rounded-md border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                  >
                    刷新
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (quotaReached) {
                        setCreateFeedback({
                          type: 'error',
                          text: `当前工作空间站点数量已达上限（${dashboard.siteCount}/${dashboard.maxSites}），如需增加站点名额请联系平台管理员`,
                        });
                        return;
                      }
                      setShowCreateForm((v) => !v);
                    }}
                    className={`rounded-md px-3.5 py-1.5 text-xs font-medium cursor-pointer ${
                      quotaReached
                        ? 'bg-slate-200 text-slate-600 hover:bg-slate-300'
                        : 'bg-blue-600 text-white hover:bg-blue-700'
                    }`}
                  >
                    {showCreateForm ? '收起表单' : '使用默认模板建站'}
                  </button>
                </div>
              </div>

              {showCreateForm && (
                <form
                  onSubmit={handleCreateSite}
                  className="rounded-lg bg-slate-50 border border-slate-200 p-4 grid grid-cols-1 md:grid-cols-3 gap-4"
                >
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">站点名称</label>
                    <input
                      type="text"
                      required
                      value={siteName}
                      onChange={(e) => setSiteName(e.target.value)}
                      placeholder="例如：Star Furniture Global"
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
                    />
                  </div>
                  <div>
                    <label className="block text-xs font-medium text-slate-700 mb-1">建站模板</label>
                    <select
                      value={selectedTemplateCode}
                      onChange={(e) => setSelectedTemplateCode(e.target.value)}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm focus:border-blue-500 focus:outline-none"
                    >
                      {templates.map((tpl) => (
                        <option key={tpl.code} value={tpl.code}>
                          {tpl.name}（{tpl.industry}）
                        </option>
                      ))}
                    </select>
                  </div>
                  <div className="flex items-end">
                    <button
                      type="submit"
                      disabled={createLoading}
                      className="w-full rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 disabled:opacity-50 cursor-pointer"
                    >
                      {createLoading ? '创建中...' : '确认创建站点'}
                    </button>
                  </div>
                </form>
              )}

              {dashboard.sites.length === 0 ? (
                <div className="rounded-lg border border-dashed border-slate-300 py-14 text-center">
                  <div className="text-sm font-medium text-slate-700">当前工作空间暂无站点</div>
                  {!showCreateForm && (
                    <button
                      type="button"
                      onClick={() => setShowCreateForm(true)}
                      className="mt-3 rounded-lg bg-blue-600 px-4 py-2 text-sm font-medium text-white hover:bg-blue-700 cursor-pointer"
                    >
                      使用默认模板建站
                    </button>
                  )}
                </div>
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                  {dashboard.sites.map((site) => (
                    <div
                      key={site.id}
                      className="rounded-lg border border-slate-200 p-4 flex flex-col justify-between gap-3 hover:border-blue-300 transition-colors"
                    >
                      <div>
                        <div className="flex items-center justify-between gap-2">
                          <h3 className="font-semibold text-slate-900">{site.name}</h3>
                          <div className="flex items-center gap-1.5">
                            {site.serviceStatus !== 'ACTIVE' && (
                              <span
                                className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                                  (SERVICE_STATUS_META[site.serviceStatus] || SERVICE_STATUS_META.ACTIVE).cls
                                }`}
                              >
                                {(SERVICE_STATUS_META[site.serviceStatus] || SERVICE_STATUS_META.ACTIVE).label}
                              </span>
                            )}
                            <span className="rounded-full bg-amber-50 px-2 py-0.5 text-xs font-medium text-amber-700">
                              {PUBLISH_STATUS_LABEL[site.publishStatus] || site.publishStatus}
                            </span>
                          </div>
                        </div>
                        <div className="mt-1.5 font-mono text-xs text-slate-500">{site.testDomain}</div>
                        <div className="mt-2 text-xs text-slate-500">
                          {site.pageCount} 个草稿页面 · {site.defaultLanguage} · 到期{' '}
                          {formatUtcTime(site.expireTime)}
                        </div>
                      </div>
                      <div className="flex items-center justify-end gap-2">
                        <button
                          type="button"
                          disabled={recycleBusyId === site.id}
                          onClick={() => void handleMoveToRecycleBin(site)}
                          className="rounded-md border border-slate-300 px-2.5 py-1.5 text-xs text-slate-600 hover:border-rose-300 hover:text-rose-700 disabled:opacity-50 cursor-pointer"
                        >
                          移入回收站
                        </button>
                        <button
                          type="button"
                          onClick={() => selectSite(site.id)}
                          className="rounded-md bg-slate-900 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800 cursor-pointer"
                        >
                          进入站点管理
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </section>

            <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
              <div className="px-6 py-4 border-b border-slate-200">
                <h2 className="text-base font-semibold text-slate-900">AI 积分流水</h2>
              </div>
              {dashboard.recentCreditLedgers.length === 0 ? (
                <div className="py-10 text-center text-sm text-slate-500">暂无积分变动记录</div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                      <tr>
                        <th className="px-6 py-3">类型</th>
                        <th className="px-6 py-3">变动积分</th>
                        <th className="px-6 py-3">变动后余额</th>
                        <th className="px-6 py-3">说明</th>
                        <th className="px-6 py-3">时间</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 bg-white">
                      {dashboard.recentCreditLedgers.map((item) => (
                        <tr key={item.id}>
                          <td className="px-6 py-3 font-medium text-slate-900">
                            {LEDGER_TYPE_LABEL[item.changeType] || item.changeType}
                          </td>
                          <td
                            className={`px-6 py-3 font-semibold ${
                              item.deltaCredits >= 0 ? 'text-emerald-600' : 'text-rose-600'
                            }`}
                          >
                            {item.deltaCredits >= 0 ? `+${item.deltaCredits}` : item.deltaCredits}
                          </td>
                          <td className="px-6 py-3 text-slate-700">{item.balanceAfter.toLocaleString()}</td>
                          <td className="px-6 py-3 text-slate-600">{item.remark || '-'}</td>
                          <td className="px-6 py-3 text-xs text-slate-500">{formatUtcTime(item.createTime)}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
              </>
            )}
          </>
        ) : null}
      </main>
    </div>
  );
}
