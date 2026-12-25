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
  siteCount?: number;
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
  serviceStatus: 'ACTIVE' | 'MANUAL_SUSPENDED' | 'EXPIRED_SUSPENDED' | 'RECYCLED';
  manualSuspended?: boolean;
  expiredSuspended?: boolean;
  inRecycleBin?: boolean;
  expireTime?: string | null;
  deletedAt?: string | null;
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
  publishedVersionNo: number;
  draftBlockCount: number;
  sortOrder: number;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface SitePageDraftResponse {
  id: string;
  siteId: string;
  siteName: string;
  testDomain: string;
  themeConfigJson: string;
  pageKey: string;
  title: string;
  publishedTitle: string | null;
  path: string;
  home: boolean;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  draftBlocksJson: string;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface UpdateSitePageDraftRequest {
  title: string;
  draftBlocksJson: string;
}

export interface PublishPageResponse {
  pageId: string;
  siteId: string;
  path: string;
  testDomain: string;
  publishedVersionNo: number;
  publishedTime: string;
}

export interface PublicNavItem {
  title: string;
  path: string;
}

export interface ProductSpecItem {
  name: string;
  value: string;
}

export interface ProductCategoryResponse {
  id?: string | null;
  name: string;
  slug: string;
  sortOrder: number;
  productCount: number;
}

export interface ProductExcelRowError {
  rowNumber: number;
  identifier: string;
  message: string;
}

export interface ProductExcelImportResponse {
  totalRows: number;
  successCount: number;
  createdCount: number;
  updatedCount: number;
  failedCount: number;
  detectedColumns: string[];
  errors: ProductExcelRowError[];
}

export interface FormFieldDefinition {
  key: string;
  label: string;
  type: 'TEXT' | 'TEXTAREA' | 'EMAIL' | 'PHONE' | 'NUMBER' | 'SELECT';
  required: boolean;
  placeholder?: string;
  options?: string[];
}

export interface SiteContactFormResponse {
  id: string;
  siteId: string;
  formKey: string;
  name: string;
  draftFields: FormFieldDefinition[];
  publishedFields: FormFieldDefinition[];
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface SaveSiteFormRequest {
  formKey?: string;
  name: string;
  fields: FormFieldDefinition[];
}

export interface PublicContactFormResponse {
  formId: string;
  formKey: string;
  name: string;
  publishedVersionNo: number;
  fields: FormFieldDefinition[];
}

export interface InquiryCustomFieldSnapshot {
  key: string;
  label: string;
  type: string;
  value: string;
}

export interface PublicSitePageResponse {
  siteId: string;
  siteName: string;
  host: string;
  defaultLanguage: string;
  timezone: string;
  themeConfigJson: string;
  siteBrandJson?: string | null;
  pageKey: string;
  title: string;
  path: string;
  publishedVersionNo: number;
  blocksJson: string;
  lastPublishedTime: string | null;
  navPages: PublicNavItem[];
  featuredProducts?: PublicProductSummaryItem[];
  contactForm?: PublicContactFormResponse | null;
}

export interface PublishProductResponse {
  productId: string;
  siteId: string;
  slug: string;
  testDomain: string;
  publicPath: string;
  publishedVersionNo: number;
  publishedTime: string;
}

export interface PublicProductSummaryItem {
  id: string;
  slug: string;
  name: string;
  modelNo: string;
  categoryName?: string;
  tags?: string[];
  summary: string;
  coverImageUrl: string | null;
  imageCount: number;
  publishedVersionNo: number;
  lastPublishedTime: string | null;
}

export interface PublicProductListResponse {
  siteId: string;
  siteName: string;
  host: string;
  defaultLanguage: string;
  timezone: string;
  themeConfigJson: string;
  siteBrandJson?: string | null;
  navPages: PublicNavItem[];
  page?: number;
  pageSize?: number;
  total?: number;
  activeCategory?: string;
  activeTag?: string;
  categories?: ProductCategoryResponse[];
  availableTags?: string[];
  products: PublicProductSummaryItem[];
}

export interface PublicProductImageItem {
  assetId: string;
  originalName: string;
  url: string;
}

export interface PublicProductDetailResponse {
  siteId: string;
  siteName: string;
  host: string;
  defaultLanguage: string;
  timezone: string;
  themeConfigJson: string;
  siteBrandJson?: string | null;
  navPages: PublicNavItem[];
  productId: string;
  slug: string;
  name: string;
  modelNo: string;
  description: string;
  categoryName?: string;
  tags?: string[];
  specs?: ProductSpecItem[];
  images: PublicProductImageItem[];
  publishedVersionNo: number;
  lastPublishedTime: string | null;
}

export interface SubmitInquiryRequest {
  submissionKey: string;
  productSlug?: string;
  formKey?: string;
  customFields?: Record<string, string>;
  buyerName: string;
  buyerEmail: string;
  buyerPhone?: string;
  buyerCompany?: string;
  quantity?: string;
  message: string;
  sourcePageUrl?: string;
  sourcePath?: string;
  utmSource?: string;
  utmMedium?: string;
  utmCampaign?: string;
  referrerUrl?: string;
  visitorKey?: string;
}

export interface SubmitInquiryResponse {
  inquiryId: string;
  newlyCreated: boolean;
  submittedTime: string;
}

export interface WorkspaceInquiryItem {
  id: string;
  siteId: string;
  siteName: string;
  siteHost: string;
  productId: string | null;
  productSlug: string;
  productName: string;
  productModelNo: string;
  productVersionNo: number;
  buyerName: string;
  buyerEmail: string;
  buyerPhone: string;
  buyerCompany: string;
  quantity: string;
  message: string;
  sourcePageUrl: string;
  sourcePath: string;
  utmSource: string;
  utmMedium: string;
  utmCampaign: string;
  referrerUrl: string;
  clientIp: string;
  userAgent: string;
  status: 'NEW' | 'READ' | 'REPLIED';
  starred?: boolean;
  formId?: string | null;
  formKey?: string;
  formName?: string;
  formVersionNo?: number;
  customFields?: InquiryCustomFieldSnapshot[];
  createTime: string;
}

export interface InquiryFormFilterOption {
  formKey: string;
  formName: string;
}

export interface WorkspaceInquiryPageResponse {
  page: number;
  pageSize: number;
  total: number;
  unreadCount?: number;
  starredCount?: number;
  availableForms?: InquiryFormFilterOption[];
  items: WorkspaceInquiryItem[];
}

export interface SiteThemeConfig {
  primaryColor: string;
  accentColor: string;
  fontFamily: string;
  surfaceColor: string;
}

export interface PageBlock {
  id: string;
  type: string;
  props?: Record<string, unknown>;
}

export interface MediaAssetResponse {
  id: string;
  siteId: string | null;
  originalName: string;
  contentType: string;
  fileSizeBytes: number;
  contentPath: string;
  createTime: string;
}

export interface ProductImageItem {
  assetId: string;
  originalName: string;
  contentType: string;
  fileSizeBytes: number;
  contentPath: string;
}

export interface ProductSummaryResponse {
  id: string;
  siteId: string;
  slug: string;
  name: string;
  modelNo: string;
  categoryName?: string;
  tags?: string[];
  specCount?: number;
  coverImageAssetId: string | null;
  coverImageContentPath: string | null;
  imageCount: number;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  version: number;
  updateTime: string;
}

export interface ProductDetailResponse {
  id: string;
  siteId: string;
  siteName: string;
  testDomain: string;
  themeConfigJson: string;
  slug: string;
  name: string;
  modelNo: string;
  description: string;
  categoryName?: string;
  tags?: string[];
  specs?: ProductSpecItem[];
  images: ProductImageItem[];
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  version: number;
  newlyCreated: boolean;
  lastPublishedTime: string | null;
  createTime: string;
  updateTime: string;
}

export interface SaveProductDraftRequest {
  name: string;
  modelNo?: string;
  description?: string;
  categoryName?: string;
  tags?: string[];
  specs?: ProductSpecItem[];
  imageAssetIds?: string[];
  requestKey?: string;
  expectedVersion?: number;
}

export interface SiteDetailResponse {
  site: SiteSummaryResponse;
  themeConfigJson: string;
  pages: SitePageSummary[];
}

export interface WorkspaceImpersonationContext {
  sessionId: string;
  adminUsername: string;
  adminDisplayName: string;
  reason: string;
  allowPrivacyAccess: boolean;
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
  impersonation?: WorkspaceImpersonationContext | null;
}

export interface NotificationItem {
  id: string;
  siteId: string | null;
  eventType: string;
  sourceType: string;
  sourceId: string;
  title: string;
  content: string;
  read: boolean;
  readTime: string | null;
  createTime: string;
}

export interface EmailDeliveryItem {
  id: string;
  siteId: string | null;
  eventType: string;
  sourceType: string;
  sourceId: string;
  recipientEmail: string;
  subject: string;
  status: 'PENDING' | 'SENT' | 'FAILED';
  attemptCount: number;
  lastErrorType: string;
  lastErrorMessage: string;
  lastDurationMs: number;
  lastAttemptTime: string | null;
  sentTime: string | null;
  createTime: string;
}

export interface NotificationCenterResponse {
  unreadCount: number;
  failedEmailCount: number;
  notifications: NotificationItem[];
  emailDeliveries: EmailDeliveryItem[];
}

export interface UpdateWorkspaceQuotasRequest {
  maxSites?: number;
  maxStorageBytes?: number;
  maxDomainsPerSite?: number;
  maxLanguagesPerSite?: number;
  reason?: string;
}

export interface UpdateAccountStatusRequest {
  status: 'ACTIVE' | 'DISABLED';
  reason?: string;
}

export interface PlatformSiteItem {
  siteId: string;
  workspaceId: string;
  workspaceCode: string;
  enterpriseName: string;
  siteName: string;
  slug: string;
  testDomain: string;
  serviceStatus: 'ACTIVE' | 'MANUAL_SUSPENDED' | 'EXPIRED_SUSPENDED' | 'RECYCLED';
  manualSuspended?: boolean;
  expiredSuspended?: boolean;
  inRecycleBin?: boolean;
  expireTime?: string | null;
  deletedAt?: string | null;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  defaultLanguage: string;
  createTime: string;
}

export interface ManualSuspendRequest {
  reason?: string;
}

export interface RenewSiteRequest {
  requestKey: string;
  periodUnit: 'MONTH' | 'YEAR';
  periodCount: number;
  remark?: string;
}

export interface SiteRenewalRecordResponse {
  id: string;
  workspaceId: string;
  siteId: string;
  requestKey: string;
  periodUnit: 'MONTH' | 'YEAR';
  periodCount: number;
  previousExpireTime: string | null;
  renewedAt: string;
  baseTimeRule: 'FROM_PREVIOUS_EXPIRE' | 'FROM_RENEWED_AT';
  newExpireTime: string;
  operatorUsername: string;
  remark: string;
  siteServiceStatus: string;
  newlyCreated: boolean;
}

export interface ExpiryScanResultResponse {
  checkedSites: number;
  reminded30dCount: number;
  reminded7dCount: number;
  expiredSuspendedCount: number;
}

export interface PlatformBrandResponse {
  platformName: string;
  logoUrl: string;
  copyrightText: string;
  platformDomain: string;
  defaultAdminLocale: string;
  updateTime?: string | null;
}

export interface UpdatePlatformBrandRequest {
  platformName: string;
  logoUrl?: string;
  copyrightText?: string;
  platformDomain?: string;
}

export interface SiteBrandConfig {
  brandName: string;
  logoUrl: string;
  copyrightText: string;
  contactEmail: string;
  contactPhone: string;
  whatsapp: string;
  address: string;
}

export interface SiteBrandSettingsResponse {
  siteId: string;
  siteName: string;
  defaultLanguage: string;
  timezone: string;
  brandDraftJson: string | null;
  brandPublishedJson: string | null;
  updateTime?: string | null;
}

export interface UpdateSiteBrandRequest {
  brandName?: string;
  logoUrl?: string;
  copyrightText?: string;
  contactEmail?: string;
  contactPhone?: string;
  whatsapp?: string;
  address?: string;
  defaultLanguage?: string;
  timezone?: string;
}

export interface AuditLogItem {
  id: string;
  operatorType: string;
  operatorId: string;
  operatorUsername: string;
  operatorDisplayName: string;
  impersonationSessionId: string | null;
  action: string;
  targetWorkspaceId: string | null;
  targetSiteId: string | null;
  targetType: string;
  targetId: string;
  reason: string;
  detailJson: string | null;
  createTime: string;
}

export interface AuditLogPageResponse {
  page: number;
  pageSize: number;
  total: number;
  items: AuditLogItem[];
}

export interface StartImpersonationRequest {
  workspaceId: string;
  reason: string;
  allowPrivacyAccess: boolean;
}

export interface ImpersonationSessionResponse {
  sessionId: string;
  adminId: string;
  adminUsername: string;
  adminDisplayName: string;
  targetWorkspaceId: string;
  targetEnterpriseName: string;
  reason: string;
  allowPrivacyAccess: boolean;
  status: 'ACTIVE' | 'ENDED';
  startedAt: string;
  expiresAt: string;
  endedAt: string | null;
  accessToken?: string | null;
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

export async function apiUpload<T>(
  path: string,
  formData: FormData,
  options: {
    token?: string | null;
    baseUrl?: string;
    signal?: AbortSignal;
  } = {}
): Promise<ApiResponse<T>> {
  const { token, baseUrl = '', signal } = options;
  const headers: Record<string, string> = {};
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const response = await fetch(`${baseUrl}${path}`, {
    method: 'POST',
    headers,
    body: formData,
    signal,
  });

  const payload = (await response.json().catch(() => null)) as ApiResponse<T> | null;
  if (!response.ok || !payload || payload.code !== 0) {
    throw new ApiError(
      payload?.message || `上传失败 (${response.status})`,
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

export function formatUtcTime(value: string | null | undefined): string {
  if (!value) return '-';
  const normalized = value.endsWith('Z') ? value : `${value}Z`;
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}

export const DEFAULT_SITE_THEME: SiteThemeConfig = {
  primaryColor: '#1d4ed8',
  accentColor: '#0f172a',
  fontFamily: 'Inter, system-ui, -apple-system, sans-serif',
  surfaceColor: '#ffffff',
};

export function parseThemeConfig(rawJson: string | null | undefined): SiteThemeConfig {
  if (!rawJson) return { ...DEFAULT_SITE_THEME };
  try {
    const parsed = JSON.parse(rawJson) as Partial<SiteThemeConfig>;
    return {
      primaryColor: typeof parsed.primaryColor === 'string' && parsed.primaryColor ? parsed.primaryColor : DEFAULT_SITE_THEME.primaryColor,
      accentColor: typeof parsed.accentColor === 'string' && parsed.accentColor ? parsed.accentColor : DEFAULT_SITE_THEME.accentColor,
      fontFamily: typeof parsed.fontFamily === 'string' && parsed.fontFamily ? parsed.fontFamily : DEFAULT_SITE_THEME.fontFamily,
      surfaceColor: typeof parsed.surfaceColor === 'string' && parsed.surfaceColor ? parsed.surfaceColor : DEFAULT_SITE_THEME.surfaceColor,
    };
  } catch {
    return { ...DEFAULT_SITE_THEME };
  }
}

export function parseBlocksJson(rawJson: string | null | undefined): PageBlock[] {
  if (!rawJson) return [];
  try {
    const parsed = JSON.parse(rawJson);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item): item is PageBlock => Boolean(item && typeof item === 'object' && typeof item.id === 'string' && typeof item.type === 'string'))
      .map((item) => ({
        id: item.id,
        type: item.type,
        props: item.props && typeof item.props === 'object' && !Array.isArray(item.props) ? (item.props as Record<string, unknown>) : {},
      }));
  } catch {
    return [];
  }
}

/**
 * 过滤不安全的链接协议（禁止 javascript: 等可执行协议，遵循 Q44）。
 */
export function sanitizeHref(rawHref: unknown, fallback = '#'): string {
  if (typeof rawHref !== 'string') return fallback;
  const trimmed = rawHref.trim();
  if (!trimmed) return fallback;
  if (trimmed.startsWith('/') || trimmed.startsWith('#')) {
    return trimmed;
  }
  const lower = trimmed.toLowerCase();
  if (lower.startsWith('https://') || lower.startsWith('http://') || lower.startsWith('mailto:') || lower.startsWith('tel:')) {
    return trimmed;
  }
  return fallback;
}

export function parseSiteBrandConfig(rawJson: string | null | undefined): SiteBrandConfig {
  const empty: SiteBrandConfig = {
    brandName: '',
    logoUrl: '',
    copyrightText: '',
    contactEmail: '',
    contactPhone: '',
    whatsapp: '',
    address: '',
  };
  if (!rawJson) return empty;
  try {
    const parsed = JSON.parse(rawJson) as Partial<SiteBrandConfig>;
    return {
      brandName: typeof parsed.brandName === 'string' ? parsed.brandName.trim() : '',
      logoUrl: typeof parsed.logoUrl === 'string' ? parsed.logoUrl.trim() : '',
      copyrightText: typeof parsed.copyrightText === 'string' ? parsed.copyrightText.trim() : '',
      contactEmail: typeof parsed.contactEmail === 'string' ? parsed.contactEmail.trim() : '',
      contactPhone: typeof parsed.contactPhone === 'string' ? parsed.contactPhone.trim() : '',
      whatsapp: typeof parsed.whatsapp === 'string' ? parsed.whatsapp.trim() : '',
      address: typeof parsed.address === 'string' ? parsed.address.trim() : '',
    };
  } catch {
    return empty;
  }
}

/**
 * 拼接站点测试域名的访问地址，默认采用 HTTPS（Q58、Q51）。
 */
export function buildSitePublicUrl(testDomain: string, path = '/', protocol: 'https' | 'http' = 'https'): string {
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${protocol}://${testDomain}${normalizedPath === '/' ? '' : normalizedPath}`;
}
