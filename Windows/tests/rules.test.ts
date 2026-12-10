import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
    decodeProgress, defaultPreferences, defaultProgress, filterTerms, makePool, makeQuestions, mergeProgress, recordAttempt, resolveQuestionCount,
    type ProgressData, type QuizDirection, type QuizLength, type QuizScope, type SrsState, type Term,
} from '../src/shared/core';

// 三端共享规则夹具：同一份输入与期望在 macOS、Windows、Android 三端分别运行，见 docs/RULES-CONTRACT.md。
interface FixtureTerm { id: number; subjectID: string; chinese: string; english: string; definition: string; important: boolean }
interface Fixture {
    terms: FixtureTerm[];
    mastery: { name: string; steps: { termID: number; correct: boolean; expect?: { streak: number; wrong: boolean; mastered: boolean } }[] }[];
    srs: { name: string; steps: { termID: number; correct: boolean; at: string;
        expect?: SrsState & { streak?: number; wrong?: boolean; mastered?: boolean } }[] }[];
    srsMigration: { name: string; now: string; progress: unknown; expect: { masteredIDs: number[]; srs: Record<string, SrsState> } }[];
    duePool: { name: string; now: string; masteredIDs: number[]; includeMastered: boolean; srs: Record<string, SrsState>; expectOrderedIDs: number[] }[];
    merge: { name: string; local: unknown; imported: unknown; expect: { attemptIDs: string[]; addedAttempts: number; favoriteIDs: number[];
        correctStreak: Record<string, number>; wrongIDs: number[]; masteredIDs: number[]; srs: Record<string, SrsState>; quizPreferencesScope: QuizScope } }[];
    filter: { name: string; filters: { query?: string; subjectID?: string; importantOnly?: boolean; favoritesOnly?: boolean; mistakesOnly?: boolean }; expectIDs: number[] }[];
    filterProgress: { favoriteIDs: number[]; wrongIDs: number[]; masteredIDs: number[] };
    pool: { name: string; preferences: { scope: QuizScope; selectedSubjectID: string; includeMastered: boolean }; expectIDs: number[] }[];
    questionCount: { length: QuizLength; available: number; expect: number }[];
    quiz: { name: string; poolIDs: number[] | 'all'; distractorIDs: number[] | 'all'; count: number; direction: QuizDirection;
        expect: { count: number; directions?: string[]; sameSubjectOptions?: boolean; distinctLabels?: boolean } }[];
    quizGolden: { name: string; platforms?: string[]; corpus: 'canonical'; seed: number; count: number; direction: QuizDirection;
        expectQuestionIDs: string[]; expectOptionIDs: number[][] }[];
}

const fixture = JSON.parse(readFileSync(new URL('../../Tests/Fixtures/rule-cases.json', import.meta.url), 'utf8')) as Fixture;
const canonical = JSON.parse(readFileSync(new URL('../../Resources/terms.json', import.meta.url), 'utf8')) as Term[];
const terms: Term[] = fixture.terms.map(t => ({ ...t, subjectName: t.subjectID, subjectNameEn: t.subjectID,
    speechText: t.english, pronunciation: { americanIPA: '', britishIPA: '' } }));
const byID = (ids: number[] | 'all') => ids === 'all' ? terms : ids.map(id => terms.find(t => t.id === id)!);
const sorted = (ids: number[]) => [...ids].sort((a, b) => a - b);
const progressWith = (state: Fixture['filterProgress']): ProgressData => ({ ...defaultProgress(), ...state });
const onThisPlatform = (platforms?: string[]) => !platforms || platforms.includes('windows');

for (const item of fixture.mastery) {
    test(`rules/mastery: ${item.name}`, () => {
        let progress = defaultProgress();
        item.steps.forEach((step, index) => {
            progress = recordAttempt(progress, {
                id: `00000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`, termID: step.termID, direction: 'zhToEn',
                selectedOptionID: step.correct ? step.termID : step.termID + 100, correctOptionID: step.termID,
                answeredAt: '2026-12-09T00:00:00Z',
            });
            if (!step.expect) return;
            assert.equal(progress.correctStreak[step.termID] ?? 0, step.expect.streak, `step ${index} streak`);
            assert.equal(progress.wrongIDs.includes(step.termID), step.expect.wrong, `step ${index} wrong`);
            assert.equal(progress.masteredIDs.includes(step.termID), step.expect.mastered, `step ${index} mastered`);
        });
    });
}
// 排期比较按时刻，不比较字符串（各端 ISO-8601 输出的小数秒写法不同）。
const normalizeSrs = (srs: Record<string, SrsState>) => Object.fromEntries(Object.entries(srs)
    .map(([id, s]) => [id, { ...s, due: Date.parse(s.due) }]).sort(([a], [b]) => Number(a) - Number(b)));
