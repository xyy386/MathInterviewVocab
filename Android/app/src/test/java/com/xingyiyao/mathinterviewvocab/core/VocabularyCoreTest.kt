package com.xingyiyao.mathinterviewvocab.core

import org.junit.Assert.*
import org.junit.Test

class VocabularyCoreTest {
    private val terms = canonicalTerms()

    @Test fun canonicalCorpusKeepsStableIDsAndSubjectOrder() {
        assertEquals(326, terms.size)
        assertEquals(130, terms.count { it.important })
        assertEquals((1..326).toList(), terms.map { it.id })
        val subjects = VocabularyCore.subjects(terms)
        assertEquals(VocabularyCore.subjectOrder, subjects.map { it.id })
        assertEquals(listOf(11, 163, 110, 27, 15), subjects.map { it.count })
        assertTrue(terms.all { it.speechText.isNotBlank() && it.pronunciation.americanIPA.isNotBlank() && it.pronunciation.britishIPA.isNotBlank() })
    }

    @Test fun searchIsCaseInsensitiveAndIncludesDefinitionsNotIPA() {
        val values = listOf(term(1, english = "Unbounded Function").copy(definition = "研究极限", pronunciation = Pronunciation("ONLYIPA", "other")))
        assertEquals(values, VocabularyCore.filterTerms(values, TermFilters(query = " \u00a0UNBOUNDED\uFEFF"), ProgressData()))
        assertEquals(values, VocabularyCore.filterTerms(values, TermFilters(query = "极限"), ProgressData()))
        assertTrue(VocabularyCore.filterTerms(values, TermFilters(query = "ONLYIPA"), ProgressData()).isEmpty())
    }

    @Test fun filtersIntersectRatherThanUnion() {
        val progress = ProgressData(favoriteIDs = setOf(2, 4), wrongIDs = setOf(2, 3))
        val values = listOf(term(1), term(2), term(3), term(4, "algebra"))
        val filters = TermFilters(subjectID = "analysis", importantOnly = true, favoritesOnly = true, mistakesOnly = true)
        assertEquals(listOf(2), VocabularyCore.filterTerms(values, filters, progress).map { it.id })
    }

    @Test fun allFiveScopesAndMasteryExclusionUseActualPool() {
        val progress = ProgressData(favoriteIDs = setOf(1, 2), wrongIDs = setOf(2, 3), masteredIDs = setOf(2))
        val values = listOf(term(1), term(2), term(3, "algebra"), term(4, "algebra"))
        val expected = mapOf("important" to listOf(4), "all" to listOf(1, 3, 4), "subject" to listOf(1),
            "mistakes" to listOf(3), "favorites" to listOf(1))
        for ((scope, ids) in expected) {
            val preferences = QuizPreferences(scope = scope, includeMastered = false)
            assertEquals(ids, VocabularyCore.makePool(values, preferences, progress).map { it.id })
        }
        assertEquals(4, VocabularyCore.makePool(values, QuizPreferences(scope = "all"), progress).size)
    }

    @Test fun questionLengthsClampToAvailableAndAllHasNoHardcodedLimit() {
        assertEquals(10, VocabularyCore.resolveQuestionCount("ten", 100))
        assertEquals(20, VocabularyCore.resolveQuestionCount("twenty", 100))
        assertEquals(50, VocabularyCore.resolveQuestionCount("fifty", 100))
        assertEquals(301, VocabularyCore.resolveQuestionCount("all", 301))
        assertEquals(3, VocabularyCore.resolveQuestionCount("fifty", 3))
        assertEquals(0, VocabularyCore.resolveQuestionCount("all", 0))
        assertEquals(0, VocabularyCore.resolveQuestionCount("ten", -1))
        assertThrows(IllegalArgumentException::class.java) { VocabularyCore.resolveQuestionCount("326", 326) }
    }

