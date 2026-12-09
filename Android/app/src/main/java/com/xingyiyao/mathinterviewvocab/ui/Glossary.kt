package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import kotlinx.coroutines.launch

@Composable
fun GlossaryScreen(
    state: AppUiState,
    viewModel: AppViewModel,
    expanded: Boolean,
    listState: LazyListState = rememberGlossaryListState(state.screen, state.filteredTerms, state.orderedSubjects),
    showInlineHeaderActions: Boolean = false,
    darkTheme: Boolean = state.screen.darkTheme,
    onToggleThemeWithOrigin: ((Offset, Boolean) -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
) {
    if (expanded) {
        Row(Modifier.fillMaxSize()) {
            TermIndex(
                state = state,
                viewModel = viewModel,
                modifier = Modifier.width(340.dp).fillMaxHeight(),
                listState = listState,
                showInlineHeaderActions = false,
                darkTheme = darkTheme,
                onToggleThemeWithOrigin = onToggleThemeWithOrigin,
                onOpenSettings = onOpenSettings,
            )
            Box(Modifier.width(1.dp).fillMaxHeight().background(Academic.Grid))
            Box(Modifier.weight(1f)) { GlossaryReading(state, viewModel) }
        }
    } else {
        AnimatedContent(
            targetState = state.selectedTerm,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(130)) },
            label = "glossaryDetailTransition",
        ) { selected ->
            if (selected != null) {
                TermDetail(selected, state, viewModel)
            } else {
                TermIndex(
                    state = state,
                    viewModel = viewModel,
                    modifier = Modifier.fillMaxSize(),
                    listState = listState,
                    showInlineHeaderActions = showInlineHeaderActions,
                    darkTheme = darkTheme,
                    onToggleThemeWithOrigin = onToggleThemeWithOrigin,
                    onOpenSettings = onOpenSettings,
                )
            }
        }
    }
}

