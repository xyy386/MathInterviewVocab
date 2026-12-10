import Foundation

/// 单个词条的间隔复习排期。
struct SrsState: Codable, Hashable, Sendable {
    var reps: Int
    var intervalDays: Int
    var easePermille: Int
    var lapses: Int
    var due: Date
}

/// SM-2 间隔复习（选择题只有对／错两级评分）。规则与三端共享夹具见 docs/RULES-CONTRACT.md，
/// 全部使用整数运算，保证 macOS、Windows、Android 结果逐位一致。
enum SpacedRepetition {
    static let initialEase = 2500
    static let minimumEase = 1300
    static let easePenalty = 200
    static let masteredInterval = 21
    static let maximumInterval = 36500
    private static let daySeconds: TimeInterval = 86_400

    static func addDays(_ date: Date, _ days: Int) -> Date {
        date.addingTimeInterval(TimeInterval(days) * daySeconds)
    }

    static func isDue(_ state: SrsState, at date: Date) -> Bool {
        state.due <= date
    }

    static func isMastered(_ state: SrsState?) -> Bool {
        (state?.intervalDays ?? 0) >= masteredInterval
    }

    /// 旧版“已掌握”词条使用的排期。
    static func seededMastery(from date: Date) -> SrsState {
        SrsState(reps: 3, intervalDays: masteredInterval, easePermille: initialEase, lapses: 0,
                 due: addDays(date, masteredInterval))
    }

    /// 返回作答后的排期；未到期的答对原样返回。
    static func schedule(_ state: SrsState?, correct: Bool, at date: Date) -> SrsState {
        guard correct else {
            let ease = max(minimumEase, (state?.easePermille ?? initialEase) - easePenalty)
            return SrsState(reps: 0, intervalDays: 1, easePermille: ease,
                            lapses: (state?.lapses ?? 0) + 1, due: addDays(date, 1))
        }
        if let state, !isDue(state, at: date) { return state }
        let reps = (state?.reps ?? 0) + 1
        let ease = state?.easePermille ?? initialEase
        let interval: Int = switch reps {
        case 1: 1
        case 2: 6
        default: min(maximumInterval, ((state?.intervalDays ?? 1) * ease + 500) / 1000)
        }
        return SrsState(reps: reps, intervalDays: interval, easePermille: ease,
                        lapses: state?.lapses ?? 0, due: addDays(date, interval))
    }

    static func validate(_ state: SrsState) throws {
        guard state.reps >= 0, state.lapses >= 0,
              (1...maximumInterval).contains(state.intervalDays),
              (minimumEase...10_000).contains(state.easePermille) else {
            throw ProgressImportError.invalid("无效复习排期。")
        }
    }
}

/// ISO-8601 日期解码同时接受带小数秒的写法（Windows `toISOString()`、Android `Instant.toString()`）。
enum FlexibleISO8601 {
    private static let fractional = Date.ISO8601FormatStyle(includingFractionalSeconds: true)
    private static let plain = Date.ISO8601FormatStyle()

    static func date(from string: String) -> Date? {
        (try? fractional.parse(string)) ?? (try? plain.parse(string))
    }

    static var decodingStrategy: JSONDecoder.DateDecodingStrategy {
        .custom { decoder in
        let container = try decoder.singleValueContainer()
        let value = try container.decode(String.self)
        guard let date = date(from: value) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "无效 ISO-8601 时间：\(value)")
        }
        return date
        }
    }
}

enum ProgressImportError: LocalizedError {
    case invalid(String)

    var errorDescription: String? {
        switch self {
        case let .invalid(reason): "导入文件不是有效的学习记录：\(reason)"
        }
    }
}