    @Test fun allQuestionsAreDeterministicAndHaveFourDifferentLabelsAndIDs() {
        val questions = VocabularyCore.makeQuestions(terms, terms, 326, "mixed", 123)
        assertEquals(questions, VocabularyCore.makeQuestions(terms, terms, 326, "mixed", 123))
        assertNotEquals(questions, VocabularyCore.makeQuestions(terms, terms, 326, "mixed", 124))
        assertEquals(326, questions.size)
        assertEquals(326, questions.map { it.term.id }.toSet().size)
        assertEquals(setOf("zhToEn", "enToZh"), questions.map { it.direction }.toSet())
        questions.forEach { question ->
            assertEquals(question.term.id, question.correctOptionID)
            assertEquals(4, question.options.map { it.id }.toSet().size)
            assertEquals(4, question.options.map { if (question.direction == "zhToEn") it.english.lowercase() else it.chinese }.toSet().size)
            assertTrue(question.options.contains(question.term))
        }
    }

    @Test fun narrowQuestionPoolStillUsesFullCorpusForDistractors() {
        val question = VocabularyCore.makeQuestions(listOf(terms.first()), terms, 10, "enToZh", 7).single()
        assertEquals(4, question.options.size)
        assertTrue(question.options.all { it.subjectID == "subjects" })
        assertEquals("enToZh", question.direction)
    }

    @Test fun seededQuestionsMatchExistingWindowsAlgorithmAndRandomCallOrder() {
        val questions = VocabularyCore.makeQuestions(terms, terms, 3, "mixed", 123)
        assertEquals(listOf("52-zhToEn-0", "118-enToZh-1", "153-zhToEn-2"), questions.map { it.id })
        assertEquals(listOf(listOf(57, 52, 73, 103), listOf(118, 137, 98, 85), listOf(90, 153, 165, 16)),
            questions.map { question -> question.options.map { it.id } })
    }

    @Test fun tinyCorpusDoesNotInventOptionsAndDuplicateIDsAreDeduplicated() {
        val small = listOf(term(1), term(2), term(3))
        assertTrue(VocabularyCore.makeQuestions(small, small, 10, "mixed", 0).isEmpty())
        val values = small + term(4)
        val questions = VocabularyCore.makeQuestions(values + values, values + values, 10, "zhToEn", 0)
        assertEquals(4, questions.size)
        assertTrue(questions.all { it.options.map { option -> option.id }.toSet().size == 4 })
    }

    @Test fun twoCorrectAnswersClearMistakeAndSameSessionStreakDoesNotMasterWithoutChangingFavorites() {
        var progress = ProgressData(favoriteIDs = setOf(1))
        progress = VocabularyCore.recordAnswer(progress, attempt(1, correct = false))
        assertEquals(setOf(1), progress.wrongIDs)
        progress = VocabularyCore.recordAnswer(progress, attempt(2))
        assertTrue(1 in progress.wrongIDs)
        progress = VocabularyCore.recordAnswer(progress, attempt(3))
        assertTrue(progress.wrongIDs.isEmpty())
        assertTrue(progress.masteredIDs.isEmpty())
        progress = VocabularyCore.recordAnswer(progress, attempt(4))
        // 已掌握改由间隔复习决定（复习间隔 ≥ 21 天），同一时刻连对不会掌握。
        assertTrue(progress.masteredIDs.isEmpty())
        assertEquals(setOf(1), progress.favoriteIDs)
        progress = VocabularyCore.recordAnswer(progress, attempt(5, correct = false))
        assertTrue(progress.masteredIDs.isEmpty())
        assertEquals(setOf(1), progress.wrongIDs)
        assertEquals(0, progress.correctStreak["1"])
    }

    @Test fun retryingSameAttemptIsIdempotentIncludingUUIDCase() {
        val first = attempt(1).copy(id = "abcdefab-cdef-4abc-8def-abcdefabcdef")
        val progress = VocabularyCore.recordAnswer(ProgressData(), first)
        assertSame(progress, VocabularyCore.recordAnswer(progress, first.copy(id = first.id.uppercase())))
        val saturated = VocabularyCore.recordAnswer(ProgressData(correctStreak = mapOf("1" to Int.MAX_VALUE)), attempt(2))
        assertEquals(Int.MAX_VALUE, saturated.correctStreak["1"])
    }

