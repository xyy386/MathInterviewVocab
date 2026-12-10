// SM-2 间隔复习（选择题只有对／错两级评分）。规则与三端共享夹具见 docs/RULES-CONTRACT.md。
// 全部使用整数运算，保证 macOS、Windows、Android 结果逐位一致。

export interface SrsState {
    reps: number;
    intervalDays: number;
    easePermille: number;
    lapses: number;
    /** ISO-8601 时刻；到达或超过即为“待复习”。 */
    due: string;
}

export const SRS_INITIAL_EASE = 2500;
export const SRS_MIN_EASE = 1300;
export const SRS_EASE_PENALTY = 200;
export const SRS_MASTERED_INTERVAL = 21;
export const SRS_MAX_INTERVAL = 36500;
const DAY_MS = 86_400_000;

export function addDays(iso: string, days: number): string {
    return new Date(Date.parse(iso) + days * DAY_MS).toISOString();
}

export function isDue(state: SrsState, at: string | number): boolean {
    const time = typeof at === 'number' ? at : Date.parse(at);
    return Date.parse(state.due) <= time;
}

export function isMasteredSchedule(state: SrsState | undefined): boolean {
    return !!state && state.intervalDays >= SRS_MASTERED_INTERVAL;
}

/** 旧版“已掌握”词条或手动标记已掌握时使用的排期。 */
export function seededMastery(from: string): SrsState {
    return { reps: 3, intervalDays: SRS_MASTERED_INTERVAL, easePermille: SRS_INITIAL_EASE, lapses: 0, due: addDays(from, SRS_MASTERED_INTERVAL) };
}

/** 返回作答后的排期；未到期的答对原样返回。 */
export function scheduleAnswer(state: SrsState | undefined, correct: boolean, answeredAt: string): SrsState {
    if (!correct) {
        const ease = Math.max(SRS_MIN_EASE, (state?.easePermille ?? SRS_INITIAL_EASE) - SRS_EASE_PENALTY);
        return { reps: 0, intervalDays: 1, easePermille: ease, lapses: (state?.lapses ?? 0) + 1, due: addDays(answeredAt, 1) };
    }
    if (state && !isDue(state, answeredAt)) return state;
    const reps = (state?.reps ?? 0) + 1;
    const ease = state?.easePermille ?? SRS_INITIAL_EASE;
    const interval = reps === 1 ? 1 : reps === 2 ? 6
        : Math.min(SRS_MAX_INTERVAL, Math.floor(((state?.intervalDays ?? 1) * ease + 500) / 1000));
    return { reps, intervalDays: interval, easePermille: ease, lapses: state?.lapses ?? 0, due: addDays(answeredAt, interval) };
}

export function validateSrsState(input: unknown): SrsState {
    if (!input || typeof input !== 'object' || Array.isArray(input)) throw new Error('无效复习排期。');
    const value = input as Record<string, unknown>;
    const int = (v: unknown, min: number, max: number) => {
        if (typeof v !== 'number' || !Number.isSafeInteger(v) || v < min || v > max) throw new Error('无效复习排期数值。');
        return v;
    };
    if (typeof value.due !== 'string' || !/^\d{4}-\d\d-\d\dT/.test(value.due) || !Number.isFinite(Date.parse(value.due))) {
        throw new Error('无效复习到期时间。');
    }
    return {
        reps: int(value.reps, 0, Number.MAX_SAFE_INTEGER),
        intervalDays: int(value.intervalDays, 1, SRS_MAX_INTERVAL),
        easePermille: int(value.easePermille, SRS_MIN_EASE, 10_000),
        lapses: int(value.lapses, 0, Number.MAX_SAFE_INTEGER),
        due: value.due,
    };
}
