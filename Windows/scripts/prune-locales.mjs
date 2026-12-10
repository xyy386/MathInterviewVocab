import { readdir, rm } from 'node:fs/promises';
import path from 'node:path';

// 界面只有中文；en-US 作为 Chromium 在其他系统语言下的兜底。其余约 54 个语言包（解压约 50 MB）不随包发布。
export const KEPT_LOCALES = Object.freeze(['en-US.pak', 'zh-CN.pak']);

export async function pruneLocales(bundleDirectory) {
    const directory = path.join(bundleDirectory, 'locales');
    const files = await readdir(directory);
    for (const file of KEPT_LOCALES) if (!files.includes(file)) throw new Error(`Electron 语言包缺失：${file}`);
    const removed = files.filter(file => !KEPT_LOCALES.includes(file));
    for (const file of removed) await rm(path.join(directory, file), { recursive: true });
    const remaining = (await readdir(directory)).sort();
    if (remaining.join('\n') !== [...KEPT_LOCALES].sort().join('\n')) throw new Error(`语言包清理结果异常：${remaining.join(', ')}`);
    return { kept: remaining, removed: removed.length };
}
