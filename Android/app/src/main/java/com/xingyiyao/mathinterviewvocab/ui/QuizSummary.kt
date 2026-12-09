package com.xingyiyao.mathinterviewvocab.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuizSummary(state: AppUiState, viewModel: AppViewModel) {
    val quiz = state.screen.quiz ?: return
    val attempts = state.progress.attempts.filter { it.id in quiz.attemptIDs }
    val correctCount = attempts.count { it.selectedOptionID == it.correctOptionID }
    val wrongIDs = attempts.filter { it.selectedOptionID != it.correctOptionID }.map { it.termID }.toSet()
    val accuracy = if (attempts.isEmpty()) 0 else (100.0 * correctCount / attempts.size).roundToInt()
    BackHandler { viewModel.finishQuiz() }
    ReadingColumn {
        SectionHeading("检测完成", "每一次回忆，都让表达更清晰。")
        AcademicCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Metric(accuracy.toString() + "%", "本次正确率")
                Metric(correctCount.toString() + " / " + attempts.size, "答对题目")
                Metric(wrongIDs.size.toString(), "需要巩固")
            }
            Button(
                onClick = viewModel::finishQuiz,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).bounceClick(),
            ) {
                Text("返回检测设置")
            }
        }
        if (wrongIDs.isNotEmpty()) {
            Text("本次待巩固词汇", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            state.terms.filter { it.id in wrongIDs }.forEach { term ->
                Card(
                    onClick = { viewModel.selectTerm(term.id) },
                    shape = Academic.Shape,
                    colors = CardDefaults.cardColors(containerColor = Academic.Surface),
                    border = BorderStroke(1.dp, Academic.Grid),
                    modifier = Modifier.fillMaxWidth().bounceClick(),
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RichMathText(term.chinese, fontWeight = FontWeight.Bold, color = Academic.Ink)
                        RichMathText(
                            term.english,
                            color = Academic.Blue,
                            fontWeight = FontWeight.Normal,
                        )
                    }
                }
            }
        } else {
            AcademicCard {
                Text("本次全部答对", style = MaterialTheme.typography.titleMedium, color = Academic.Success)
                Text("可以尝试其他科目，或切换检测方向继续练习。", color = Academic.Muted)
            }
        }
    }
}
