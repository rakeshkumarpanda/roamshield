import Foundation

/// The answer to "what happens if this number calls me now?"
public struct NumberCheck: Equatable, Sendable {
    public enum Outcome: Equatable, Sendable {
        /// iPhone sends the call straight to voicemail or ends it without ringing.
        case blocked
        /// The call rings and shows this label under the number.
        case labelled(String)
        case rings
    }

    public var number: String
    public var outcome: Outcome
    /// Why, in one or two short sentences.
    public var reason: String

    public static func check(
        _ raw: String,
        rules: [Rule],
        spamList: SpamList?,
        settings: AppSettings,
        result: BuildResult
    ) -> NumberCheck? {
        guard let digits = PhoneNumbers.normalizeNumber(raw, homeCountryCode: settings.homeCountryCode),
              let n = Int64(digits) else { return nil }
        let shown = PhoneNumbers.format(digits)

        func covers(_ ranges: [NumberRange]) -> Bool { ranges.contains { $0.contains(n) } }
        let ruleByID = Dictionary(rules.map { ($0.id, $0) }, uniquingKeysWith: { a, _ in a })

        // Allow rules first: they win over everything.
        for rule in rules where rule.action == .allow && rule.isActive(roaming: settings.roamingMode) {
            if covers(Expansion.allowRanges(for: rule)) {
                return NumberCheck(number: shown, outcome: .rings, reason: "Allowed by your rule \u{201C}\(rule.name)\u{201D}.")
            }
        }

        let blocked = NumberRangeSet(result.snapshot.blocked)
        if blocked.contains(n) {
            // Name the narrowest source that covers it.
            let matches = result.reports.compactMap { report -> (SourceReport, Int64)? in
                guard case .blocked = report.status, covers(ranges(of: report.source, ruleByID, spamList)) else { return nil }
                return (report, report.size)
            }
            if let best = matches.min(by: { $0.1 < $1.1 })?.0 {
                switch best.source {
                case .rule:
                    return NumberCheck(number: shown, outcome: .blocked, reason: "Blocked by your rule \u{201C}\(best.title)\u{201D}.")
                case .listEntry:
                    return NumberCheck(number: shown, outcome: .blocked, reason: "Blocked by the shared spam list: \(best.title).")
                }
            }
            return NumberCheck(number: shown, outcome: .blocked, reason: "Blocked.")
        }

        let labelMap = result.snapshot.labelled
        if let item = labelMap.first(where: { $0.range.contains(n) }) {
            let text = result.snapshot.labels.indices.contains(item.label) ? result.snapshot.labels[item.label] : "Spam"
            return NumberCheck(number: shown, outcome: .labelled(text), reason: "The call rings with the label \u{201C}\(text)\u{201D}.")
        }

        // Not blocked. Explain rules that would match but are off or skipped.
        for report in result.reports {
            guard covers(ranges(of: report.source, ruleByID, spamList)) else { continue }
            switch report.status {
            case .overLimit(let needed):
                return NumberCheck(number: shown, outcome: .rings,
                                   reason: "\u{201C}\(report.title)\u{201D} would block it, but it needs \(needed.formatted()) more entries than the entry limit leaves. Raise the limit in Settings.")
            case .inactive:
                if case .rule(let id) = report.source, let rule = ruleByID[id], rule.enabled {
                    let when = rule.activeIn == .roamingOnly ? "only when Roaming mode is on" : "only when Roaming mode is off"
                    return NumberCheck(number: shown, outcome: .rings,
                                       reason: "Your rule \u{201C}\(rule.name)\u{201D} matches, but it applies \(when).")
                }
            default:
                continue
            }
        }
        return NumberCheck(number: shown, outcome: .rings, reason: "No rule or spam list entry matches, so the call rings.")
    }

    static func ranges(of source: Source, _ rules: [Int64: Rule], _ list: SpamList?) -> [NumberRange] {
        switch source {
        case .rule(let id):
            guard let rule = rules[id] else { return [] }
            return (try? Expansion.blockRanges(for: rule).get()) ?? []
        case .listEntry(let type, let value):
            guard let entry = list?.entries.first(where: { $0.type == type && $0.value == value }) else { return [] }
            return (try? Expansion.ranges(for: entry).get()) ?? []
        }
    }
}
