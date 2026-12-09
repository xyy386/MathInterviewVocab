import SwiftUI

struct GlossaryView: View {
    @Environment(TermLibrary.self) var library
    @Environment(ProgressStore.self) var progress
    @Environment(SpeechService.self) var speech

    @State var searchText = ""
    @State var selectedSubjectID: String?
    @State var importantOnly = false
    @State var favoritesOnly = false
    @State var mistakesOnly = false
    @State var columnVisibility = NavigationSplitViewVisibility.all
    @State var selectedTermID: Int?

    var filteredTerms: [Term] {
        TermFilter.filter(
            library.terms,
            filters: TermFilters(
                query: searchText,
                subjectID: selectedSubjectID,
                importantOnly: importantOnly,
                favoritesOnly: favoritesOnly,
                mistakesOnly: mistakesOnly
            ),
            favoriteIDs: progress.favoriteIDs,
            wrongIDs: progress.wrongIDs
        )
    }

    var visibleTermIDs: [Int] {
        library.subjects.flatMap { subject in
            filteredTerms.filter { $0.subjectID == subject.id }.map(\.id)
        }
    }

    var body: some View {
        Group {
            if let loadError = library.loadError {
                ContentUnavailableView(
                    "词汇数据无法载入",
                    systemImage: "exclamationmark.triangle",
                    description: Text(loadError)
                )
            } else {
                glossaryContent
            }
        }
        .tint(AcademicTheme.formulaBlue)
    }

    var glossaryContent: some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            VStack(spacing: 0) {
                filterStrip
                Divider()
                termList(selection: $selectedTermID)
            }
            .navigationTitle("专业词汇")
            .navigationSplitViewColumnWidth(min: 320, ideal: 380, max: 460)
        } detail: {
            if let selectedTermID,
               let term = library.term(id: selectedTermID) {
                TermDetailView(term: term)
                    .id(term.id)
            } else {
                GlossaryWelcomeView()
            }
        }
        .background {
            WindowStudyShortcuts { shortcut in
                guard shortcut == .previous || shortcut == .next else { return false }
                if let nextID = StudyShortcut.adjacentID(
                    in: visibleTermIDs, selectedID: selectedTermID, direction: shortcut
                ), nextID != selectedTermID {
                    speech.stop()
                    selectedTermID = nextID
                }
                return true
            }
            .frame(width: 0, height: 0)
        }
        .onChange(of: filteredTerms.map(\.id)) { _, visibleIDs in
            if let selectedTermID, !visibleIDs.contains(selectedTermID) {
                self.selectedTermID = nil
            }
        }
        .navigationSplitViewStyle(.balanced)
    }

    var activeFilterCount: Int {
        [importantOnly, favoritesOnly, mistakesOnly].filter { $0 }.count
            + (selectedSubjectID == nil ? 0 : 1)
    }

    var toggleFilterCount: Int {
        [importantOnly, favoritesOnly, mistakesOnly].filter { $0 }.count
    }

    func termList(selection: Binding<Int?>) -> some View {
        ScrollViewReader { proxy in
            List(selection: selection) {
                learningHeader

                if filteredTerms.isEmpty {
                    ContentUnavailableView(
                        "没有符合条件的词汇",
                        systemImage: "text.magnifyingglass",
                        description: Text("请更换搜索内容、科目或筛选条件。")
                    )
                } else {
                    ForEach(library.subjects) { subject in
                        let subjectTerms = filteredTerms.filter { $0.subjectID == subject.id }
                        if !subjectTerms.isEmpty {
                            Section(subject.name) {
                                ForEach(subjectTerms) { term in
                                    TermRow(
                                        term: term,
                                        isSelected: selectedTermID == term.id
                                    )
                                    .tag(term.id)
                                    .id(term.id)
                                }
                            }
                        }
                    }
                }
            }
            .listStyle(.sidebar)
            .task(id: selectedTermID) {
                // 等列表完成本轮选中更新，避免重入 NSTableView 的 delegate。
                await Task.yield()
                guard !Task.isCancelled, let selectedTermID else { return }
                proxy.scrollTo(selectedTermID)
            }
            .task(id: columnVisibility) {
                await Task.yield()
                guard !Task.isCancelled, columnVisibility != .detailOnly,
                      let selectedTermID else { return }
                proxy.scrollTo(selectedTermID)
            }
        }
    }

    var learningHeader: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                VStack(alignment: .leading, spacing: 3) {
                    Text("知识坐标")
                        .font(.headline)
                        .foregroundStyle(AcademicTheme.inkNavy)
                    Text("已掌握 \(progress.masteredIDs.count) 个词汇")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Text("\(Int(masteryProgress * 100))%")
                    .font(.title3.monospacedDigit().weight(.semibold))
                    .foregroundStyle(AcademicTheme.formulaBlue)
            }

            KnowledgeAxis(progress: masteryProgress)
        }
        .academicCard(contentPadding: 16)
        .listRowInsets(EdgeInsets(top: 12, leading: 14, bottom: 12, trailing: 14))
        .listRowBackground(Color.clear)
    }

    var masteryProgress: Double {
        guard !library.terms.isEmpty else { return 0 }
        return Double(progress.masteredIDs.count) / Double(library.terms.count)
    }
}
