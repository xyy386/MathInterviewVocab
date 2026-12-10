import Foundation
import Observation

struct QuizAttempt: Codable, Identifiable, Hashable, Sendable {
    let id: UUID
    let termID: Int
    let direction: QuizDirection
    let selectedOptionID: Int
    let correctOptionID: Int
    let answeredAt: Date

    var isCorrect: Bool {
        selectedOptionID == correctOptionID
    }

    init(
        id: UUID = UUID(),
        termID: Int,
        direction: QuizDirection,
        selectedOptionID: Int,
        correctOptionID: Int,
        answeredAt: Date = Date()
    ) {
        self.id = id
        self.termID = termID
        self.direction = direction
        self.selectedOptionID = selectedOptionID
        self.correctOptionID = correctOptionID
        self.answeredAt = answeredAt
    }
}

enum QuizScope: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case important
    case all
    case subject
    case mistakes
    case favorites
    case due

    var id: String { rawValue }
}

enum QuizLength: String, Codable, CaseIterable, Identifiable, Hashable, Sendable {
    case ten
    case twenty
    case fifty
    case all

    var id: String { rawValue }

    func resolvedCount(availableCount: Int) -> Int {
        let fixedCount: Int? = switch self {
        case .ten: 10
        case .twenty: 20
        case .fifty: 50
        case .all: nil
        }
        return min(fixedCount ?? availableCount, availableCount)
    }

    fileprivate init(legacyQuestionCount: Int) {
        self = switch legacyQuestionCount {
        case 10: .ten
        case 50: .fifty
        case 326: .all
        default: .twenty
        }
    }
}

struct QuizPreferences: Codable, Hashable, Sendable {
    var direction: QuizDirection
    var scope: QuizScope
    var questionLength: QuizLength
    var selectedSubjectID: String
    var includeMastered: Bool

    init(
        direction: QuizDirection = .mixed,
        scope: QuizScope = .important,
        questionLength: QuizLength = .twenty,
        selectedSubjectID: String = "analysis",
        includeMastered: Bool = true
    ) {
        self.direction = direction
        self.scope = scope
        self.questionLength = questionLength
        self.selectedSubjectID = selectedSubjectID
        self.includeMastered = includeMastered
    }

    private enum CodingKeys: String, CodingKey {
        case direction
        case scope
        case questionLength
        case selectedSubjectID
        case includeMastered

        // Legacy keys retained for read compatibility with version 1.0.
        case questionCount
        case selectedSubjectIDs
        case importantOnly
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)

        direction = try container.decodeIfPresent(
            QuizDirection.self,
            forKey: .direction
        ) ?? .mixed
        includeMastered = try container.decodeIfPresent(
            Bool.self,
            forKey: .includeMastered
        ) ?? true

        let legacySubjects = try container.decodeIfPresent(
            Set<String>.self,
            forKey: .selectedSubjectIDs
        ) ?? []
        selectedSubjectID = try container.decodeIfPresent(
            String.self,
            forKey: .selectedSubjectID
        ) ?? legacySubjects.sorted().first ?? "analysis"

        if let storedScope = try container.decodeIfPresent(
            QuizScope.self,
            forKey: .scope
        ) {
            scope = storedScope
        } else if !legacySubjects.isEmpty {
            scope = .subject
        } else {
            let legacyImportantOnly = try container.decodeIfPresent(
                Bool.self,
                forKey: .importantOnly
            ) ?? true
            scope = legacyImportantOnly ? .important : .all
        }

        if let storedLength = try container.decodeIfPresent(
            QuizLength.self,
            forKey: .questionLength
        ) {
            questionLength = storedLength
        } else {
            let legacyCount = try container.decodeIfPresent(
                Int.self,
                forKey: .questionCount
            ) ?? 20
            questionLength = QuizLength(legacyQuestionCount: legacyCount)
        }
    }

    func encode(to encoder: Encoder) throws {
        var container = encoder.container(keyedBy: CodingKeys.self)
        try container.encode(direction, forKey: .direction)
        try container.encode(scope, forKey: .scope)
        try container.encode(questionLength, forKey: .questionLength)
        try container.encode(selectedSubjectID, forKey: .selectedSubjectID)
        try container.encode(includeMastered, forKey: .includeMastered)
    }
}

