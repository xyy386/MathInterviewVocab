package com.xingyiyao.mathinterviewvocab.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * 三端共享规则夹具：与 macOS `Tests/RuleFixtureTests.swift`、Windows `tests/rules.test.ts`
 * 读取同一份 `Tests/Fixtures/rule-cases.json`，防止三份实现的掌握判定、筛选与组卷规则漂移。
 */
class RuleFixtureTest {
    private val root = System.getProperty("math.repositoryRoot")?.let(::File)
        ?: generateSequence(File(System.getProperty("user.dir") ?: ".")) { it.parentFile }
            .first { File(it, "Tests/Fixtures/rule-cases.json").isFile }
    private val fixture = Json.parseToJsonElement(File(root, "Tests/Fixtures/rule-cases.json").readText()).jsonObject
    private val terms = fixture.array("terms").map { element ->
        val t = element.jsonObject
        val english = t.string("english")
        Term(
            t.int("id"), t.string("subjectID"), t.string("subjectID"), t.string("subjectID"), t.string("chinese"),
            english, t.string("definition"), t.bool("important"), english, Pronunciation("", ""),
        )
    }
    private val filterProgress = fixture.getValue("filterProgress").jsonObject.let { p ->
        ProgressData(favoriteIDs = p.ids("favoriteIDs").toSet(), wrongIDs = p.ids("wrongIDs").toSet(), masteredIDs = p.ids("masteredIDs").toSet())
    }

    private fun byID(value: JsonElement): List<Term> =
        if (value is JsonPrimitive) terms else value.jsonArray.map { id -> terms.first { it.id == id.jsonPrimitive.int } }

    private fun onThisPlatform(item: JsonObject) =
        item["platforms"]?.jsonArray?.any { it.jsonPrimitive.content == "android" } ?: true

    @Test fun mastery() {
        for (item in fixture.array("mastery").map { it.jsonObject }) {
            var progress = ProgressData()
            item.array("steps").map { it.jsonObject }.forEachIndexed { index, step ->
                val termID = step.int("termID")
                val correct = step.bool("correct")
                progress = VocabularyCore.recordAnswer(progress, QuizAttempt(
                    "00000000-0000-4000-8000-${(index + 1).toString().padStart(12, '0')}", termID, "zhToEn",
                    if (correct) termID else termID + 100, termID, "2026-12-09T00:00:00Z",
                ))
                val expect = step["expect"]?.jsonObject ?: return@forEachIndexed
                val label = "${item.string("name")} / step $index"
                assertEquals(label, expect.int("streak"), progress.correctStreak[termID.toString()] ?: 0)
                assertEquals(label, expect.bool("wrong"), termID in progress.wrongIDs)
                assertEquals(label, expect.bool("mastered"), termID in progress.masteredIDs)
            }
        }
    }

    @Test fun filter() {
        for (item in fixture.array("filter").map { it.jsonObject }) {
            val f = item.getValue("filters").jsonObject
            val filters = TermFilters(
                query = f["query"]?.jsonPrimitive?.content ?: "",
                subjectID = f["subjectID"]?.jsonPrimitive?.content,
                importantOnly = f.flag("importantOnly"),
                favoritesOnly = f.flag("favoritesOnly"),
                mistakesOnly = f.flag("mistakesOnly"),
            )
            val result = VocabularyCore.filterTerms(terms, filters, filterProgress).map { it.id }.sorted()
            assertEquals(item.string("name"), item.ids("expectIDs"), result)
        }
    }

    @Test fun pool() {
        for (item in fixture.array("pool").map { it.jsonObject }) {
            val p = item.getValue("preferences").jsonObject
            val preferences = QuizPreferences(
                scope = p.string("scope"), selectedSubjectID = p.string("selectedSubjectID"), includeMastered = p.bool("includeMastered"),
            )
            val result = VocabularyCore.makePool(terms, preferences, filterProgress).map { it.id }.sorted()
            assertEquals(item.string("name"), item.ids("expectIDs"), result)
        }
    }

    @Test fun questionCount() {
        for (item in fixture.array("questionCount").map { it.jsonObject }) {
            assertEquals(item.toString(), item.int("expect"),
                VocabularyCore.resolveQuestionCount(item.string("length"), item.int("available")))
        }
    }

    @Test fun quizInvariants() {
        for (item in fixture.array("quiz").map { it.jsonObject }) {
            val expect = item.getValue("expect").jsonObject
            val directions = expect["directions"]?.jsonArray?.map { it.jsonPrimitive.content }
            for (seed in 1L..40L) {
                val label = "${item.string("name")} / seed $seed"
                val questions = VocabularyCore.makeQuestions(
                    byID(item.getValue("poolIDs")), byID(item.getValue("distractorIDs")),
                    item.int("count"), item.string("direction"), seed,
                )
                assertEquals(label, expect.int("count"), questions.size)
                assertEquals(label, questions.size, questions.map { it.term.id }.toSet().size)
                for (q in questions) {
                    assertEquals(label, q.term.id, q.correctOptionID)
                    assertEquals(label, 4, q.options.map { it.id }.toSet().size)
                    assertTrue(label, q.options.any { it.id == q.term.id })
                    directions?.let { assertTrue(label, q.direction in it) }
                    if (expect.flag("sameSubjectOptions")) assertTrue(label, q.options.all { it.subjectID == q.term.subjectID })
                    if (expect.flag("distinctLabels")) {
                        val labels = q.options.map { (if (q.direction == "zhToEn") it.english else it.chinese).trim().lowercase(Locale.ROOT) }
                        assertEquals(label, 4, labels.toSet().size)
                    }
                }
            }
        }
    }

    @Test fun quizGolden() {
        val canonical = canonicalTerms()
        for (item in fixture.array("quizGolden").map { it.jsonObject }.filter(::onThisPlatform)) {
            val questions = VocabularyCore.makeQuestions(
                canonical, canonical, item.int("count"), item.string("direction"), item.getValue("seed").jsonPrimitive.long,
            )
            assertEquals(item.string("name"), item.getValue("expectQuestionIDs").jsonArray.map { it.jsonPrimitive.content }, questions.map { it.id })
            assertEquals(item.string("name"), item.getValue("expectOptionIDs").jsonArray.map { row -> row.jsonArray.map { it.jsonPrimitive.int } },
                questions.map { q -> q.options.map { it.id } })
        }
    }

    private fun JsonObject.array(key: String): JsonArray = getValue(key).jsonArray
    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content
    private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int
    private fun JsonObject.bool(key: String): Boolean = getValue(key).jsonPrimitive.boolean
    private fun JsonObject.flag(key: String): Boolean = this[key]?.jsonPrimitive?.booleanOrNull ?: false
    private fun JsonObject.ids(key: String): List<Int> = array(key).map { it.jsonPrimitive.int }
}
