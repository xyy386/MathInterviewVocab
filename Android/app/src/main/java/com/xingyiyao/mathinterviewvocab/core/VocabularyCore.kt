package com.xingyiyao.mathinterviewvocab.core

import java.text.Normalizer
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

object VocabularyCore {
    val subjectOrder = listOf("subjects", "analysis", "algebra", "probability", "statistics")
    val learningStatuses = setOf("attempted", "mastered", "learning", "mistakes", "unseen")

    fun learningStatusFor(
        term: Term,
        progress: ProgressData,
        attemptedIDs: Set<Int> = progress.attempts.map { it.termID }.toSet(),
    ): String = when {
        term.id in progress.masteredIDs -> "mastered"
        term.id in progress.wrongIDs -> "mistakes"
        term.id in attemptedIDs || (progress.correctStreak[term.id.toString()] ?: 0) > 0 -> "learning"
        else -> "unseen"
    }

    fun subjects(terms: List<Term>): List<SubjectSummary> = subjectOrder.mapNotNull { id ->
        val matching = terms.filter { it.subjectID == id }
        matching.firstOrNull()?.let {
            SubjectSummary(id, it.subjectName, it.subjectNameEn, matching.size)
        }
    }

    fun filterTerms(terms: List<Term>, filters: TermFilters, progress: ProgressData): List<Term> {
        val query = trimWhitespace(filters.query).lowercase(Locale.ROOT)
        val mathQuery = MathTextDocument.searchText(query)
        val status = filters.learningStatus?.takeIf { it in learningStatuses }
        val needAttempts = filters.attemptedOnly || status in setOf("attempted", "learning", "unseen")
        val attemptedIDs = if (needAttempts) progress.attempts.map { it.termID }.toSet() else emptySet()
        return terms.filter { term ->
            val matchesStatus = when (status) {
                null -> true
                "attempted" -> term.id in attemptedIDs
                else -> learningStatusFor(term, progress, attemptedIDs) == status
            }
            (filters.subjectID.isNullOrEmpty() || term.subjectID == filters.subjectID) &&
                (!filters.importantOnly || term.important) &&
                (!filters.favoritesOnly || term.id in progress.favoriteIDs) &&
                (!filters.mistakesOnly || term.id in progress.wrongIDs) &&
                (!filters.attemptedOnly || term.id in attemptedIDs) &&
                (!filters.masteredOnly || term.id in progress.masteredIDs) &&
                matchesStatus &&
                (query.isEmpty() || listOf(term.chinese, term.english, term.definition).any { field ->
                    field.lowercase(Locale.ROOT).contains(query) ||
                        (mathQuery.isNotEmpty() && MathTextDocument.searchText(field).contains(mathQuery))
                })
        }
    }

    /** 有排期且已到期的词条，最逾期优先，同时刻按编号。 */
    fun dueTerms(terms: List<Term>, progress: ProgressData, now: Instant = Instant.now()): List<Term> = terms
        .mapNotNull { term -> progress.srs[term.id.toString()]?.takeIf { SpacedRepetition.isDue(it, now) }?.let { term to SpacedRepetition.instant(it.due) } }
        .sortedWith(compareBy<Pair<Term, Instant>> { it.second }.thenBy { it.first.id })
        .map { it.first }

    /** 旧文件没有排期：已掌握词条从最后作答时刻（没有则 now）起排 21 天。 */
    fun migrateLegacyMastery(attempts: List<QuizAttempt>, masteredIDs: Set<Int>, now: Instant): Map<String, SrsState> =
        masteredIDs.associate { id -> id.toString() to SpacedRepetition.seededMastery(lastAnsweredAt(attempts, id) ?: now) }

    private fun lastAnsweredAt(attempts: List<QuizAttempt>, termID: Int): Instant? =
        attempts.filter { it.termID == termID }.maxOfOrNull { SpacedRepetition.instant(it.answeredAt) }

