import SwiftUI

enum AppDestination: String, CaseIterable, Identifiable {
    case glossary
    case quiz
    case progress

    var id: String { rawValue }

    var title: String {
        switch self {
        case .glossary: "词汇"
        case .quiz: "检测"
        case .progress: "学习记录"
        }
    }

    var icon: String {
        switch self {
        case .glossary: "text.book.closed"
        case .quiz: "checkmark.circle"
        case .progress: "chart.bar.xaxis"
        }
    }

    var shortcut: KeyEquivalent {
        KeyEquivalent(Character(shortcutLabel))
    }

    var shortcutLabel: String {
        switch self {
        case .glossary: "1"
        case .quiz: "2"
        case .progress: "3"
        }
    }
}

struct RootView: View {
    @State private var selection = AppDestination.glossary

    var body: some View {
        destinationView(selection)
            .academicSoftScrollEdge()
            .safeAreaInset(edge: .top, spacing: 0) { UpdateProgressBanner() }
            .toolbar {
                ToolbarItem(placement: .principal) {
                    AppSectionPicker(selection: $selection)
                }

                ToolbarItem(placement: .primaryAction) {
                    SettingsLink {
                        Label("设置", systemImage: "gearshape")
                    }
                    .labelStyle(.iconOnly)
                    .help("设置发音、软件更新与本地数据")
                }
            }
            .tint(AcademicTheme.formulaBlue)
    }

    @ViewBuilder
    private func destinationView(_ destination: AppDestination) -> some View {
        switch destination {
        case .glossary:
            GlossaryView()
        case .quiz:
            QuizView()
        case .progress:
            ProgressDashboardView()
        }
    }
}

private struct AppSectionPicker: View {
    @Binding var selection: AppDestination
    @Namespace private var selectionNamespace

    var body: some View {
        HStack(spacing: 2) {
            ForEach(AppDestination.allCases) { destination in
                let isSelected = selection == destination
                Button {
                    withAnimation(.snappy(duration: 0.28)) {
                        selection = destination
                    }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: destination.icon)
                            .accessibilityHidden(true)
                        Text(destination.title)
                    }
                        .font(.subheadline.weight(.semibold))
                        .frame(minWidth: 92)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 6)
                        .foregroundStyle(
                            isSelected
                                ? Color.white
                                : AcademicTheme.inkNavy.opacity(0.78)
                        )
                        .background {
                            // A capsule inside a capsule, inset by the same
                            // 3 pt on every side, keeps the corners concentric.
                            if isSelected {
                                Capsule()
                                    .fill(AcademicTheme.formulaBlue)
                                    .matchedGeometryEffect(id: "selection", in: selectionNamespace)
                            }
                        }
                        .contentShape(Capsule())
                }
                .buttonStyle(.plain)
                .keyboardShortcut(destination.shortcut, modifiers: .command)
                .help("\(destination.title)（⌘\(destination.shortcutLabel)）")
                .accessibilityAddTraits(isSelected ? .isSelected : [])
            }
        }
        .padding(3)
        .modifier(SectionPickerSurface())
        .accessibilityElement(children: .contain)
        .accessibilityLabel("主要功能")
    }
}

/// macOS 26+ already sets toolbar items on Liquid Glass, so the picker adds no
/// second layer there; earlier systems get a material capsule of their own.
private struct SectionPickerSurface: ViewModifier {
    func body(content: Content) -> some View {
        if #available(macOS 26.0, *) {
            content
        } else {
            content.academicGlass(in: Capsule())
        }
    }
}
