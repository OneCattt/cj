import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  AuditLogPageResponse,
  CreateEnterpriseRequest,
  EnterpriseOnboardingResponse,
  formatBytes,
  formatUtcTime,
  ImpersonationSessionResponse,
  LoginResponse,
  PlatformSiteItem,
  StartImpersonationRequest,
  UpdateAccountStatusRequest,
  UpdateWorkspaceQuotasRequest,
} from '@cj/shared';

const TOKEN_STORAGE_KEY = 'cj_platform_admin_token';
const ADMIN_USER_STORAGE_KEY = 'cj_platform_admin_user';
const WORKSPACE_APP_URL =
  (import.meta.env.VITE_WORKSPACE_URL as string | undefined) || 'http://localhost:5174';

interface StoredAdmin {
  username: string;
  displayName: string;
}

const ACTION_LABELS: Record<string, string> = {
  ENTERPRISE_CREATE: '企业开户',
  WORKSPACE_QUOTA_UPDATE: '调整工作空间额度',
  ACCOUNT_DISABLE: '停用企业账号',
  ACCOUNT_ENABLE: '启用企业账号',
  IMPERSONATION_START: '开启代运营',
  IMPERSONATION_END: '结束代运营',
  SITE_CREATE: '代运营建站',
  PAGE_DRAFT_UPDATE: '代运营编辑页面草稿',
  PAGE_PUBLISH: '代运营发布页面',
  PRODUCT_CREATE: '代运营新建产品',
  PRODUCT_UPDATE: '代运营编辑产品',
  PRODUCT_DELETE: '代运营删除产品',
  PRODUCT_PUBLISH: '代运营发布产品',
  INQUIRY_MARK_READ: '代运营标记询盘已读',
};

function generateRequestKey(): string {
  if (typeof crypto !== 'undefined' && crypto.randomUUID) {
    return `onboard_${crypto.randomUUID().slice(0, 12)}`;
  }
  return `onboard_${Date.now()}`;
}

