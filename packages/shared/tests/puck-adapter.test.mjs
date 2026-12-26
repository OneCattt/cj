import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {
  BLOCK_CATALOG,
  CJ_LEGACY_BLOCK_TYPE,
  cjBlocksToPuckData,
  cjBlockToPuckItem,
  puckDataToCjBlocks,
  puckItemToCjBlock,
  resolveBlockDeviceStyle,
  viewportWidthToDevice,
} from '../dist/index.js';

test('所有 50 款区块目录项均完整注册且支持无损往返转换（#34–#43）', () => {
  assert.equal(BLOCK_CATALOG.length, 50);

  const originalBlocks = BLOCK_CATALOG.map((item, idx) => ({
    id: `blk-${idx + 1}-${item.type}`,
    type: item.type,
    props: {
      ...item.defaultProps,
      productIds: idx === 0 ? ['1001', '1002'] : undefined,
      articleSlugs: idx === 1 ? ['valve-guide'] : undefined,
      formKey: idx === 2 ? 'contact' : undefined,
    },
    styles: {
      desktop: { fontSize: 40, paddingY: 80, columns: 3, aspectRatio: '4/3', hidden: false },
      tablet: { fontSize: 32, paddingY: 60, columns: 2, aspectRatio: '4/3', hidden: false },
      mobile: { fontSize: 22, paddingY: 32, columns: 1, aspectRatio: '1/1', hidden: idx % 2 === 0 },
    },
  }));

  for (const b of originalBlocks) {
    for (const k of Object.keys(b.props)) {
      if (b.props[k] === undefined) delete b.props[k];
    }
  }

  const puckData = cjBlocksToPuckData('全量 50 款回归测试页', originalBlocks);
  assert.equal(puckData.root.props.title, '全量 50 款回归测试页');
  assert.equal(puckData.content.length, 50);

  const restored = puckDataToCjBlocks(puckData);
  assert.equal(restored.title, '全量 50 款回归测试页');
  assert.equal(restored.blocks.length, 50);

  for (let i = 0; i < originalBlocks.length; i++) {
    assert.equal(restored.blocks[i].id, originalBlocks[i].id);
    assert.equal(restored.blocks[i].type, originalBlocks[i].type);
    assert.deepEqual(restored.blocks[i].styles, originalBlocks[i].styles);
    for (const [k, v] of Object.entries(originalBlocks[i].props)) {
      assert.deepEqual(restored.blocks[i].props[k], v, `block ${originalBlocks[i].type} prop ${k}`);
    }
  }
});

test('暂未适配的历史/未知区块经 Puck 往返原样保留，绝不静默丢弃（#23、#28、#29）', () => {
  const legacyBlock = {
    id: 'legacy-special-99',
    type: 'custom-legacy-3d-viewer',
    props: {
      title: 'Legacy 3D Model',
      modelAssetId: '987654321',
      nested: { autoplay: false, angle: 45 },
    },
    styles: {
      mobile: { hidden: true },
    },
  };
  const regularBlock = {
    id: 'hero-1',
    type: 'hero-banner',
    props: {
      headline: 'ISO Factory',
      subheadline: 'OEM Supply',
      ctaText: 'Contact',
      ctaHref: '/contact',
      productIds: ['555'],
    },
  };

  const puckData = cjBlocksToPuckData('历史混合页', [regularBlock, legacyBlock]);
  assert.equal(puckData.content[1].type, CJ_LEGACY_BLOCK_TYPE);
  assert.equal(puckData.content[1].props.id, 'legacy-special-99');

  puckData.content[0].props.headline = 'Updated ISO Factory';

  const restored = puckDataToCjBlocks(puckData);
  assert.equal(restored.blocks.length, 2);
  assert.equal(restored.blocks[0].id, 'hero-1');
  assert.equal(restored.blocks[0].props.headline, 'Updated ISO Factory');
  assert.deepEqual(restored.blocks[0].props.productIds, ['555']);
  assert.deepEqual(restored.blocks[1], legacyBlock);
});

