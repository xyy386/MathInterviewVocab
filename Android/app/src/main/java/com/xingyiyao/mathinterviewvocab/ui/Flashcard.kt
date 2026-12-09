package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.core.QuizQuestion
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore

/**
 * 7. 面试闪卡（Flashcard）3D 翻转自测卡片
 */
internal fun flashcardTargetRotation(flipped: Boolean): Float = if (flipped) -180f else 0f

internal fun isFlashcardBackVisible(rotation: Float): Boolean = rotation < -90f

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlashcardQuestionCard(
    question: QuizQuestion,
    busy: Boolean,
    onSpeak: (String) -> Unit,
    onSelfGrade: (Boolean) -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    var flipped by rememberSaveable(question.id) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = flashcardTargetRotation(flipped),
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 300f),
        label = "flashcardFlipRotation",
    )
    val showBack = isFlashcardBackVisible(rotation)

    Card(
        onClick = { flipped = !flipped },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Academic.Surface),
        border = BorderStroke(1.5.dp, if (showBack) Academic.Blue else Academic.Grid),
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick()
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    if (showBack) rotationY = -180f
                }
                .padding(22.dp),
        ) {
            if (!showBack) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    TermBadge(question.term.subjectName, Academic.Blue)
                    RichMathText(
                        if (question.direction == "zhToEn") question.term.chinese else question.term.english,
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = if (question.direction == "zhToEn") FontFamily.Serif else FontFamily.SansSerif,
                        color = if (question.direction == "zhToEn") Academic.Ink else Academic.Blue,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        color = Academic.SecondarySurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "💡 面试模拟提示：先在心中或出声拼读目标术语与核心定义，再点击卡片翻转核对。",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = Academic.Muted,
                        )
                    }
                    FilledTonalButton(
                        onClick = { flipped = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Text(" 翻转闪卡核对答案")
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TermBadge(question.term.subjectName, Academic.Blue)
                        TextButton(
                            onClick = onToggleFavorite,
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Icon(
                                if (isFavorite) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                                contentDescription = null,
                                tint = if (isFavorite) Academic.Blue else Academic.Muted,
                            )
                            Text(
                                if (isFavorite) " 已收藏" else " 收藏",
                                color = if (isFavorite) Academic.Blue else Academic.Muted,
                            )
                        }
                    }
                    RichMathText(
                        question.term.chinese,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Academic.Ink,
                    )
                    RichMathText(
                        question.term.english,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Academic.Blue,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "US ${VocabularyCore.displayIpa(question.term.pronunciation.americanIPA, withSlashes = true)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.SansSerif,
                            color = Academic.Muted,
                        )
                        Text(
                            "UK ${VocabularyCore.displayIpa(question.term.pronunciation.britishIPA, withSlashes = true)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.SansSerif,
                            color = Academic.Muted,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { onSpeak("en-US") },
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null)
                            Text(" 美式发音")
                        }
                        OutlinedButton(
                            onClick = { onSpeak("en-GB") },
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null)
                            Text(" 英式发音")
                        }
                    }
                    HorizontalDivider(color = Academic.Grid)
                    RichMathText(
                        question.term.definition,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Academic.Ink,
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onSelfGrade(false) },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).bounceClick(!busy),
                        ) {
                            Icon(Icons.Outlined.Close, contentDescription = null, tint = Academic.Error)
                            Text(" 记错了·需复习", color = Academic.Error)
                        }
                        Button(
                            onClick = { onSelfGrade(true) },
                            enabled = !busy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 50.dp).bounceClick(!busy),
                        ) {
                            Icon(Icons.Outlined.Check, contentDescription = null)
                            Text(" 熟练答出")
                        }
                    }
                }
            }
        }
    }
}
