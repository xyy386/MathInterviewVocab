package com.xingyiyao.mathinterviewvocab

import androidx.lifecycle.SavedStateHandle
import com.xingyiyao.mathinterviewvocab.core.ProgressData
import com.xingyiyao.mathinterviewvocab.core.Term
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 界面状态（[SavedScreen]）在 SavedStateHandle 中的编码、恢复与校验。
 * 不依赖 ViewModel，便于单独测试；恢复时会修正非法取值并迁移旧版布尔筛选字段。
 */
internal object ScreenPersistence {
    const val SAVED_STATE_KEY = "screen"
    private const val MAX_ENCODED_LENGTH = 250_000

    fun encode(json: Json, screen: SavedScreen): String = json.encodeToString(screen)

    fun restore(json: Json, encoded: String?, fresh: () -> SavedScreen): SavedScreen {
        if (encoded == null) return fresh()
        if (encoded.length > MAX_ENCODED_LENGTH) return SavedScreen()
        val screen = runCatching { json.decodeFromString<SavedScreen>(encoded) }.getOrDefault(SavedScreen())
        val migratedStatus = screen.learningStatus?.takeIf { it in VocabularyCore.learningStatuses }
            ?: when {
                screen.mistakesOnly -> "mistakes"
                screen.attemptedOnly -> "attempted"
                screen.masteredOnly -> "mastered"
                else -> null
            }
        return screen.copy(
            tab = screen.tab.takeIf { it in setOf("glossary", "quiz", "progress") } ?: "glossary",
            maskMode = screen.maskMode.takeIf { it in setOf("none", "hideEn", "hideZh") } ?: "none",
            quizPracticeMode = screen.quizPracticeMode.takeIf { it in setOf("choice", "flashcard") } ?: "choice",
            learningStatus = migratedStatus,
            mistakesOnly = false,
            attemptedOnly = false,
            masteredOnly = false,
            detailReturnTab = screen.detailReturnTab?.takeIf { it in setOf("quiz", "progress") },
        )
    }

    fun restoreSavedAnswer(screen: SavedScreen, progress: ProgressData, terms: List<Term>): SavedScreen {
        val quiz = screen.quiz ?: return screen
        val ids = terms.map(Term::id).toSet()
        val valid = quiz.questions.isNotEmpty() && quiz.index in quiz.questions.indices &&
            quiz.stage in setOf("active", "summary") && quiz.questions.all {
                it.termID in ids && it.correctOptionID == it.termID && it.optionIDs.size == 4 &&
                    it.optionIDs.toSet().size == 4 && it.optionIDs.all(ids::contains) && it.termID in it.optionIDs &&
                    it.direction in setOf("zhToEn", "enToZh")
            }
        if (!valid) return screen.copy(quiz = null)
        val saved = quiz.pendingAttempt?.let { pending -> progress.attempts.any { it.id == pending.id } } == true
        val restored = quiz.copy(
            mode = quiz.mode.takeIf { it in setOf("choice", "flashcard") } ?: "choice",
            answerSaved = saved,
            attemptIDs = (quiz.attemptIDs + if (saved) listOf(quiz.pendingAttempt.id) else emptyList()).distinct(),
        )
        return screen.copy(quiz = restored)
    }
}
