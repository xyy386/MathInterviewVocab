import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdirSync, mkdtempSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
// @ts-expect-error 打包脚本是无类型的 .mjs
import { pruneLocales, KEPT_LOCALES } from '../scripts/prune-locales.mjs';

function bundleWith(files: string[]) {
    const bundle = mkdtempSync(path.join(tmpdir(), 'vocab-locales-'));
    mkdirSync(path.join(bundle, 'locales'));
    for (const file of files) writeFileSync(path.join(bundle, 'locales', file), 'pak');
    return bundle;
}

test('只保留 zh-CN 与 en-US 语言包', async () => {
    const bundle = bundleWith(['am.pak', 'en-GB.pak', 'en-US.pak', 'ja.pak', 'zh-CN.pak', 'zh-TW.pak']);
    try {
        const result = await pruneLocales(bundle);
        assert.deepEqual(result, { kept: ['en-US.pak', 'zh-CN.pak'], removed: 4 });
        assert.deepEqual(readdirSync(path.join(bundle, 'locales')).sort(), [...KEPT_LOCALES].sort());
    } finally { rmSync(bundle, { recursive: true, force: true }); }
});

test('缺少必需语言包时拒绝打包且不删除任何文件', async () => {
    const bundle = bundleWith(['en-US.pak', 'ja.pak']);
    try {
        await assert.rejects(pruneLocales(bundle), /zh-CN\.pak/);
        assert.deepEqual(readdirSync(path.join(bundle, 'locales')).sort(), ['en-US.pak', 'ja.pak']);
    } finally { rmSync(bundle, { recursive: true, force: true }); }
});