for (const item of fixture.srs) {
    test(`rules/srs: ${item.name}`, () => {
        let progress = defaultProgress();
        item.steps.forEach((step, index) => {
            progress = recordAttempt(progress, {
                id: `00000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`, termID: step.termID, direction: 'zhToEn',
                selectedOptionID: step.correct ? step.termID : step.termID + 100, correctOptionID: step.termID, answeredAt: step.at,
            });
            const e = step.expect;
            if (!e) return;
            const s = progress.srs[step.termID];
            assert.deepEqual({ reps: s.reps, intervalDays: s.intervalDays, easePermille: s.easePermille, lapses: s.lapses, due: Date.parse(s.due) },
                { reps: e.reps, intervalDays: e.intervalDays, easePermille: e.easePermille, lapses: e.lapses, due: Date.parse(e.due) }, `step ${index} schedule`);
            if (e.streak !== undefined) assert.equal(progress.correctStreak[step.termID] ?? 0, e.streak, `step ${index} streak`);
            if (e.wrong !== undefined) assert.equal(progress.wrongIDs.includes(step.termID), e.wrong, `step ${index} wrong`);
            if (e.mastered !== undefined) assert.equal(progress.masteredIDs.includes(step.termID), e.mastered, `step ${index} mastered`);
        });
    });
}
for (const item of fixture.srsMigration) {
    test(`rules/srsMigration: ${item.name}`, () => {
        const progress = decodeProgress(item.progress, new Date(item.now));
        assert.deepEqual(sorted(progress.masteredIDs), item.expect.masteredIDs);
        assert.deepEqual(normalizeSrs(progress.srs), normalizeSrs(item.expect.srs));
    });
}
for (const item of fixture.duePool) {
    test(`rules/duePool: ${item.name}`, () => {
        const progress: ProgressData = { ...defaultProgress(), masteredIDs: item.masteredIDs, srs: item.srs };
        const preferences = { ...defaultPreferences(), scope: 'due' as const, includeMastered: item.includeMastered };
        assert.deepEqual(makePool(terms, preferences, progress, new Date(item.now)).map(t => t.id), item.expectOrderedIDs);
    });
}
for (const item of fixture.merge) {
    test(`rules/merge: ${item.name}`, () => {
        const { progress, addedAttempts } = mergeProgress(decodeProgress(item.local), decodeProgress(item.imported));
        assert.deepEqual(progress.attempts.map(a => a.id), item.expect.attemptIDs);
        assert.equal(addedAttempts, item.expect.addedAttempts);
        assert.deepEqual(progress.favoriteIDs, item.expect.favoriteIDs);
        assert.deepEqual(progress.correctStreak, item.expect.correctStreak);
        assert.deepEqual(sorted(progress.wrongIDs), item.expect.wrongIDs);
        assert.deepEqual(sorted(progress.masteredIDs), item.expect.masteredIDs);
        assert.deepEqual(normalizeSrs(progress.srs), normalizeSrs(item.expect.srs));
        assert.equal(progress.quizPreferences.scope, item.expect.quizPreferencesScope);
    });
}
for (const item of fixture.filter) {
    test(`rules/filter: ${item.name}`, () => {
        const f = item.filters;
        const result = filterTerms(terms, { query: f.query ?? '', subjectID: f.subjectID ?? null, importantOnly: f.importantOnly ?? false,
            favoritesOnly: f.favoritesOnly ?? false, mistakesOnly: f.mistakesOnly ?? false }, progressWith(fixture.filterProgress));
        assert.deepEqual(sorted(result.map(t => t.id)), item.expectIDs);
    });
}
for (const item of fixture.pool) {
    test(`rules/pool: ${item.name}`, () => {
        const preferences = { ...defaultPreferences(), ...item.preferences };
        assert.deepEqual(sorted(makePool(terms, preferences, progressWith(fixture.filterProgress)).map(t => t.id)), item.expectIDs);
    });
}
test('rules/questionCount', () => {
    for (const item of fixture.questionCount) assert.equal(resolveQuestionCount(item.length, item.available), item.expect, JSON.stringify(item));
});
for (const item of fixture.quiz) {
    test(`rules/quiz: ${item.name}`, () => {
        // 随机出题只校验不变量；重复多次以覆盖不同随机序列。
        for (let seed = 1; seed <= 40; seed++) {
            const questions = makeQuestions(byID(item.poolIDs), byID(item.distractorIDs), item.count, item.direction, seed);
            assert.equal(questions.length, item.expect.count, `seed ${seed} count`);
            assert.equal(new Set(questions.map(q => q.term.id)).size, questions.length, 'each term asked once');
            for (const q of questions) {
                assert.equal(q.correctOptionID, q.term.id);
                assert.equal(q.options.length, 4);
                assert.equal(new Set(q.options.map(o => o.id)).size, 4);
                assert.ok(q.options.some(o => o.id === q.term.id));
                if (item.expect.directions) assert.ok(item.expect.directions.includes(q.direction), q.direction);
                if (item.expect.sameSubjectOptions) assert.ok(q.options.every(o => o.subjectID === q.term.subjectID));
                if (item.expect.distinctLabels) {
                    const label = (t: Term) => (q.direction === 'zhToEn' ? t.english : t.chinese).trim().toLowerCase();
                    assert.equal(new Set(q.options.map(label)).size, 4, `seed ${seed} labels`);
                }
            }
        }
    });
}
for (const item of fixture.quizGolden) {
    test(`rules/quizGolden: ${item.name}`, { skip: !onThisPlatform(item.platforms) }, () => {
        const questions = makeQuestions(canonical, canonical, item.count, item.direction, item.seed);
        assert.deepEqual(questions.map(q => q.id), item.expectQuestionIDs);
        assert.deepEqual(questions.map(q => q.options.map(o => o.id)), item.expectOptionIDs);
    });
}