test('三端视口宽度映射、分端样式隔离与重置恢复继承（#25）', () => {
  assert.equal(viewportWidthToDevice(1280), 'desktop');
  assert.equal(viewportWidthToDevice('100%'), 'desktop');
  assert.equal(viewportWidthToDevice(768), 'tablet');
  assert.equal(viewportWidthToDevice(390), 'mobile');

  const block = {
    id: 'grid-1',
    type: 'product-grid',
    props: { title: 'Valves' },
    styles: {
      mobile: { columns: 2, hidden: true },
    },
  };
  assert.equal(resolveBlockDeviceStyle(block, 'desktop').hidden, false);
  assert.equal(resolveBlockDeviceStyle(block, 'desktop').columns, 3);
  assert.equal(resolveBlockDeviceStyle(block, 'tablet').hidden, false);
  assert.equal(resolveBlockDeviceStyle(block, 'tablet').columns, 2);
  assert.equal(resolveBlockDeviceStyle(block, 'mobile').hidden, true);
  assert.equal(resolveBlockDeviceStyle(block, 'mobile').columns, 2);

  // 重置手机端样式后恢复默认继承（hidden: false, columns: 1）
  const resetBlock = { ...block, styles: undefined };
  assert.equal(resolveBlockDeviceStyle(resetBlock, 'mobile').hidden, false);
  assert.equal(resolveBlockDeviceStyle(resetBlock, 'mobile').columns, 1);
});

test('同一我的区块设计插入两次生成独立副本，改一处不影响另一处（#32）', () => {
  const copyA = cjBlockToPuckItem({
    id: 'saved-inst-a',
    type: 'hero-split',
    props: { headline: 'Original Split' },
  });
  const copyB = cjBlockToPuckItem({
    id: 'saved-inst-b',
    type: 'hero-split',
    props: { headline: 'Original Split' },
  });
  copyA.props.headline = 'Edited Instance A';

  const cjA = puckItemToCjBlock(copyA);
  const cjB = puckItemToCjBlock(copyB);
  assert.notEqual(cjA.id, cjB.id);
  assert.equal(cjA.props.headline, 'Edited Instance A');
  assert.equal(cjB.props.headline, 'Original Split');
});

test('Next.js 公开展示站不依赖 @puckeditor/core（#23）', () => {
  const websitePkgPath = path.resolve(process.cwd(), '../../apps/website/package.json');
  const pkg = JSON.parse(fs.readFileSync(websitePkgPath, 'utf-8'));
  assert.equal(pkg.dependencies?.['@puckeditor/core'], undefined);
  assert.equal(pkg.devDependencies?.['@puckeditor/core'], undefined);
});

test('V13 全部 5 套新增行业模板页面快照经 Puck 往返无损保留且无未知块（#44–#50）', () => {
  const v13Path = path.resolve(
    process.cwd(),
    '../../backend/src/main/resources/db/migration/V13__init_template_versions_and_industry_templates.sql'
  );
  const sql = fs.readFileSync(v13Path, 'utf-8');
  // 提取 5 套模板的 pages_snapshot_json 字符串字面量
  const matches = [...sql.matchAll(/'(\[\{"pageKey":[\s\S]*?\])'/g)];
  assert.equal(matches.length, 5, '应匹配 5 套行业模板的页面快照 JSON');

  for (const m of matches) {
    const rawJson = m[1].replace(/\\"/g, '"').replace(/''/g, "'");
    const pages = JSON.parse(rawJson);
    assert.ok(Array.isArray(pages) && pages.length >= 3);
    for (const page of pages) {
      const puckData = cjBlocksToPuckData(page.title, page.blocks);
      for (const item of puckData.content) {
        assert.notEqual(item.type, CJ_LEGACY_BLOCK_TYPE, `模板区块 ${item.type} 不应降级为未知块`);
      }
      const restored = puckDataToCjBlocks(puckData);
      assert.equal(restored.title, page.title);
      assert.equal(restored.blocks.length, page.blocks.length);
      for (let i = 0; i < page.blocks.length; i++) {
        assert.equal(restored.blocks[i].id, page.blocks[i].id);
        assert.equal(restored.blocks[i].type, page.blocks[i].type);
        for (const [k, v] of Object.entries(page.blocks[i].props || {})) {
          assert.deepEqual(restored.blocks[i].props[k], v);
        }
      }
    }
  }
});
