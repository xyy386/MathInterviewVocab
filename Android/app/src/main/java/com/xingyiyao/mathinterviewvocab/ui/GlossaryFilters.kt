package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import com.xingyiyao.mathinterviewvocab.core.SubjectSummary
import com.xingyiyao.mathinterviewvocab.core.Term

/** 词汇索引顶部的搜索、科目、遮挡模式与筛选面板；状态由 [TermIndex] 持有。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GlossaryFilterHeader(
    state: AppUiState,
    viewModel: AppViewModel,
    terms: List<Term>,
    subjects: List<SubjectSummary>,
    headerMaxHeight: Dp,
    filtersExpanded: Boolean,
    onFiltersExpandedChange: (Boolean) -> Unit,
    searchFocused: Boolean,
    onSearchFocusedChange: (Boolean) -> Unit,
    themeButtonCenter: Offset,
    onThemeButtonCenterChange: (Offset) -> Unit,
    filterCount: Int,
    activeStatus: String?,
    browsedCount: () -> Int,
    showInlineHeaderActions: Boolean,
    darkTheme: Boolean,
    onToggleThemeWithOrigin: ((Offset, Boolean) -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    dismissKeyboard: () -> Unit,
) {
    Surface(color = Academic.Surface, shadowElevation = 1.dp) {
        Column(
            Modifier.heightIn(max = headerMaxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // 紧凑顶部搜索栏：搜索框 + 筛选 + 可选的主题/设置快捷按钮
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Academic.Paper,
                    border = BorderStroke(1.dp, if (searchFocused) Academic.Blue else Academic.Grid),
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = null,
                            tint = Academic.Muted,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (state.screen.query.isEmpty()) {
                                Text(
                                    "搜索中英文或释义",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Academic.Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = state.screen.query,
                                onValueChange = viewModel::setQuery,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Academic.Ink),
                                cursorBrush = SolidColor(Academic.Blue),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { dismissKeyboard() }),
                                modifier = Modifier.fillMaxWidth().onFocusChanged { onSearchFocusedChange(it.isFocused) },
                            )
                        }
                        if (state.screen.query.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.setQuery("") },
                                modifier = Modifier.size(24.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Clear,
                                    contentDescription = "清空搜索",
                                    tint = Academic.Muted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                Surface(
                    onClick = { dismissKeyboard(); onFiltersExpandedChange(!filtersExpanded) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (filterCount > 0 || filtersExpanded) Academic.BlueSoft else Academic.SecondarySurface,
                    border = BorderStroke(
                        1.dp,
                        if (filterCount > 0 || filtersExpanded) Academic.Blue else Academic.Grid,
                    ),
                    modifier = Modifier.heightIn(min = 40.dp).bounceClick(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.FilterList,
                            contentDescription = "筛选条件",
                            tint = if (filterCount > 0 || filtersExpanded) Academic.Blue else Academic.Ink,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            if (filterCount > 0) "筛选($filterCount)" else "筛选",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (filterCount > 0 || filtersExpanded) Academic.Blue else Academic.Ink,
                        )
                    }
                }
                if (showInlineHeaderActions) {
                    IconButton(
                        onClick = {
                            dismissKeyboard()
                            if (onToggleThemeWithOrigin != null) {
                                onToggleThemeWithOrigin(themeButtonCenter, !darkTheme)
                            } else {
                                viewModel.toggleTheme(!darkTheme)
                            }
                        },
                        modifier = Modifier
                            .size(36.dp)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                onThemeButtonCenterChange(
                                    Offset(
                                        pos.x + coords.size.width / 2f,
                                        pos.y + coords.size.height / 2f,
                                    ),
                                )
                            },
                    ) {
                        Icon(
                            if (darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (darkTheme) "切换浅色主题" else "切换深色主题",
                            tint = Academic.Blue,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (onOpenSettings != null) {
                        IconButton(
                            onClick = { dismissKeyboard(); onOpenSettings() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = "设置",
                                tint = Academic.Ink,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // 10. 标签选择：紧凑芯片，点标签时选中项轻微放大，周边标签向两侧让位
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ElasticTagChip(
                    label = "全部科目",
                    selected = state.screen.subjectID == null,
                    compact = true,
                    onClick = { dismissKeyboard(); viewModel.setSubject(null) },
                )
                subjects.forEach { subject ->
                    ElasticTagChip(
                        label = subject.name,
                        selected = state.screen.subjectID == subject.id,
                        accentColor = Academic.Blue,
                        compact = true,
                        onClick = { dismissKeyboard(); viewModel.setSubject(subject.id) },
                    )
                }
            }

            // 2. 紧凑遮挡自测模式栏 + 进度计数
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(
                    "none" to "👁 完整",
                    "hideEn" to "🙈 遮英文",
                    "hideZh" to "🙈 遮中文",
                ).forEach { (mode, label) ->
                    val active = state.screen.maskMode == mode
                    Surface(
                        onClick = { dismissKeyboard(); viewModel.setMaskMode(mode) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) Academic.BlueSoft else Color.Transparent,
                        border = BorderStroke(1.dp, if (active) Academic.Blue else Academic.Grid),
                        modifier = Modifier.bounceClick(),
                    ) {
                        Text(
                            label,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active) Academic.Blue else Academic.Muted,
                        )
                    }
                }
                Text(
                    "${terms.size}/${state.terms.size} 词 · 浏览 ${browsedCount()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Academic.Muted,
                )
            }

            if (!filtersExpanded && filterCount > 0) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.screen.importantOnly) {
                        ActiveFilterChip("重点词汇") { dismissKeyboard(); viewModel.setImportantOnly(false) }
                    }
                    if (state.screen.favoritesOnly) {
                        ActiveFilterChip("我的收藏") { dismissKeyboard(); viewModel.setFavoritesOnly(false) }
                    }
                    if (activeStatus != null) {
                        val statusLabel = LearningStatusLabels.firstOrNull { it.first == activeStatus }?.second
                            ?: activeStatus
                        ActiveFilterChip(statusLabel) { dismissKeyboard(); viewModel.setLearningStatus(null) }
                    }
                }
            }

            // 3. 批量错峰弹性勾选面板 + 学习状态单选互斥胶囊
            AnimatedVisibility(
                visible = filtersExpanded,
                enter = expandVertically(tween(220)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140)),
            ) {
                Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StaggeredBatchFilterPanel(
                        items = listOf(
                            BatchFilterItem("important", "仅重点词汇", state.screen.importantOnly, viewModel::setImportantOnly),
                            BatchFilterItem("favorites", "仅我的收藏（支持右滑飞出取消收藏）", state.screen.favoritesOnly, viewModel::setFavoritesOnly),
                        ),
                        onClearAll = viewModel::clearFilters,
                    )
                    Text(
                        "学习状态（单选，再点取消）",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Academic.Muted,
                    )
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LearningStatusLabels.forEach { (statusId, label) ->
                            val selected = activeStatus == statusId
                            ElasticTagChip(
                                label = label,
                                selected = selected,
                                compact = true,
                                accentColor = if (statusId == "mistakes") Academic.Error else Academic.Blue,
                                onClick = {
                                    dismissKeyboard()
                                    viewModel.setLearningStatus(if (selected) null else statusId)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ActiveFilterChip(label: String, onClear: () -> Unit) {
    Surface(
        onClick = onClear,
        shape = RoundedCornerShape(999.dp),
        color = Academic.BlueSoft,
        border = BorderStroke(1.dp, Academic.Blue.copy(alpha = 0.45f)),
        modifier = Modifier.bounceClick(),
    ) {
        Text(
            "$label ×",
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = Academic.Blue,
        )
    }
}
