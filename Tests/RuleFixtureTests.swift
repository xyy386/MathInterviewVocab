import Foundation
import XCTest
@testable import MathInterviewVocab

/// 三端共享规则夹具：与 Windows `tests/rules.test.ts`、Android `core/RuleFixtureTest.kt`
/// 读取同一份 `Tests/Fixtures/rule-cases.json`，见 docs/RULES-CONTRACT.md。
@MainActor
final class RuleFixtureTests: XCTestCase {
    private struct Fixture: Decodable {
        struct FixtureTerm: Decodable {
            let id: Int
            let subjectID: String
            let chinese: String
            let english: String
            let definition: String
            let important: Bool
        }
        struct Expectation: Decodable {
            let streak: Int
            let wrong: Bool
            let mastered: Bool
        }
        struct Step: Decodable {
            let termID: Int
            let correct: Bool
            let expect: Expectation?
        }
        struct Mastery: Decodable {
            let name: String
            let steps: [Step]
        }
        struct Filters: Decodable {
            let query: String?
            let subjectID: String?
            let importantOnly: Bool?
            let favoritesOnly: Bool?
            let mistakesOnly: Bool?
        }
        struct FilterCase: Decodable {
            let name: String
            let filters: Filters
            let expectIDs: [Int]
        }
        struct ProgressState: Decodable {
            let favoriteIDs: [Int]
            let wrongIDs: [Int]
            let masteredIDs: [Int]
        }
        struct Preferences: Decodable {
            let scope: String
            let selectedSubjectID: String
            let includeMastered: Bool
        }
        struct PoolCase: Decodable {
            let name: String
            let preferences: Preferences
            let expectIDs: [Int]
        }
        struct CountCase: Decodable {
            let length: String
            let available: Int
            let expect: Int
        }
        enum IDs: Decodable {
            case all
            case ids([Int])

            init(from decoder: Decoder) throws {
                let container = try decoder.singleValueContainer()
                if let ids = try? container.decode([Int].self) {
                    self = .ids(ids)
                } else {
                    guard try container.decode(String.self) == "all" else {
                        throw DecodingError.dataCorruptedError(in: container, debugDescription: "expected id list or \"all\"")
                    }
                    self = .all
                }
            }
        }
        struct QuizExpectation: Decodable {
            let count: Int
            let directions: [String]?
            let sameSubjectOptions: Bool?
            let distinctLabels: Bool?
        }
        struct QuizCase: Decodable {
            let name: String
            let poolIDs: IDs
            let distractorIDs: IDs
            let count: Int
            let direction: String
            let expect: QuizExpectation
        }
        struct GoldenCase: Decodable {
            let name: String
            let platforms: [String]?
        }

        let terms: [FixtureTerm]
        let mastery: [Mastery]
        let filter: [FilterCase]
        let filterProgress: ProgressState
        let pool: [PoolCase]
        let questionCount: [CountCase]
        let quiz: [QuizCase]
        let quizGolden: [GoldenCase]
    }

    private func loadFixture() throws -> Fixture {
        let directory = try XCTUnwrap(Bundle(for: RuleFixtureBundleMarker.self).resourceURL)
        let data = try Data(contentsOf: directory.appendingPathComponent("rule-cases.json"))
        return try JSONDecoder().decode(Fixture.self, from: data)
    }

    private func terms(_ fixture: Fixture) -> [Term] {
        fixture.terms.map {
            Term(
                id: $0.id,
                subjectID: $0.subjectID,
                subjectName: $0.subjectID,
                subjectNameEn: $0.subjectID,
                chinese: $0.chinese,
                english: $0.english,
                definition: $0.definition,
                important: $0.important
            )
        }
    }

    private func resolve(_ ids: Fixture.IDs, in terms: [Term]) -> [Term] {
        switch ids {
        case .all:
            terms
        case let .ids(values):
            values.map { id in terms.first { $0.id == id }! }
        }
    }

    func testMastery() throws {
        let fixture = try loadFixture()
        for item in fixture.mastery {
            let directoryURL = FileManager.default.temporaryDirectory
                .appendingPathComponent("RuleFixture-\(UUID().uuidString)", isDirectory: true)
            defer { try? FileManager.default.removeItem(at: directoryURL) }
            let store = ProgressStore(fileURL: directoryURL.appendingPathComponent("progress.json"))

            for (index, step) in item.steps.enumerated() {
                store.recordAttempt(QuizAttempt(
                    termID: step.termID,
                    direction: .zhToEn,
                    selectedOptionID: step.correct ? step.termID : step.termID + 100,
                    correctOptionID: step.termID
                ))
                guard let expect = step.expect else { continue }
                let label = "\(item.name) / step \(index)"
                XCTAssertEqual(store.correctStreak[step.termID] ?? 0, expect.streak, label)
                XCTAssertEqual(store.isWrong(step.termID), expect.wrong, label)
                XCTAssertEqual(store.isMastered(step.termID), expect.mastered, label)
            }
        }
    }