@MainActor
@Observable
final class ProgressStore {
    private(set) var attempts: [QuizAttempt]
    private(set) var favoriteIDs: Set<Int>
    private(set) var correctStreak: [Int: Int]
    private(set) var wrongIDs: Set<Int>
    private(set) var masteredIDs: Set<Int>
    /// 间隔复习排期，见 docs/RULES-CONTRACT.md。
    private(set) var srs: [Int: SrsState]
    private(set) var lastPersistenceError: String?

    var quizPreferences: QuizPreferences {
        didSet {
            persist()
        }
    }

    @ObservationIgnored
    private let fileURL: URL

    @ObservationIgnored
    private let fileManager: FileManager

    init(
        fileURL: URL? = nil,
        fileManager: FileManager = .default
    ) {
        self.fileManager = fileManager
        self.fileURL = fileURL ?? Self.defaultFileURL(using: fileManager)

        do {
            let payload = try Self.load(
                from: self.fileURL,
                using: fileManager
            )
            attempts = payload.attempts
            favoriteIDs = payload.favoriteIDs
            correctStreak = payload.correctStreak
            wrongIDs = payload.wrongIDs
            masteredIDs = payload.masteredIDs
            srs = payload.srs ?? [:]
            quizPreferences = payload.quizPreferences
            lastPersistenceError = nil
        } catch {
            let payload = ProgressSnapshot()
            attempts = payload.attempts
            favoriteIDs = payload.favoriteIDs
            correctStreak = payload.correctStreak
            wrongIDs = payload.wrongIDs
            masteredIDs = payload.masteredIDs
            srs = [:]
            quizPreferences = payload.quizPreferences
            lastPersistenceError = error.localizedDescription
        }
    }

    var storageURL: URL {
        fileURL
    }

    func isFavorite(_ termID: Int) -> Bool {
        favoriteIDs.contains(termID)
    }

    func isWrong(_ termID: Int) -> Bool {
        wrongIDs.contains(termID)
    }

    func isMastered(_ termID: Int) -> Bool {
        masteredIDs.contains(termID)
    }

    @discardableResult
    func toggleFavorite(_ termID: Int) -> Bool {
        let isNowFavorite: Bool

        if favoriteIDs.remove(termID) != nil {
            isNowFavorite = false
        } else {
            favoriteIDs.insert(termID)
            isNowFavorite = true
        }

        persist()
        return isNowFavorite
    }

    func setFavorite(_ isFavorite: Bool, for termID: Int) {
        if isFavorite {
            favoriteIDs.insert(termID)
        } else {
            favoriteIDs.remove(termID)
        }
        persist()
    }

    func updatePreferences(_ preferences: QuizPreferences) {
        quizPreferences = preferences
    }

    @discardableResult
    func recordAnswer(
        for question: QuizQuestion,
        selectedOptionID: Int,
        answeredAt: Date = Date()
    ) -> Bool {
        let attempt = QuizAttempt(
            termID: question.term.id,
            direction: question.direction,
            selectedOptionID: selectedOptionID,
            correctOptionID: question.correctOptionID,
            answeredAt: answeredAt
        )
        recordAttempt(attempt)
        return attempt.isCorrect
    }

    func recordAttempt(_ attempt: QuizAttempt) {
        var snapshot = self.snapshot
        snapshot.apply(attempt)
        restore(snapshot)
        persist()
    }

    /// 有排期且已到期的词条编号，最逾期优先，同时刻按编号。
    func dueTermIDs(at date: Date = Date()) -> [Int] {
        srs.filter { SpacedRepetition.isDue($0.value, at: date) }
            .sorted { ($0.value.due, $0.key) < ($1.value.due, $1.key) }
            .map(\.key)
    }

    /// 下一个尚未到期的复习时刻。
    func nextDueDate(after date: Date = Date()) -> Date? {
        srs.values.map(\.due).filter { $0 > date }.min()
    }