@Composable
internal fun GlossaryReading(state: AppUiState, viewModel: AppViewModel) {
    val term = state.selectedTerm
    if (term == null) WelcomePage(state, viewModel) else TermDetail(term, state, viewModel)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TermIndex(
    state: AppUiState,
    viewModel: AppViewModel,
    modifier: Modifier,
    listState: LazyListState,
    showInlineHeaderActions: Boolean,
    darkTheme: Boolean,
    onToggleThemeWithOrigin: ((Offset, Boolean) -> Unit)?,
    onOpenSettings: (() -> Unit)?,
) {
    val terms = state.filteredTerms
    val subjects = state.orderedSubjects
    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    var themeButtonCenter by remember { mutableStateOf(Offset(960f, 96f)) }
    val activeStatus = activeLearningStatusOf(state.screen)
    val filterCount = listOf(
        state.screen.importantOnly,
        state.screen.favoritesOnly,
        activeStatus != null,
    ).count { it }
    val hasActiveFilter = state.screen.query.isNotEmpty() || state.screen.subjectID != null || filterCount > 0
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val coroutineScope = rememberCoroutineScope()
    val showScrollToTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 2 } }
    val atTop by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset < 24 }
    }
    val browsedCount by remember(listState, terms) {
        derivedStateOf {
            if (terms.isEmpty()) 0
            else {
                val firstTermId = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.key is Int }
                    ?.key as? Int
                val indexInTerms = firstTermId?.let { id -> terms.indexOfFirst { it.id == id } } ?: -1
                if (indexInTerms >= 0) indexInTerms + 1 else 1
            }
        }
    }
    val pinToolbar = state.screen.query.isNotEmpty() || filtersExpanded || searchFocused || terms.isEmpty()
    val chrome = rememberGlossaryScrollChrome(listState, pinToolbar, atTop, showScrollToTop)

    fun dismissKeyboard() {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    BoxWithConstraints(modifier.background(Academic.Paper).nestedScroll(chrome.nestedScrollConnection)) {
        val headerMaxHeight = maxHeight * 0.54f
        Column(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = chrome.toolbarVisible,
                enter = expandVertically(tween(200), expandFrom = Alignment.Top) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(180), shrinkTowards = Alignment.Top) + fadeOut(tween(130)),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    GlossaryFilterHeader(
                        state = state,
                        viewModel = viewModel,
                        terms = terms,
                        subjects = subjects,
                        headerMaxHeight = headerMaxHeight,
                        filtersExpanded = filtersExpanded,
                        onFiltersExpandedChange = { filtersExpanded = it },
                        searchFocused = searchFocused,
                        onSearchFocusedChange = { searchFocused = it },
                        themeButtonCenter = themeButtonCenter,
                        onThemeButtonCenterChange = { themeButtonCenter = it },
                        filterCount = filterCount,
                        activeStatus = activeStatus,
                        browsedCount = { browsedCount },
                        showInlineHeaderActions = showInlineHeaderActions,
                        darkTheme = darkTheme,
                        onToggleThemeWithOrigin = onToggleThemeWithOrigin,
                        onOpenSettings = onOpenSettings,
                        dismissKeyboard = ::dismissKeyboard,
                    )
                    HorizontalDivider(color = Academic.Grid)
                }
            }
            if (terms.isEmpty()) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("没有符合条件的词汇", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
                    Text("试试其他关键词，或清除科目和筛选条件。", color = Academic.Muted)
                    TextButton(onClick = { dismissKeyboard(); viewModel.setQuery(""); viewModel.clearFilters() }) {
                        Text("显示全部词汇")
                    }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    val showDashboard = !hasActiveFilter
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        if (showDashboard) {
                            item(key = "mini-study-dashboard") {
                                Box(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    MiniStudyDashboardCard(state = state)
                                }
                            }
                        }
                        subjects.forEach { subject ->
                            val matching = terms.filter { it.subjectID == subject.id }
                            if (matching.isNotEmpty()) {
                                item(key = "subject-" + subject.id) {
                                    Surface(color = Academic.Surface, modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            Text(
                                                subject.name + " · " + matching.size,
                                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                                                fontFamily = FontFamily.Serif,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Academic.Ink,
                                            )
                                            HorizontalDivider(color = Academic.Grid)
                                        }
                                    }
                                }
                                items(matching, key = { it.id }) { term ->
                                    val swipeAction = when {
                                        state.screen.favoritesOnly -> "取消收藏" to { viewModel.dismissFavoriteWithUndo(term) }
                                        activeStatus == "mistakes" -> "移出错题" to { viewModel.dismissWrongWithUndo(term) }
                                        else -> null
                                    }
                                    if (swipeAction != null) {
                                        SwipeToFlyCornerCard(
                                            itemKey = "${swipeAction.first}-${term.id}",
                                            dismissLabel = swipeAction.first,
                                            onDismissed = swipeAction.second,
                                        ) {
                                            TermRow(
                                                term = term,
                                                state = state,
                                                onSpeak = { viewModel.speak(term.speechText) },
                                                onToggleFavorite = { viewModel.toggleFavorite(term.id) },
                                                onClick = {
                                                    dismissKeyboard()
                                                    viewModel.selectTerm(term.id)
                                                },
                                            )
                                        }
                                    } else {
                                        TermRow(
                                            term = term,
                                            state = state,
                                            onSpeak = { viewModel.speak(term.speechText) },
                                            onToggleFavorite = { viewModel.toggleFavorite(term.id) },
                                            onClick = {
                                                dismissKeyboard()
                                                viewModel.selectTerm(term.id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    GlossaryScrollToTopButton(
                        visible = showScrollToTop && chrome.scrollingUp,
                        onClick = {
                            dismissKeyboard()
                            chrome.resetToTop()
                            coroutineScope.launch { listState.scrollToItem(0) }
                        },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlossaryScrollToTopButton(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.8f, animationSpec = tween(180)),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.8f, animationSpec = tween(150)),
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Academic.Surface,
            border = BorderStroke(1.dp, Academic.Blue.copy(alpha = 0.35f)),
            shadowElevation = 4.dp,
            modifier = Modifier.size(42.dp).bounceClick(),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.KeyboardArrowUp,
                    contentDescription = "回到顶部",
                    tint = Academic.Blue,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}
