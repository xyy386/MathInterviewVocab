import SwiftUI

extension QuizView {
    @ViewBuilder
    var activeQuizView: some View {
        if questions.indices.contains(questionIndex) {
            let question = questions[questionIndex]

            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack {
                        Text("第 \(questionIndex + 1) / \(questions.count) 题")
                            .font(.subheadline.monospacedDigit().weight(.semibold))
                            .foregroundStyle(AcademicTheme.formulaBlue)
                        Spacer()
                        Text("答对 \(correctCount)")
                            .font(.subheadline.monospacedDigit())
                            .foregroundStyle(.secondary)

                        Button("结束本轮") {
                            stage = .summary
                        }
                        .buttonStyle(.bordered)
                        .controlSize(.small)
                    }

                    ProgressView(value: Double(answeredCount), total: Double(max(questions.count, 1)))
                        .tint(AcademicTheme.formulaBlue)

                    Text("A–D／1–4 选择 · Enter／→／↓ 继续")
                        .font(.caption)
                        .foregroundStyle(.secondary)

                    VStack(alignment: .leading, spacing: 10) {
                        SectionBadge(
                            question.direction == .zhToEn ? "选择对应英文" : "选择对应中文",
                            systemImage: "questionmark"
                        )
                        RichMathText(source: prompt(for: question), size: 26, weight: .bold,
                            color: NSColor(AcademicTheme.inkNavy), serif: true)
                            .fixedSize(horizontal: false, vertical: true)
                            .accessibilityAddTraits(.isHeader)
                    }
                    .frame(maxWidth: .infinity, minHeight: 130, alignment: .leading)
                    .academicCard(emphasized: true)

                    VStack(spacing: 11) {
                        ForEach(Array(question.options.enumerated()), id: \.element.id) { index, option in
                            optionButton(
                                option,
                                index: index,
                                question: question
                            )
                        }
                    }

                    if let selectedOptionID {
                        answerFeedback(
                            question: question,
                            selectedOptionID: selectedOptionID
                        )
                    }
                }
                .academicContentColumn()
            }
            .id(question.id)
        } else {
            ContentUnavailableView(
                "无法生成题目",
                systemImage: "exclamationmark.triangle",
                description: Text("请返回并更换练习范围。")
            )
        }
    }

    func optionButton(
        _ option: Term,
        index: Int,
        question: QuizQuestion
    ) -> some View {
        let isCorrectOption = option.id == question.correctOptionID
        let isSelected = option.id == selectedOptionID

        return Button {
            select(option.id, for: question)
        } label: {
            HStack(spacing: 14) {
                Text(String(UnicodeScalar(65 + index)!))
                    .font(.headline.monospaced())
                    .frame(width: 30, height: 30)
                    .background(optionMarkerColor(isCorrect: isCorrectOption, isSelected: isSelected), in: Circle())
                    .foregroundStyle(selectedOptionID == nil ? AcademicTheme.formulaBlue : Color.white)

                RichMathText(source: answer(for: option, direction: question.direction), weight: .semibold,
                    color: NSColor(AcademicTheme.inkNavy), selectable: false)
                    .multilineTextAlignment(.leading)
                    .frame(maxWidth: .infinity, alignment: .leading)

                if selectedOptionID != nil && isCorrectOption {
                    Image(systemName: "checkmark.circle.fill")
                        .foregroundStyle(AcademicTheme.successGreen)
                } else if selectedOptionID != nil && isSelected {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(AcademicTheme.errorRed)
                }
            }
            .padding(14)
            .background(optionBackground(isCorrect: isCorrectOption, isSelected: isSelected))
            .overlay {
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(optionBorder(isCorrect: isCorrectOption, isSelected: isSelected), lineWidth: 1.5)
            }
            .clipShape(RoundedRectangle(cornerRadius: 14, style: .continuous))
        }
        .buttonStyle(.plain)
        .disabled(selectedOptionID != nil)
        .accessibilityLabel("选项 \(index + 1)，\(answer(for: option, direction: question.direction))")
    }

    func answerFeedback(
        question: QuizQuestion,
        selectedOptionID: Int
    ) -> some View {
        let isCorrect = selectedOptionID == question.correctOptionID

        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                Label(
                    isCorrect ? "回答正确" : "回答错误",
                    systemImage: isCorrect ? "checkmark.circle.fill" : "xmark.circle.fill"
                )
                .font(.headline)
                .foregroundStyle(isCorrect ? AcademicTheme.successGreen : AcademicTheme.errorRed)

                Spacer()
            }

            Text(question.term.chinese)
                .font(.title3.weight(.semibold))
                .foregroundStyle(AcademicTheme.inkNavy)

            SelectablePronunciationText(
                text: question.term.english,
                selectedText: $feedbackSelectedText
            ) { selection in
                speech.speak(text: selection)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            PronunciationPanel(term: question.term, compact: true)

            HStack(spacing: 10) {
                Button {
                    speech.speak(question.term)
                } label: {
                    Label("朗读完整词组", systemImage: "speaker.wave.2.fill")
                }
                .buttonStyle(.bordered)

                Button {
                    if SpeechSelectionSanitizer.sanitize(
                        feedbackSelectedText
                    ) != nil {
                        speech.speak(text: feedbackSelectedText)
                    }
                } label: {
                    Label("朗读所选", systemImage: "text.cursor")
                }
                .buttonStyle(.bordered)
                .disabled(
                    SpeechSelectionSanitizer.sanitize(feedbackSelectedText) == nil
                )
                .help(
                    SpeechSelectionSanitizer.sanitize(feedbackSelectedText) == nil
                        ? "先双击单词或拖动选择一段英文"
                        : "朗读：\(feedbackSelectedText)"
                )
            }

            RichMathText(source: question.term.definition, color: NSColor(AcademicTheme.inkNavy).withAlphaComponent(0.88))

            Button(action: advanceQuestion) {
                Label(
                    questionIndex + 1 == questions.count ? "查看结果" : "下一题",
                    systemImage: "arrow.right"
                )
                .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
        }
        .academicCard(emphasized: true)
    }

    func prompt(for question: QuizQuestion) -> String {
        question.direction == .zhToEn
            ? question.term.chinese
            : question.term.english
    }

    func answer(for option: Term, direction: QuizDirection) -> String {
        direction == .zhToEn
            ? option.english
            : option.chinese
    }

    func optionMarkerColor(isCorrect: Bool, isSelected: Bool) -> Color {
        guard selectedOptionID != nil else { return AcademicTheme.gridBlue.opacity(0.72) }
        if isCorrect { return AcademicTheme.successGreen }
        if isSelected { return AcademicTheme.errorRed }
        return AcademicTheme.inkNavy.opacity(0.42)
    }

    func optionBackground(isCorrect: Bool, isSelected: Bool) -> Color {
        guard selectedOptionID != nil else { return AcademicTheme.paperWhite }
        if isCorrect { return AcademicTheme.successGreen.opacity(0.10) }
        if isSelected { return AcademicTheme.errorRed.opacity(0.10) }
        return AcademicTheme.paperWhite.opacity(0.72)
    }

    func optionBorder(isCorrect: Bool, isSelected: Bool) -> Color {
        guard selectedOptionID != nil else { return AcademicTheme.gridBlue }
        if isCorrect { return AcademicTheme.successGreen }
        if isSelected { return AcademicTheme.errorRed }
        return AcademicTheme.gridBlue.opacity(0.72)
    }
}