    /// 导出当前学习记录（与 progress.json 同一格式）。
    func exportData() throws -> Data {
        try Self.encoder.encode(snapshot)
    }

    struct ImportSummary: Equatable {
        let addedAttempts: Int
        let totalAttempts: Int
        let backupURL: URL?
    }

    /// 校验并合并另一台设备导出的学习记录；写入前先备份本机文件。
    @discardableResult
    func importMerging(_ data: Data, validTermIDs: Set<Int>, now: Date = Date()) throws -> ImportSummary {
        let imported: ProgressSnapshot
        do {
            imported = try Self.decode(data, now: now)
            try imported.validate(termIDs: validTermIDs)
        } catch let error as ProgressImportError {
            throw error
        } catch {
            throw ProgressImportError.invalid(error.localizedDescription)
        }
        let (merged, added) = ProgressSnapshot.merge(local: snapshot, imported: imported)
        var backupURL: URL?
        if fileManager.fileExists(atPath: fileURL.path) {
            let backup = fileURL.deletingLastPathComponent()
                .appendingPathComponent("\(fileURL.lastPathComponent).backup-\(Int(now.timeIntervalSince1970 * 1000))-\(UUID().uuidString.prefix(8))")
            try fileManager.copyItem(at: fileURL, to: backup)
            backupURL = backup
        }
        let previous = snapshot
        restore(merged)
        do {
            try save()
        } catch {
            restore(previous)
            lastPersistenceError = error.localizedDescription
            throw error
        }
        return ImportSummary(addedAttempts: added, totalAttempts: merged.attempts.count, backupURL: backupURL)
    }

    private var snapshot: ProgressSnapshot {
        ProgressSnapshot(
            attempts: attempts,
            favoriteIDs: favoriteIDs,
            correctStreak: correctStreak,
            wrongIDs: wrongIDs,
            masteredIDs: masteredIDs,
            quizPreferences: quizPreferences,
            srs: srs
        )
    }

    private func restore(_ value: ProgressSnapshot) {
        attempts = value.attempts
        favoriteIDs = value.favoriteIDs
        correctStreak = value.correctStreak
        wrongIDs = value.wrongIDs
        masteredIDs = value.masteredIDs
        srs = value.srs ?? [:]
        if quizPreferences != value.quizPreferences {
            quizPreferences = value.quizPreferences
        }
    }

    func reset(keepingPreferences: Bool = false) {
        attempts.removeAll()
        favoriteIDs.removeAll()
        correctStreak.removeAll()
        wrongIDs.removeAll()
        masteredIDs.removeAll()
        srs.removeAll()

        if keepingPreferences {
            persist()
        } else {
            quizPreferences = QuizPreferences()
        }
    }

    private static var encoder: JSONEncoder {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return encoder
    }

    func save() throws {
        let payload = snapshot
        let encoder = Self.encoder

        let parentDirectory = fileURL.deletingLastPathComponent()
        try fileManager.createDirectory(
            at: parentDirectory,
            withIntermediateDirectories: true
        )
        let data = try encoder.encode(payload)
        try data.write(to: fileURL, options: .atomic)
        lastPersistenceError = nil
    }

    private func persist() {
        do {
            try save()
        } catch {
            lastPersistenceError = error.localizedDescription
        }
    }

    private static func defaultFileURL(using fileManager: FileManager) -> URL {
        let fallbackDirectory = URL(
            fileURLWithPath: NSTemporaryDirectory(),
            isDirectory: true
        )
        let baseDirectory = (
            try? fileManager.url(
                for: .applicationSupportDirectory,
                in: .userDomainMask,
                appropriateFor: nil,
                create: true
            )
        ) ?? fallbackDirectory

        return baseDirectory
            .appendingPathComponent("MathInterviewVocab", isDirectory: true)
            .appendingPathComponent("progress.json", isDirectory: false)
    }

