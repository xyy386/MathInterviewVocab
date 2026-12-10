package com.xingyiyao.mathinterviewvocab

import com.xingyiyao.mathinterviewvocab.core.ProgressData
import com.xingyiyao.mathinterviewvocab.core.QuizAttempt
import com.xingyiyao.mathinterviewvocab.core.QuizPreferences
import com.xingyiyao.mathinterviewvocab.core.QuizQuestion
import com.xingyiyao.mathinterviewvocab.core.SpeechSettings
import com.xingyiyao.mathinterviewvocab.core.SubjectSummary
import com.xingyiyao.mathinterviewvocab.core.Term
import com.xingyiyao.mathinterviewvocab.core.TermFilters
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore
import kotlinx.serialization.Serializable

@Serializable
data class SavedQuestion(
    val id: String,
    val termID: Int,
    val direction: String,
    val optionIDs: List<Int>,
    val correctOptionID: Int,
)

@Serializable
data class SavedQuiz(
    val stage: String = "active",
    val mode: String = "choice",
    val questions: List<SavedQuestion> = emptyList(),
    val index: Int = 0,
    val selectedOptionID: Int? = null,
    val pendingAttempt: QuizAttempt? = null,
    val answerSaved: Boolean = false,
    val attemptIDs: List<String> = emptyList(),
)

@Serializable
data class SavedScreen(
    val tab: String = "glossary",
    val showSettings: Boolean = false,
    val darkTheme: Boolean = false,
    val maskMode: String = "none",
    val quizPracticeMode: String = "choice",
    val subjectOrder: List<String> = emptyList(),
    val query: String = "",
    val subjectID: String? = null,
    val importantOnly: Boolean = false,
    val favoritesOnly: Boolean = false,
    val mistakesOnly: Boolean = false,
    val selectedTermID: Int? = null,
    val lastViewedTermID: Int? = null,
    val quiz: SavedQuiz? = null,
    val pendingQuizPreferences: QuizPreferences? = null,
    val attemptedOnly: Boolean = false,
    val masteredOnly: Boolean = false,
    val learningStatus: String? = null,
    val detailReturnTab: String? = null,
)

data class UndoBanner(
    val id: String,
    val termID: Int,
    val kind: String,
    val message: String,
)

data class AppUiState(
    val loading: Boolean = true,
    val loadError: String? = null,
    val operationError: String? = null,
    /** 导出／导入学习记录后的结果提示。 */
    val transferMessage: String? = null,
    val undoBanner: UndoBanner? = null,
    val busy: Boolean = false,
    val terms: List<Term> = emptyList(),
    val progress: ProgressData = ProgressData(),
    val settings: SpeechSettings = SpeechSettings(),
    val screen: SavedScreen = SavedScreen(),
) {
    val orderedSubjects: List<SubjectSummary>
        get() {
            val base = VocabularyCore.subjects(terms)
            if (screen.subjectOrder.isEmpty()) return base
            val byId = base.associateBy { it.id }
            val ordered = screen.subjectOrder.mapNotNull { byId[it] }
            val remaining = base.filter { it.id !in screen.subjectOrder }
            return ordered + remaining
        }
    val filters: TermFilters
        get() = TermFilters(
            screen.query, screen.subjectID, screen.importantOnly,
            screen.favoritesOnly, screen.mistakesOnly,
            screen.attemptedOnly, screen.masteredOnly,
            screen.learningStatus,
        )
    val filteredTerms: List<Term>
        get() {
            val raw = VocabularyCore.filterTerms(terms, filters, progress)
            if (screen.subjectOrder.isEmpty()) return raw
            val rank = orderedSubjects.mapIndexed { index, s -> s.id to index }.toMap()
            return raw.sortedWith(compareBy({ rank[it.subjectID] ?: Int.MAX_VALUE }, { it.id }))
        }
    val selectedTerm: Term?
        get() = terms.find { it.id == screen.selectedTermID }
    val selectedTermIndex: Int
        get() = screen.selectedTermID?.let { id -> filteredTerms.indexOfFirst { it.id == id } } ?: -1
    val previousTerm: Term?
        get() = if (selectedTermIndex > 0) filteredTerms.getOrNull(selectedTermIndex - 1) else null
    val nextTerm: Term?
        get() = if (selectedTermIndex >= 0) filteredTerms.getOrNull(selectedTermIndex + 1) else null
    val currentQuestion: QuizQuestion?
        get() {
            val quiz = screen.quiz ?: return null
            val saved = quiz.questions.getOrNull(quiz.index) ?: return null
            val term = terms.find { it.id == saved.termID } ?: return null
            val options = saved.optionIDs.mapNotNull { id -> terms.find { it.id == id } }
            if (options.size != 4) return null
            return QuizQuestion(saved.id, term, saved.direction, options, saved.correctOptionID)
        }
}
