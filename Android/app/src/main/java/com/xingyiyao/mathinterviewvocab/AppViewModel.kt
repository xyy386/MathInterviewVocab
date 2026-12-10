package com.xingyiyao.mathinterviewvocab

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.xingyiyao.mathinterviewvocab.core.ProgressData
import com.xingyiyao.mathinterviewvocab.core.QuizAttempt
import com.xingyiyao.mathinterviewvocab.core.QuizPreferences
import com.xingyiyao.mathinterviewvocab.core.SpeechSettings
import com.xingyiyao.mathinterviewvocab.core.Term
import com.xingyiyao.mathinterviewvocab.core.TermFilters
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore
import com.xingyiyao.mathinterviewvocab.data.ProgressRepository
import com.xingyiyao.mathinterviewvocab.data.TermLibrary
import com.xingyiyao.mathinterviewvocab.data.UiPreferencesStore
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class AppViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val services = (application as MathVocabApplication).services
    private val uiPreferences = UiPreferencesStore(application)
    val speechState = services.speech.state
    val updateState = services.updater.state
    val updater get() = services.updater
    val canRecoverData get() = repository != null
    private var repository: ProgressRepository? = null
    private var progressCollector: Job? = null
    private var settingsCollector: Job? = null
    private var errorCollector: Job? = null
    private var undoDismissJob: Job? = null
    private var loading = false
    private val mutableState = MutableStateFlow(
        AppUiState(screen = restoreScreen(savedStateHandle.get<String>(ScreenPersistence.SAVED_STATE_KEY))),
    )
    val state: StateFlow<AppUiState> = mutableState.asStateFlow()

    init { load() }

    fun load() {
        if (loading) return
        loading = true
        mutableState.value = mutableState.value.copy(loading = true, loadError = null)
        viewModelScope.launch {
            try {
                val terms = withContext(Dispatchers.IO) {
                    TermLibrary.load(getApplication<Application>().assets)
                }
                val store = repository ?: ProgressRepository(
                    getApplication<Application>().filesDir, terms.map { it.id }.toSet(),
                ).also { repository = it }
                store.load()
                var screen = mutableState.value.screen
                val validIds = terms.map { it.id }.toSet()
                if (screen.selectedTermID !in validIds) {
                    screen = screen.copy(selectedTermID = null)
                }
                if (screen.lastViewedTermID !in validIds) {
                    screen = screen.copy(lastViewedTermID = null)
                }
                screen = restoreSavedAnswer(screen, store.progress.value, terms)
                mutableState.value = AppUiState(
                    loading = false, terms = terms, progress = store.progress.value,
                    settings = store.settings.value, screen = screen,
                )
                persistScreen(screen)
                progressCollector?.cancel()
                settingsCollector?.cancel()
                errorCollector?.cancel()
                progressCollector = launch {
                    store.progress.collect { progress ->
                        val current = mutableState.value.copy(progress = progress)
                        val selected = current.screen.selectedTermID
                        val lastViewed = current.screen.lastViewedTermID
                        val visibleTerms = current.filteredTerms
                        val visible = visibleTerms.any { it.id == selected }
                        val lastVisible = visibleTerms.any { it.id == lastViewed }
                        val screen = current.screen.copy(
                            selectedTermID = if (selected != null && !visible) null else selected,
                            lastViewedTermID = if (lastViewed != null && !lastVisible) null else lastViewed,
                        )
                        mutableState.value = current.copy(screen = screen)
                        if (screen != current.screen) { stopSpeech(); persistScreen(screen) }
                    }
                }
                settingsCollector = launch {
                    store.settings.collect { settings ->
                        mutableState.value = mutableState.value.copy(settings = settings)
                    }
                }
                errorCollector = launch {
                    store.error.collect { error ->
                        if (error != null) mutableState.value = mutableState.value.copy(operationError = error)
                    }
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                mutableState.value = mutableState.value.copy(
                    loading = false,
                    loadError = failure.message ?: "无法读取本地数据，请重试。原有记录未被覆盖。",
                )
            } finally { loading = false }
        }
    }

    fun recoverData(resetProgress: Boolean) {
        val store = repository ?: return
        if (loading || state.value.busy) return
        mutableState.value = mutableState.value.copy(busy = true)
        viewModelScope.launch {
            try {
                if (resetProgress) {
                    store.resetKeepingPreferences()
                    updateScreen { it.copy(quiz = null) }
                } else store.saveSettings(SpeechSettings())
                mutableState.value = mutableState.value.copy(busy = false)
                load()
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                mutableState.value = mutableState.value.copy(
                    busy = false, loadError = failure.message ?: "恢复失败，原文件仍已保留。",
                )
            }
        }
    }

    fun selectTab(tab: String) {
        if (tab !in listOf("glossary", "quiz", "progress")) return
        stopSpeech()
        updateScreen { it.copy(tab = tab, showSettings = false, detailReturnTab = null) }
    }

    fun showSettings(show: Boolean) {
        stopSpeech()
        updateScreen { it.copy(showSettings = show) }
    }

    fun toggleTheme(dark: Boolean = !state.value.screen.darkTheme) {
        uiPreferences.saveDarkTheme(dark)
        updateScreen { it.copy(darkTheme = dark) }
    }

    fun setMaskMode(mode: String) {
        if (mode !in setOf("none", "hideEn", "hideZh")) return
        updateScreen { it.copy(maskMode = mode) }
    }

    fun setQuizPracticeMode(mode: String) {
        if (mode !in setOf("choice", "flashcard")) return
        uiPreferences.saveQuizPracticeMode(mode)
        updateScreen { it.copy(quizPracticeMode = mode) }
    }

    fun moveSubject(fromIndex: Int, toIndex: Int) {
        val current = state.value.orderedSubjects.map { it.id }.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        uiPreferences.saveSubjectOrder(current)
        updateScreen { it.copy(subjectOrder = current) }
    }

    fun setQuery(query: String) = changeFilters { it.copy(query = query) }
    fun setSubject(subjectID: String?) = changeFilters { it.copy(subjectID = subjectID) }
    fun setImportantOnly(value: Boolean) = changeFilters { it.copy(importantOnly = value) }
    fun setFavoritesOnly(value: Boolean) = changeFilters { it.copy(favoritesOnly = value) }
    fun setMistakesOnly(value: Boolean) = setLearningStatus(if (value) "mistakes" else null)
    fun setAttemptedOnly(value: Boolean) = setLearningStatus(if (value) "attempted" else null)
    fun setMasteredOnly(value: Boolean) = setLearningStatus(if (value) "mastered" else null)
    fun setLearningStatus(status: String?) = changeFilters {
        it.copy(
            learningStatus = status?.takeIf { s -> s in VocabularyCore.learningStatuses },
            mistakesOnly = false,
            attemptedOnly = false,
            masteredOnly = false,
        )
    }

    fun clearFilters() = changeFilters {
        it.copy(
            subjectID = null,
            importantOnly = false,
            favoritesOnly = false,
            mistakesOnly = false,
            attemptedOnly = false,
            masteredOnly = false,
            learningStatus = null,
        )
    }

    fun selectTerm(id: Int?) {
        if (id == null) {
            closeTermDetail()
            return
        }
        if (state.value.terms.none { it.id == id }) return
        stopSpeech()
        updateScreen { current ->
            val returnTab = when {
                current.tab != "glossary" -> current.tab
                current.selectedTermID != null -> current.detailReturnTab
                else -> null
            }
            current.copy(
                tab = "glossary",
                selectedTermID = id,
                lastViewedTermID = id,
                detailReturnTab = returnTab,
                showSettings = false,
            )
        }
    }

    fun closeTermDetail() {
        stopSpeech()
        updateScreen { current ->
            val targetTab = current.detailReturnTab ?: current.tab
            current.copy(
                tab = targetTab,
                selectedTermID = null,
                detailReturnTab = null,
                showSettings = false,
            )
        }
    }

    fun selectAdjacentTerm(delta: Int) {
        val target = when {
            delta < 0 -> state.value.previousTerm
            delta > 0 -> state.value.nextTerm
            else -> null
        } ?: return
        selectTerm(target.id)
    }

    fun openFilteredGlossary(
        subjectID: String? = null,
        importantOnly: Boolean = false,
        favoritesOnly: Boolean = false,
        mistakesOnly: Boolean = false,
        attemptedOnly: Boolean = false,
        masteredOnly: Boolean = false,
        learningStatus: String? = null,
    ) {
        if (subjectID != null && subjectID !in VocabularyCore.subjectOrder) return
        val resolvedStatus = learningStatus?.takeIf { it in VocabularyCore.learningStatuses }
            ?: when {
                mistakesOnly -> "mistakes"
                attemptedOnly -> "attempted"
                masteredOnly -> "mastered"
                else -> null
            }
        stopSpeech()
        updateScreen {
            it.copy(
                tab = "glossary",
                showSettings = false,
                query = "",
                subjectID = subjectID,
                importantOnly = importantOnly,
                favoritesOnly = favoritesOnly,
                mistakesOnly = false,
                attemptedOnly = false,
                masteredOnly = false,
                learningStatus = resolvedStatus,
                selectedTermID = null,
                lastViewedTermID = null,
                detailReturnTab = null,
            )
        }
    }

    fun toggleFavorite(id: Int) = mutate { it.toggleFavorite(id) }

    fun toggleMastered(id: Int) = mutate { it.toggleMastered(id) }

    fun toggleWrong(id: Int) = mutate { it.toggleWrong(id) }

    fun dismissWrongWithUndo(term: Term) {
        if (term.id !in state.value.progress.wrongIDs) return
        mutate { store ->
            store.toggleWrong(term.id)
            showUndoBanner(
                UndoBanner(
                    id = UUID.randomUUID().toString(),
                    termID = term.id,
                    kind = "wrong",
                    message = "已将「${VocabularyCore.displayMathNotation(term.chinese)}」移出待复习错题",
                ),
            )
        }
    }

    fun dismissFavoriteWithUndo(term: Term) {
        if (term.id !in state.value.progress.favoriteIDs) return
        mutate { store ->
            store.toggleFavorite(term.id)
            showUndoBanner(
                UndoBanner(
                    id = UUID.randomUUID().toString(),
                    termID = term.id,
                    kind = "favorite",
                    message = "已将「${VocabularyCore.displayMathNotation(term.chinese)}」取消收藏",
                ),
            )
        }
    }

    fun undoLastDismiss() {
        val banner = state.value.undoBanner ?: return
        if (state.value.busy) return
        dismissUndoBanner()
        mutate { store ->
            val progress = store.progress.value
            when (banner.kind) {
                "wrong" -> if (banner.termID !in progress.wrongIDs) store.toggleWrong(banner.termID)
                "favorite" -> if (banner.termID !in progress.favoriteIDs) store.toggleFavorite(banner.termID)
            }
        }
    }

    fun dismissUndoBanner() {
        undoDismissJob?.cancel()
        undoDismissJob = null
        if (mutableState.value.undoBanner != null) {
            mutableState.value = mutableState.value.copy(undoBanner = null)
        }
    }

    private fun showUndoBanner(banner: UndoBanner) {
        undoDismissJob?.cancel()
        mutableState.value = mutableState.value.copy(undoBanner = banner)
        undoDismissJob = viewModelScope.launch {
            delay(5000L)
            if (mutableState.value.undoBanner?.id == banner.id) {
                mutableState.value = mutableState.value.copy(undoBanner = null)
            }
        }
    }

    fun saveSettings(settings: SpeechSettings) = mutate { it.saveSettings(settings) }

    fun setPreferences(preferences: QuizPreferences) = mutate { it.updatePreferences(preferences) }

    /** 把学习记录写入用户通过系统文件选择器指定的文件（SAF，无需存储权限）。 */
    fun exportProgress(uri: Uri) = mutate { store ->
        val text = store.exportProgress()
        withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                ?: throw IOException("无法写入所选文件。")
        }
        mutableState.value = mutableState.value.copy(transferMessage = "学习记录已导出。可在另一台设备的设置中选择“导入并合并”。")
    }

    fun importProgress(uri: Uri) = mutate { store ->
        val text = withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readNBytesCompat(MAX_IMPORT_BYTES + 1)
                if (bytes.size > MAX_IMPORT_BYTES) throw IOException("导入文件过大。")
                bytes.toString(Charsets.UTF_8)
            } ?: throw IOException("无法读取所选文件。")
        }
        val summary = store.importMerge(text)
        mutableState.value = mutableState.value.copy(
            transferMessage = "已合并：新增 ${summary.addedAttempts} 次作答，共 ${summary.totalAttempts} 次。合并前的记录已备份。",
        )
    }

    fun dismissTransferMessage() {
        mutableState.value = mutableState.value.copy(transferMessage = null)
    }

    fun resetProgress() = mutate { store ->
        store.resetKeepingPreferences()
        stopSpeech()
        dismissUndoBanner()
        updateScreen {
            it.copy(
                quiz = null,
                pendingQuizPreferences = null,
                favoritesOnly = false,
                mistakesOnly = false,
                attemptedOnly = false,
                masteredOnly = false,
                learningStatus = null,
                detailReturnTab = null,
            )
        }
    }

    fun startQuiz(
        preferences: QuizPreferences = state.value.progress.quizPreferences,
        replaceExisting: Boolean = false,
    ) {
        if (state.value.busy) return
        val current = state.value
        if (current.screen.quiz?.stage == "active" && !replaceExisting) {
            stopSpeech()
            updateScreen { it.copy(tab = "quiz", showSettings = false, pendingQuizPreferences = preferences) }
            return
        }
        val fullPool = VocabularyCore.makePool(current.terms, preferences, current.progress)
        val count = VocabularyCore.resolveQuestionCount(preferences.questionLength, fullPool.size)
        // 到期复习：先截取最逾期的词条，再交给出题打乱顺序。
        val pool = if (preferences.scope == "due") fullPool.take(count) else fullPool
        val questions = VocabularyCore.makeQuestions(pool, current.terms, count, preferences.direction)
        if (questions.isEmpty()) return
        val practiceMode = current.screen.quizPracticeMode
        mutate { store ->
            store.updatePreferences(preferences)
            stopSpeech()
            updateScreen { screen ->
                screen.copy(
                    tab = "quiz",
                    pendingQuizPreferences = null,
                    quiz = SavedQuiz(
                        mode = practiceMode,
                        questions = questions.map {
                            SavedQuestion(it.id, it.term.id, it.direction, it.options.map(Term::id), it.correctOptionID)
                        },
                    ),
                )
            }
        }
    }

    fun confirmQuizReplacement() {
        val preferences = state.value.screen.pendingQuizPreferences ?: return
        startQuiz(preferences, replaceExisting = true)
    }

    fun cancelQuizReplacement() = updateScreen { it.copy(pendingQuizPreferences = null) }

    fun answer(optionID: Int) {
        val current = state.value
        val quiz = current.screen.quiz ?: return
        val question = current.currentQuestion ?: return
        if (current.busy || quiz.stage != "active" || quiz.selectedOptionID != null ||
            question.options.none { it.id == optionID }) return
        // 同一个 UUID 贯穿保存、失败重试和状态恢复，不能重复计分。
        val attempt = QuizAttempt(
            UUID.randomUUID().toString(), question.term.id, question.direction,
            optionID, question.correctOptionID, Instant.now().toString(),
        )
        updateScreen { it.copy(quiz = quiz.copy(selectedOptionID = optionID, pendingAttempt = attempt)) }
        savePendingAnswer()
    }

    fun answerFlashcard(knewIt: Boolean) {
        val question = state.value.currentQuestion ?: return
        val optionID = if (knewIt) {
            question.correctOptionID
        } else {
            question.options.firstOrNull { it.id != question.correctOptionID }?.id ?: return
        }
        answer(optionID)
    }

    fun retryAnswerSave() { savePendingAnswer() }

    private fun savePendingAnswer() {
        val quiz = state.value.screen.quiz ?: return
        val attempt = quiz.pendingAttempt ?: return
        if (state.value.busy || quiz.answerSaved) return
        mutate { store ->
            if (store.progress.value.attempts.none { it.id == attempt.id }) store.recordAnswer(attempt)
            var autoAdvanced = false
            updateScreen { screen ->
                val active = screen.quiz ?: return@updateScreen screen
                val updatedAttemptIDs = (active.attemptIDs + attempt.id).distinct()
                if (active.mode == "flashcard") {
                    autoAdvanced = true
                    val nextQuiz = if (active.index + 1 >= active.questions.size) {
                        active.copy(
                            stage = "summary",
                            selectedOptionID = null,
                            pendingAttempt = null,
                            answerSaved = false,
                            attemptIDs = updatedAttemptIDs,
                        )
                    } else {
                        active.copy(
                            index = active.index + 1,
                            selectedOptionID = null,
                            pendingAttempt = null,
                            answerSaved = false,
                            attemptIDs = updatedAttemptIDs,
                        )
                    }
                    screen.copy(quiz = nextQuiz)
                } else {
                    screen.copy(quiz = active.copy(
                        answerSaved = true,
                        attemptIDs = updatedAttemptIDs,
                    ))
                }
            }
            if (autoAdvanced) stopSpeech()
        }
    }

    fun nextQuestion() {
        val quiz = state.value.screen.quiz ?: return
        if (state.value.busy || !quiz.answerSaved) return
        stopSpeech()
        updateScreen {
            it.copy(quiz = if (quiz.index + 1 >= quiz.questions.size) quiz.copy(stage = "summary")
            else quiz.copy(index = quiz.index + 1, selectedOptionID = null, pendingAttempt = null, answerSaved = false))
        }
    }

    fun finishQuiz() {
        if (state.value.busy) return
        stopSpeech()
        updateScreen { it.copy(quiz = null, pendingQuizPreferences = null) }
    }

    fun reviewMistakes() {
        val preferences = state.value.progress.quizPreferences.copy(scope = "mistakes", includeMastered = true)
        startQuiz(preferences)
    }

    fun speak(text: String, accent: String = state.value.settings.accent) {
        services.speech.speak(text, accent, state.value.settings.speed)
    }

    fun stopSpeech() { services.speech.stop() }

    fun dismissError() {
        mutableState.value = mutableState.value.copy(operationError = null)
    }

    private fun mutate(operation: suspend (ProgressRepository) -> Unit) {
        val store = repository ?: return
        if (state.value.busy || state.value.loading || state.value.loadError != null) return
        mutableState.value = mutableState.value.copy(busy = true, operationError = null, transferMessage = null)
        viewModelScope.launch {
            try { operation(store) }
            catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                mutableState.value = mutableState.value.copy(
                    operationError = failure.message ?: "本地记录保存失败，请检查磁盘空间后重试。",
                )
            } finally { mutableState.value = mutableState.value.copy(busy = false) }
        }
    }

    private fun changeFilters(transform: (SavedScreen) -> SavedScreen) {
        val screen = transform(state.value.screen)
        val filters = TermFilters(
            screen.query, screen.subjectID, screen.importantOnly, screen.favoritesOnly, screen.mistakesOnly,
            screen.attemptedOnly, screen.masteredOnly, screen.learningStatus,
        )
        val selected = screen.selectedTermID
        val lastViewed = screen.lastViewedTermID
        val visible = VocabularyCore.filterTerms(state.value.terms, filters, state.value.progress)
        updateScreen {
            screen.copy(
                selectedTermID = selected?.takeIf { id -> visible.any { it.id == id } },
                lastViewedTermID = lastViewed?.takeIf { id -> visible.any { it.id == id } },
            )
        }
        if (state.value.screen.selectedTermID != selected) stopSpeech()
    }

    private fun updateScreen(transform: (SavedScreen) -> SavedScreen) {
        val screen = transform(state.value.screen)
        mutableState.value = mutableState.value.copy(screen = screen)
        persistScreen(screen)
    }

    private fun persistScreen(screen: SavedScreen) {
        savedStateHandle[ScreenPersistence.SAVED_STATE_KEY] = ScreenPersistence.encode(json, screen)
    }

    private fun restoreScreen(encoded: String?): SavedScreen = ScreenPersistence.restore(json, encoded) {
        val prefs = uiPreferences.load()
        SavedScreen(
            darkTheme = prefs.darkTheme,
            subjectOrder = prefs.subjectOrder,
            quizPracticeMode = prefs.quizPracticeMode,
        )
    }

    private fun restoreSavedAnswer(screen: SavedScreen, progress: ProgressData, terms: List<Term>): SavedScreen =
        ScreenPersistence.restoreSavedAnswer(screen, progress, terms)

    override fun onCleared() { stopSpeech(); super.onCleared() }
}

private const val MAX_IMPORT_BYTES = 32 * 1024 * 1024

/** InputStream.readNBytes 需要 API 33；minSdk 29 下自行限长读取。 */
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val output = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (output.size() < limit) {
        val read = read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (read < 0) break
        output.write(buffer, 0, read)
    }
    return output.toByteArray()
}
