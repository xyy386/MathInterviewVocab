import Foundation
import XCTest
@testable import MathInterviewVocab

/// 共享规则夹具 `rule-cases.json` 中的间隔复习、迁移、到期复习题池与导入合并段落，
/// 与 Windows `tests/rules.test.ts`、Android `core/RuleFixtureTest.kt` 读取同一份期望。
@MainActor
final class SpacedRepetitionFixtureTests: XCTestCase {
    private func fixture() throws -> [String: Any] {
        let directory = try XCTUnwrap(Bundle(for: SpacedRepetitionFixtureTests.self).resourceURL)
        let data = try Data(contentsOf: directory.appendingPathComponent("rule-cases.json"))
        return try XCTUnwrap(JSONSerialization.jsonObject(with: data) as? [String: Any])
    }

    private func date(_ value: Any?) throws -> Date {
        try XCTUnwrap(FlexibleISO8601.date(from: XCTUnwrap(value as? String)))
    }

    private func data(_ value: Any?) throws -> Data {
        try JSONSerialization.data(withJSONObject: XCTUnwrap(value))
    }

    private func schedule(_ value: Any?) throws -> SrsState {
        let object = try XCTUnwrap(value as? [String: Any])
        return try SrsState(
            reps: XCTUnwrap(object["reps"] as? Int),
            intervalDays: XCTUnwrap(object["intervalDays"] as? Int),
            easePermille: XCTUnwrap(object["easePermille"] as? Int),
            lapses: XCTUnwrap(object["lapses"] as? Int),
            due: date(object["due"])
        )
    }

    private func schedules(_ value: Any?) throws -> [Int: SrsState] {
        let object = try XCTUnwrap(value as? [String: Any])
        return try Dictionary(uniqueKeysWithValues: object.map { key, state in
            (try XCTUnwrap(Int(key)), try schedule(state))
        })
    }

    private func temporaryStore() -> (ProgressStore, URL) {
        let directory = FileManager.default.temporaryDirectory
            .appendingPathComponent("SrsFixture-\(UUID().uuidString)", isDirectory: true)
        return (ProgressStore(fileURL: directory.appendingPathComponent("progress.json")), directory)
    }

    func testSrs() throws {
        for item in try XCTUnwrap(fixture()["srs"] as? [[String: Any]]) {
            let name = item["name"] as? String ?? ""
            let (store, directory) = temporaryStore()
            defer { try? FileManager.default.removeItem(at: directory) }
            for (index, step) in try XCTUnwrap(item["steps"] as? [[String: Any]]).enumerated() {
                let termID = try XCTUnwrap(step["termID"] as? Int)
                let correct = try XCTUnwrap(step["correct"] as? Bool)
                store.recordAttempt(QuizAttempt(
                    termID: termID,
                    direction: .zhToEn,
                    selectedOptionID: correct ? termID : termID + 100,
                    correctOptionID: termID,
                    answeredAt: try date(step["at"])
                ))
                guard let expect = step["expect"] as? [String: Any] else { continue }
                let label = "\(name) / step \(index)"
                XCTAssertEqual(store.srs[termID], try schedule(expect), label)
                if let streak = expect["streak"] as? Int { XCTAssertEqual(store.correctStreak[termID] ?? 0, streak, label) }
                if let wrong = expect["wrong"] as? Bool { XCTAssertEqual(store.isWrong(termID), wrong, label) }
                if let mastered = expect["mastered"] as? Bool { XCTAssertEqual(store.isMastered(termID), mastered, label) }
            }
        }
    }

    func testSrsMigration() throws {
        for item in try XCTUnwrap(fixture()["srsMigration"] as? [[String: Any]]) {
            let name = item["name"] as? String ?? ""
            let snapshot = try ProgressStore.decode(data(item["progress"]), now: date(item["now"]))
            let expect = try XCTUnwrap(item["expect"] as? [String: Any])
            XCTAssertEqual(snapshot.masteredIDs.sorted(), expect["masteredIDs"] as? [Int], name)
            XCTAssertEqual(snapshot.srs, try schedules(expect["srs"]), name)
        }
    }

    func testDuePool() throws {
        let root = try fixture()
        let terms = try XCTUnwrap(root["terms"] as? [[String: Any]]).map { t in
            Term(
                id: t["id"] as! Int, subjectID: t["subjectID"] as! String, subjectName: "", subjectNameEn: "",
                chinese: t["chinese"] as! String, english: t["english"] as! String,
                definition: t["definition"] as! String, important: t["important"] as! Bool
            )
        }
        for item in try XCTUnwrap(root["duePool"] as? [[String: Any]]) {
            let pool = QuizPoolBuilder.makePool(
                from: terms,
                scope: .due,
                selectedSubjectID: "analysis",
                wrongIDs: [],
                favoriteIDs: [],
                masteredIDs: Set(item["masteredIDs"] as? [Int] ?? []),
                includeMastered: try XCTUnwrap(item["includeMastered"] as? Bool),
                srs: try schedules(item["srs"]),
                now: try date(item["now"])
            )
            XCTAssertEqual(pool.map(\.id), item["expectOrderedIDs"] as? [Int], item["name"] as? String ?? "")
        }
    }

