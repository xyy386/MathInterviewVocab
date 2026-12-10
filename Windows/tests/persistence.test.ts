import test from 'node:test';
import assert from 'node:assert/strict';
import { mkdirSync, mkdtempSync, writeFileSync, readFileSync, readdirSync, renameSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { randomUUID } from 'node:crypto';
import { LocalRepository } from '../src/main/persistence';

function withRepository(run: (directory: string) => void): void {
    const directory = mkdtempSync(path.join(tmpdir(), 'math-vocab-storage-'));
    try { run(directory); } finally { rmSync(directory, { recursive: true }); }
}
const ids = new Set(Array.from({ length: 326 }, (_, i) => i + 1));
test('favorites, settings and completed answers survive process reload', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    repository.favorite(104);
    repository.setSettings({ accent: 'en-GB', speed: 0.75 });
    repository.answer({ id: randomUUID(), termID: 104, correctOptionID: 104, selectedOptionID: 1, direction: 'enToZh', answeredAt: '2026-10-28T02:00:00Z' });
    const reloaded = new LocalRepository(directory, ids);
    assert.deepEqual(reloaded.progress.favoriteIDs, [104]); assert.deepEqual(reloaded.progress.wrongIDs, [104]);
    assert.equal(reloaded.progress.attempts.length, 1); assert.deepEqual(reloaded.settings, { accent: 'en-GB', speed: 0.75 });
}));
test('one attempt UUID cannot be saved twice', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    const attempt = { id: randomUUID(), termID: 104, correctOptionID: 104, selectedOptionID: 104, direction: 'zhToEn', answeredAt: '2026-10-28T02:00:00Z' };
    repository.answer(attempt); repository.answer(attempt); assert.equal(repository.progress.attempts.length, 1);
}));
test('corrupt progress is not silently overwritten and reset preserves backup', () => withRepository(directory => {
    const original = '{broken JSON';
    writeFileSync(path.join(directory, 'progress.json'), original);
    const repository = new LocalRepository(directory, ids);
    assert.ok(repository.error); assert.throws(() => repository.favorite(104));
    assert.equal(readFileSync(path.join(directory, 'progress.json'), 'utf8'), original);
    repository.reset();
    const backup = readdirSync(directory).find(name => name.startsWith('progress.json.backup-'))!;
    assert.equal(readFileSync(path.join(directory, backup), 'utf8'), original);
    assert.equal(new LocalRepository(directory, ids).progress.attempts.length, 0);
}));
test('reset clears records but preserves quiz and voice preferences', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    repository.preferences({ direction: 'enToZh', scope: 'favorites', questionLength: 'all', selectedSubjectID: 'statistics', includeMastered: false });
    repository.setSettings({ accent: 'en-GB', speed: 1.25 }); repository.favorite(104); repository.reset();
    assert.deepEqual(repository.progress.favoriteIDs, []); assert.equal(repository.progress.quizPreferences.scope, 'favorites');
    assert.equal(repository.settings.accent, 'en-GB'); assert.equal(repository.settings.speed, 1.25);
}));
test('unknown term IDs and malicious settings are rejected', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    assert.throws(() => repository.favorite(327)); assert.throws(() => repository.setSettings({ accent: "'; rm -rf /", speed: 1 }));
}));
test('recovering voice settings cannot hide corrupt progress protection', () => withRepository(directory => {
    writeFileSync(path.join(directory, 'progress.json'), '{broken progress');
    writeFileSync(path.join(directory, 'settings.json'), '{broken settings');
    const repository = new LocalRepository(directory, ids);
    repository.setSettings({ accent: 'en-US', speed: 1 });
    assert.match(repository.error!, /学习记录无法读取/);
    assert.doesNotMatch(repository.error!, /发音设置无法读取/);
    assert.throws(() => repository.favorite(104));
    repository.reset(); assert.equal(repository.error, null);
}));