export default function App() {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem(TOKEN_STORAGE_KEY));
  const [adminUser, setAdminUser] = useState<StoredAdmin | null>(() => {
    const raw = localStorage.getItem(ADMIN_USER_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as StoredAdmin) : null;
  });

  // 顶部主导航：enterprises | sites | audit | impersonation
  const [activeTab, setActiveTab] = useState<'enterprises' | 'sites' | 'audit' | 'impersonation'>('enterprises');

  // 登录表单状态
  const [loginUsername, setLoginUsername] = useState('admin');
  const [loginPassword, setLoginPassword] = useState('');
  const [loginLoading, setLoginLoading] = useState(false);
  const [loginError, setLoginError] = useState<string | null>(null);

  // 企业列表状态
  const [enterprises, setEnterprises] = useState<EnterpriseOnboardingResponse[]>([]);
  const [listLoading, setListLoading] = useState(false);
  const [listError, setListError] = useState<string | null>(null);

  // 开户表单状态
  const [enterpriseName, setEnterpriseName] = useState('');
  const [username, setUsername] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [password, setPassword] = useState('');
  const [requestKey, setRequestKey] = useState<string>(() => generateRequestKey());
  const [submitLoading, setSubmitLoading] = useState(false);
  const [actionFeedback, setActionFeedback] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);

  // 调额面板状态
  const [quotaTarget, setQuotaTarget] = useState<EnterpriseOnboardingResponse | null>(null);
  const [quotaMaxSites, setQuotaMaxSites] = useState('1');
  const [quotaReason, setQuotaReason] = useState('');
  const [quotaSaving, setQuotaSaving] = useState(false);

  // 账号启停加载态
  const [statusUpdatingId, setStatusUpdatingId] = useState<string | null>(null);

  // 代运营面板状态
  const [impersonateTarget, setImpersonateTarget] = useState<EnterpriseOnboardingResponse | null>(null);
  const [impersonateReason, setImpersonateReason] = useState('');
  const [impersonatePrivacy, setImpersonatePrivacy] = useState(false);
  const [impersonateSubmitting, setImpersonateSubmitting] = useState(false);
  const [latestImpersonation, setLatestImpersonation] = useState<ImpersonationSessionResponse | null>(null);

  // 全平台站点状态
  const [platformSites, setPlatformSites] = useState<PlatformSiteItem[]>([]);
  const [siteFilterWorkspaceId, setSiteFilterWorkspaceId] = useState('');
  const [sitesLoading, setSitesLoading] = useState(false);

  // 审计日志状态
  const [auditPage, setAuditPage] = useState(1);
  const [auditOnlyImpersonation, setAuditOnlyImpersonation] = useState(false);
  const [auditData, setAuditData] = useState<AuditLogPageResponse | null>(null);
  const [auditLoading, setAuditLoading] = useState(false);

  // 代运营会话列表状态
  const [sessions, setSessions] = useState<ImpersonationSessionResponse[]>([]);
  const [sessionsLoading, setSessionsLoading] = useState(false);

  const handleLogout = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(ADMIN_USER_STORAGE_KEY);
    setToken(null);
    setAdminUser(null);
    setEnterprises([]);
    setActionFeedback(null);
    setLatestImpersonation(null);
  }, []);

  const loadEnterprises = useCallback(
    async (activeToken: string) => {
      setListLoading(true);
      setListError(null);
      try {
        const res = await apiRequest<EnterpriseOnboardingResponse[]>('/api/platform/enterprises', {
          token: activeToken,
        });
        setEnterprises(res.data);
        return true;
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) {
          handleLogout();
          return false;
        }
        setListError(err instanceof Error ? err.message : '加载外贸企业列表失败');
        return false;
      } finally {
        setListLoading(false);
      }
    },
    [handleLogout]
  );

  const loadPlatformSites = useCallback(
    async (activeToken: string, wsId?: string) => {
      setSitesLoading(true);
      try {
        const qs = wsId ? `?workspaceId=${encodeURIComponent(wsId)}` : '';
        const res = await apiRequest<PlatformSiteItem[]>(`/api/platform/sites${qs}`, {
          token: activeToken,
        });
        setPlatformSites(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) handleLogout();
      } finally {
        setSitesLoading(false);
      }
    },
    [handleLogout]
  );

  const loadAuditLogs = useCallback(
    async (activeToken: string, page: number, impersonationOnly: boolean) => {
      setAuditLoading(true);
      try {
        const params = new URLSearchParams({
          page: String(page),
          pageSize: '20',
        });
        if (impersonationOnly) params.set('impersonationOnly', 'true');
        const res = await apiRequest<AuditLogPageResponse>(`/api/platform/audit-logs?${params.toString()}`, {
          token: activeToken,
        });
        setAuditData(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) handleLogout();
      } finally {
        setAuditLoading(false);
      }
    },
    [handleLogout]
  );

  const loadImpersonationSessions = useCallback(
    async (activeToken: string) => {
      setSessionsLoading(true);
      try {
        const res = await apiRequest<ImpersonationSessionResponse[]>('/api/platform/impersonation/sessions', {
          token: activeToken,
        });
        setSessions(res.data);
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) handleLogout();
      } finally {
        setSessionsLoading(false);
      }
    },
    [handleLogout]
  );

  useEffect(() => {
    if (!token) return;
    void loadEnterprises(token);
  }, [token, loadEnterprises]);

  useEffect(() => {
    if (!token) return;
    if (activeTab === 'sites') {
      void loadPlatformSites(token, siteFilterWorkspaceId);
    } else if (activeTab === 'audit') {
      void loadAuditLogs(token, auditPage, auditOnlyImpersonation);
    } else if (activeTab === 'impersonation') {
      void loadImpersonationSessions(token);
    }
  }, [
    token,
    activeTab,
    siteFilterWorkspaceId,
    auditPage,
    auditOnlyImpersonation,
    loadPlatformSites,
    loadAuditLogs,
    loadImpersonationSessions,
  ]);

  async function handleLogin(e: FormEvent) {
    e.preventDefault();
    setLoginLoading(true);
    setLoginError(null);
    try {
      const res = await apiRequest<LoginResponse>('/api/platform/auth/login', {
        method: 'POST',
        body: { username: loginUsername.trim(), password: loginPassword },
      });
      const user: StoredAdmin = {
        username: res.data.username,
        displayName: res.data.displayName,
      };
      localStorage.setItem(TOKEN_STORAGE_KEY, res.data.accessToken);
      localStorage.setItem(ADMIN_USER_STORAGE_KEY, JSON.stringify(user));
      setToken(res.data.accessToken);
      setAdminUser(user);
      setLoginPassword('');
    } catch (err) {
      setLoginError(err instanceof Error ? err.message : '登录失败');
    } finally {
      setLoginLoading(false);
    }
  }

  async function handleCreateEnterprise(e: FormEvent) {
    e.preventDefault();
    if (!token) return;
    setSubmitLoading(true);
    setActionFeedback(null);
    try {
      const payload: CreateEnterpriseRequest = {
        enterpriseName: enterpriseName.trim(),
        username: username.trim(),
        displayName: displayName.trim() || undefined,
        password,
        requestKey: requestKey.trim() || undefined,
      };
      const res = await apiRequest<EnterpriseOnboardingResponse>('/api/platform/enterprises', {
        method: 'POST',
        token,
        body: payload,
      });

      const baseMsg = res.data.newlyCreated
        ? `已为「${res.data.enterpriseName}」开户（工作空间 ${res.data.workspaceCode}，AI 积分 ${res.data.aiCreditBalance.toLocaleString()}）`
        : `命中幂等防重：账号「${res.data.username}」已存在，未重复赠送积分`;

      const refreshed = await loadEnterprises(token);
      setActionFeedback({
        type: 'success',
        text: refreshed ? baseMsg : `${baseMsg}；列表刷新失败，请手动点击刷新`,
      });
      setEnterpriseName('');
      setUsername('');
      setDisplayName('');
      setPassword('');
      setRequestKey(generateRequestKey());
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '开户失败',
      });
    } finally {
      setSubmitLoading(false);
    }
  }

  async function handleSaveQuota(e: FormEvent) {
    e.preventDefault();
    if (!token || !quotaTarget) return;
    const parsedMaxSites = Number(quotaMaxSites);
    if (!Number.isInteger(parsedMaxSites) || parsedMaxSites < 1) {
      setActionFeedback({ type: 'error', text: '最大站点数必须为大于等于 1 的整数' });
      return;
    }
    setQuotaSaving(true);
    setActionFeedback(null);
    try {
      const payload: UpdateWorkspaceQuotasRequest = {
        maxSites: parsedMaxSites,
        reason: quotaReason.trim() || undefined,
      };
      await apiRequest<EnterpriseOnboardingResponse>(
        `/api/platform/workspaces/${quotaTarget.workspaceId}/quotas`,
        { method: 'PATCH', token, body: payload }
      );
      const refreshed = await loadEnterprises(token);
      setActionFeedback({
        type: 'success',
        text: refreshed
          ? `已将「${quotaTarget.enterpriseName}」站点上限调整为 ${parsedMaxSites}（既有站点不受影响）`
          : `额度已更新；列表刷新失败，请手动刷新`,
      });
      setQuotaTarget(null);
      setQuotaReason('');
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '调整额度失败',
      });
    } finally {
      setQuotaSaving(false);
    }
  }

  async function handleToggleAccountStatus(item: EnterpriseOnboardingResponse) {
    if (!token) return;
    const nextStatus: 'ACTIVE' | 'DISABLED' = item.accountStatus === 'ACTIVE' ? 'DISABLED' : 'ACTIVE';
    setStatusUpdatingId(item.accountId);
    setActionFeedback(null);
    try {
      const payload: UpdateAccountStatusRequest = {
        status: nextStatus,
        reason: nextStatus === 'DISABLED' ? '平台后台停用登录账号' : '平台后台恢复登录账号',
      };
      const res = await apiRequest<EnterpriseOnboardingResponse>(
        `/api/platform/enterprises/${item.accountId}/status`,
        { method: 'PATCH', token, body: payload }
      );
      const refreshed = await loadEnterprises(token);
      setActionFeedback({
        type: 'success',
        text: refreshed
          ? `${item.enterpriseName}（${item.username}）${res.message}`
          : `${res.message}；列表刷新失败，请手动刷新`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '变更账号状态失败',
      });
    } finally {
      setStatusUpdatingId(null);
    }
  }

  async function handleStartImpersonation(e: FormEvent) {
    e.preventDefault();
    if (!token || !impersonateTarget) return;
    setImpersonateSubmitting(true);
    setActionFeedback(null);
    try {
      const payload: StartImpersonationRequest = {
        workspaceId: impersonateTarget.workspaceId,
        reason: impersonateReason.trim(),
        allowPrivacyAccess: impersonatePrivacy,
      };
      const res = await apiRequest<ImpersonationSessionResponse>('/api/platform/impersonation/sessions', {
        method: 'POST',
        token,
        body: payload,
      });
      setLatestImpersonation(res.data);
      setImpersonateTarget(null);
      setImpersonateReason('');
      setImpersonatePrivacy(false);
      setActionFeedback({
        type: 'success',
        text: `已开启「${res.data.targetEnterpriseName}」代运营会话（隐私权限：${res.data.allowPrivacyAccess ? '已授权' : '未授权'}）`,
      });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '开启代运营失败',
      });
    } finally {
      setImpersonateSubmitting(false);
    }
  }

  async function handleEndSession(sessionId: string) {
    if (!token) return;
    try {
      await apiRequest<ImpersonationSessionResponse>(
        `/api/platform/impersonation/sessions/${sessionId}/end`,
        { method: 'POST', token }
      );
      if (latestImpersonation?.sessionId === sessionId) {
        setLatestImpersonation(null);
      }
      await loadImpersonationSessions(token);
      setActionFeedback({ type: 'success', text: '代运营会话已结束，原令牌立即失效' });
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        handleLogout();
        return;
      }
      setActionFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '结束会话失败',
      });
    }
  }

  if (!token) {
    return (
      <div className="min-h-screen flex items-center justify-center p-4 bg-slate-100">
        <div className="w-full max-w-sm rounded-xl bg-white p-8 shadow-sm border border-slate-200">
          <div className="mb-6">
            <div className="text-xs font-semibold uppercase tracking-wider text-indigo-600">CJ CMS</div>
            <h1 className="mt-1 text-xl font-semibold text-slate-900">平台管理后台</h1>
          </div>

          <form onSubmit={handleLogin} className="space-y-4">
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">管理员账号</label>
              <input
                type="text"
                required
                value={loginUsername}
                onChange={(e) => setLoginUsername(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-100"
                placeholder="admin"
              />
            </div>
            <div>
              <label className="block text-sm font-medium text-slate-700 mb-1">密码</label>
              <input
                type="password"
                required
                value={loginPassword}
                onChange={(e) => setLoginPassword(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-100"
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
              className="w-full rounded-lg bg-indigo-600 px-4 py-2.5 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
            >
              {loginLoading ? '登录中...' : '登录'}
            </button>
          </form>
        </div>
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-slate-50">
      <header className="bg-white border-b border-slate-200">
        <div className="mx-auto max-w-6xl px-6 h-14 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <span className="font-semibold text-slate-900">CJ CMS</span>
            <span className="text-slate-300">/</span>
            <span className="text-sm font-medium text-indigo-600">平台管理后台</span>
          </div>
          <div className="flex items-center gap-4 text-sm">
            <span className="text-slate-600">{adminUser?.displayName || adminUser?.username}</span>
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

      <main className="mx-auto max-w-6xl px-6 py-6 space-y-6">
        {/* 主导航标签 */}
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-200">
          {(
            [
              ['enterprises', `外贸企业与开户（${enterprises.length}）`],
              ['sites', '全平台站点'],
              ['audit', '操作审计日志'],
              ['impersonation', '代运营记录'],
            ] as const
          ).map(([key, label]) => (
            <button
              key={key}
              type="button"
              onClick={() => setActiveTab(key)}
              className={`px-4 py-2.5 text-sm font-medium border-b-2 transition-colors cursor-pointer ${
                activeTab === key
                  ? 'border-indigo-600 text-indigo-600'
                  : 'border-transparent text-slate-600 hover:text-slate-900'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {actionFeedback && (
          <div
            className={`rounded-lg px-4 py-3 text-sm border flex items-center justify-between ${
              actionFeedback.type === 'success'
                ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
                : 'bg-red-50 border-red-200 text-red-700'
            }`}
          >
            <span>{actionFeedback.text}</span>
            <button
              type="button"
              onClick={() => setActionFeedback(null)}
              className="text-xs opacity-70 hover:opacity-100 cursor-pointer"
            >
              关闭
            </button>
          </div>
        )}

        {latestImpersonation && latestImpersonation.accessToken && (
          <div className="rounded-xl bg-amber-50 border border-amber-300 p-4 flex flex-wrap items-center justify-between gap-3 text-sm text-amber-900">
            <div>
              <span className="font-semibold">代运营会话已就绪：</span>
              目标企业「{latestImpersonation.targetEnterpriseName}」· 原因：{latestImpersonation.reason} · 隐私权限：
              {latestImpersonation.allowPrivacyAccess ? '已授权' : '未授权'}
            </div>
            <div className="flex items-center gap-2">
              <a
                href={`${WORKSPACE_APP_URL}/#impersonation=${encodeURIComponent(latestImpersonation.accessToken)}`}
                target="_blank"
                rel="noreferrer"
                className="rounded-md bg-amber-600 px-3 py-1.5 text-xs font-medium text-white hover:bg-amber-700"
              >
                打开工作台（代运营）↗
              </a>
              <button
                type="button"
                onClick={() => void handleEndSession(latestImpersonation.sessionId)}
                className="rounded-md border border-amber-400 px-3 py-1.5 text-xs font-medium text-amber-900 hover:bg-amber-100 cursor-pointer"
              >
                结束会话
              </button>
            </div>
          </div>
        )}

        {activeTab === 'enterprises' && (
          <div className="space-y-6">
            <section className="rounded-xl bg-white p-6 shadow-xs border border-slate-200">
              <h2 className="text-base font-semibold text-slate-900 mb-4">外贸企业开户</h2>
              <form
                onSubmit={handleCreateEnterprise}
                className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4"
              >
                <div>
                  <label className="block text-sm font-medium text-slate-700 mb-1">外贸企业名称</label>
                  <input
                    type="text"
                    required
                    value={enterpriseName}
                    onChange={(e) => setEnterpriseName(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
                    placeholder="例如：星辰家具有限公司"
                  />
                </div>
                <div>
                  <label className="block text-sm font-medium text-slate-700 mb-1">登录账号（兼收件邮箱）</label>
                  <input
                    type="text"
                    required
                    minLength={3}
                    value={username}
                    onChange={(e) => setUsername(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
                    placeholder="例如：owner@star-furniture.com"
                  />
                </div>
                <div>
                  <label className="block text-sm font-medium text-slate-700 mb-1">初始密码</label>
                  <input
                    type="password"
                    required
                    minLength={8}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
                    placeholder="至少 8 位字符"
                  />
                </div>
                <div>
                  <label className="block text-sm font-medium text-slate-700 mb-1">账号显示名称（选填）</label>
                  <input
                    type="text"
                    value={displayName}
                    onChange={(e) => setDisplayName(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
                    placeholder="默认同外贸企业名称"
                  />
                </div>
                <div>
                  <label className="block text-sm font-medium text-slate-700 mb-1">幂等请求键</label>
                  <input
                    type="text"
                    value={requestKey}
                    onChange={(e) => setRequestKey(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm font-mono focus:border-indigo-500 focus:outline-none"
                  />
                </div>
                <div className="flex items-end">
                  <button
                    type="submit"
                    disabled={submitLoading}
                    className="w-full rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
                  >
                    {submitLoading ? '创建中...' : '创建企业账号与工作空间'}
                  </button>
                </div>
              </form>
            </section>

            {/* 调额面板 */}
            {quotaTarget && (
              <form
                onSubmit={handleSaveQuota}
                className="rounded-xl bg-white border border-indigo-200 p-5 grid grid-cols-1 md:grid-cols-4 gap-4 items-end"
              >
                <div className="md:col-span-4 flex items-center justify-between">
                  <div className="text-sm font-semibold text-slate-900">
                    调整「{quotaTarget.enterpriseName}」站点名额（当前已建 {quotaTarget.siteCount ?? 0} / 上限{' '}
                    {quotaTarget.maxSites}）
                  </div>
                  <button
                    type="button"
                    onClick={() => setQuotaTarget(null)}
                    className="text-xs text-slate-500 hover:text-slate-800 cursor-pointer"
                  >
                    取消
                  </button>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-700 mb-1">最大站点数</label>
                  <input
                    type="number"
                    min={1}
                    max={1000}
                    required
                    value={quotaMaxSites}
                    onChange={(e) => setQuotaMaxSites(e.target.value)}
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </div>
                <div className="md:col-span-2">
                  <label className="block text-xs font-medium text-slate-700 mb-1">调整原因（选填）</label>
                  <input
                    type="text"
                    maxLength={255}
                    value={quotaReason}
                    onChange={(e) => setQuotaReason(e.target.value)}
                    placeholder="例如：扩容至 2 站"
                    className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </div>
                <button
                  type="submit"
                  disabled={quotaSaving}
                  className="rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-700 disabled:opacity-50 cursor-pointer"
                >
                  {quotaSaving ? '保存中...' : '确认调整'}
                </button>
              </form>
            )}

            {/* 代运营登记面板 */}
            {impersonateTarget && (
              <form
                onSubmit={handleStartImpersonation}
                className="rounded-xl bg-amber-50/70 border border-amber-300 p-5 space-y-4"
              >
                <div className="flex items-center justify-between">
                  <div className="text-sm font-semibold text-amber-950">
                    进入代运营：{impersonateTarget.enterpriseName}（{impersonateTarget.workspaceCode}）
                  </div>
                  <button
                    type="button"
                    onClick={() => setImpersonateTarget(null)}
                    className="text-xs text-amber-800 hover:text-amber-950 cursor-pointer"
                  >
                    取消
                  </button>
                </div>
                <div className="grid grid-cols-1 md:grid-cols-3 gap-4 items-end">
                  <div className="md:col-span-2">
                    <label className="block text-xs font-medium text-amber-950 mb-1">代运营原因 *</label>
                    <input
                      type="text"
                      required
                      minLength={2}
                      maxLength={255}
                      value={impersonateReason}
                      onChange={(e) => setImpersonateReason(e.target.value)}
                      placeholder="例如：协助企业排查首页发布配置"
                      className="w-full rounded-lg border border-amber-300 bg-white px-3 py-2 text-sm"
                    />
                  </div>
                  <button
                    type="submit"
                    disabled={impersonateSubmitting}
                    className="rounded-lg bg-amber-600 px-4 py-2 text-sm font-medium text-white hover:bg-amber-700 disabled:opacity-50 cursor-pointer"
                  >
                    {impersonateSubmitting ? '生成中...' : '登记原因并进入代运营'}
                  </button>
                </div>
                <label className="inline-flex items-center gap-2 text-xs text-amber-950 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={impersonatePrivacy}
                    onChange={(e) => setImpersonatePrivacy(e.target.checked)}
                    className="rounded border-amber-400"
                  />
                  <span>单独授予本次会话询盘等隐私数据访问权限（切换企业不继承）</span>
                </label>
              </form>
            )}

            <section className="rounded-xl bg-white shadow-xs border border-slate-200 overflow-hidden">
              <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
                <h2 className="text-base font-semibold text-slate-900">
                  外贸企业与工作空间（{enterprises.length}）
                </h2>
                <button
                  type="button"
                  onClick={() => token && void loadEnterprises(token)}
                  disabled={listLoading}
                  className="rounded-md border border-slate-300 px-3 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 cursor-pointer"
                >
                  {listLoading ? '刷新中...' : '刷新'}
                </button>
              </div>

              {listError && (
                <div className="m-4 rounded-lg bg-red-50 border border-red-200 px-4 py-2.5 text-sm text-red-700">
                  {listError}
                </div>
              )}

              {enterprises.length === 0 ? (
                <div className="py-12 text-center text-sm text-slate-500">暂无已开户的外贸企业</div>
              ) : (
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                      <tr>
                        <th className="px-5 py-3">外贸企业</th>
                        <th className="px-5 py-3">登录账号</th>
                        <th className="px-5 py-3">站点名额</th>
                        <th className="px-5 py-3">其他额度</th>
                        <th className="px-5 py-3">账号状态</th>
                        <th className="px-5 py-3 text-right">管理操作</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 bg-white">
                      {enterprises.map((item) => (
                        <tr key={item.accountId} className="hover:bg-slate-50">
                          <td className="px-5 py-3.5">
                            <div className="font-medium text-slate-900">{item.enterpriseName}</div>
                            <div className="font-mono text-xs text-slate-400">{item.workspaceCode}</div>
                          </td>
                          <td className="px-5 py-3.5 text-slate-700">{item.username}</td>
                          <td className="px-5 py-3.5 text-xs font-medium text-slate-800">
                            {item.siteCount ?? 0} / {item.maxSites} 站
                          </td>
                          <td className="px-5 py-3.5 text-xs text-slate-600">
                            {item.aiCreditBalance.toLocaleString()} 分 · {formatBytes(item.maxStorageBytes)}
                          </td>
                          <td className="px-5 py-3.5">
                            <span
                              className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${
                                item.accountStatus === 'ACTIVE'
                                  ? 'bg-emerald-50 text-emerald-700'
                                  : 'bg-rose-50 text-rose-700'
                              }`}
                            >
                              {item.accountStatus === 'ACTIVE' ? '启用' : '已停用'}
                            </span>
                          </td>
                          <td className="px-5 py-3.5 text-right">
                            <div className="inline-flex items-center gap-1.5">
                              <button
                                type="button"
                                onClick={() => {
                                  setQuotaTarget(item);
                                  setQuotaMaxSites(String(item.maxSites));
                                  setQuotaReason('');
                                  setImpersonateTarget(null);
                                }}
                                className="rounded border border-slate-300 px-2.5 py-1 text-xs text-slate-700 hover:bg-slate-100 cursor-pointer"
                              >
                                调额
                              </button>
                              <button
                                type="button"
                                disabled={statusUpdatingId === item.accountId}
                                onClick={() => void handleToggleAccountStatus(item)}
                                className={`rounded border px-2.5 py-1 text-xs cursor-pointer disabled:opacity-50 ${
                                  item.accountStatus === 'ACTIVE'
                                    ? 'border-rose-300 text-rose-700 hover:bg-rose-50'
                                    : 'border-emerald-300 text-emerald-700 hover:bg-emerald-50'
                                }`}
                              >
                                {item.accountStatus === 'ACTIVE' ? '停用账号' : '启用账号'}
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setImpersonateTarget(item);
                                  setImpersonateReason('');
                                  setImpersonatePrivacy(false);
                                  setQuotaTarget(null);
                                }}
                                className="rounded bg-amber-600 px-2.5 py-1 text-xs font-medium text-white hover:bg-amber-700 cursor-pointer"
                              >
                                代运营
                              </button>
                            </div>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </section>
          </div>
        )}

        {activeTab === 'sites' && (
          <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-base font-semibold text-slate-900">
                全平台站点归属（{platformSites.length}）
              </h2>
              <div className="flex items-center gap-2">
                <select
                  aria-label="按外贸企业筛选站点"
                  value={siteFilterWorkspaceId}
                  onChange={(e) => setSiteFilterWorkspaceId(e.target.value)}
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
                  onClick={() => token && void loadPlatformSites(token, siteFilterWorkspaceId)}
                  disabled={sitesLoading}
                  className="rounded-md border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
                >
                  刷新
                </button>
              </div>
            </div>
            {platformSites.length === 0 ? (
              <div className="py-12 text-center text-sm text-slate-500">暂无站点记录</div>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                    <tr>
                      <th className="px-6 py-3">站点名称</th>
                      <th className="px-6 py-3">测试域名</th>
                      <th className="px-6 py-3">归属外贸企业</th>
                      <th className="px-6 py-3">服务状态</th>
                      <th className="px-6 py-3">发布状态</th>
                      <th className="px-6 py-3">创建时间</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 bg-white">
                    {platformSites.map((s) => (
                      <tr key={s.siteId}>
                        <td className="px-6 py-3.5 font-medium text-slate-900">{s.siteName}</td>
                        <td className="px-6 py-3.5 font-mono text-xs text-slate-600">{s.testDomain}</td>
                        <td className="px-6 py-3.5">
                          <div className="text-slate-900">{s.enterpriseName}</div>
                          <div className="font-mono text-xs text-slate-400">{s.workspaceCode}</div>
                        </td>
                        <td className="px-6 py-3.5 text-xs">
                          <span
                            className={`rounded-full px-2 py-0.5 font-medium ${
                              s.serviceStatus === 'ACTIVE'
                                ? 'bg-emerald-50 text-emerald-700'
                                : 'bg-rose-50 text-rose-700'
                            }`}
                          >
                            {s.serviceStatus === 'ACTIVE' ? '运行中' : s.serviceStatus}
                          </span>
                        </td>
                        <td className="px-6 py-3.5 text-xs text-slate-600">
                          {s.publishStatus === 'PUBLISHED' ? '已发布' : '未发布'}
                        </td>
                        <td className="px-6 py-3.5 text-xs text-slate-500">{formatUtcTime(s.createTime)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        )}

        {activeTab === 'audit' && (
          <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-200 flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-base font-semibold text-slate-900">
                操作审计日志（共 {auditData?.total ?? 0} 条）
              </h2>
              <div className="flex items-center gap-3">
                <label className="inline-flex items-center gap-1.5 text-xs text-slate-700 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={auditOnlyImpersonation}
                    onChange={(e) => {
                      setAuditOnlyImpersonation(e.target.checked);
                      setAuditPage(1);
                    }}
                  />
                  <span>仅看代运营操作</span>
                </label>
                <button
                  type="button"
                  onClick={() => token && void loadAuditLogs(token, auditPage, auditOnlyImpersonation)}
                  disabled={auditLoading}
                  className="rounded-md border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
                >
                  刷新
                </button>
              </div>
            </div>

            {!auditData || auditData.items.length === 0 ? (
              <div className="py-12 text-center text-sm text-slate-500">暂无审计日志</div>
            ) : (
              <>
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                      <tr>
                        <th className="px-5 py-3">时间</th>
                        <th className="px-5 py-3">实际操作者</th>
                        <th className="px-5 py-3">动作</th>
                        <th className="px-5 py-3">目标对象</th>
                        <th className="px-5 py-3">原因 / 详情</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-200 bg-white">
                      {auditData.items.map((logItem) => (
                        <tr key={logItem.id}>
                          <td className="px-5 py-3 text-xs text-slate-500 whitespace-nowrap">
                            {formatUtcTime(logItem.createTime)}
                          </td>
                          <td className="px-5 py-3 text-xs">
                            <div className="font-medium text-slate-900">
                              {logItem.operatorDisplayName} ({logItem.operatorUsername})
                            </div>
                            {logItem.impersonationSessionId && (
                              <span className="inline-block mt-0.5 rounded bg-amber-50 px-1.5 py-0.5 text-[11px] text-amber-800">
                                代运营 #{logItem.impersonationSessionId}
                              </span>
                            )}
                          </td>
                          <td className="px-5 py-3 text-xs font-medium text-slate-800">
                            {ACTION_LABELS[logItem.action] || logItem.action}
                          </td>
                          <td className="px-5 py-3 font-mono text-xs text-slate-600">
                            {logItem.targetType}:{logItem.targetId}
                          </td>
                          <td className="px-5 py-3 text-xs text-slate-600 max-w-md break-all">
                            {logItem.reason && <div className="text-slate-800">{logItem.reason}</div>}
                            {logItem.detailJson && (
                              <div className="mt-0.5 font-mono text-[11px] text-slate-400">
                                {logItem.detailJson}
                              </div>
                            )}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                {auditData.total > auditData.pageSize && (
                  <div className="px-6 py-3 border-t border-slate-200 flex items-center justify-between text-xs text-slate-600">
                    <span>第 {auditData.page} 页</span>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        disabled={auditPage <= 1}
                        onClick={() => setAuditPage((p) => Math.max(1, p - 1))}
                        className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 cursor-pointer"
                      >
                        上一页
                      </button>
                      <button
                        type="button"
                        disabled={auditPage * auditData.pageSize >= auditData.total}
                        onClick={() => setAuditPage((p) => p + 1)}
                        className="rounded border border-slate-300 px-2.5 py-1 disabled:opacity-40 cursor-pointer"
                      >
                        下一页
                      </button>
                    </div>
                  </div>
                )}
              </>
            )}
          </section>
        )}

        {activeTab === 'impersonation' && (
          <section className="rounded-xl bg-white border border-slate-200 overflow-hidden">
            <div className="px-6 py-4 border-b border-slate-200 flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900">代运营授权记录（{sessions.length}）</h2>
              <button
                type="button"
                onClick={() => token && void loadImpersonationSessions(token)}
                disabled={sessionsLoading}
                className="rounded-md border border-slate-300 px-3 py-1 text-xs text-slate-700 hover:bg-slate-50 cursor-pointer"
              >
                刷新
              </button>
            </div>
            {sessions.length === 0 ? (
              <div className="py-12 text-center text-sm text-slate-500">暂无代运营记录</div>
            ) : (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50 text-left text-xs font-medium text-slate-500">
                    <tr>
                      <th className="px-5 py-3">实际操作人</th>
                      <th className="px-5 py-3">目标企业</th>
                      <th className="px-5 py-3">原因</th>
                      <th className="px-5 py-3">隐私权限</th>
                      <th className="px-5 py-3">状态</th>
                      <th className="px-5 py-3">时间</th>
                      <th className="px-5 py-3 text-right">操作</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-200 bg-white">
                    {sessions.map((s) => (
                      <tr key={s.sessionId}>
                        <td className="px-5 py-3 text-xs font-medium text-slate-900">
                          {s.adminDisplayName} ({s.adminUsername})
                        </td>
                        <td className="px-5 py-3 text-xs text-slate-800">{s.targetEnterpriseName}</td>
                        <td className="px-5 py-3 text-xs text-slate-600">{s.reason}</td>
                        <td className="px-5 py-3 text-xs">
                          {s.allowPrivacyAccess ? (
                            <span className="rounded-full bg-amber-50 px-2 py-0.5 text-amber-800 font-medium">
                              已授权
                            </span>
                          ) : (
                            <span className="rounded-full bg-slate-100 px-2 py-0.5 text-slate-600">未授权</span>
                          )}
                        </td>
                        <td className="px-5 py-3 text-xs">
                          <span
                            className={`rounded-full px-2 py-0.5 font-medium ${
                              s.status === 'ACTIVE'
                                ? 'bg-emerald-50 text-emerald-700'
                                : 'bg-slate-100 text-slate-500'
                            }`}
                          >
                            {s.status === 'ACTIVE' ? '生效中' : '已结束'}
                          </span>
                        </td>
                        <td className="px-5 py-3 text-xs text-slate-500">{formatUtcTime(s.startedAt)}</td>
                        <td className="px-5 py-3 text-right">
                          {s.status === 'ACTIVE' && (
                            <button
                              type="button"
                              onClick={() => void handleEndSession(s.sessionId)}
                              className="rounded border border-rose-300 px-2.5 py-1 text-xs text-rose-700 hover:bg-rose-50 cursor-pointer"
                            >
                              结束会话
                            </button>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        )}
      </main>
    </div>
  );
}