    func testFilter() throws {
        let fixture = try loadFixture()
        let terms = terms(fixture)
        for item in fixture.filter {
            let filters = TermFilters(
                query: item.filters.query ?? "",
                subjectID: item.filters.subjectID,
                importantOnly: item.filters.importantOnly ?? false,
                favoritesOnly: item.filters.favoritesOnly ?? false,
                mistakesOnly: item.filters.mistakesOnly ?? false
            )
            let result = TermFilter.filter(
                terms,
                filters: filters,
                favoriteIDs: Set(fixture.filterProgress.favoriteIDs),
                wrongIDs: Set(fixture.filterProgress.wrongIDs)
            )
            XCTAssertEqual(result.map(\.id).sorted(), item.expectIDs, item.name)
        }
    }

    func testPool() throws {
        let fixture = try loadFixture()
        let terms = terms(fixture)
        for item in fixture.pool {
            let pool = QuizPoolBuilder.makePool(
                from: terms,
                scope: try XCTUnwrap(QuizScope(rawValue: item.preferences.scope)),
                selectedSubjectID: item.preferences.selectedSubjectID,
                wrongIDs: Set(fixture.filterProgress.wrongIDs),
                favoriteIDs: Set(fixture.filterProgress.favoriteIDs),
                masteredIDs: Set(fixture.filterProgress.masteredIDs),
                includeMastered: item.preferences.includeMastered
            )
            XCTAssertEqual(pool.map(\.id).sorted(), item.expectIDs, item.name)
        }
    }

    func testQuestionCount() throws {
        for item in try loadFixture().questionCount {
            let length = try XCTUnwrap(QuizLength(rawValue: item.length))
            XCTAssertEqual(length.resolvedCount(availableCount: item.available), item.expect, "\(item.length)/\(item.available)")
        }
    }

    func testQuizInvariants() throws {
        let fixture = try loadFixture()
        let terms = terms(fixture)
        for item in fixture.quiz {
            let direction = try XCTUnwrap(QuizDirection(rawValue: item.direction))
            // 随机出题只校验不变量；重复多次以覆盖不同随机序列。
            for seed in UInt64(1)...40 {
                let label = "\(item.name) / seed \(seed)"
                let questions = QuizEngine(seed: seed).makeQuestions(
                    from: resolve(item.poolIDs, in: terms),
                    distractorsFrom: resolve(item.distractorIDs, in: terms),
                    count: item.count,
                    direction: direction
                )
                XCTAssertEqual(questions.count, item.expect.count, label)
                XCTAssertEqual(Set(questions.map(\.term.id)).count, questions.count, label)
                for question in questions {
                    XCTAssertEqual(question.correctOptionID, question.term.id, label)
                    XCTAssertEqual(Set(question.options.map(\.id)).count, 4, label)
                    XCTAssertTrue(question.options.contains { $0.id == question.term.id }, label)
                    if let directions = item.expect.directions {
                        XCTAssertTrue(directions.contains(question.direction.rawValue), label)
                    }
                    if item.expect.sameSubjectOptions == true {
                        XCTAssertTrue(question.options.allSatisfy { $0.subjectID == question.term.subjectID }, label)
                    }
                    if item.expect.distinctLabels == true {
                        let labels = question.options.map {
                            (question.direction == .zhToEn ? $0.english : $0.chinese)
                                .trimmingCharacters(in: .whitespacesAndNewlines)
                                .lowercased()
                        }
                        XCTAssertEqual(Set(labels).count, 4, label)
                    }
                }
            }
        }
    }

    func testGoldenCasesAreScopedToOtherPlatforms() throws {
        // macOS 使用 SplitMix64 与标准库洗牌，种子结果按设计不与 Windows/Android 逐位一致。
        for item in try loadFixture().quizGolden {
            XCTAssertFalse(item.platforms?.contains("macos") ?? true, item.name)
        }
    }
}

private final class RuleFixtureBundleMarker: NSObject {}
