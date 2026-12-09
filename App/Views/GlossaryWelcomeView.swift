import SwiftUI

struct GlossaryWelcomeView: View {
    @Environment(TermLibrary.self) var library
    @Environment(ProgressStore.self) var progress

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 26) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("数学专业面试")
                        .font(.system(.largeTitle, design: .serif, weight: .bold))
                        .foregroundStyle(AcademicTheme.inkNavy)
                    Text("英文专业词汇汇总")
                        .font(.system(.title, design: .serif, weight: .semibold))
                        .foregroundStyle(AcademicTheme.formulaBlue)
                    Text("从左侧选择一个词汇，查看规范英文、中文释义并播放发音。")
                        .foregroundStyle(.secondary)
                }

                HStack(spacing: 12) {
                    WelcomeMetric(value: "\(library.terms.count)", label: "全部词汇")
                    WelcomeMetric(value: "\(library.terms.filter(\.important).count)", label: "重点词汇")
                    WelcomeMetric(value: "\(progress.masteredIDs.count)", label: "已掌握")
                }

                VStack(alignment: .leading, spacing: 14) {
                    Text("五个学习板块")
                        .font(.headline)
                        .foregroundStyle(AcademicTheme.inkNavy)
                    ForEach(library.subjects) { subject in
                        HStack {
                            SectionBadge(subject.name)
                            Spacer()
                            Text("\(subject.count) 词")
                                .font(.subheadline.monospacedDigit())
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .academicCard()
            }
            .academicContentColumn()
        }
        .background(AcademicTheme.gridBlue.opacity(0.16))
    }
}

struct WelcomeMetric: View {
    let value: String
    let label: String

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(value)
                .font(.title.monospacedDigit().weight(.bold))
                .foregroundStyle(AcademicTheme.formulaBlue)
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .academicCard(contentPadding: 14)
    }
}
