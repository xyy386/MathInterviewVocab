package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.core.Term

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TermRow(
    term: Term,
    state: AppUiState,
    onSpeak: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
) {
    val selected = state.screen.selectedTermID == term.id
    val recentlyViewed = !selected && state.screen.selectedTermID == null && state.screen.lastViewedTermID == term.id
    val isFavorite = term.id in state.progress.favoriteIDs
    val maskMode = state.screen.maskMode
    var revealed by rememberSaveable(term.id, maskMode) { mutableStateOf(false) }
    val hideChinese = maskMode == "hideZh" && !revealed
    val hideEnglish = maskMode == "hideEn" && !revealed
    val streak = state.progress.correctStreak[term.id.toString()] ?: 0

    val rowBackground = when {
        selected -> Academic.Blue.copy(alpha = if (Academic.IsDark) 0.20f else 0.08f)
        recentlyViewed -> Academic.Blue.copy(alpha = if (Academic.IsDark) 0.12f else 0.05f)
        else -> Academic.Surface
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(rowBackground)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (hideChinese) {
                    Surface(
                        onClick = { revealed = true },
                        shape = RoundedCornerShape(8.dp),
                        color = Academic.SecondarySurface,
                        border = BorderStroke(1.dp, Academic.Blue.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Visibility, null, tint = Academic.Blue, modifier = Modifier.size(15.dp))
                            Text(
                                "点击显词 · 先看英文回忆中文概念",
                                style = MaterialTheme.typography.labelMedium,
                                color = Academic.Blue,
                            )
                        }
                    }
                } else {
                    RichMathText(
                        term.chinese,
                        fontWeight = if (term.important) FontWeight.Bold else FontWeight.Medium,
                        color = Academic.Ink,
                    )
                }

                if (hideEnglish) {
                    Surface(
                        onClick = { revealed = true },
                        shape = RoundedCornerShape(8.dp),
                        color = Academic.SecondarySurface,
                        border = BorderStroke(1.dp, Academic.Blue.copy(alpha = 0.35f)),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Visibility, null, tint = Academic.Blue, modifier = Modifier.size(15.dp))
                            Text(
                                "点击显词 · 先默想英文表达与发音",
                                style = MaterialTheme.typography.labelMedium,
                                color = Academic.Blue,
                            )
                        }
                    }
                } else {
                    RichMathText(
                        term.english,
                        color = Academic.Blue,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = if (term.important) FontWeight.Bold else FontWeight.Normal,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (recentlyViewed) TermBadge("刚刚浏览")
                    if (term.important) TermBadge("重点")
                    if (isFavorite) TermBadge("已收藏")
                    if (term.id in state.progress.masteredIDs) {
                        TermBadge("已掌握", Academic.Success)
                    } else if (streak > 0) {
                        TermBadge("连对 $streak/3", Academic.Blue)
                    }
                    if (term.id in state.progress.wrongIDs) TermBadge("待复习", Academic.Error)
                    if (maskMode != "none" && revealed) {
                        Surface(
                            onClick = { revealed = false },
                            shape = RoundedCornerShape(999.dp),
                            color = Academic.SecondarySurface,
                        ) {
                            Row(
                                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(Icons.Outlined.VisibilityOff, null, tint = Academic.Muted, modifier = Modifier.size(12.dp))
                                Text("重遮", style = MaterialTheme.typography.labelSmall, color = Academic.Muted)
                            }
                        }
                    }
                }
            }
            // 1. 列表行右侧直接提供「🔊 一键朗读」+「⭐ 一键收藏」快捷按钮
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSpeak,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = "朗读 ${term.english}",
                        tint = Academic.Blue,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onToggleFavorite,
                    enabled = !state.busy,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏词汇",
                        tint = if (isFavorite) Academic.Blue else Academic.Muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        HorizontalDivider(color = Academic.Grid.copy(alpha = 0.6f))
    }
}
