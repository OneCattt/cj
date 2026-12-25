import { FormEvent, useCallback, useEffect, useState } from 'react';
import {
  ApiError,
  apiRequest,
  CreateEnterpriseRequest,
  EnterpriseOnboardingResponse,
  formatBytes,
  formatUtcTime,
  LoginResponse,
} from '@cj/shared';

const TOKEN_STORAGE_KEY = 'cj_platform_admin_token';
const ADMIN_USER_STORAGE_KEY = 'cj_platform_admin_user';

interface StoredAdmin {
  username: string;
  displayName: string;
}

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
  const [submitFeedback, setSubmitFeedback] = useState<{
    type: 'success' | 'error';
    text: string;
  } | null>(null);

  const handleLogout = useCallback(() => {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
    localStorage.removeItem(ADMIN_USER_STORAGE_KEY);
    setToken(null);
    setAdminUser(null);
    setEnterprises([]);
    setSubmitFeedback(null);
  }, []);

  const loadEnterprises = useCallback(async (activeToken: string) => {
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
  }, [handleLogout]);

  useEffect(() => {
    if (token) {
      void loadEnterprises(token);
    }
  }, [token, loadEnterprises]);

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
    setSubmitFeedback(null);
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
        : `命中幂等防重：账号「${res.data.username}」已存在，未重复赠送积分（当前 ${res.data.aiCreditBalance.toLocaleString()}）`;

      const refreshed = await loadEnterprises(token);
      setSubmitFeedback({
        type: 'success',
        text: refreshed ? baseMsg : `${baseMsg}；列表刷新失败，请手动点击刷新，勿重复提交开户`,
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
      setSubmitFeedback({
        type: 'error',
        text: err instanceof Error ? err.message : '开户失败',
      });
    } finally {
      setSubmitLoading(false);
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
        <div className="mx-auto max-w-6xl px-6 h-14 flex items-center justify-between">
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

      <main className="mx-auto max-w-6xl px-6 py-8 space-y-8">
        <section className="rounded-xl bg-white p-6 shadow-xs border border-slate-200">
          <h2 className="text-base font-semibold text-slate-900 mb-4">外贸企业开户</h2>
          <form onSubmit={handleCreateEnterprise} className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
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
              <label className="block text-sm font-medium text-slate-700 mb-1">登录账号</label>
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

          {submitFeedback && (
            <div
              className={`mt-4 rounded-lg px-4 py-2.5 text-sm border ${
                submitFeedback.type === 'success'
                  ? 'bg-emerald-50 border-emerald-200 text-emerald-800'
                  : 'bg-red-50 border-red-200 text-red-700'
              }`}
            >
              {submitFeedback.text}
            </div>
          )}
        </section>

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
                    <th className="px-6 py-3">外贸企业</th>
                    <th className="px-6 py-3">登录账号</th>
                    <th className="px-6 py-3">工作空间编码</th>
                    <th className="px-6 py-3">AI 积分</th>
                    <th className="px-6 py-3">默认额度</th>
                    <th className="px-6 py-3">状态</th>
                    <th className="px-6 py-3">创建时间</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-200 bg-white">
                  {enterprises.map((item) => (
                    <tr key={item.accountId} className="hover:bg-slate-50">
                      <td className="px-6 py-3.5 font-medium text-slate-900">{item.enterpriseName}</td>
                      <td className="px-6 py-3.5 text-slate-700">{item.username}</td>
                      <td className="px-6 py-3.5 font-mono text-xs text-slate-600">{item.workspaceCode}</td>
                      <td className="px-6 py-3.5 font-semibold text-indigo-700">
                        {item.aiCreditBalance.toLocaleString()}
                      </td>
                      <td className="px-6 py-3.5 text-xs text-slate-600">
                        {item.maxSites} 站 · {formatBytes(item.maxStorageBytes)} · {item.maxDomainsPerSite} 域名 ·{' '}
                        {item.maxLanguagesPerSite} 语言
                      </td>
                      <td className="px-6 py-3.5">
                        <span
                          className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ${
                            item.accountStatus === 'ACTIVE'
                              ? 'bg-emerald-50 text-emerald-700'
                              : 'bg-slate-100 text-slate-600'
                          }`}
                        >
                          {item.accountStatus === 'ACTIVE' ? '启用' : '停用'}
                        </span>
                      </td>
                      <td className="px-6 py-3.5 text-xs text-slate-500">{formatUtcTime(item.createTime)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </main>
    </div>
  );
}