    private static func load(
        from fileURL: URL,
        using fileManager: FileManager
    ) throws -> ProgressSnapshot {
        guard fileManager.fileExists(atPath: fileURL.path) else {
            return ProgressSnapshot(srs: [:])
        }

        return try decode(Data(contentsOf: fileURL), now: Date())
    }

    /// 解码学习记录；接受带小数秒的时间，没有排期字段的旧文件按契约迁移。
    nonisolated static func decode(_ data: Data, now: Date) throws -> ProgressSnapshot {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = FlexibleISO8601.decodingStrategy
        var snapshot = try decoder.decode(ProgressSnapshot.self, from: data)
        if snapshot.srs == nil {
            snapshot.srs = ProgressSnapshot.migrateLegacyMastery(attempts: snapshot.attempts, masteredIDs: snapshot.masteredIDs, now: now)
        }
        return snapshot
    }
}

/// progress.json 的完整内容；三端字段一致。
struct ProgressSnapshot: Codable, Equatable {
    var attempts: [QuizAttempt]
    var favoriteIDs: Set<Int>
    var correctStreak: [Int: Int]
    var wrongIDs: Set<Int>
    var masteredIDs: Set<Int>
    var quizPreferences: QuizPreferences
    /// nil 表示旧文件没有排期字段，解码后会按契约补齐。
    var srs: [Int: SrsState]?

    init(
        attempts: [QuizAttempt] = [],
        favoriteIDs: Set<Int> = [],
        correctStreak: [Int: Int] = [:],
        wrongIDs: Set<Int> = [],
        masteredIDs: Set<Int> = [],
        quizPreferences: QuizPreferences = QuizPreferences(),
        srs: [Int: SrsState]? = nil
    ) {
        self.attempts = attempts
        self.favoriteIDs = favoriteIDs
        self.correctStreak = correctStreak
        self.wrongIDs = wrongIDs
        self.masteredIDs = masteredIDs
        self.quizPreferences = quizPreferences
        self.srs = srs
    }