    @Test fun favoritesRemainIndependentFromMistakesAndMastery() {
        val progress = ProgressData(wrongIDs = setOf(1), masteredIDs = setOf(2))
        val favorite = VocabularyCore.toggleFavorite(progress, 1)
        assertEquals(setOf(1), favorite.favoriteIDs)
        assertEquals(progress.wrongIDs, favorite.wrongIDs)
        assertEquals(progress.masteredIDs, favorite.masteredIDs)
        assertEquals(progress, VocabularyCore.toggleFavorite(favorite, 1))
    }

    @Test fun summarySeparatesUniqueStudiedTermsFromAnswerCount() {
        val progress = ProgressData(attempts = listOf(attempt(1), attempt(2), attempt(3, 2, false)),
            masteredIDs = setOf(1), wrongIDs = setOf(2))
        val summary = VocabularyCore.summarizeProgress(listOf(term(1), term(2)), progress)
        assertEquals(2, summary.attemptedCount)
        assertEquals(3, summary.totalAttemptCount)
        assertEquals(67, summary.accuracyPercentage)
        assertEquals(0.5, summary.overallMastery, 0.0)
        assertEquals(listOf(2), summary.wrongTerms.map { it.id })
        assertEquals(0, VocabularyCore.summarizeProgress(emptyList(), ProgressData()).accuracyPercentage)
        assertEquals(0.0, VocabularyCore.summarizeProgress(emptyList(), ProgressData()).overallMastery, 0.0)
    }

    @Test fun selectionRetainsSingleAndMultipleWordsAndInternalPunctuation() {
        mapOf("unbounded" to "unbounded", "  unbounded function " to "unbounded function",
            "（well-defined），" to "well-defined", "‘Euler’s formula.’" to "Euler’s formula",
            "...αβ 变量..." to "αβ 变量", "\u00a0１½\uFEFF" to "１½").forEach { (input, expected) ->
            assertEquals(expected, VocabularyCore.sanitizeSelection(input))
        }
        listOf("", " \t\n", "—…！？", "\u00a0\uFEFF", "😀 + =").forEach {
            assertNull(VocabularyCore.sanitizeSelection(it))
        }
    }

    @Test fun selectionUsesUTF16BoundsWithoutSplittingSurrogatePairs() {
        val value = "😀 unbounded function"
        assertEquals("unbounded", VocabularyCore.selectedText(value, 3, 12))
        assertEquals("𐐀x", VocabularyCore.selectedText("𐐀x", 0, 3))
        assertNull(VocabularyCore.selectedText("𐐀x", 1, 3))
        assertNull(VocabularyCore.selectedText(value, -1, 5))
        assertNull(VocabularyCore.selectedText(value, 5, 4))
        assertNull(VocabularyCore.selectedText(value, 0, 100))
        assertNull(VocabularyCore.sanitizeSelection("x\uD800"))
    }

    @Test fun audioNormalizationMatchesBundledManifestWithoutLowercasing() {
        assertEquals("Euler's well-defined Function", VocabularyCore.normalizeAudioText("\uFEFF Ｅｕｌｅｒ’s\u00a0well‑defined \n Function  "))
        assertEquals("a-b-c-d-e-f-g", VocabularyCore.normalizeAudioText("a‐b‑c‒d–e—f−g"))
        assertEquals("", VocabularyCore.normalizeAudioText("\u00a0\n\uFEFF"))
    }

    @Test fun mathDisplayMatchesDesktopNotation() {
        assertEquals("AᵀA⁻¹ λ² + ξ³ ≤ ∞", VocabularyCore.displayMathNotation("`\\(A^\\mathsf{T}A^{-1} \\lambda^2 + \\xi^3 \\le \\infty\\)`"))
        assertEquals("𝓕 ∫ f d x ∈ Ω", VocabularyCore.displayMathNotation("\\mathcal F \\int f \\mathrm{d} x \\in \\Omega"))
        assertFalse(VocabularyCore.displayMathNotation(terms.joinToString { it.definition }).contains('\\'))
    }