    fun makePool(terms: List<Term>, preferences: QuizPreferences, progress: ProgressData, now: Instant = Instant.now()): List<Term> {
        VocabularyJson.validatePreferences(preferences)
        if (preferences.scope == "due") return dueTerms(terms, progress, now)
        return terms.filter { term ->
            val inScope = when (preferences.scope) {
                "all" -> true
                "important" -> term.important
                "subject" -> term.subjectID == preferences.selectedSubjectID
                "mistakes" -> term.id in progress.wrongIDs
                "favorites" -> term.id in progress.favoriteIDs
                else -> false
            }
            inScope && (preferences.includeMastered || term.id !in progress.masteredIDs)
        }
    }

    fun resolveQuestionCount(length: String, available: Int): Int {
        val requested = when (length) {
            "ten" -> 10
            "twenty" -> 20
            "fifty" -> 50
            "all" -> available
            else -> throw IllegalArgumentException("无效题目数量。")
        }
        return requested.coerceAtMost(available).coerceAtLeast(0)
    }

    fun makeQuestions(
        pool: List<Term>,
        allTerms: List<Term>,
        count: Int,
        requestedDirection: String,
        seed: Long? = null,
    ): List<QuizQuestion> {
        require(requestedDirection in setOf("mixed", "zhToEn", "enToZh")) { "无效出题方向。" }
        if (count <= 0) return emptyList()
        val random = seed?.let(::seededRandom) ?: { Random.Default.nextDouble() }
        val distractors = uniqueTerms(allTerms)
        val questions = shuffled(uniqueTerms(pool).filter { term ->
            distractors.count { it.id != term.id } >= 3
        }, random).take(count)

        return questions.mapIndexed { index, term ->
            val direction = if (requestedDirection == "mixed") {
                if (random() < 0.5) "zhToEn" else "enToZh"
            } else requestedDirection
            val candidates = shuffled(distractors.filter {
                it.id != term.id && it.subjectID == term.subjectID
            }, random) + shuffled(distractors.filter {
                it.id != term.id && it.subjectID != term.subjectID
            }, random)
            fun label(value: Term) = trimWhitespace(if (direction == "zhToEn") value.english else value.chinese)
                .lowercase(Locale.ROOT)
            val labels = mutableSetOf(label(term))
            val selected = mutableListOf<Term>()
            for (candidate in candidates) {
                if (selected.size == 3) break
                if (labels.add(label(candidate))) selected += candidate
            }
            // 极小自定义词库仍维持四个不同编号，与桌面版降级规则一致。
            for (candidate in candidates) {
                if (selected.size == 3) break
                if (selected.none { it.id == candidate.id }) selected += candidate
            }
            QuizQuestion(
                id = "${term.id}-$direction-$index",
                term = term,
                direction = direction,
                options = shuffled(listOf(term) + selected, random),
                correctOptionID = term.id,
            )
        }
    }

