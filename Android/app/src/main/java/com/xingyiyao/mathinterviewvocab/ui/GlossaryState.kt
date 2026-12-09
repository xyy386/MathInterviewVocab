package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.xingyiyao.mathinterviewvocab.SavedScreen
import com.xingyiyao.mathinterviewvocab.core.SubjectSummary
import com.xingyiyao.mathinterviewvocab.core.Term
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore

internal val LearningStatusLabels = listOf(
    "attempted" to "已检测词汇",
    "mastered" to "已掌握",
    "learning" to "学习巩固中",
    "mistakes" to "待复习错题",
    "unseen" to "尚未检测",
)

internal fun activeLearningStatusOf(screen: SavedScreen): String? =
    screen.learningStatus?.takeIf { it in VocabularyCore.learningStatuses }
        ?: when {
            screen.mistakesOnly -> "mistakes"
            screen.attemptedOnly -> "attempted"
            screen.masteredOnly -> "mastered"
            else -> null
        }

fun glossaryListItemIndex(
    terms: List<Term>,
    subjects: List<SubjectSummary>,
    termID: Int,
    leadingItems: Int = 0,
): Int? {
    var index = leadingItems
    for (subject in subjects) {
        val matching = terms.filter { it.subjectID == subject.id }
        if (matching.isEmpty()) continue
        index += 1 // 科目吸顶标题
        for (term in matching) {
            if (term.id == termID) return index
            index += 1
        }
    }
    return null
}

@Composable
fun rememberGlossaryListState(
    screen: SavedScreen,
    filteredTerms: List<Term> = emptyList(),
    subjects: List<SubjectSummary> = emptyList(),
): LazyListState {
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val filterKey = listOf(
        screen.query,
        screen.subjectID.orEmpty(),
        screen.importantOnly.toString(),
        screen.favoritesOnly.toString(),
        activeLearningStatusOf(screen).orEmpty(),
        screen.subjectOrder.joinToString(","),
    )
    var previousFilterKey by rememberSaveable { mutableStateOf(filterKey) }
    LaunchedEffect(filterKey) {
        if (previousFilterKey != filterKey) {
            previousFilterKey = filterKey
            listState.scrollToItem(0)
        }
    }
    val targetID = screen.selectedTermID ?: screen.lastViewedTermID
    val hasDashboard = screen.query.isEmpty() && screen.subjectID == null &&
        !screen.importantOnly && !screen.favoritesOnly && activeLearningStatusOf(screen) == null
    val leadingItems = if (hasDashboard) 1 else 0
    LaunchedEffect(screen.selectedTermID, targetID, filteredTerms.size, leadingItems) {
        if (targetID == null || filteredTerms.isEmpty() || subjects.isEmpty()) return@LaunchedEffect
        val targetIndex = glossaryListItemIndex(filteredTerms, subjects, targetID, leadingItems)
            ?: return@LaunchedEffect
        withFrameNanos {}
        val info = listState.layoutInfo
        if (info.totalItemsCount > 0 && info.visibleItemsInfo.none { it.key == targetID }) {
            listState.scrollToItem(targetIndex)
        }
    }
    return listState
}

internal class GlossaryScrollChrome(
    private val listState: LazyListState,
) {
    var toolbarVisible by mutableStateOf(true)
        private set
    var scrollingUp by mutableStateOf(false)
        private set
    var pinToolbar: Boolean = false
    private var downScrollAccumPx = 0f
    private var upScrollAccumPx = 0f

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val dy = available.y
            if (dy < -1f) {
                downScrollAccumPx += -dy
                upScrollAccumPx = 0f
                if (downScrollAccumPx > 48f && listState.canScrollForward) {
                    scrollingUp = false
                    if (!pinToolbar) {
                        toolbarVisible = false
                    }
                }
            } else if (dy > 1f) {
                upScrollAccumPx += dy
                downScrollAccumPx = 0f
                if (upScrollAccumPx > 28f) {
                    toolbarVisible = true
                    scrollingUp = true
                }
            }
            return Offset.Zero
        }
    }

    fun syncBoundary(pin: Boolean, atTop: Boolean, showScrollToTop: Boolean) {
        pinToolbar = pin
        if (pin || atTop) {
            toolbarVisible = true
            downScrollAccumPx = 0f
        }
        if (atTop || !showScrollToTop) {
            scrollingUp = false
        }
    }

    fun resetToTop() {
        scrollingUp = false
        toolbarVisible = true
        downScrollAccumPx = 0f
        upScrollAccumPx = 0f
    }
}

@Composable
internal fun rememberGlossaryScrollChrome(
    listState: LazyListState,
    pinToolbar: Boolean,
    atTop: Boolean,
    showScrollToTop: Boolean,
): GlossaryScrollChrome {
    val chrome = remember(listState) { GlossaryScrollChrome(listState) }
    chrome.pinToolbar = pinToolbar
    LaunchedEffect(pinToolbar, atTop, showScrollToTop) {
        chrome.syncBoundary(pinToolbar, atTop, showScrollToTop)
    }
    return chrome
}
