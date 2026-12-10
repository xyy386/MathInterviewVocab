package com.xingyiyao.mathinterviewvocab.ui

import androidx.compose.runtime.Composable
import com.xingyiyao.mathinterviewvocab.AppUiState
import com.xingyiyao.mathinterviewvocab.AppViewModel

val QuizScopes = listOf(
    "important" to "重点词汇", "all" to "全部词汇", "subject" to "指定科目",
    "mistakes" to "错题复习", "favorites" to "我的收藏", "due" to "到期复习",
)
val QuizDirections = listOf("zhToEn" to "中文 → 英文", "enToZh" to "英文 → 中文", "mixed" to "双向混合")
val QuizPracticeModes = listOf(
    "choice" to ("四选一客观题" to "从 4 个干扰项中辨析准确术语"),
    "flashcard" to ("面试闪卡翻转自测" to "先主动口述回忆，再 3D 翻面核对并自评"),
)
val QuizLengths = listOf("ten" to "10 题", "twenty" to "20 题", "fifty" to "50 题", "all" to "全部")

@Composable
fun QuizScreen(state: AppUiState, viewModel: AppViewModel) {
    val quiz = state.screen.quiz
    when {
        quiz == null -> QuizSetup(state, viewModel)
        quiz.stage == "summary" -> QuizSummary(state, viewModel)
        else -> ActiveQuiz(state, viewModel)
    }
}
