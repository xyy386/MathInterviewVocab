package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel
import com.xingyiyao.mathinterviewvocab.core.QuizPreferences
import com.xingyiyao.mathinterviewvocab.core.VocabularyCore
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuizSetup(state: AppUiState, viewModel: AppViewModel) {
    val preferences = state.progress.quizPreferences
    val pool = VocabularyCore.makePool(state.terms, preferences, state.progress)
    val count = VocabularyCore.resolveQuestionCount(preferences.questionLength, pool.size)
    var modeRipple by remember { mutableIntStateOf(0) }
    var modeOrigin by remember { mutableIntStateOf(0) }
    var directionRipple by remember { mutableIntStateOf(0) }
    var directionOrigin by remember { mutableIntStateOf(0) }
    var scopeRipple by remember { mutableIntStateOf(0) }
    var scopeOrigin by remember { mutableIntStateOf(0) }

    fun save(value: QuizPreferences) { viewModel.setPreferences(value) }
    ReadingColumn {
        SectionHeading("检测", "支持四选一客观检测与面试闪卡 3D 翻转自测；每次答题立即保存到本机。")
        AcademicCard {
            Text("训练模式", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            QuizPracticeModes.forEachIndexed { index, (id, pair) ->
                val (label, subtitle) = pair
                ChoiceRow(
                    label = label,
                    selected = state.screen.quizPracticeMode == id,
                    onSelect = {
                        modeOrigin = index
                        modeRipple += 1
                        viewModel.setQuizPracticeMode(id)
                    },
                    enabled = !state.busy,
                    supporting = subtitle,
                    rippleSignal = modeRipple,
                    rippleDistance = abs(index - modeOrigin),
                )
            }
        }
        AcademicCard {
            Text("检测方向", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            QuizDirections.forEachIndexed { index, (id, label) ->
                ChoiceRow(
                    label = label,
                    selected = preferences.direction == id,
                    onSelect = {
                        directionOrigin = index
                        directionRipple += 1
                        save(preferences.copy(direction = id))
                    },
                    enabled = !state.busy,
                    rippleSignal = directionRipple,
                    rippleDistance = abs(index - directionOrigin),
                )
            }
        }
        AcademicCard {
            Text("检测范围", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            QuizScopes.forEachIndexed { index, (id, label) ->
                val available = VocabularyCore.makePool(state.terms, preferences.copy(scope = id), state.progress).size
                ChoiceRow(
                    label = label,
                    selected = preferences.scope == id,
                    onSelect = {
                        scopeOrigin = index
                        scopeRipple += 1
                        save(preferences.copy(scope = id))
                    },
                    enabled = !state.busy,
                    supporting = "可出题 $available 个词汇",
                    rippleSignal = scopeRipple,
                    rippleDistance = abs(index - scopeOrigin),
                )
            }
            if (preferences.scope == "subject") SubjectDropdown(
                subjects = state.orderedSubjects,
                selected = preferences.selectedSubjectID,
                onSelect = { id -> if (id != null) save(preferences.copy(selectedSubjectID = id)) },
                allowAll = false,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !state.busy) {
                        save(preferences.copy(includeMastered = !preferences.includeMastered))
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = preferences.includeMastered,
                    onCheckedChange = null,
                    enabled = !state.busy,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Text("包含已掌握词汇", Modifier.weight(1f), color = Academic.Ink)
            }
            Text(
                if (preferences.includeMastered) "范围中包含所有符合条件的词汇。"
                else "已从可出题数量中扣除已掌握词汇。",
                color = Academic.Muted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        AcademicCard {
            Text("题目数量（拖动滑杆或点击刻度）", style = MaterialTheme.typography.titleLarge, color = Academic.Ink)
            SnapPhysicsSlider(
                options = QuizLengths,
                selected = preferences.questionLength,
                onSelect = { save(preferences.copy(questionLength = it)) },
                enabled = !state.busy,
            )
            HorizontalDivider(color = Academic.Grid)
            Text("本次检测 $count 题", style = MaterialTheme.typography.titleMedium, color = Academic.Ink)
            if (count == 0) Text("当前范围没有可检测词汇。请选择其他范围，或包含已掌握词汇。", color = Academic.Muted)
            Button(
                onClick = { viewModel.startQuiz() },
                enabled = count > 0 && !state.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).bounceClick(count > 0 && !state.busy),
            ) {
                Text(if (state.busy) "正在保存…" else "开始检测")
            }
        }
    }
}
