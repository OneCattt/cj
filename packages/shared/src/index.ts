export interface ApiResponse<T> {
  code: number;
  message: string;
  data: T;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  userId: string;
  username: string;
  displayName: string;
  role: 'PLATFORM_ADMIN' | 'ENTERPRISE_USER';
  workspaceId: string | null;
  enterpriseName: string | null;
}

export interface CreateEnterpriseRequest {
  enterpriseName: string;
  username: string;
  displayName?: string;
  password: string;
  requestKey?: string;
}

export interface EnterpriseOnboardingResponse {
  accountId: string;
  workspaceId: string;
  workspaceCode: string;
  enterpriseName: string;
  username: string;
  displayName: string;
  accountStatus: 'ACTIVE' | 'DISABLED';
  maxSites: number;
  maxStorageBytes: number;
  maxDomainsPerSite: number;
  maxLanguagesPerSite: number;
  aiCreditBalance: number;
  aiCreditReserved: number;
  newlyCreated: boolean;
  createTime: string;
}

export interface CreditLedgerItem {
  id: string;
  changeType: string;
  deltaCredits: number;
  balanceAfter: number;
  remark: string;
  createTime: string;
}

export interface SiteTemplateResponse {
  id: string;
  code: string;
  name: string;
  industry: string;
  description: string;
  defaultTemplate: boolean;
}

export interface CreateSiteRequest {
  name: string;
  templateCode?: string;
  defaultLanguage?: string;
  timezone?: string;
  requestKey?: string;
}

export interface SiteSummaryResponse {
  id: string;
  workspaceId: string;
  name: string;
  slug: string;
  testDomain: string;
  templateCode: string;
  defaultLanguage: string;
  timezone: string;
  serviceStatus: 'ACTIVE' | 'MANUAL_SUSPENDED' | 'EXPIRED_SUSPENDED';
  publishStatus: 'DRAFT' | 'PUBLISHED';
  pageCount: number;
  newlyCreated: boolean;
  createTime: string;
  updateTime: string;
}

export interface SitePageSummary {
  id: string;
  pageKey: string;
  title: string;
  path: string;
  home: boolean;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  draftBlockCount: number;
  sortOrder: number;
  updateTime: string;
}

export interface SiteDetailResponse {
  site: SiteSummaryResponse;
  themeConfigJson: string;
  pages: SitePageSummary[];
}

export interface WorkspaceDashboardResponse {
  workspaceId: string;
  workspaceCode: string;
  enterpriseName: string;
  username: string;
  displayName: string;
  siteCount: number;
  maxSites: number;
  usedStorageBytes: number;
  maxStorageBytes: number;
  maxDomainsPerSite: number;
  maxLanguagesPerSite: number;
  aiCreditBalance: number;
  aiCreditReserved: number;
  sites: SiteSummaryResponse[];
  recentCreditLedgers: CreditLedgerItem[];
}

export class ApiError extends Error {
  status: number;
  code: number;

  constructor(message: string, status: number, code: number) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export async function apiRequest<T>(
  path: string,
  options: {
    method?: string;
    token?: string | null;
    body?: unknown;
    baseUrl?: string;
  } = {}
): Promise<ApiResponse<T>> {
  const { method = 'GET', token, body, baseUrl = '' } = options;
  const headers: Record<string, string> = {};
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const response = await fetch(`${baseUrl}${path}`, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null;
  if (!response.ok || !payload || payload.code !== 0) {
    throw new ApiError(
      payload?.message || `请求失败 (${response.status})`,
      response.status,
      payload?.code ?? response.status
    );
  }
  return payload;
}

export function formatBytes(bytes: number): string {
  if (bytes <= 0) return '0 B';
  const units = ['B', 'KB', 'MB', 'GB', 'TB'];
  let value = bytes;
  let idx = 0;
  while (value >= 1024 && idx < units.length - 1) {
    value /= 1024;
    idx += 1;
  }
  return `${Number.isInteger(value) ? value : value.toFixed(1)} ${units[idx]}`;
}

export function formatUtcTime(value: string): string {
  if (!value) return '-';
  const normalized = value.endsWith('Z') ? value : `${value}Z`;
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}