    private enum CodingKeys: String, CodingKey {
        case attempts
        case favoriteIDs
        case correctStreak
        case wrongIDs
        case masteredIDs
        case quizPreferences
        case srs
    }

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)

        attempts = try container.decodeIfPresent(
            [QuizAttempt].self,
            forKey: .attempts
        ) ?? []
        favoriteIDs = try container.decodeIfPresent(
            Set<Int>.self,
            forKey: .favoriteIDs
        ) ?? []
        correctStreak = try container.decodeIfPresent(
            [Int: Int].self,
            forKey: .correctStreak
        ) ?? [:]
        wrongIDs = try container.decodeIfPresent(
            Set<Int>.self,
            forKey: .wrongIDs
        ) ?? []
        masteredIDs = try container.decodeIfPresent(
            Set<Int>.self,
            forKey: .masteredIDs
        ) ?? []
        quizPreferences = try container.decodeIfPresent(
            QuizPreferences.self,
            forKey: .quizPreferences
        ) ?? QuizPreferences()
        srs = try container.decodeIfPresent(
            [Int: SrsState].self,
            forKey: .srs
        )
    }

    /// 记录一次作答：错题本按连续答对数，已掌握按复习间隔。
    mutating func apply(_ attempt: QuizAttempt) {
        attempts.append(attempt)
        let termID = attempt.termID
        if attempt.isCorrect {
            let previous = correctStreak[termID] ?? 0
            let streak = previous == Int.max ? Int.max : previous + 1
            correctStreak[termID] = streak
            if streak >= 2 { wrongIDs.remove(termID) }
        } else {
            correctStreak[termID] = 0
            wrongIDs.insert(termID)
        }
        var schedules = srs ?? [:]
        let schedule = SpacedRepetition.schedule(schedules[termID], correct: attempt.isCorrect, at: attempt.answeredAt)
        schedules[termID] = schedule
        srs = schedules
        if SpacedRepetition.isMastered(schedule) {
            masteredIDs.insert(termID)
        } else {
            masteredIDs.remove(termID)
        }
    }

    static func migrateLegacyMastery(attempts: [QuizAttempt], masteredIDs: Set<Int>, now: Date) -> [Int: SrsState] {
        Dictionary(uniqueKeysWithValues: masteredIDs.map { id in
            (id, SpacedRepetition.seededMastery(from: lastAnsweredAt(attempts, id) ?? now))
        })
    }

    private static func lastAnsweredAt(_ attempts: [QuizAttempt], _ termID: Int) -> Date? {
        attempts.filter { $0.termID == termID }.map(\.answeredAt).max()
    }

    func validate(termIDs: Set<Int>) throws {
        var seen = Set<UUID>()
        for attempt in attempts {
            guard attempt.correctOptionID == attempt.termID else {
                throw ProgressImportError.invalid("正确答案编号与题目不一致。")
            }
            guard seen.insert(attempt.id).inserted else { throw ProgressImportError.invalid("答题记录编号重复。") }
        }
        let referenced = Set(attempts.flatMap { [$0.termID, $0.selectedOptionID, $0.correctOptionID] })
            .union(favoriteIDs).union(wrongIDs).union(masteredIDs)
            .union(correctStreak.keys).union((srs ?? [:]).keys)
        guard referenced.isSubset(of: termIDs) else {
            throw ProgressImportError.invalid("记录包含词库中不存在的编号。")
        }
        guard correctStreak.values.allSatisfy({ $0 >= 0 }) else { throw ProgressImportError.invalid("无效连续答对计数。") }
        try (srs ?? [:]).values.forEach(SpacedRepetition.validate)
    }

    /// 导入合并：作答取并集，每个词条跟随最后作答更晚的一方；规则见 docs/RULES-CONTRACT.md。
    static func merge(local: ProgressSnapshot, imported: ProgressSnapshot) -> (ProgressSnapshot, Int) {
        var seen = Set(local.attempts.map(\.id))
        let added = imported.attempts.filter { seen.insert($0.id).inserted }
        let attempts = (local.attempts + added).sorted {
            ($0.answeredAt, $0.id.uuidString.lowercased()) < ($1.answeredAt, $1.id.uuidString.lowercased())
        }
        let localSrs = local.srs ?? [:], importedSrs = imported.srs ?? [:]
        func keys(_ value: ProgressSnapshot, _ srs: [Int: SrsState]) -> Set<Int> {
            Set(value.attempts.map(\.termID)).union(value.wrongIDs).union(value.masteredIDs)
                .union(value.correctStreak.keys).union(srs.keys)
        }
        var result = ProgressSnapshot(
            attempts: attempts,
            favoriteIDs: local.favoriteIDs.union(imported.favoriteIDs),
            quizPreferences: local.quizPreferences,
            srs: [:]
        )
        var schedules: [Int: SrsState] = [:]
        for id in keys(local, localSrs).union(keys(imported, importedSrs)) {
            let localLast = lastAnsweredAt(local.attempts, id)
            let importedLast = lastAnsweredAt(imported.attempts, id)
            if localLast == nil, importedLast == nil {
                if let streak = [local.correctStreak[id], imported.correctStreak[id]].compactMap({ $0 }).max() {
                    result.correctStreak[id] = streak
                }
                if local.wrongIDs.contains(id) || imported.wrongIDs.contains(id) { result.wrongIDs.insert(id) }
                if local.masteredIDs.contains(id) || imported.masteredIDs.contains(id) { result.masteredIDs.insert(id) }
                schedules[id] = localSrs[id] ?? importedSrs[id]
                continue
            }
            let importedWins: Bool = if let importedLast {
                localLast.map { importedLast > $0 } ?? true
            } else {
                false
            }
            let winner = importedWins ? imported : local
            let winnerSrs = importedWins ? importedSrs : localSrs
            result.correctStreak[id] = winner.correctStreak[id]
            if winner.wrongIDs.contains(id) { result.wrongIDs.insert(id) }
            if winner.masteredIDs.contains(id) { result.masteredIDs.insert(id) }
            schedules[id] = winnerSrs[id]
        }
        result.srs = schedules
        return (result, added.count)
    }
}
