import type { ComponentConfig, Config, Dictionary, Fields, Viewport } from '@puckeditor/core';
import { createUsePuck } from '@puckeditor/core';
import {
  BLOCK_CATALOG,
  BLOCK_CATALOG_MAP,
  BLOCK_CATEGORY_LABELS,
  BlockAspectRatio,
  BlockCategoryKey,
  CJ_LEGACY_BLOCK_TYPE,
  DeviceBlockStyle,
  EditorDevice,
  PageBlock,
  PageSharedOverrideResponse,
  PublicArticleSummaryItem,
  PublicContactFormResponse,
  PublicProductSummaryItem,
  puckItemToCjBlock,
  resolveBlockDeviceStyle,
  ResponsiveBlockStyles,
  sanitizeBlockText,
  SiteSharedBlockResponse,
  SiteThemeConfig,
  viewportWidthToDevice,
} from '@cj/shared';
import { CjBlockView } from '@cj/shared/blocks';

export const useCjPuck = createUsePuck();

export interface CjPuckMetadata {
  siteName: string;
  theme: SiteThemeConfig;
  featuredProducts: PublicProductSummaryItem[];
  featuredArticles: PublicArticleSummaryItem[];
  contactForm: PublicContactFormResponse | null;
  sharedBlocks: SiteSharedBlockResponse[];
  sharedOverrides: PageSharedOverrideResponse[];
}

/**
 * Puck 编辑器全中文界面词典（不依赖 Puck Cloud，#23）。
 */
export const CJ_PUCK_ZH_DICTIONARY: Dictionary = {
  'header-publish': '发布页面',
  'header-undo': '撤销',
  'header-redo': '重做',
  'header-toggle-leftsidebar': '切换左侧面板',
  'header-toggle-rightsidebar': '切换右侧属性面板',
  'header-toggle-menubar': '切换菜单栏',
  'action-selectparent': '选中父级',
  'action-drag': '拖拽排序',
  'action-duplicate': '复制区块',
  'action-delete': '删除区块',
  'label-page': '页面设置',
  'label-component': '区块',
  'outline-empty': '暂无图层，请从左侧拖入区块',
  'outline-item-collapse': '折叠',
  'outline-item-expand': '展开',
  'outline-header-title': '页面图层',
  'outline-header-collapseall': '全部折叠',
  'outline-item-duplicate': '复制',
  'outline-item-delete': '删除',
  'drawer-category-collapse': '折叠 {title}',
  'drawer-category-expand': '展开 {title}',
  'drawer-category-other': '其他区块',
  'canvas-noconfig': '暂未适配区块：{type}',
  'field-readonly': '只读',
  'field-arrayitem-summary': '第 {index} 项',
  'field-arrayitem-duplicate': '复制',
  'field-arrayitem-delete': '删除',
  'viewport-zoom-in': '放大画布',
  'viewport-zoom-out': '缩小画布',
  'viewport-zoom-auto': '{zoom}%（自适应）',
  'viewport-toggle-menu': '切换视口菜单',
  'viewport-switch': '切换到{label}预览',
  'viewport-switch-default': '切换设备预览',
  'plugin-blocks': '区块库',
  'plugin-outline': '图层',
  'plugin-fields': '属性',
  'plugin-components': '区块库',
  'layout-maximize': '最大化',
  'layout-minimize': '还原',
  'loader-loading': '加载中...',
};

/**
 * CJ 三端预览视口定义：桌面 / 平板 / 手机（与分端样式自动联动，#25）。
 */
export const CJ_PUCK_VIEWPORTS: Viewport[] = [
  { width: 1280, height: 'auto', label: '桌面' },
  { width: 768, height: 'auto', label: '平板' },
  { width: 390, height: 'auto', label: '手机' },
];

const ASPECT_RATIO_OPTIONS: BlockAspectRatio[] = ['auto', '16/9', '4/3', '1/1', '3/4'];

const DEVICE_LABELS: Record<EditorDevice, string> = {
  desktop: '桌面端',
  tablet: '平板端',
  mobile: '手机端',
};

const OVERRIDE_MODE_LABELS: Record<string, string> = {
  FOLLOW: '跟随全站',
  HIDDEN: '单页隐藏',
  DETACHED: '已解除关联',
};