test('failed atomic writes preserve memory and expose update veto until a successful retry', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    repository.favorite(104);
    const progress = path.join(directory, 'progress.json');
    const backup = path.join(directory, 'fixture-progress-backup.json');
    renameSync(progress, backup);
    mkdirSync(progress);
    assert.throws(() => repository.favorite(1));
    assert.deepEqual(repository.progress.favoriteIDs, [104]);
    assert.match(repository.error!, /保存失败/);
    assert.equal(readdirSync(directory).filter(name => name.endsWith('.tmp')).length, 0);
    rmSync(progress, { recursive: true });
    renameSync(backup, progress);
    repository.favorite(1);
    assert.equal(repository.error, null);
    assert.deepEqual(new LocalRepository(directory, ids).progress.favoriteIDs.sort((a, b) => a - b), [1, 104]);
}));
test('export writes the current progress and import merges another device with a backup', () => withRepository(directory => {
    const deviceA = path.join(directory, 'a'), deviceB = path.join(directory, 'b');
    const a = new LocalRepository(deviceA, ids), b = new LocalRepository(deviceB, ids);
    a.favorite(5);
    a.answer({ id: randomUUID(), termID: 104, correctOptionID: 104, selectedOptionID: 1, direction: 'enToZh', answeredAt: '2026-10-28T02:00:00.123Z' });
    b.favorite(7);
    b.answer({ id: randomUUID(), termID: 200, correctOptionID: 200, selectedOptionID: 200, direction: 'zhToEn', answeredAt: '2026-10-29T02:00:00Z' });
    const exported = path.join(directory, 'export.json');
    a.exportTo(exported);
    assert.deepEqual(JSON.parse(readFileSync(exported, 'utf8')), JSON.parse(readFileSync(path.join(deviceA, 'progress.json'), 'utf8')));
    const before = readFileSync(path.join(deviceB, 'progress.json'), 'utf8');
    const result = b.importMerge(exported);
    assert.equal(result.addedAttempts, 1);
    assert.equal(readFileSync(result.backupPath!, 'utf8'), before);
    const reloaded = new LocalRepository(deviceB, ids);
    assert.deepEqual(reloaded.progress.favoriteIDs, [5, 7]);
    assert.deepEqual(reloaded.progress.wrongIDs, [104]);
    assert.equal(reloaded.progress.attempts.length, 2);
    assert.ok(reloaded.progress.srs['104'] && reloaded.progress.srs['200']);
    assert.equal(b.importMerge(exported).addedAttempts, 0, 're-importing the same file is idempotent');
}));
test('invalid import files are rejected without touching local progress', () => withRepository(directory => {
    const repository = new LocalRepository(directory, ids);
    repository.favorite(3);
    const before = readFileSync(path.join(directory, 'progress.json'), 'utf8');
    const bad = path.join(directory, 'bad.json');
    writeFileSync(bad, JSON.stringify({ favoriteIDs: [999] }));
    assert.throws(() => repository.importMerge(bad), /导入文件不是有效的学习记录/);
    writeFileSync(bad, '{not json');
    assert.throws(() => repository.importMerge(bad), /导入文件不是有效的学习记录/);
    assert.equal(readFileSync(path.join(directory, 'progress.json'), 'utf8'), before);
    assert.ok(!readdirSync(directory).some(name => name.includes('.backup-')));
}));
test('importing onto unreadable local progress backs it up and restores from the file', () => withRepository(directory => {
    const source = path.join(directory, 'source'), target = path.join(directory, 'target');
    const exporter = new LocalRepository(source, ids);
    exporter.favorite(9);
    exporter.exportTo(path.join(directory, 'export.json'));
    mkdirSync(target);
    writeFileSync(path.join(target, 'progress.json'), '{broken');
    const repository = new LocalRepository(target, ids);
    assert.ok(repository.error);
    repository.importMerge(path.join(directory, 'export.json'));
    assert.equal(repository.error, null);
    assert.deepEqual(new LocalRepository(target, ids).progress.favoriteIDs, [9]);
    assert.ok(readdirSync(target).some(name => name.startsWith('progress.json.backup-')));
}));
