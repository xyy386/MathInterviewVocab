package com.xingyiyao.mathinterviewvocab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import com.xingyiyao.mathinterviewvocab.core.QuizQuestion

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveQuiz(state: AppUiState, viewModel: AppViewModel) {
    val quiz = state.screen.quiz ?: return
    val question = state.currentQuestion ?: return
    val answered = quiz.selectedOptionID != null
    val correct = quiz.selectedOptionID == question.correctOptionID
    val isFlashcard = quiz.mode == "flashcard"
    var confirmEnd by remember { mutableStateOf(false) }

    BackHandler { confirmEnd = true }
    ReadingColumn(resetKey = question.id) {
        val subtitleText = buildString {
            append("第 ${quiz.index + 1} / ${quiz.questions.size} 题 · ")
            if (isFlashcard) append("面试闪卡自测 · ")
            append(if (question.direction == "zhToEn") "选择对应的英文术语" else "选择对应的中文术语")
        }
        SectionHeading("检测进行中", subtitleText)
        MasteryLine((quiz.index + if (answered) 1.0 else 0.0) / quiz.questions.size)

        if (isFlashcard) {
            FlashcardQuestionCard(
                question = question,
                busy = state.busy,
                isFavorite = question.term.id in state.progress.favoriteIDs,
                onToggleFavorite = { viewModel.toggleFavorite(question.term.id) },
                onSpeak = { accent -> viewModel.speak(question.term.speechText, accent) },
                onSelfGrade = { knewIt -> viewModel.answerFlashcard(knewIt) },
            )
            if (answered && !quiz.answerSaved) {
                AcademicCard {
                    Text(
                        if (state.busy) "正在保存答题记录…" else "此题尚未保存。请重试，保存成功后再继续。",
                        color = if (state.busy) Academic.Muted else Academic.Error,
                    )
                    if (!state.busy) OutlinedButton(
                        onClick = viewModel::retryAnswerSave,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("重试保存") }
                }
            }
        } else {
            QuizQuestionPromptCard(question = question, isFlashcard = false)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                question.options.forEachIndexed { index, term ->
                    val chosen = term.id == quiz.selectedOptionID
                    val right = term.id == question.correctOptionID
                    QuizOptionCard(
                        index = index,
                        label = if (question.direction == "zhToEn") term.english else term.chinese,
                        chosen = chosen,
                        right = right,
                        answered = answered,
                        enabled = !answered && !state.busy,
                        onSelect = { viewModel.answer(term.id) },
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = !isFlashcard && answered,
            enter = expandVertically(spring(dampingRatio = 0.76f, stiffness = 340f)) + fadeIn(tween(180)),
            exit = shrinkVertically() + fadeOut(),
        ) {
            AcademicCard {
                Text(
                    if (correct) "回答正确" else "再记一次",
                    color = if (correct) Academic.Success else Academic.Error,
                    style = MaterialTheme.typography.titleLarge,
                )
                RichMathText(
                    question.term.chinese,
                    style = MaterialTheme.typography.titleMedium,
                    color = Academic.Ink,
                )
                PronunciationPanel(
                    question.term,
                    onSpeak = { text, accent ->
                        if (accent == null) viewModel.speak(text) else viewModel.speak(text, accent)
                    },
                    onStop = viewModel::stopSpeech,
                    emphasizeImportant = false,
                )
                SelectableMathText(
                    question.term.definition,
                    color = Academic.Muted,
                    allowHorizontalScrollOverflow = true,
                )
                OutlinedButton(
                    onClick = { viewModel.toggleFavorite(question.term.id) },
                    enabled = !state.busy,
                    modifier = Modifier.heightIn(min = 48.dp).bounceClick(!state.busy),
                ) {
                    Icon(
                        if (question.term.id in state.progress.favoriteIDs) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                        contentDescription = null,
                    )
                    Text(if (question.term.id in state.progress.favoriteIDs) " 取消收藏" else " 收藏词汇")
                }
                if (!quiz.answerSaved) {
                    Text(
                        if (state.busy) "正在保存答题记录…" else "此题尚未保存。请重试，保存成功后再继续。",
                        color = if (state.busy) Academic.Muted else Academic.Error,
                    )
                    if (!state.busy) OutlinedButton(
                        onClick = viewModel::retryAnswerSave,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("重试保存") }
                }
                Button(
                    onClick = viewModel::nextQuestion,
                    enabled = quiz.answerSaved && !state.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).bounceClick(quiz.answerSaved && !state.busy),
                ) {
                    Text(if (quiz.index + 1 == quiz.questions.size) "查看结果" else "下一题")
                }
            }
        }
        TextButton(
            onClick = { confirmEnd = true },
            enabled = !state.busy,
            modifier = Modifier.heightIn(min = 48.dp),
        ) { Text("结束本次检测") }
    }
    if (confirmEnd) AlertDialog(
        onDismissRequest = { confirmEnd = false },
        title = { Text("结束检测？") },
        text = { Text("已成功保存的答题记录会保留。当前未完成的题目不计分。") },
        confirmButton = { TextButton(onClick = { confirmEnd = false; viewModel.finishQuiz() }) { Text("结束检测") } },
        dismissButton = { TextButton(onClick = { confirmEnd = false }) { Text("继续答题") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuizQuestionPromptCard(
    question: QuizQuestion,
    isFlashcard: Boolean = false,
) {
    AcademicCard {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TermBadge(question.term.subjectName, Academic.Blue)
            if (isFlashcard) TermBadge("面试闪卡", Academic.Blue)
        }
        RichMathText(
            if (question.direction == "zhToEn") question.term.chinese else question.term.english,
            style = MaterialTheme.typography.headlineMedium,
            fontFamily = if (question.direction == "zhToEn") FontFamily.Serif else FontFamily.SansSerif,
            color = if (question.direction == "zhToEn") Academic.Ink else Academic.Blue,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun QuizOptionCard(
    index: Int,
    label: String,
    chosen: Boolean,
    right: Boolean,
    answered: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val color = when {
        answered && right -> Academic.Success
        answered && chosen -> Academic.Error
        else -> Academic.Grid
    }
    val bgColor = if (answered && (right || chosen)) color.copy(alpha = 0.08f) else Academic.Surface
    Card(
        onClick = onSelect,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).bounceClick(enabled),
        shape = Academic.Shape,
        border = BorderStroke(if (answered && (right || chosen)) 1.5.dp else 1.dp, color),
        colors = CardDefaults.cardColors(
            containerColor = bgColor,
            disabledContainerColor = bgColor,
            disabledContentColor = Academic.Ink,
        ),
    ) {
        Row(Modifier.padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                ('A' + index).toString(),
                color = Academic.Blue,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RichMathText(
                    label,
                    fontWeight = FontWeight.Normal,
                    color = Academic.Ink,
                )
                if (answered && right) Text("正确答案", color = Academic.Success, style = MaterialTheme.typography.labelMedium)
                else if (answered && chosen) Text("你的选择", color = Academic.Error, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
