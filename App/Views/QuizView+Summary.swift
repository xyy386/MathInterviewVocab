import SwiftUI

extension QuizView {
    var summaryView: some View {
        ScrollView {
            VStack(spacing: 22) {
                Image(systemName: resultIcon)
                    .font(.system(size: 58, weight: .semibold))
                    .foregroundStyle(resultColor)

                VStack(spacing: 6) {
                    Text(resultTitle)
                        .font(.system(.largeTitle, design: .serif, weight: .bold))
                        .foregroundStyle(AcademicTheme.inkNavy)
                    Text(answeredCount == 0 ? "本轮尚未作答" : "本轮完成 \(answeredCount) 题")
                        .foregroundStyle(.secondary)
                }

                HStack(spacing: 12) {
                    SummaryMetric(value: "\(correctCount)", label: "答对", tint: AcademicTheme.successGreen)
                    SummaryMetric(value: "\(max(answeredCount - correctCount, 0))", label: "答错", tint: AcademicTheme.errorRed)
                    SummaryMetric(value: "\(accuracyPercentage)%", label: "正确率", tint: AcademicTheme.formulaBlue)
                }

                VStack(spacing: 12) {
                    Button {
                        startQuiz()
                    } label: {
                        Label("再来一轮", systemImage: "arrow.clockwise")
                            .frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)

                    if !progress.wrongIDs.isEmpty {
                        Button {
                            scope = .mistakes
                            startQuiz()
                        } label: {
                            Label("复习当前错题（\(progress.wrongIDs.count)）", systemImage: "arrow.counterclockwise")
                                .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.bordered)
                        .controlSize(.large)
                    }

                    Button("返回设置") {
                        stage = .setup
                    }
                    .buttonStyle(.plain)
                    .foregroundStyle(AcademicTheme.formulaBlue)
                }
                .frame(maxWidth: 520)
            }
            .academicContentColumn(verticalPadding: 32)
        }
    }

    var accuracyPercentage: Int {
        guard answeredCount > 0 else { return 0 }
        return Int((Double(correctCount) / Double(answeredCount) * 100).rounded())
    }

    var resultTitle: String {
        guard answeredCount > 0 else { return "准备好后再开始" }
        return switch accuracyPercentage {
        case 90...: "掌握得很扎实"
        case 70...: "再复习一轮就更稳了"
        default: "从错题开始巩固"
        }
    }

    var resultIcon: String {
        guard answeredCount > 0 else { return "pause.circle.fill" }
        return switch accuracyPercentage {
        case 90...: "checkmark.seal.fill"
        case 70...: "chart.line.uptrend.xyaxis"
        default: "arrow.counterclockwise.circle.fill"
        }
    }

    var resultColor: Color {
        guard answeredCount > 0 else { return AcademicTheme.formulaBlue }
        return switch accuracyPercentage {
        case 90...: AcademicTheme.successGreen
        case 70...: AcademicTheme.formulaBlue
        default: AcademicTheme.errorRed
        }
    }
}
