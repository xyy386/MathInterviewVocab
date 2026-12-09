import Foundation

/// 词汇列表筛选条件。与 Windows `TermFilters`、Android `TermFilters` 的公共字段一致。
struct TermFilters: Hashable, Sendable {
    var query: String = ""
    var subjectID: String?
    var importantOnly = false
    var favoritesOnly = false
    var mistakesOnly = false
}

/// 词汇列表筛选规则，三端共享夹具 `Tests/Fixtures/rule-cases.json` 约束其行为。
enum TermFilter {
    /// 与 Windows `String.trim()`、Android `trimWhitespace` 一致：额外去掉 U+FEFF（BOM / 零宽不换行空格）。
    static let searchTrimCharacters = CharacterSet.whitespacesAndNewlines.union(CharacterSet(charactersIn: "\u{FEFF}"))

    static func filter(
        _ terms: [Term],
        filters: TermFilters,
        favoriteIDs: Set<Int>,
        wrongIDs: Set<Int>
    ) -> [Term] {
        let normalizedQuery = filters.query.trimmingCharacters(in: searchTrimCharacters)
        let mathQuery = MathTextDocument.searchText(normalizedQuery)
        // 与 Windows/Android 一致：空字符串科目视为“全部科目”。
        let subjectID = filters.subjectID.flatMap { $0.isEmpty ? nil : $0 }
        return terms.filter { term in
            let matchesSubject = subjectID == nil || term.subjectID == subjectID
            let matchesImportant = !filters.importantOnly || term.important
            let matchesFavorite = !filters.favoritesOnly || favoriteIDs.contains(term.id)
            let matchesMistake = !filters.mistakesOnly || wrongIDs.contains(term.id)
            let matchesSearch = normalizedQuery.isEmpty
                || term.chinese.localizedCaseInsensitiveContains(normalizedQuery)
                || term.english.localizedCaseInsensitiveContains(normalizedQuery)
                || term.definition.localizedCaseInsensitiveContains(normalizedQuery)
                || (!mathQuery.isEmpty && [term.chinese, term.english, term.definition].contains { MathTextDocument.searchText($0).contains(mathQuery) })

            return matchesSubject
                && matchesImportant
                && matchesFavorite
                && matchesMistake
                && matchesSearch
        }
    }
}