    @Test fun extractWordsSplitsAndDeduplicatesSpeechTokens() {
        assertEquals(
            listOf("Lebesgue", "dominated", "convergence", "theorem"),
            VocabularyCore.extractWords("Lebesgue dominated convergence theorem"),
        )
        assertEquals(
            listOf("Green’s", "theorem", "formula"),
            VocabularyCore.extractWords("Green’s theorem, Green’s formula"),
        )
        assertTrue(terms.all { VocabularyCore.extractWords(it.speechText).isNotEmpty() })
    }

    @Test fun toggleMasteredAndToggleWrongMaintainMutualConsistencyAndStreaks() {
        var progress = ProgressData(wrongIDs = setOf(5), correctStreak = mapOf("5" to 1))
        val now = java.time.Instant.parse("2026-12-10T00:00:00Z")
        progress = VocabularyCore.toggleMastered(progress, 5, now)
        assertEquals(setOf(5), progress.masteredIDs)
        assertTrue(progress.wrongIDs.isEmpty())
        assertEquals(3, progress.correctStreak["5"])
        assertEquals(SrsState(3, 21, 2500, 0, "2026-12-31T00:00:00Z"), progress.srs["5"])

        progress = VocabularyCore.toggleWrong(progress, 5, now)
        assertEquals(setOf(5), progress.wrongIDs)
        assertTrue(progress.masteredIDs.isEmpty())
        assertEquals(0, progress.correctStreak["5"])
        assertEquals(SrsState(0, 1, 2300, 1, "2026-12-11T00:00:00Z"), progress.srs["5"])

        progress = VocabularyCore.toggleWrong(progress, 5)
        assertTrue(progress.wrongIDs.isEmpty())

        progress = VocabularyCore.toggleMastered(progress, 5, now)
        progress = VocabularyCore.toggleMastered(progress, 5, now)
        assertTrue(5 !in progress.masteredIDs)
        assertTrue("5" !in progress.srs)
    }

    @Test fun relatedTermsSelectsSameSubjectConceptualNeighbors() {
        val target = terms.first { it.subjectID == "analysis" && it.english.contains("convergence", ignoreCase = true) }
        val related = VocabularyCore.relatedTerms(target, terms, limit = 4)
        assertEquals(4, related.size)
        assertTrue(related.none { it.id == target.id })
        assertTrue(related.all { it.subjectID == target.subjectID })
    }

    @Test fun displayIpaKeepsMidWordStressJoinedWithoutBlockingWordBreaks() {
        assertEquals(
            "/sɪɡ\u2060ˈnɪfɪkəns ˈlɛvəl ˈælfə/",
            VocabularyCore.displayIpa("sɪɡˈnɪfɪkəns ˈlɛvəl ˈælfə", withSlashes = true),
        )
        assertEquals(
            "/\u2060ˈaɪdʒən\u2060ˌvaljuː/",
            VocabularyCore.displayIpa("/ˈaɪdʒənˌvaljuː/", withSlashes = true),
        )
        assertEquals("", VocabularyCore.displayIpa("   ", withSlashes = true))
    }

