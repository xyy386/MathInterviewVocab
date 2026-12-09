import SwiftUI

extension GlossaryView {
    var filterStrip: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(AcademicTheme.inkNavy.opacity(0.52))

                TextField("搜索中文、英文或释义", text: $searchText)
                    .textFieldStyle(.plain)

                if !searchText.isEmpty {
                    Button {
                        searchText = ""
                    } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(.tertiary)
                    }
                    .buttonStyle(.plain)
                    .help("清除搜索")
                }
            }
            .padding(.horizontal, 10)
            .frame(height: 30)
            .background(Color.white.opacity(0.78), in: RoundedRectangle(cornerRadius: 8, style: .continuous))
            .overlay {
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .stroke(AcademicTheme.gridBlue, lineWidth: 1)
            }

            HStack(spacing: 8) {
                Picker("科目", selection: $selectedSubjectID) {
                    Text("全部科目（\(library.terms.count)）")
                        .tag(String?.none)

                    ForEach(library.subjects) { subject in
                        Text("\(subject.name)（\(subject.count)）")
                            .tag(Optional(subject.id))
                    }
                }
                .labelsHidden()
                .pickerStyle(.menu)
                .frame(maxWidth: .infinity, alignment: .leading)

                Menu {
                    Toggle("仅看重点", isOn: $importantOnly)
                    Toggle("仅看收藏", isOn: $favoritesOnly)
                    Toggle("仅看错题", isOn: $mistakesOnly)

                    Divider()

                    Button("清除筛选") {
                        importantOnly = false
                        favoritesOnly = false
                        mistakesOnly = false
                        selectedSubjectID = nil
                    }
                    .disabled(activeFilterCount == 0)
                } label: {
                    Label(
                        toggleFilterCount == 0 ? "筛选" : "筛选 \(toggleFilterCount)",
                        systemImage: toggleFilterCount == 0
                            ? "line.3.horizontal.decrease"
                            : "line.3.horizontal.decrease.circle.fill"
                    )
                    .font(.subheadline.weight(.semibold))
                }
                .menuStyle(.button)
                .fixedSize()
            }

            Text("显示 \(filteredTerms.count) / \(library.terms.count) 个词汇")
                .font(.caption.monospacedDigit().weight(.medium))
                .foregroundStyle(AcademicTheme.inkNavy.opacity(0.62))
        }
        .padding(14)
        .background(AcademicTheme.paperWhite.opacity(0.96))
    }
}
