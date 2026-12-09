import SwiftUI

struct TermRow: View {
    @Environment(ProgressStore.self) var progress
    let term: Term
    let isSelected: Bool

    var body: some View {
        HStack(spacing: 12) {
            Text("\(term.id)")
                .font(.caption.monospacedDigit().weight(.semibold))
                .foregroundStyle(
                    isSelected ? Color.white.opacity(0.90) : AcademicTheme.formulaBlue
                )
                .frame(width: 30, alignment: .trailing)

            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(term.chinese)
                        .font(.body.weight(term.important ? .bold : .medium))
                        .foregroundStyle(isSelected ? Color.white : AcademicTheme.inkNavy)

                    if term.important {
                        Text("重点")
                            .font(.caption2.weight(.bold))
                            .foregroundStyle(
                                isSelected ? Color.white.opacity(0.86) : AcademicTheme.formulaBlue
                            )
                    }
                }

                RichMathText(source: term.english, size: 12,
                    color: isSelected ? NSColor.white.withAlphaComponent(0.82) : .secondaryLabelColor, selectable: false)
                    .lineLimit(2)
                    .environment(\.locale, Locale(identifier: "en"))
            }

            Spacer(minLength: 4)

            HStack(spacing: 6) {
                if progress.isFavorite(term.id) {
                    Image(systemName: "star.fill")
                        .foregroundStyle(AcademicTheme.formulaBlue)
                        .accessibilityLabel("已收藏")
                }

                if progress.isMastered(term.id) {
                    Image(systemName: "checkmark.seal.fill")
                        .foregroundStyle(AcademicTheme.successGreen)
                        .accessibilityLabel("已掌握")
                } else if progress.isWrong(term.id) {
                    Image(systemName: "arrow.counterclockwise.circle.fill")
                        .foregroundStyle(AcademicTheme.errorRed)
                        .accessibilityLabel("待复习")
                }
            }
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }
}