    func testMerge() throws {
        let now = Date()
        for item in try XCTUnwrap(fixture()["merge"] as? [[String: Any]]) {
            let name = item["name"] as? String ?? ""
            let local = try ProgressStore.decode(data(item["local"]), now: now)
            let imported = try ProgressStore.decode(data(item["imported"]), now: now)
            let (merged, added) = ProgressSnapshot.merge(local: local, imported: imported)
            let expect = try XCTUnwrap(item["expect"] as? [String: Any])
            XCTAssertEqual(merged.attempts.map { $0.id.uuidString.lowercased() }, expect["attemptIDs"] as? [String], name)
            XCTAssertEqual(added, expect["addedAttempts"] as? Int, name)
            XCTAssertEqual(merged.favoriteIDs.sorted(), expect["favoriteIDs"] as? [Int], name)
            let streaks = try XCTUnwrap(expect["correctStreak"] as? [String: Int])
            XCTAssertEqual(merged.correctStreak, Dictionary(uniqueKeysWithValues: streaks.map { (Int($0.key)!, $0.value) }), name)
            XCTAssertEqual(merged.wrongIDs.sorted(), expect["wrongIDs"] as? [Int], name)
            XCTAssertEqual(merged.masteredIDs.sorted(), expect["masteredIDs"] as? [Int], name)
            XCTAssertEqual(merged.srs, try schedules(expect["srs"]), name)
            XCTAssertEqual(merged.quizPreferences.scope.rawValue, expect["quizPreferencesScope"] as? String, name)
        }
    }

    /// Windows（毫秒）与 Android（大写 UUID 之外的任意写法）导出的文件可以直接导入，并在写入前备份本机文件。
    func testImportFromOtherPlatformsBacksUpAndIsIdempotent() throws {
        let (store, directory) = temporaryStore()
        defer { try? FileManager.default.removeItem(at: directory) }
        store.toggleFavorite(7)
        let windows = """
        {"attempts":[{"id":"5a3c0d1e-2b4f-4c6d-8e9f-0a1b2c3d4e5f","termID":12,"direction":"enToZh",
        "selectedOptionID":3,"correctOptionID":12,"answeredAt":"2026-12-01T08:30:00.123Z"}],
        "favoriteIDs":[12],"correctStreak":{"12":0},"wrongIDs":[12],"masteredIDs":[],
        "srs":{"12":{"reps":0,"intervalDays":1,"easePermille":2300,"lapses":1,"due":"2026-12-02T08:30:00.123Z"}}}
        """
        let before = try Data(contentsOf: store.storageURL)
        let summary = try store.importMerging(Data(windows.utf8), validTermIDs: Set(1...326))
        XCTAssertEqual(summary.addedAttempts, 1)
        XCTAssertEqual(try Data(contentsOf: XCTUnwrap(summary.backupURL)), before)
        XCTAssertEqual(store.favoriteIDs, [7, 12])
        XCTAssertEqual(store.wrongIDs, [12])
        XCTAssertEqual(store.srs[12]?.due, FlexibleISO8601.date(from: "2026-12-02T08:30:00.123Z"))
        XCTAssertEqual(try store.importMerging(Data(windows.utf8), validTermIDs: Set(1...326)).addedAttempts, 0)

        let reloaded = ProgressStore(fileURL: store.storageURL)
        XCTAssertNil(reloaded.lastPersistenceError)
        XCTAssertEqual(reloaded.attempts.count, 1)
        XCTAssertEqual(reloaded.wrongIDs, [12])
    }

    func testInvalidImportIsRejectedWithoutTouchingLocalFile() throws {
        let (store, directory) = temporaryStore()
        defer { try? FileManager.default.removeItem(at: directory) }
        store.toggleFavorite(3)
        let before = try Data(contentsOf: store.storageURL)
        for source in [#"{"favoriteIDs":[999]}"#, "{broken", "[]"] {
            XCTAssertThrowsError(try store.importMerging(Data(source.utf8), validTermIDs: Set(1...326))) { error in
                XCTAssertTrue(error.localizedDescription.hasPrefix("导入文件不是有效的学习记录"), error.localizedDescription)
            }
        }
        XCTAssertEqual(try Data(contentsOf: store.storageURL), before)
        let files = try FileManager.default.contentsOfDirectory(atPath: directory.path)
        XCTAssertFalse(files.contains { $0.contains(".backup-") })
    }

    func testExportRoundTripsThroughDecode() throws {
        let (store, directory) = temporaryStore()
        defer { try? FileManager.default.removeItem(at: directory) }
        store.recordAttempt(QuizAttempt(termID: 5, direction: .zhToEn, selectedOptionID: 5, correctOptionID: 5,
                                        answeredAt: Date(timeIntervalSince1970: 1_800_000_000)))
        let snapshot = try ProgressStore.decode(store.exportData(), now: Date())
        XCTAssertEqual(snapshot.attempts.map(\.termID), [5])
        XCTAssertEqual(snapshot.srs?[5]?.intervalDays, 1)
    }
}
