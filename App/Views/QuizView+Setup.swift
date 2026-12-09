import SwiftUI

extension QuizView {
    var setupView: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 20) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("用主动选择检验记忆")
                        .font(.system(.largeTitle, design: .serif, weight: .bold))
                        .foregroundStyle(AcademicTheme.inkNavy)
                    Text("每题四个选项，答题后立即查看释义和英文发音。")
                        .foregroundStyle(.secondary)
                }

                VStack(alignment: .leading, spacing: 16) {
                    QuizSettingLabel(title: "出题方向", icon: "arrow.left.arrow.right")
                    Picker("出题方向", selection: $direction) {
                        Text("中文 → 英文").tag(QuizDirection.zhToEn)
                        Text("英文 → 中文").tag(QuizDirection.enToZh)
                        Text("双向混合").tag(QuizDirection.mixed)
                    }
                    .pickerStyle(.segmented)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .academicCard()

                VStack(alignment: .leading, spacing: 14) {
                    QuizSettingLabel(title: "练习范围", icon: "scope")
                    LazyVGrid(columns: [GridItem(.adaptive(minimum: 145), spacing: 10)], spacing: 10) {
                        ForEach(QuizScope.allCases) { candidate in
                            ScopeButton(
                                scope: candidate,
                                count: count(for: candidate),
                                isSelected: scope == candidate
                            ) {
                                scope = candidate
                            }
                        }
                    }

                    if scope == .subject {
                        Picker("选择科目", selection: $selectedSubjectID) {
                            ForEach(library.subjects) { subject in
                                Text("\(subject.name)（\(count(forSubject: subject.id))）")
                                    .tag(subject.id)
                            }
                        }
                        .pickerStyle(.menu)
                    }
                }
                .academicCard()

                VStack(alignment: .leading, spacing: 16) {
                    QuizSettingLabel(title: "题目数量", icon: "number")
                    Picker("题目数量", selection: $questionLength) {
                        ForEach(QuizLength.allCases) { length in
                            Text(length.title).tag(length)
                        }
                    }
                    .pickerStyle(.segmented)

                    Toggle("包含已经掌握的词汇", isOn: $includeMastered)
                        .tint(AcademicTheme.formulaBlue)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .academicCard()

                if availableQuestionPool.isEmpty {
                    ContentUnavailableView(
                        "当前范围没有可练习的词汇",
                        systemImage: "tray",
                        description: Text(emptyScopeMessage)
                    )
                    .academicCard()
                } else {
                    Button(action: startQuiz) {
                        HStack {
                            Label("开始检测", systemImage: "play.fill")
                            Spacer()
                            Text("\(requestedQuestionCount) 题")
                                .font(.subheadline.monospacedDigit())
                                .opacity(0.82)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 5)
                    }
                    .buttonStyle(.borderedProminent)
                    .controlSize(.large)
                }
            }
            .academicContentColumn()
        }
    }
}