function ResponsiveStyleEditor({
  blockType,
  value,
  onChange,
}: {
  blockType: string;
  value: ResponsiveBlockStyles | undefined;
  onChange: (next: ResponsiveBlockStyles | undefined) => void;
}) {
  const viewportWidth = useCjPuck((s) => s.appState.ui.viewports.current.width);
  const device = viewportWidthToDevice(viewportWidth);
  const dummyBlock: PageBlock = { id: 'style-preview', type: blockType, styles: value };
  const resolved = resolveBlockDeviceStyle(dummyBlock, device);
  const hasOverrideOnDevice = Boolean(value?.[device] && Object.keys(value[device] || {}).length > 0);
  const isGrid =
    blockType === 'product-grid' ||
    blockType === 'product-catalog' ||
    blockType.startsWith('catalog-') ||
    blockType.startsWith('media-') ||
    blockType.startsWith('article-');

  function patchDevice(patch: Partial<DeviceBlockStyle>) {
    const prev = value || {};
    onChange({
      ...prev,
      [device]: {
        ...(prev[device] || {}),
        ...patch,
      },
    });
  }

  function resetCurrentDevice() {
    if (!value) return;
    const copy = { ...value };
    delete copy[device];
    onChange(Object.keys(copy).length > 0 ? copy : undefined);
  }

  return (
    <div className="rounded-lg border border-slate-200 bg-slate-50/80 p-3 space-y-3 text-xs">
      <div className="flex items-center justify-between gap-2">
        <span className="font-semibold text-slate-800">
          {DEVICE_LABELS[device]}独立样式
        </span>
        {hasOverrideOnDevice && (
          <button
            type="button"
            onClick={resetCurrentDevice}
            className="text-[11px] text-blue-600 hover:underline cursor-pointer"
          >
            恢复继承默认
          </button>
        )}
      </div>

      <label className="flex items-center justify-between rounded border border-slate-200 bg-white px-2.5 py-1.5 cursor-pointer">
        <span className="text-slate-700">仅在{DEVICE_LABELS[device]}隐藏此区块</span>
        <input
          type="checkbox"
          checked={resolved.hidden}
          onChange={(e) => patchDevice({ hidden: e.target.checked })}
          className="h-4 w-4 rounded border-slate-300 text-blue-600"
        />
      </label>

      <div>
        <div className="flex justify-between text-slate-600 mb-1">
          <span>标题字号</span>
          <span className="font-mono">{resolved.fontSize}px</span>
        </div>
        <input
          type="range"
          min={16}
          max={72}
          value={resolved.fontSize}
          onChange={(e) => patchDevice({ fontSize: Number(e.target.value) })}
          className="w-full"
        />
      </div>

      <div>
        <div className="flex justify-between text-slate-600 mb-1">
          <span>上下间距</span>
          <span className="font-mono">{resolved.paddingY}px</span>
        </div>
        <input
          type="range"
          min={0}
          max={160}
          step={4}
          value={resolved.paddingY}
          onChange={(e) => patchDevice({ paddingY: Number(e.target.value) })}
          className="w-full"
        />
      </div>

      {isGrid && (
        <>
          <div>
            <div className="text-slate-600 mb-1">每行列数</div>
            <div className="grid grid-cols-4 gap-1">
              {[1, 2, 3, 4].map((col) => (
                <button
                  key={col}
                  type="button"
                  onClick={() => patchDevice({ columns: col })}
                  className={`rounded border py-1 font-medium cursor-pointer ${
                    resolved.columns === col
                      ? 'border-blue-600 bg-blue-50 text-blue-700'
                      : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
                  }`}
                >
                  {col}列
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="text-slate-600 mb-1">卡片比例</div>
            <select
              value={resolved.aspectRatio}
              onChange={(e) => patchDevice({ aspectRatio: e.target.value as BlockAspectRatio })}
              className="w-full rounded border border-slate-300 bg-white px-2 py-1 text-xs"
            >
              {ASPECT_RATIO_OPTIONS.map((ar) => (
                <option key={ar} value={ar}>
                  {ar}
                </option>
              ))}
            </select>
          </div>
        </>
      )}
    </div>
  );
}

function PuckSharedBlockRenderer({
  blockType,
  puckProps,
  metadata,
}: {
  blockType: string;
  puckProps: Record<string, unknown>;
  metadata?: CjPuckMetadata;
}) {
  const viewportWidth = useCjPuck((s) => s.appState.ui.viewports.current.width);
  const activeDevice = viewportWidthToDevice(viewportWidth);
  const block = puckItemToCjBlock({
    type: blockType,
    props: puckProps as Record<string, unknown> & { id: string },
  });

  const theme: SiteThemeConfig = metadata?.theme || {
    primaryColor: '#1d4ed8',
    accentColor: '#0f172a',
    fontFamily: 'Inter, system-ui, sans-serif',
    surfaceColor: '#ffffff',
  };

  return (
    <CjBlockView
      block={block}
      theme={theme}
      siteName={metadata?.siteName || 'Site'}
      featuredProducts={metadata?.featuredProducts || []}
      featuredArticles={metadata?.featuredArticles || []}
      contactForm={metadata?.contactForm || null}
      mode="editor"
      activeDevice={activeDevice}
    />
  );
}

function parseSharedObj(raw?: string | null): Record<string, unknown> {
  if (!raw) return {};
  try {
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : {};
  } catch {
    return {};
  }
}

function PuckPageRoot({
  children,
  title,
  metadata,
}: {
  children?: React.ReactNode;
  title?: string;
  metadata?: CjPuckMetadata;
}) {
  const theme: SiteThemeConfig = metadata?.theme || {
    primaryColor: '#1d4ed8',
    accentColor: '#0f172a',
    fontFamily: 'Inter, system-ui, sans-serif',
    surfaceColor: '#ffffff',
  };
  const siteName = metadata?.siteName || 'Site';

  const headerOv = metadata?.sharedOverrides?.find((o) => o.slotKey === 'header');
  const footerOv = metadata?.sharedOverrides?.find((o) => o.slotKey === 'footer');
  const headerMode = headerOv?.overrideMode || 'FOLLOW';
  const footerMode = footerOv?.overrideMode || 'FOLLOW';

  const sharedHeaderBlock = metadata?.sharedBlocks?.find((b) => b.slotKey === 'header');
  const sharedFooterBlock = metadata?.sharedBlocks?.find((b) => b.slotKey === 'footer');

  const headerCfg = parseSharedObj(
    headerMode === 'DETACHED'
      ? headerOv?.detachedConfigJson
      : sharedHeaderBlock?.publishedConfigJson || sharedHeaderBlock?.draftConfigJson
  );
  const footerCfg = parseSharedObj(
    footerMode === 'DETACHED'
      ? footerOv?.detachedConfigJson
      : sharedFooterBlock?.publishedConfigJson || sharedFooterBlock?.draftConfigJson
  );

  const headerBrand =
    typeof headerCfg.brandLabel === 'string' && headerCfg.brandLabel.trim()
      ? sanitizeBlockText(headerCfg.brandLabel.trim())
      : siteName;
  const announcement =
    typeof headerCfg.announcement === 'string' && headerCfg.announcement.trim()
      ? sanitizeBlockText(headerCfg.announcement.trim())
      : '';
  const footerNote =
    typeof footerCfg.footerNote === 'string' && footerCfg.footerNote.trim()
      ? sanitizeBlockText(footerCfg.footerNote.trim())
      : `© ${siteName}`;

  return (
    <div
      style={{
        minHeight: '100%',
        fontFamily: theme.fontFamily,
        backgroundColor: theme.surfaceColor,
        color: theme.accentColor,
        margin: 0,
      }}
    >
      {/* 公共页眉预览区（明确标识 FOLLOW / HIDDEN / DETACHED，#31） */}
      {headerMode === 'HIDDEN' ? (
        <div
          style={{
            padding: '6px 16px',
            backgroundColor: '#f1f5f9',
            borderBottom: '1px dashed #cbd5e1',
            fontSize: '11px',
            color: '#64748b',
            display: 'flex',
            justifyContent: 'space-between',
          }}
        >
          <span>公共页眉：本页已隐藏（取消隐藏后自动恢复跟随全站）</span>
          <span>HIDDEN</span>
        </div>
      ) : (
        <div style={{ borderBottom: '1px solid #e2e8f0', backgroundColor: theme.surfaceColor }}>
          {announcement && (
            <div
              style={{
                padding: '6px 16px',
                textAlign: 'center',
                fontSize: '12px',
                color: '#ffffff',
                backgroundColor: theme.accentColor,
              }}
            >
              {announcement}
            </div>
          )}
          <div
            style={{
              padding: '0 24px',
              height: '48px',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'space-between',
              fontSize: '14px',
            }}
          >
            <span style={{ fontWeight: 700 }}>{headerBrand}</span>
            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '12px' }}>
              <span style={{ fontWeight: 500, color: theme.primaryColor }}>
                {sanitizeBlockText(title || '')}
              </span>
              <span
                style={{
                  borderRadius: '4px',
                  backgroundColor: '#f1f5f9',
                  padding: '2px 6px',
                  fontSize: '10px',
                  color: '#64748b',
                }}
              >
                页眉·{OVERRIDE_MODE_LABELS[headerMode] || headerMode}
              </span>
            </div>
          </div>
        </div>
      )}

      {/* Puck 主画布区块流 */}
      <div>{children}</div>

      {/* 公共页脚预览区（#31） */}
      {footerMode === 'HIDDEN' ? (
        <div
          style={{
            padding: '6px 16px',
            backgroundColor: '#f1f5f9',
            borderTop: '1px dashed #cbd5e1',
            fontSize: '11px',
            color: '#64748b',
            display: 'flex',
            justifyContent: 'space-between',
          }}
        >
          <span>公共页脚：本页已隐藏</span>
          <span>HIDDEN</span>
        </div>
      ) : (
        <div
          style={{
            padding: '16px 24px',
            backgroundColor: '#f8fafc',
            borderTop: '1px solid #e2e8f0',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            fontSize: '12px',
            color: '#64748b',
          }}
        >
          <span>{footerNote}</span>
          <span
            style={{
              borderRadius: '4px',
              backgroundColor: '#e2e8f0',
              padding: '2px 6px',
              fontSize: '10px',
              color: '#475569',
            }}
          >
            页脚·{OVERRIDE_MODE_LABELS[footerMode] || footerMode}
          </span>
        </div>
      )}
    </div>
  );
}

/**
 * 构建稳定的 CJ Puck Config（一次性注册全部 10 大类 50 款区块 + 历史未适配保真区块）。
 */
export function buildCjPuckConfig(): Config {
  const components: Record<string, ComponentConfig<any>> = {};
  const categories: Record<string, { title: string; components: string[]; defaultExpanded?: boolean }> = {};

  for (const [catKey, catLabel] of Object.entries(BLOCK_CATEGORY_LABELS) as Array<[BlockCategoryKey, string]>) {
    categories[catKey] = {
      title: catLabel,
      components: [],
      defaultExpanded: catKey === 'hero' || catKey === 'catalog',
    };
  }

  for (const item of BLOCK_CATALOG) {
    categories[item.category].components.push(item.type);

    const fields: Fields<Record<string, any>> = {};
    for (const f of item.fields) {
      fields[f.key] = {
        type: f.multiline ? 'textarea' : 'text',
        label: f.label,
      };
    }
    fields.__cjStyles = {
      type: 'custom',
      label: '三端独立样式',
      render: ({ value, onChange }) => (
        <ResponsiveStyleEditor
          blockType={item.type}
          value={value as ResponsiveBlockStyles | undefined}
          onChange={onChange}
        />
      ),
    };

    components[item.type] = {
      label: item.label,
      fields,
      defaultProps: { ...item.defaultProps },
      render: (props: Record<string, any>) => {
        const { puck, ...rest } = props;
        return (
          <PuckSharedBlockRenderer
            blockType={item.type}
            puckProps={rest}
            metadata={puck?.metadata as CjPuckMetadata | undefined}
          />
        );
      },
    };
  }

  // 历史未适配区块保真组件（绝不静默丢弃，不在组件抽屉列出）
  components[CJ_LEGACY_BLOCK_TYPE] = {
    label: '历史兼容区块（只读保真）',
    fields: {
      __cjLegacyType: {
        type: 'custom',
        label: '原始区块类型（只读保真）',
        render: ({ value }) => (
          <div className="rounded border border-amber-200 bg-amber-50 px-2.5 py-1.5 font-mono text-xs text-amber-900">
            {String(value || 'unknown')}
          </div>
        ),
      },
    },
    render: (props: Record<string, any>) => {
      const original = props.__cjOriginalBlock as PageBlock | undefined;
      return (
        <div
          style={{
            padding: '20px 24px',
            backgroundColor: '#fffbeb',
            borderTop: '1px dashed #fcd34d',
            borderBottom: '1px dashed #fcd34d',
            fontSize: '12px',
            color: '#78350f',
          }}
        >
          <div style={{ fontWeight: 600 }}>
            历史区块「{String(props.__cjLegacyType || original?.type || 'unknown')}」（原样保真，不会丢失）
          </div>
          <div style={{ marginTop: '4px', color: '#b45309', fontFamily: 'monospace' }}>
            ID: {String(props.id || original?.id || '')}
          </div>
        </div>
      );
    },
  };

  return {
    categories,
    components,
    root: {
      fields: {
        title: {
          type: 'text',
          label: '页面标题',
        },
      },
      render: ({ children, title, puck }: any) => (
        <PuckPageRoot title={title} metadata={puck?.metadata as CjPuckMetadata | undefined}>
          {children}
        </PuckPageRoot>
      ),
    },
  };
}

export const CJ_REGISTERED_BLOCK_TYPES = new Set(Object.keys(BLOCK_CATALOG_MAP));
