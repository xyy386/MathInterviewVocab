package com.xingyiyao.mathinterviewvocab.core

import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.serialization.Serializable

/** 单个词条的间隔复习排期；due 为 ISO-8601 时刻。 */
@Serializable
data class SrsState(
    val reps: Int,
    val intervalDays: Int,
    val easePermille: Int,
    val lapses: Int,
    val due: String,
)

/**
 * SM-2 间隔复习（选择题只有对／错两级评分）。规则与三端共享夹具见 docs/RULES-CONTRACT.md，
 * 全部使用整数运算，保证 macOS、Windows、Android 结果逐位一致。
 */
object SpacedRepetition {
    const val INITIAL_EASE = 2500
    const val MIN_EASE = 1300
    const val EASE_PENALTY = 200
    const val MASTERED_INTERVAL = 21
    const val MAX_INTERVAL = 36500
    private const val DAY_SECONDS = 86_400L

    fun instant(value: String): Instant = OffsetDateTime.parse(value).toInstant()

    fun addDays(value: String, days: Int): String = addDays(instant(value), days)

    fun addDays(value: Instant, days: Int): String = value.plusSeconds(days * DAY_SECONDS).toString()

    fun isDue(state: SrsState, at: Instant): Boolean = !instant(state.due).isAfter(at)

    fun isMastered(state: SrsState?): Boolean = state != null && state.intervalDays >= MASTERED_INTERVAL

    /** 旧版“已掌握”词条或手动标记已掌握时使用的排期。 */
    fun seededMastery(from: Instant): SrsState =
        SrsState(3, MASTERED_INTERVAL, INITIAL_EASE, 0, addDays(from, MASTERED_INTERVAL))

    /** 返回作答后的排期；未到期的答对原样返回。 */
    fun schedule(state: SrsState?, correct: Boolean, answeredAt: String): SrsState {
        val at = instant(answeredAt)
        if (!correct) {
            val ease = maxOf(MIN_EASE, (state?.easePermille ?: INITIAL_EASE) - EASE_PENALTY)
            return SrsState(0, 1, ease, (state?.lapses ?: 0) + 1, addDays(at, 1))
        }
        if (state != null && !isDue(state, at)) return state
        val reps = (state?.reps ?: 0) + 1
        val ease = state?.easePermille ?: INITIAL_EASE
        val interval = when (reps) {
            1 -> 1
            2 -> 6
            else -> minOf(MAX_INTERVAL.toLong(), ((state?.intervalDays ?: 1).toLong() * ease + 500) / 1000).toInt()
        }
        return SrsState(reps, interval, ease, state?.lapses ?: 0, addDays(at, interval))
    }

    fun validate(state: SrsState): SrsState {
        require(state.reps >= 0 && state.lapses >= 0) { "无效复习排期数值。" }
        require(state.intervalDays in 1..MAX_INTERVAL) { "无效复习间隔。" }
        require(state.easePermille in MIN_EASE..10_000) { "无效复习难度系数。" }
        require(runCatching { instant(state.due) }.isSuccess) { "无效复习到期时间。" }
        return state
    }
}