    @Test fun attemptedOnlyAndMasteredOnlyFiltersMatchSummaryAndIntersectCleanly() {
        val values = listOf(
            term(1, subject = "analysis"),
            term(2, subject = "analysis"),
            term(3, subject = "algebra"),
            term(4, subject = "algebra"),
        )
        val emptyProgress = ProgressData()
        assertTrue(VocabularyCore.filterTerms(values, TermFilters(attemptedOnly = true), emptyProgress).isEmpty())
        assertTrue(VocabularyCore.filterTerms(values, TermFilters(masteredOnly = true), emptyProgress).isEmpty())

        val progress = ProgressData(
            attempts = listOf(attempt(1, termID = 1), attempt(2, termID = 1), attempt(3, termID = 3, correct = false)),
            masteredIDs = setOf(1, 2),
        )
        val summary = VocabularyCore.summarizeProgress(values, progress)
        val attemptedFiltered = VocabularyCore.filterTerms(values, TermFilters(attemptedOnly = true), progress)
        val masteredFiltered = VocabularyCore.filterTerms(values, TermFilters(masteredOnly = true), progress)

        assertEquals(listOf(1, 3), attemptedFiltered.map { it.id })
        assertEquals(summary.attemptedCount, attemptedFiltered.size)
        assertEquals(listOf(1, 2), masteredFiltered.map { it.id })
        assertEquals(summary.masteredCount, masteredFiltered.size)

        // 与科目、关键词及多条件交集生效
        assertEquals(
            listOf(3),
            VocabularyCore.filterTerms(values, TermFilters(subjectID = "algebra", attemptedOnly = true), progress).map { it.id },
        )
        assertEquals(
            listOf(1),
            VocabularyCore.filterTerms(values, TermFilters(attemptedOnly = true, masteredOnly = true), progress).map { it.id },
        )
        assertEquals(
            listOf(2),
            VocabularyCore.filterTerms(values, TermFilters(query = "2", masteredOnly = true), progress).map { it.id },
        )
    }

    @Test fun learningStatusCoversFourDisjointStatesAndIntersectsWithAttributeFilters() {
        // term 1: 已掌握 (masteredIDs)
        // term 2: 待复习错题 (wrongIDs + attempts)
        // term 3: 学习巩固中 (attempts 但未掌握、非错题)
        // term 4: 学习巩固中 (仅连对记录 correctStreak=1)
        // term 5: 尚未检测
        val values = listOf(
            term(1, subject = "analysis"),
            term(2, subject = "analysis"),
            term(3, subject = "algebra"),
            term(4, subject = "algebra"),
            term(5, subject = "probability"),
        )
        val progress = ProgressData(
            attempts = listOf(
                attempt(1, termID = 1),
                attempt(2, termID = 2, correct = false),
                attempt(3, termID = 3),
            ),
            favoriteIDs = setOf(2, 4),
            correctStreak = mapOf("1" to 3, "3" to 1, "4" to 1),
            wrongIDs = setOf(2),
            masteredIDs = setOf(1),
        )
        val mastered = VocabularyCore.filterTerms(values, TermFilters(learningStatus = "mastered"), progress).map { it.id }
        val mistakes = VocabularyCore.filterTerms(values, TermFilters(learningStatus = "mistakes"), progress).map { it.id }
        val learning = VocabularyCore.filterTerms(values, TermFilters(learningStatus = "learning"), progress).map { it.id }
        val unseen = VocabularyCore.filterTerms(values, TermFilters(learningStatus = "unseen"), progress).map { it.id }
        val attempted = VocabularyCore.filterTerms(values, TermFilters(learningStatus = "attempted"), progress).map { it.id }

        assertEquals(listOf(1), mastered)
        assertEquals(listOf(2), mistakes)
        assertEquals(listOf(3, 4), learning)
        assertEquals(listOf(5), unseen)
        assertEquals(listOf(1, 2, 3), attempted)

        // 四态互斥且覆盖全部词库
        val union = mastered + mistakes + learning + unseen
        assertEquals(values.map { it.id }.toSet(), union.toSet())
        assertEquals(values.size, union.size)

        // 与属性筛选及科目筛选自由组合
        assertEquals(
            listOf(4),
            VocabularyCore.filterTerms(
                values,
                TermFilters(learningStatus = "learning", favoritesOnly = true, importantOnly = true),
                progress,
            ).map { it.id },
        )
        assertEquals(
            listOf(3, 4),
            VocabularyCore.filterTerms(
                values,
                TermFilters(learningStatus = "learning", subjectID = "algebra"),
                progress,
            ).map { it.id },
        )
    }
}
