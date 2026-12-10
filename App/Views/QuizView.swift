import SwiftUI

extension QuizScope {
    var title: String {
        switch self {
        case .important: "重点词汇"
        case .all: "全部词汇"
        case .subject: "指定科目"
        case .mistakes: "错题复习"
        case .favorites: "我的收藏"
        case .due: "到期复习"
        }
    }

    var icon: String {
        switch self {
        case .important: "bookmark.fill"
        case .all: "square.grid.2x2"
        case .subject: "books.vertical"
        case .mistakes: "arrow.counterclockwise"
        case .favorites: "star.fill"
        case .due: "clock"
        }
    }
}

extension QuizLength {
    var title: String {
        switch self {
        case .ten: "10 题"
        case .twenty: "20 题"
        case .fifty: "50 题"
        case .all: "全部"
        }
    }
}

enum QuizStage {
    case setup
    case active
    case summary
}

struct QuizView: View {
    @Environment(TermLibrary.self) var library
    @Environment(ProgressStore.self) var progress
    @Environment(SpeechService.self) var speech

    @State var stage: QuizStage = .setup
    @State var direction: QuizDirection = .mixed
    @State var scope: QuizScope = .important
    @State var selectedSubjectID = "analysis"
    @State var questionLength: QuizLength = .twenty
    @State var includeMastered = true

    @State var questions: [QuizQuestion] = []
    @State var questionIndex = 0
    @State var selectedOptionID: Int?
    @State var feedbackSelectedText = ""
    @State var answeredCount = 0
    @State var correctCount = 0
    @State var hasLoadedPreferences = false

    var body: some View {
        Group {
            switch stage {
            case .setup:
                setupView
            case .active:
                activeQuizView
            case .summary:
                summaryView
            }
        }
        .background(AcademicTheme.gridBlue.opacity(0.14))
        .background {
            WindowStudyShortcuts(isEnabled: stage == .active, scope: .quiz, handle: handleShortcut)
                .frame(width: 0, height: 0)
        }
        .onAppear(perform: loadPreferencesOnce)
        .onDisappear {
            feedbackSelectedText = ""
            speech.stop()
        }
    }

    var availableQuestionPool: [Term] {
        pool(for: scope)
    }

    func pool(for scope: QuizScope) -> [Term] {
        QuizPoolBuilder.makePool(
            from: library.terms,
            scope: scope,
            selectedSubjectID: selectedSubjectID,
            wrongIDs: progress.wrongIDs,
            favoriteIDs: progress.favoriteIDs,
            masteredIDs: progress.masteredIDs,
            includeMastered: includeMastered,
            srs: progress.srs
        )
    }

    func count(for scope: QuizScope) -> Int {
        pool(for: scope).count
    }

    func count(forSubject subjectID: String) -> Int {
        QuizPoolBuilder.makePool(
            from: library.terms,
            scope: .subject,
            selectedSubjectID: subjectID,
            wrongIDs: progress.wrongIDs,
            favoriteIDs: progress.favoriteIDs,
            masteredIDs: progress.masteredIDs,
            includeMastered: includeMastered
        ).count
    }

    var requestedQuestionCount: Int {
        questionLength.resolvedCount(availableCount: availableQuestionPool.count)
    }

    var emptyScopeMessage: String {
        switch scope {
        case .mistakes: "答错的词汇会自动出现在这里。"
        case .favorites: "先在词汇详情中收藏想要练习的术语。"
        case .due: "暂时没有到期的词汇。答过的词会按遗忘曲线自动排进复习。"
        default: "请开启“包含已经掌握的词汇”或选择其他范围。"
        }
    }

    func loadPreferencesOnce() {
        guard !hasLoadedPreferences else { return }
        hasLoadedPreferences = true
        direction = progress.quizPreferences.direction
        questionLength = progress.quizPreferences.questionLength
        includeMastered = progress.quizPreferences.includeMastered
        selectedSubjectID = progress.quizPreferences.selectedSubjectID
        scope = progress.quizPreferences.scope
    }

    func startQuiz() {
        let pool = availableQuestionPool
        guard !pool.isEmpty else {
            stage = .setup
            return
        }

        let requestedCount = questionLength.resolvedCount(availableCount: pool.count)
        // 到期复习：先截取最逾期的词条，再交给出题打乱顺序。
        let questionPool = scope == .due ? Array(pool.prefix(requestedCount)) : pool
        questions = QuizEngine().makeQuestions(
            from: questionPool,
            distractorsFrom: library.terms,
            count: requestedCount,
            direction: direction
        )
        guard !questions.isEmpty else {
            stage = .setup
            return
        }

        progress.updatePreferences(
            QuizPreferences(
                direction: direction,
                scope: scope,
                questionLength: questionLength,
                selectedSubjectID: selectedSubjectID,
                includeMastered: includeMastered
            )
        )
        questionIndex = 0
        selectedOptionID = nil
        feedbackSelectedText = ""
        answeredCount = 0
        correctCount = 0
        stage = .active
    }

    func select(_ optionID: Int, for question: QuizQuestion) {
        guard stage == .active, selectedOptionID == nil,
              questions.indices.contains(questionIndex),
              questions[questionIndex] == question,
              question.options.contains(where: { $0.id == optionID }) else { return }
        selectedOptionID = optionID
        answeredCount += 1
        if progress.recordAnswer(for: question, selectedOptionID: optionID) {
            correctCount += 1
        }
    }

    func advanceQuestion() {
        guard stage == .active, selectedOptionID != nil,
              questions.indices.contains(questionIndex) else { return }
        speech.stop()
        feedbackSelectedText = ""
        if questionIndex + 1 < questions.count {
            selectedOptionID = nil
            questionIndex += 1
        } else {
            stage = .summary
        }
    }

    func handleShortcut(_ shortcut: StudyShortcut) -> Bool {
        guard stage == .active, questions.indices.contains(questionIndex) else { return false }
        switch shortcut {
        case .answer(let index):
            let question = questions[questionIndex]
            if question.options.indices.contains(index) {
                select(question.options[index].id, for: question)
            }
            return true
        case .next, .advance:
            advanceQuestion()
            return true
        case .previous:
            return false
        }
    }
}
