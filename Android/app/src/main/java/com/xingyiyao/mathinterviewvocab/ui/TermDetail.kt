package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import com.xingyiyao.mathinterviewvocab.core.Term
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TermDetail(term: Term, state: AppUiState, viewModel: AppViewModel) {
    val previousTerm = state.previousTerm
    val nextTerm = state.nextTerm
    val index = state.selectedTermIndex
    val total = state.filteredTerms.size
    var relatedExpanded by rememberSaveable { mutableStateOf(true) }
    val streak = (state.progress.correctStreak[term.id.toString()] ?: 0).coerceIn(0, 3)
    val isMastered = term.id in state.progress.masteredIDs
    val isWrong = term.id in state.progress.wrongIDs
    val isFavorite = term.id in state.progress.favoriteIDs
    val termAttempts = remember(term.id, state.progress.attempts) {
        state.progress.attempts.filter { it.termID == term.id }
    }
    val termCorrect = remember(termAttempts) {
        termAttempts.count { it.selectedOptionID == it.correctOptionID }
    }
    val relatedTerms = remember(term.id, state.terms) {
        VocabularyCore.relatedTerms(term, state.terms, limit = 4)
    }

    ReadingColumn(resetKey = term.id) {
        SectionHeading(term.chinese, term.subjectName + " · " + term.subjectNameEn)
        if (index >= 0 && total > 0) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { viewModel.selectAdjacentTerm(-1) },
                    enabled = previousTerm != null,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(previousTerm != null),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                    Text(" 上一个")
                }
                Text(
                    "第 ${index + 1} / $total 个",
                    style = MaterialTheme.typography.labelLarge,
                    color = Academic.Muted,
                )
                OutlinedButton(
                    onClick = { viewModel.selectAdjacentTerm(1) },
                    enabled = nextTerm != null,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(nextTerm != null),
                ) {
                    Text("下一个 ")
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null)
                }
            }
        }
        AcademicCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (term.important) TermBadge("重点词汇")
                if (isMastered) TermBadge("已掌握", Academic.Success)
                if (isWrong) TermBadge("待复习", Academic.Error)
                if (isFavorite) TermBadge("已收藏")
            }
            PronunciationPanel(
                term,
                onSpeak = { text, selectedAccent ->
                    if (selectedAccent == null) viewModel.speak(text) else viewModel.speak(text, selectedAccent)
                },
                onStop = viewModel::stopSpeech,
            )
            HorizontalDivider(color = Academic.Grid)
            Text("概念释义", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
            SelectableMathText(
                term.definition,
                style = MaterialTheme.typography.bodyLarge,
                color = Academic.Ink,
                allowHorizontalScrollOverflow = true,
            )
            OutlinedButton(
                onClick = { viewModel.toggleFavorite(term.id) },
                enabled = !state.busy,
                modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
            ) {
                Icon(if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder, null)
                Text(if (isFavorite) " 取消收藏" else " 收藏词汇")
            }
        }

        // 4. 本词个人掌握轨迹 + 手动标为已掌握 / 待复习
        AcademicCard {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("本词掌握轨迹与熟练度", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
                    Text(
                        if (termAttempts.isEmpty()) "尚未在词汇检测中作答过本词"
                        else "历史作答 ${termAttempts.size} 次 · 答对 $termCorrect 次（正确率 ${(termCorrect * 100) / termAttempts.size}%）",
                        style = MaterialTheme.typography.bodySmall,
                        color = Academic.Muted,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val effectiveDots = if (isMastered) 3 else streak
                    repeat(3) { dotIndex ->
                        val active = dotIndex < effectiveDots
                        Box(
                            Modifier
                                .size(12.dp)
                                .background(
                                    if (active) Academic.Success else Academic.Grid,
                                    CircleShape,
                                ),
                        )
                    }
                    Text(
                        "${if (isMastered) 3 else streak}/3",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isMastered) Academic.Success else Academic.Muted,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { viewModel.toggleMastered(term.id) },
                    enabled = !state.busy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null)
                    Text(if (isMastered) " 移出已掌握" else " 标为已掌握")
                }
                OutlinedButton(
                    onClick = { viewModel.toggleWrong(term.id) },
                    enabled = !state.busy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
                ) {
                    Text(if (isWrong) "✓ 移出待复习错题" else "⚑ 加入待复习错题")
                }
            }
        }

        // 5. 同科关联概念对比 + 本科目自测
        ExpandableSection(
            title = "同科关联概念对比与本科目自测",
            subtitle = "精选 ${relatedTerms.size} 个同科易混或递进术语，点击可直接跳转对比",
            expanded = relatedExpanded,
            onToggle = { relatedExpanded = !relatedExpanded },
        ) {
            if (relatedTerms.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    relatedTerms.forEach { rel ->
                        RelatedTermCard(
                            rel = rel,
                            onSelect = { viewModel.selectTerm(rel.id) },
                            onSpeak = { viewModel.speak(rel.speechText) },
                        )
                    }
                }
            }
            Text(
                "先根据中文回忆英文，再朗读并核对。连续答对两次可移出错题，连续答对三次标记为已掌握。",
                color = Academic.Muted,
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = {
                    viewModel.startQuiz(
                        state.progress.quizPreferences.copy(
                            scope = "subject",
                            selectedSubjectID = term.subjectID,
                            includeMastered = true,
                        ),
                    )
                },
                enabled = !state.busy,
                modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
            ) {
                Text("检测本科目")
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
internal fun RelatedTermCard(
    rel: Term,
    onSelect: () -> Unit,
    onSpeak: () -> Unit,
) {
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(12.dp),
        color = Academic.SecondarySurface,
        border = BorderStroke(1.dp, Academic.Grid),
        modifier = Modifier.fillMaxWidth().bounceClick(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                RichMathText(
                    rel.chinese,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Academic.Ink,
                )
                RichMathText(
                    rel.english,
                    style = MaterialTheme.typography.bodySmall,
                    color = Academic.Blue,
                )
            }
            IconButton(
                onClick = onSpeak,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.VolumeUp,
                    contentDescription = "朗读 ${rel.english}",
                    tint = Academic.Blue,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