    fun recordAnswer(progress: ProgressData, attempt: QuizAttempt): ProgressData {
        VocabularyJson.validateAttempt(attempt)
        if (progress.attempts.any { it.id.equals(attempt.id, ignoreCase = true) }) return progress
        val correct = attempt.selectedOptionID == attempt.correctOptionID
        val previous = progress.correctStreak[attempt.termID.toString()] ?: 0
        val streak = if (correct) previous.toLong().plus(1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt() else 0
        val key = attempt.termID.toString()
        val schedule = SpacedRepetition.schedule(progress.srs[key], correct, attempt.answeredAt)
        val wrong = progress.wrongIDs.toMutableSet()
        val mastered = progress.masteredIDs.toMutableSet()
        if (!correct) wrong += attempt.termID else if (streak >= 2) wrong -= attempt.termID
        if (SpacedRepetition.isMastered(schedule)) mastered += attempt.termID else mastered -= attempt.termID
        return progress.copy(
            attempts = progress.attempts + attempt,
            correctStreak = progress.correctStreak + (key to streak),
            wrongIDs = wrong.toSet(),
            masteredIDs = mastered.toSet(),
            srs = progress.srs + (key to schedule),
        )
    }

    data class MergeResult(val progress: ProgressData, val addedAttempts: Int)

    /** 导入合并：作答取并集，每个词条跟随最后作答更晚的一方；规则见 docs/RULES-CONTRACT.md。 */
    fun mergeProgress(local: ProgressData, imported: ProgressData): MergeResult {
        val seen = local.attempts.map { it.id.lowercase(Locale.ROOT) }.toMutableSet()
        val added = imported.attempts.filter { seen.add(it.id.lowercase(Locale.ROOT)) }
        val attempts = (local.attempts + added).sortedWith(
            compareBy<QuizAttempt> { SpacedRepetition.instant(it.answeredAt) }.thenBy { it.id.lowercase(Locale.ROOT) },
        )
        fun keys(progress: ProgressData) = progress.attempts.map { it.termID } + progress.wrongIDs + progress.masteredIDs +
            progress.correctStreak.keys.map(String::toInt) + progress.srs.keys.map(String::toInt)
        val streaks = linkedMapOf<String, Int>()
        val srs = linkedMapOf<String, SrsState>()
        val wrong = mutableSetOf<Int>()
        val mastered = mutableSetOf<Int>()
        for (id in (keys(local) + keys(imported)).toSortedSet()) {
            val key = id.toString()
            val localLast = lastAnsweredAt(local.attempts, id)
            val importedLast = lastAnsweredAt(imported.attempts, id)
            if (localLast == null && importedLast == null) {
                listOfNotNull(local.correctStreak[key], imported.correctStreak[key]).maxOrNull()?.let { streaks[key] = it }
                if (id in local.wrongIDs || id in imported.wrongIDs) wrong += id
                if (id in local.masteredIDs || id in imported.masteredIDs) mastered += id
                (local.srs[key] ?: imported.srs[key])?.let { srs[key] = it }
                continue
            }
            val winner = if (importedLast != null && (localLast == null || importedLast.isAfter(localLast))) imported else local
            winner.correctStreak[key]?.let { streaks[key] = it }
            if (id in winner.wrongIDs) wrong += id
            if (id in winner.masteredIDs) mastered += id
            winner.srs[key]?.let { srs[key] = it }
        }
        return MergeResult(
            ProgressData(
                attempts = attempts,
                favoriteIDs = (local.favoriteIDs + imported.favoriteIDs).toSortedSet(),
                correctStreak = streaks.toMap(),
                wrongIDs = wrong.toSortedSet(),
                masteredIDs = mastered.toSortedSet(),
                quizPreferences = local.quizPreferences,
                srs = srs.toMap(),
            ),
            added.size,
        )
    }

    fun toggleFavorite(progress: ProgressData, id: Int): ProgressData {
        require(id > 0) { "无效词汇编号。" }
        val favorites = progress.favoriteIDs.toMutableSet()
        if (!favorites.remove(id)) favorites += id
        return progress.copy(favoriteIDs = favorites.toSet())
    }

    fun toggleMastered(progress: ProgressData, id: Int, now: Instant = Instant.now()): ProgressData {
        require(id > 0) { "无效词汇编号。" }
        val mastered = progress.masteredIDs.toMutableSet()
        val wrong = progress.wrongIDs.toMutableSet()
        val streaks = progress.correctStreak.toMutableMap()
        val srs = progress.srs.toMutableMap()
        if (!mastered.remove(id)) {
            mastered += id
            wrong -= id
            streaks[id.toString()] = maxOf(streaks[id.toString()] ?: 0, 3)
            srs[id.toString()] = SpacedRepetition.seededMastery(now)
        } else {
            streaks[id.toString()] = 0
            srs -= id.toString()
        }
        return progress.copy(
            masteredIDs = mastered.toSet(),
            wrongIDs = wrong.toSet(),
            correctStreak = streaks.toMap(),
            srs = srs.toMap(),
        )
    }

    fun toggleWrong(progress: ProgressData, id: Int, now: Instant = Instant.now()): ProgressData {
        require(id > 0) { "无效词汇编号。" }
        val wrong = progress.wrongIDs.toMutableSet()
        val mastered = progress.masteredIDs.toMutableSet()
        val streaks = progress.correctStreak.toMutableMap()
        val srs = progress.srs.toMutableMap()
        if (!wrong.remove(id)) {
            wrong += id
            mastered -= id
            streaks[id.toString()] = 0
            // 手动加入错题按一次答错处理排期，避免仍按“已掌握”的长间隔。
            srs[id.toString()] = SpacedRepetition.schedule(srs[id.toString()], false, now.toString())
        }
        return progress.copy(
            wrongIDs = wrong.toSet(),
            masteredIDs = mastered.toSet(),
            correctStreak = streaks.toMap(),
            srs = srs.toMap(),
        )
    }

    fun relatedTerms(term: Term, allTerms: List<Term>, limit: Int = 4): List<Term> {
        if (limit <= 0) return emptyList()
        val targetWords = extractWords(term.speechText).map { it.lowercase(Locale.ROOT) }.toSet()
        val targetChars = term.chinese.filter { it.code > 127 }.toSet()
        return allTerms
            .asSequence()
            .filter { it.id != term.id && it.subjectID == term.subjectID }
            .sortedWith(
                compareByDescending<Term> { candidate ->
                    val words = extractWords(candidate.speechText).map { it.lowercase(Locale.ROOT) }.toSet()
                    val sharedWords = words.intersect(targetWords).size * 10
                    val sharedChars = candidate.chinese.count { it in targetChars } * 3
                    val proximity = (20 - kotlin.math.abs(candidate.id - term.id)).coerceAtLeast(0)
                    sharedWords + sharedChars + proximity
                }.thenBy { kotlin.math.abs(it.id - term.id) },
            )
            .take(limit)
            .toList()
    }

    fun summarizeProgress(terms: List<Term>, progress: ProgressData, now: Instant = Instant.now()): ProgressSummary {
        val correct = progress.attempts.count { it.selectedOptionID == it.correctOptionID }
        val total = progress.attempts.size
        val ids = terms.map { it.id.toString() }.toSet()
        val nextDue = progress.srs.filterKeys { it in ids }.values
            .map { SpacedRepetition.instant(it.due) }.filter { it.isAfter(now) }.minOrNull()
        return ProgressSummary(
            dueCount = dueTerms(terms, progress, now).size,
            nextDue = nextDue?.toString(),
            attemptedCount = progress.attempts.map { it.termID }.distinct().size,
            masteredCount = progress.masteredIDs.size,
            wrongCount = progress.wrongIDs.size,
            correctAttemptCount = correct,
            totalAttemptCount = total,
            accuracyPercentage = if (total == 0) 0 else (correct.toDouble() / total * 100).roundToInt(),
            overallMastery = if (terms.isEmpty()) 0.0 else progress.masteredIDs.size.toDouble() / terms.size,
            subjects = subjects(terms).map { subject ->
                val mastered = terms.count { it.subjectID == subject.id && it.id in progress.masteredIDs }
                SubjectProgress(subject.id, subject.name, subject.englishName, subject.count, mastered,
                    if (subject.count == 0) 0.0 else mastered.toDouble() / subject.count)
            },
            wrongTerms = terms.filter { it.id in progress.wrongIDs },
        )
    }

    fun selectedText(source: String, start: Int, end: Int): String? {
        if (start < 0 || end <= start || end > source.length) return null
        return sanitizeSelection(source.substring(start, end))
    }

    fun extractWords(text: String): List<String> {
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        for (raw in text.split(Regex("[\\s/]+"))) {
            val cleaned = sanitizeSelection(raw) ?: continue
            val normalized = normalizeAudioText(cleaned)
            if (normalized.isNotEmpty() && seen.add(normalized.lowercase(Locale.ROOT))) {
                result += cleaned
            }
        }
        return result
    }

    fun sanitizeSelection(text: String): String? {
        if (hasUnpairedSurrogate(text)) return null
        var start = 0
        var end = text.length
        while (start < end) {
            val codePoint = text.codePointAt(start)
            if (!isBoundary(codePoint)) break
            start += Character.charCount(codePoint)
        }
        while (end > start) {
            val codePoint = text.codePointBefore(end)
            if (!isBoundary(codePoint)) break
            end -= Character.charCount(codePoint)
        }
        val selected = text.substring(start, end)
        val hasContent = selected.codePoints().anyMatch { codePoint ->
            Character.isLetter(codePoint) || Character.getType(codePoint) in numberTypes
        }
        return selected.takeIf { it.isNotEmpty() && hasContent }
    }

    fun normalizeAudioText(text: String): String {
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .replace(Regex("[‘’ʼ＇]"), "'")
            .replace(Regex("[‐‑‒–—−]"), "-")
        val output = StringBuilder()
        var pendingSpace = false
        normalized.codePoints().forEachOrdered { codePoint ->
            if (isWhitespace(codePoint)) pendingSpace = output.isNotEmpty()
            else {
                if (pendingSpace) output.append(' ')
                output.appendCodePoint(codePoint)
                pendingSpace = false
            }
        }
        return output.toString()
    }

    fun displayMathNotation(source: String): String {
        var text = source.replace("`", "").replace("\\(", "").replace("\\)", "")
            .replace("\\[", "").replace("\\]", "")
        val replacements = listOf(
            "\\operatorname{adj}" to "adj", "^\\mathsf{T}" to "ᵀ", "\\mathsf{T}" to "ᵀ",
            "\\mathrm{d}" to "d", "\\mathcal F" to "𝓕", "\\varepsilon" to "ε", "\\epsilon" to "ε",
            "\\lambda" to "λ", "\\delta" to "δ", "\\xi" to "ξ", "\\alpha" to "α", "\\Omega" to "Ω",
            "\\sigma" to "σ", "\\infty" to "∞", "\\times" to "×", "\\le" to "≤", "\\ge" to "≥",
            "\\mid" to "∣", "\\cap" to "∩", "\\oplus" to "⊕", "\\perp" to "⊥", "\\subseteq" to "⊆",
            "\\det" to "det", "\\dim" to "dim", "\\sum" to "∑", "\\int" to "∫", "\\in" to "∈",
            "\\ldots" to "…", "\\," to " ", "\\!" to "", "^2" to "²", "^3" to "³", "^{-1}" to "⁻¹",
            "\\{" to "{", "\\}" to "}", "\\" to "",
        )
        for ((from, to) in replacements) text = text.replace(from, to)
        return text
    }

    private val midWordStressPattern = Regex("(?<=\\S)([ˈˌ])")

    /** 为 IPA 重音符插入非换行零宽连接符，防止单词在重音记号处被拆成两半，同时保留空格处正常换行。 */
    fun displayIpa(ipa: String, withSlashes: Boolean = false): String {
        val clean = trimWhitespace(ipa).trim('/')
        if (clean.isEmpty()) return ""
        val formatted = if (withSlashes) "/$clean/" else clean
        return midWordStressPattern.replace(formatted, "\u2060$1")
    }

    private fun uniqueTerms(terms: List<Term>): List<Term> = linkedMapOf<Int, Term>().apply {
        terms.forEach { put(it.id, it) }
    }.values.toList()

    private fun <T> shuffled(values: List<T>, random: () -> Double): List<T> {
        val output = values.toMutableList()
        for (i in output.lastIndex downTo 1) {
            val j = (random() * (i + 1)).toInt()
            val previous = output[i]
            output[i] = output[j]
            output[j] = previous
        }
        return output
    }

    private fun seededRandom(seed: Long): () -> Double {
        var state = seed.toInt()
        return {
            state += 0x6D2B79F5
            var value = (state xor (state ushr 15)) * (state or 1)
            value = value xor (value + ((value xor (value ushr 7)) * (value or 61)))
            ((value xor (value ushr 14)).toLong() and 0xffffffffL).toDouble() / 4_294_967_296.0
        }
    }

    private val punctuationTypes = setOf(
        Character.CONNECTOR_PUNCTUATION.toInt(), Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(), Character.END_PUNCTUATION.toInt(),
        Character.INITIAL_QUOTE_PUNCTUATION.toInt(), Character.FINAL_QUOTE_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
    )
    private val numberTypes = setOf(
        Character.DECIMAL_DIGIT_NUMBER.toInt(), Character.LETTER_NUMBER.toInt(), Character.OTHER_NUMBER.toInt(),
    )
    private fun isWhitespace(codePoint: Int) = Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint) || codePoint == 0xfeff
    private fun isBoundary(codePoint: Int) = isWhitespace(codePoint) || Character.getType(codePoint) in punctuationTypes
    private fun trimWhitespace(text: String): String = text.trim { isWhitespace(it.code) }

    private fun hasUnpairedSurrogate(text: String): Boolean {
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (Character.isHighSurrogate(char)) {
                if (index + 1 >= text.length || !Character.isLowSurrogate(text[index + 1])) return true
                index += 2
            } else {
                if (Character.isLowSurrogate(char)) return true
                index += 1
            }
        }
        return false
    }
}
