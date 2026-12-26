export {
  BLOCK_CATALOG,
  BLOCK_CATALOG_MAP,
  BLOCK_CATEGORY_LABELS,
  createBlockFromCatalog,
} from './block-catalog.js';
export type {
  BlockCatalogItem,
  BlockCategoryKey,
  BlockEditableField,
} from './block-catalog.js';
export {
  CJ_LEGACY_BLOCK_TYPE,
  cjBlocksToPuckData,
  cjBlockToPuckItem,
  puckDataToCjBlocks,
  puckItemToCjBlock,
  viewportWidthToDevice,
} from './puck-adapter.js';
export type { PuckComponentItem, PuckPageData } from './puck-adapter.js';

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
  templateVersion?: number;
  status?: 'ACTIVE' | 'DISABLED';
  themeConfigJson?: string;
  pagesSnapshotJson?: string;
  updateTime?: string;
}

export interface CreateSiteRequest {
  name: string;
  templateCode?: string;
  templateVersion?: number;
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
  draftVersion: number;
  draftBlocksJson: string;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface UpdateSitePageDraftRequest {
  title: string;
  draftBlocksJson: string;
  expectedDraftVersion?: number;
}

export interface CreateSitePageRequest {
  title: string;
  path: string;
  draftBlocksJson?: string;
}

export interface SiteThemePresetResponse {
  id: string;
  siteId: string;
  name: string;
  themeConfigJson: string;
  active: boolean;
  updateTime: string;
}

export interface SaveThemePresetRequest {
  name: string;
  themeConfigJson: string;
}

export interface SiteRedirectResponse {
  id: string;
  siteId: string;
  sourcePath: string;
  targetPath: string;
  statusCode: 301 | 302;
  createTime: string;
}

export interface CreateSiteRedirectRequest {
  sourcePath: string;
  targetPath: string;
  statusCode: 301 | 302;
}

export interface PublicRedirectLookupResponse {
  sourcePath: string;
  targetPath: string;
  statusCode: 301 | 302;
}

export interface SitePublishPendingItem {
  entityType: string;
  entityId: string;
  title: string;
  pathOrSlug: string;
  publishStatus: string;
  updateTime: string;
}

export interface SitePublishDependencyItem {
  entityType: string;
  entityId: string;
  title: string;
  referencedByPagePath: string;
  reason: string;
  blocking: boolean;
}

export interface SitePublishCheckResponse {
  siteId: string;
  siteName: string;
  totalPendingCount: number;
  pendingPages: SitePublishPendingItem[];
  pendingProducts: SitePublishPendingItem[];
  pendingArticles: SitePublishPendingItem[];
  pendingSharedBlocks: SitePublishPendingItem[];
  pendingForms: SitePublishPendingItem[];
  pendingBrand: boolean;
  unpublishedDependencies: SitePublishDependencyItem[];
  latestReleaseNo: number;
}

export interface SiteReleaseResponse {
  id: string;
  siteId: string;
  releaseNo: number;
  releaseNote: string;
  publishedPageCount: number;
  publishedProductCount: number;
  publishedArticleCount: number;
  createTime: string;
}

export interface ContentVersionItemResponse {
  id: string;
  versionNo: number;
  title: string;
  pathOrSlug: string;
  currentOnline: boolean;
  createTime: string;
}

export interface ProductReferenceItem {
  pageId: string;
  pageTitle: string;
  pagePath: string;
  blockId: string;
  blockType: string;
  scope: 'PUBLISHED' | 'DRAFT';
  soleProduct: boolean;
}

export interface ProductReferenceCheckResponse {
  productId: string;
  productName: string;
  productSlug: string;
  publishStatus: string;
  references: ProductReferenceItem[];
  removedEmptyBlockCount: number;
  updatedBlockCount: number;
}

export interface SiteSharedBlockResponse {
  id: string;
  siteId: string;
  slotKey: 'header' | 'footer';
  name: string;
  draftConfigJson: string;
  publishedConfigJson: string | null;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface PageSharedOverrideResponse {
  pageId: string;
  slotKey: 'header' | 'footer';
  overrideMode: 'FOLLOW' | 'HIDDEN' | 'DETACHED';
  detachedConfigJson: string | null;
}

export interface WorkspaceSavedBlockResponse {
  id: string;
  workspaceId: string;
  sourceSiteId: string | null;
  name: string;
  category: string;
  blockType: string;
  blockJson: string;
  previewSummary: string;
  requiresRebind: boolean;
  rebindHints: string[];
  updateTime: string;
}

export interface CopySiteThemeResponse {
  createdPreset: SiteThemePresetResponse;
  targetDomainPreserved: string;
  copiedMediaAssetIds: string[];
  rebindPrompts: string[];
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
  featuredArticles?: PublicArticleSummaryItem[];
  contactForm?: PublicContactFormResponse | null;
  sharedHeaderJson?: string | null;
  sharedHeaderHidden?: boolean;
  sharedFooterJson?: string | null;
  sharedFooterHidden?: boolean;
  enabledLanguages?: SiteLanguageItem[];
  requestedLanguage?: string;
  resolvedLanguage?: string;
  languageFallbackUsed?: boolean;
  primaryRedirectHost?: string | null;
  canonicalUrl?: string | null;
  seoTitle?: string | null;
  seoDescription?: string | null;
  socialLinksJson?: string | null;
  googleTagId?: string | null;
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

export type EditorDevice = 'desktop' | 'tablet' | 'mobile';

export type BlockAspectRatio = 'auto' | '16/9' | '4/3' | '1/1' | '3/4';

export interface DeviceBlockStyle {
  fontSize?: number;
  paddingY?: number;
  columns?: number;
  aspectRatio?: BlockAspectRatio;
  hidden?: boolean;
}

export interface ResponsiveBlockStyles {
  desktop?: DeviceBlockStyle;
  tablet?: DeviceBlockStyle;
  mobile?: DeviceBlockStyle;
}

export interface ResolvedBlockStyle {
  fontSize: number;
  paddingY: number;
  columns: number;
  aspectRatio: BlockAspectRatio;
  hidden: boolean;
}

export interface PageBlock {
  id: string;
  type: string;
  props?: Record<string, unknown>;
  styles?: ResponsiveBlockStyles;
}

export interface MediaAssetResponse {
  id: string;
  siteId: string | null;
  siteName?: string;
  folderName?: string;
  originalName: string;
  contentType: string;
  fileSizeBytes: number;
  hasCompressedVariant?: boolean;
  compressedSizeBytes?: number;
  width?: number | null;
  height?: number | null;
  cropJson?: string | null;
  referenceCount?: number;
  newlyCreated?: boolean;
  contentPath: string;
  compressedContentPath?: string;
  createTime: string;
}

export interface WorkspaceMediaLibraryResponse {
  usedStorageBytes: number;
  maxStorageBytes: number;
  folders: string[];
  items: MediaAssetResponse[];
}

export interface MediaReferenceItemResponse {
  refType: 'PRODUCT_DRAFT' | 'PRODUCT_PUBLISHED' | 'ARTICLE_DRAFT' | 'ARTICLE_PUBLISHED' | string;
  siteId: string;
  siteName: string;
  targetId: string;
  targetTitle: string;
}

export interface BatchMediaUploadItem {
  index: number;
  originalName: string;
  success: boolean;
  asset?: MediaAssetResponse | null;
  errorMessage?: string | null;
}

export interface BatchMediaUploadResponse {
  total: number;
  successCount: number;
  failedCount: number;
  items: BatchMediaUploadItem[];
}

export interface SaveArticleDraftRequest {
  title: string;
  summary?: string;
  categoryName?: string;
  tags?: string[];
  coverImageAssetId?: string | null;
  bodyContent?: string;
  bodyMediaAssetIds?: string[];
  requestKey?: string;
  expectedVersion?: number;
}

export interface ArticleSummaryResponse {
  id: string;
  siteId: string;
  slug: string;
  title: string;
  summary: string;
  categoryName: string;
  tags: string[];
  coverImageAssetId: string | null;
  coverImageContentPath: string | null;
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  version: number;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface ArticleDetailResponse {
  id: string;
  siteId: string;
  siteName: string;
  testDomain: string;
  slug: string;
  title: string;
  summary: string;
  categoryName: string;
  tags: string[];
  coverImageAssetId: string | null;
  coverImageContentPath: string | null;
  bodyContent: string;
  bodyMediaAssetIds: string[];
  publishStatus: 'DRAFT' | 'PUBLISHED';
  publishedVersionNo: number;
  version: number;
  newlyCreated: boolean;
  lastPublishedTime: string | null;
  updateTime: string;
}

export interface PublishArticleResponse {
  articleId: string;
  siteId: string;
  slug: string;
  testDomain: string;
  publicPath: string;
  publishedVersionNo: number;
  publishedTime: string;
}

export interface PublicArticleSummaryItem {
  id: string;
  slug: string;
  title: string;
  summary: string;
  categoryName: string;
  tags: string[];
  coverImageUrl: string | null;
  publishedVersionNo: number;
  lastPublishedTime: string | null;
}

export interface PublicArticleListResponse {
  siteId: string;
  siteName: string;
  host: string;
  defaultLanguage: string;
  timezone: string;
  themeConfigJson: string;
  siteBrandJson?: string | null;
  navPages: PublicNavItem[];
  page: number;
  pageSize: number;
  total: number;
  activeCategory: string;
  activeTag: string;
  categories: ProductCategoryResponse[];
  availableTags: string[];
  articles: PublicArticleSummaryItem[];
}

export interface PublicArticleDetailResponse {
  siteId: string;
  siteName: string;
  host: string;
  defaultLanguage: string;
  timezone: string;
  themeConfigJson: string;
  siteBrandJson?: string | null;
  navPages: PublicNavItem[];
  articleId: string;
  slug: string;
  title: string;
  summary: string;
  categoryName: string;
  tags: string[];
  coverImageUrl: string | null;
  bodyContent: string;
  bodyImageUrls: string[];
  publishedVersionNo: number;
  lastPublishedTime: string | null;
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

const VALID_ASPECT_RATIOS: BlockAspectRatio[] = ['auto', '16/9', '4/3', '1/1', '3/4'];

function parseDeviceStyle(raw: unknown): DeviceBlockStyle | undefined {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return undefined;
  const obj = raw as Record<string, unknown>;
  const out: DeviceBlockStyle = {};
  if (typeof obj.fontSize === 'number' && Number.isFinite(obj.fontSize)) {
    out.fontSize = Math.max(12, Math.min(84, Math.round(obj.fontSize)));
  }
  if (typeof obj.paddingY === 'number' && Number.isFinite(obj.paddingY)) {
    out.paddingY = Math.max(0, Math.min(180, Math.round(obj.paddingY)));
  }
  if (typeof obj.columns === 'number' && Number.isFinite(obj.columns)) {
    out.columns = Math.max(1, Math.min(4, Math.round(obj.columns)));
  }
  if (typeof obj.aspectRatio === 'string' && VALID_ASPECT_RATIOS.includes(obj.aspectRatio as BlockAspectRatio)) {
    out.aspectRatio = obj.aspectRatio as BlockAspectRatio;
  }
  if (typeof obj.hidden === 'boolean') {
    out.hidden = obj.hidden;
  }
  return Object.keys(out).length > 0 ? out : undefined;
}

function parseResponsiveStyles(raw: unknown): ResponsiveBlockStyles | undefined {
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return undefined;
  const obj = raw as Record<string, unknown>;
  const desktop = parseDeviceStyle(obj.desktop);
  const tablet = parseDeviceStyle(obj.tablet);
  const mobile = parseDeviceStyle(obj.mobile);
  if (!desktop && !tablet && !mobile) return undefined;
  const styles: ResponsiveBlockStyles = {};
  if (desktop) styles.desktop = desktop;
  if (tablet) styles.tablet = tablet;
  if (mobile) styles.mobile = mobile;
  return styles;
}

export function parseBlocksJson(rawJson: string | null | undefined): PageBlock[] {
  if (!rawJson) return [];
  try {
    const parsed = JSON.parse(rawJson);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .filter((item): item is PageBlock => Boolean(item && typeof item === 'object' && typeof item.id === 'string' && typeof item.type === 'string'))
      .map((item) => {
        const styles = parseResponsiveStyles(item.styles);
        const block: PageBlock = {
          id: item.id,
          type: item.type,
          props: item.props && typeof item.props === 'object' && !Array.isArray(item.props) ? (item.props as Record<string, unknown>) : {},
        };
        if (styles) {
          block.styles = styles;
        }
        return block;
      });
  } catch {
    return [];
  }
}

/**
 * 去除输入文本中的脚本标签与危险内联事件，保证画布与展示站均不会执行自定义脚本（#23）。
 */
export function sanitizeBlockText(raw: unknown): string {
  if (typeof raw !== 'string') return '';
  return raw
    .replace(/<script\b[^>]*>[\s\S]*?<\/script>/gi, '')
    .replace(/<\/?(script|iframe|object|embed|style)\b[^>]*>/gi, '')
    .replace(/\bon[a-z]{2,}\s*=/gi, '');
}

/**
 * 获取区块在指定设备上的解析后样式（各端独立，互不覆盖，#25）。
 */
export function resolveBlockDeviceStyle(block: PageBlock, device: EditorDevice): ResolvedBlockStyle {
  const isHero = block.type === 'hero-banner';
  const isGrid = block.type === 'product-grid' || block.type === 'product-catalog';

  const defaults: Record<EditorDevice, ResolvedBlockStyle> = {
    desktop: {
      fontSize: isHero ? 44 : 28,
      paddingY: isHero ? 80 : 56,
      columns: isGrid ? 3 : 1,
      aspectRatio: isGrid ? '4/3' : 'auto',
      hidden: false,
    },
    tablet: {
      fontSize: isHero ? 36 : 24,
      paddingY: isHero ? 60 : 44,
      columns: isGrid ? 2 : 1,
      aspectRatio: isGrid ? '4/3' : 'auto',
      hidden: false,
    },
    mobile: {
      fontSize: isHero ? 28 : 20,
      paddingY: isHero ? 44 : 32,
      columns: 1,
      aspectRatio: isGrid ? '4/3' : 'auto',
      hidden: false,
    },
  };

  const base = defaults[device];
  const override = block.styles?.[device];
  return {
    fontSize: override?.fontSize ?? base.fontSize,
    paddingY: override?.paddingY ?? base.paddingY,
    columns: override?.columns ?? base.columns,
    aspectRatio: override?.aspectRatio ?? base.aspectRatio,
    hidden: override?.hidden ?? base.hidden,
  };
}

/**
 * 为展示站生成严格校验后的三端响应式样式表（画布与展示站共享同一解析规则，#23、#25）。
 */
export function buildResponsiveBlockCss(blocks: PageBlock[]): string {
  const desktopRules: string[] = [];
  const tabletRules: string[] = [];
  const mobileRules: string[] = [];

  for (const block of blocks) {
    const safeId = block.id.replace(/[^a-zA-Z0-9_-]/g, '');
    if (!safeId) continue;
    const sel = `[data-block-id="${safeId}"]`;
    const d = resolveBlockDeviceStyle(block, 'desktop');
    const t = resolveBlockDeviceStyle(block, 'tablet');
    const m = resolveBlockDeviceStyle(block, 'mobile');

    desktopRules.push(
      `${sel}{display:${d.hidden ? 'none' : 'block'};padding-top:${d.paddingY}px;padding-bottom:${d.paddingY}px;}`,
      `${sel} [data-block-heading]{font-size:${d.fontSize}px;}`,
      `${sel} [data-block-grid]{grid-template-columns:repeat(${d.columns},minmax(0,1fr));}`,
      `${sel} [data-block-media]{aspect-ratio:${d.aspectRatio};}`
    );
    tabletRules.push(
      `${sel}{display:${t.hidden ? 'none' : 'block'};padding-top:${t.paddingY}px;padding-bottom:${t.paddingY}px;}`,
      `${sel} [data-block-heading]{font-size:${t.fontSize}px;}`,
      `${sel} [data-block-grid]{grid-template-columns:repeat(${t.columns},minmax(0,1fr));}`,
      `${sel} [data-block-media]{aspect-ratio:${t.aspectRatio};}`
    );
    mobileRules.push(
      `${sel}{display:${m.hidden ? 'none' : 'block'};padding-top:${m.paddingY}px;padding-bottom:${m.paddingY}px;}`,
      `${sel} [data-block-heading]{font-size:${m.fontSize}px;}`,
      `${sel} [data-block-grid]{grid-template-columns:repeat(${m.columns},minmax(0,1fr));}`,
      `${sel} [data-block-media]{aspect-ratio:${m.aspectRatio};}`
    );
  }

  return [
    desktopRules.join('\n'),
    `@media (max-width: 1024px) {\n${tabletRules.join('\n')}\n}`,
    `@media (max-width: 767px) {\n${mobileRules.join('\n')}\n}`,
  ].join('\n');
}

/**
 * 创建可插入画布的标准区块模板（#23、#24）。
 */
export function createDefaultBlock(type: string): PageBlock {
  const suffix = Math.random().toString(36).slice(2, 8);
  switch (type) {
    case 'hero-banner':
      return {
        id: `hero-${suffix}`,
        type: 'hero-banner',
        props: {
          headline: 'Precision Industrial Solutions for Global Buyers',
          subheadline: 'Factory-direct OEM/ODM manufacturing with ISO-certified quality control and fast global lead times.',
          ctaText: 'Request a Quote',
          ctaHref: '/contact',
        },
      };
    case 'product-grid':
      return {
        id: `products-${suffix}`,
        type: 'product-grid',
        props: {
          title: 'Featured Products',
          limit: 6,
        },
      };
    case 'brand-story':
      return {
        id: `story-${suffix}`,
        type: 'brand-story',
        props: {
          title: 'Why Partner With Our Factory',
          summary: 'Over 15 years of export manufacturing experience serving B2B distributors across Europe, North America, and APAC.',
        },
      };
    case 'contact-cta':
      return {
        id: `cta-${suffix}`,
        type: 'contact-cta',
        props: {
          title: 'Need Custom Specifications or Bulk Pricing?',
          buttonText: 'Contact Sales Team',
          buttonHref: '/contact',
        },
      };
    case 'inquiry-form':
      return {
        id: `inquiry-${suffix}`,
        type: 'inquiry-form',
        props: {
          title: 'Send an Inquiry',
          submitText: 'Submit Inquiry',
        },
      };
    default:
      return {
        id: `block-${suffix}`,
        type,
        props: {
          title: 'New Section',
          summary: 'Add section content here.',
        },
      };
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

// ============================================================
// Issues #51–#59: AI 共享积分、模型渠道、AI 编排与五步建站
// ============================================================

export interface AdjustWorkspaceCreditsRequest {
  changeType: 'ADMIN_RECHARGE' | 'ADMIN_ADJUST';
  deltaCredits: number;
  requestKey: string;
  remark: string;
}

export interface CreditLedgerPageItem {
  id: string;
  changeType: string;
  deltaCredits: number;
  balanceBefore: number;
  balanceAfter: number;
  idempotencyKey: string;
  operatorType: string;
  operatorId: string;
  siteId: string | null;
  taskId: string | null;
  remark: string;
  newlyCreated: boolean;
  createTime: string;
}

export interface CreditLedgerPageResponse {
  workspaceId: string;
  aiCreditBalance: number;
  aiCreditReserved: number;
  page: number;
  pageSize: number;
  total: number;
  items: CreditLedgerPageItem[];
}

export interface AiModelChannelResponse {
  id: string;
  sceneCode: string;
  name: string;
  provider: string;
  modelName: string;
  endpointUrl: string;
  hasApiKey: boolean;
  apiKeyMasked: string;
  timeoutSeconds: number;
  costPerCallUsd: number;
  creditsPerCall: number;
  enabled: boolean;
  updateTime: string;
}

export interface SaveAiModelChannelRequest {
  name: string;
  provider: string;
  modelName: string;
  endpointUrl?: string;
  apiKeySecret?: string;
  timeoutSeconds: number;
  costPerCallUsd: number;
  creditsPerCall: number;
  enabled: boolean;
}

export interface AiModelCallLogItem {
  id: string;
  traceId: string;
  taskId: string | null;
  channelId: string | null;
  sceneCode: string;
  workspaceId: string | null;
  siteId: string | null;
  provider: string;
  modelName: string;
  requestSummary: string;
  responseSummary: string;
  status: 'SUCCESS' | 'FAILED' | 'TIMEOUT';
  durationMs: number;
  actualCostUsd: number;
  chargedCredits: number;
  errorType: string;
  errorMessage: string;
  createTime: string;
}

export interface AiModelCallLogResponse {
  items: AiModelCallLogItem[];
  totalCalls: number;
  failedCalls: number;
  totalActualCostUsd: number;
  totalChargedCredits: number;
}

export interface AiTaskResponse {
  id: string;
  workspaceId: string;
  siteId: string | null;
  pageId: string | null;
  blockId: string | null;
  baseDraftVersion: number | null;
  taskType: 'BLOCK_EDIT' | 'PAGE_OPTIMIZE' | 'SITE_VISUAL' | 'HOME_GENERATE' | 'SITE_GENERATE' | 'IMAGE_GEN';
  requestKey: string;
  status: 'RUNNING' | 'WAITING_REVIEW' | 'APPLIED' | 'DISCARDED' | 'FAILED' | 'TIMED_OUT' | 'SKIPPED';
  reservedCredits: number;
  settledCredits: number;
  releasedCredits: number;
  promptText: string;
  proposalJson: string | null;
  errorMessage: string;
  newlyCreated: boolean;
  workspaceCreditBalance: number;
  workspaceCreditReserved: number;
  timeoutAt: string | null;
  completedAt: string | null;
  createTime: string;
  updateTime: string;
}

export interface StockAssetItem {
  id: string;
  title: string;
  category: string;
  sourceTag: 'LICENSED_STOCK';
  licenseNote: string;
  previewUrl: string;
}

export interface AiMediaCatalogResponse {
  priorityOrder: string[];
  customerMediaCount: number;
  stockAssets: StockAssetItem[];
  creditsPerImage: number;
  aiUsageNotice: string;
}

// ============================================================
// Issues #60–#62: 站点多语言切换、发布增量翻译与人工校订重试
// ============================================================

export interface SiteLanguageItem {
  langCode: string;
  langName: string;
  default?: boolean;
  isDefault?: boolean;
}

export interface SiteLanguageConfigResponse {
  siteId: string;
  defaultLanguage: string;
  maxLanguagesPerSite: number;
  enabledLanguages: SiteLanguageItem[];
  supportedCatalog: SiteLanguageItem[];
}

export interface PageTranslationItem {
  id: string;
  langCode: string;
  sourceVersionNo: number;
  pendingSourceVersionNo: number | null;
  translatedTitle: string;
  translatedBlocksJson: string | null;
  status: string;
  manuallyEdited: boolean;
  needsManualReview: boolean;
  lastErrorMessage: string;
  updateTime: string;
}

export interface PageTranslationTaskItem {
  id: string;
  sourceVersionNo: number;
  requestKey: string;
  taskMode: string;
  status: string;
  wordCount: number;
  targetLangCount: number;
  succeededLanguages: string[];
  failedLanguages: string[];
  reservedCredits: number;
  settledCredits: number;
  releasedCredits: number;
  errorMessage: string;
  newlyCreated: boolean;
  sourcePublished: boolean;
  createTime: string;
}

export interface PageTranslationOverviewResponse {
  pageId: string;
  publishedVersionNo: number;
  estimatedWordCount: number;
  creditsPerLanguage: number;
  totalEstimatedCredits: number;
  availableCredits: number;
  targetLanguages: string[];
  translations: PageTranslationItem[];
  recentTasks: PageTranslationTaskItem[];
}

