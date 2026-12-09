import SwiftUI

struct QuizSettingLabel: View {
    let title: String
    let icon: String

    var body: some View {
        Label(title, systemImage: icon)
            .font(.headline)
            .foregroundStyle(AcademicTheme.inkNavy)
    }
}

struct ScopeButton: View {
    let scope: QuizScope
    let count: Int
    let isSelected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: scope.icon)
                    .frame(width: 20)
                VStack(alignment: .leading, spacing: 2) {
                    Text(scope.title)
                        .font(.subheadline.weight(.semibold))
                    Text("\(count) 个词")
                        .font(.caption.monospacedDigit())
                        .opacity(0.74)
                }
                Spacer(minLength: 0)
            }
            .foregroundStyle(isSelected ? Color.white : AcademicTheme.inkNavy)
            .padding(12)
            .background(
                isSelected ? AcademicTheme.formulaBlue : AcademicTheme.gridBlue.opacity(0.44),
                in: RoundedRectangle(cornerRadius: 12, style: .continuous)
            )
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

struct SummaryMetric: View {
    let value: String
    let label: String
    let tint: Color

    var body: some View {
        VStack(spacing: 5) {
            Text(value)
                .font(.title.monospacedDigit().weight(.bold))
                .foregroundStyle(tint)
            Text(label)
                .font(.caption)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity)
        .academicCard(contentPadding: 14)
    }
}
