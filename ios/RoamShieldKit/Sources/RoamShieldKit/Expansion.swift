import Foundation

/// Turns rules and list entries into number ranges. The Call Directory only takes single
/// numbers, so a series becomes every number of the right length that starts with it.
public enum Expansion {
    public enum Failure: Error, Hashable, Sendable {
        /// The value is not a phone number, series or pattern this app can read.
        case invalid(String)
        /// The app does not know how long numbers are in this country. Set a number length on the rule.
        case unknownLength(countryCode: String)
        /// A pattern with `#` in many places would need too many ranges.
        case tooComplex
    }

    /// Most ranges one pattern may produce.
    static let maxPatternRanges = 10_000

    static func pow10(_ n: Int) -> Int64 {
        var v: Int64 = 1
        for _ in 0..<n { v *= 10 }
        return v
    }

    /// Every number of `totalLength` digits that starts with `prefix`.
    static func range(prefix: String, totalLength: Int) -> NumberRange? {
        guard !prefix.isEmpty, prefix.count <= totalLength, totalLength <= PhoneNumbers.maxDigits,
              let start = Int64(prefix) else { return nil }
        let free = totalLength - prefix.count
        let lower = start * pow10(free)
        return NumberRange(lower, lower + pow10(free) - 1)
    }

    /// Full lengths to use when blocking numbers that start with `prefix`.
    static func blockLengths(prefix: String, override: Int?) -> Result<[Int], Failure> {
        guard let split = PhoneNumbers.splitCountryCode(prefix) else {
            return .failure(.invalid("Start with a country code, for example +91."))
        }
        let lengths: [Int]
        if let override {
            lengths = [override]
        } else if let known = PhoneNumbers.fullLengths(forPrefix: prefix) {
            lengths = known
        } else {
            return .failure(.unknownLength(countryCode: split.countryCode))
        }
        let usable = lengths.filter { $0 >= prefix.count && $0 <= PhoneNumbers.maxDigits }
        guard !usable.isEmpty else { return .failure(.invalid("The series is longer than a full number.")) }
        return .success(usable)
    }

    /// Ranges a block rule covers.
    public static func blockRanges(for rule: Rule) -> Result<[NumberRange], Failure> {
        switch rule.type {
        case .exact:
            return exactRange(rule.digits).map { [$0] }
        case .prefix:
            return prefixRanges(rule.digits, override: rule.numberLength)
        case .country:
            let digits = rule.digits
            guard let split = PhoneNumbers.splitCountryCode(digits), split.national.isEmpty else {
                return .failure(.invalid("Enter a country code such as +92."))
            }
            return prefixRanges(digits, override: rule.numberLength)
        case .pattern:
            return patternRanges(rule.value, override: rule.numberLength, allLengths: false)
        }
    }

    /// Ranges an allow rule covers. Allow rules cover every length, so nothing they name is blocked.
    public static func allowRanges(for rule: Rule) -> [NumberRange] {
        switch rule.type {
        case .exact:
            return (try? exactRange(rule.digits).get()).map { [$0] } ?? []
        case .prefix, .country:
            return allLengthRanges(rule.digits)
        case .pattern:
            return (try? patternRanges(rule.value, override: nil, allLengths: true).get()) ?? []
        }
    }

    /// Ranges a shared list entry covers.
    public static func ranges(for entry: SpamListEntry) -> Result<[NumberRange], Failure> {
        switch entry.type {
        case .exact: return exactRange(entry.digits).map { [$0] }
        case .prefix: return prefixRanges(entry.digits, override: nil)
        }
    }

    /// True when a pattern can be read, whatever the country.
    public static func isValidPattern(_ value: String) -> Bool {
        if case .success = patternRanges(value, override: nil, allLengths: true) { return true }
        return false
    }

    static func exactRange(_ digits: String) -> Result<NumberRange, Failure> {
        guard (7...PhoneNumbers.maxDigits).contains(digits.count), PhoneNumbers.splitCountryCode(digits) != nil,
              let n = Int64(digits) else {
            return .failure(.invalid("Not a full international number."))
        }
        return .success(NumberRange(single: n))
    }

    static func prefixRanges(_ digits: String, override: Int?) -> Result<[NumberRange], Failure> {
        blockLengths(prefix: digits, override: override).map { lengths in
            lengths.compactMap { range(prefix: digits, totalLength: $0) }
        }
    }

    static func allLengthRanges(_ digits: String) -> [NumberRange] {
        guard !digits.isEmpty else { return [] }
        return (max(digits.count, 1)...PhoneNumbers.maxDigits).compactMap { range(prefix: digits, totalLength: $0) }
    }

    /// Patterns: `#` is one digit, a final `*` is any digits. "+911600######" is one range.
    static func patternRanges(_ value: String, override: Int?, allLengths: Bool) -> Result<[NumberRange], Failure> {
        var body = value.filter { !$0.isWhitespace && $0 != "-" }
        if body.hasPrefix("+") { body.removeFirst() }
        guard !body.isEmpty, body.allSatisfy({ $0.isASCIIDigit || $0 == "#" || $0 == "*" }) else {
            return .failure(.invalid("Use digits, # for one digit and * at the end."))
        }
        if let star = body.firstIndex(of: "*") {
            guard body.index(after: star) == body.endIndex else {
                return .failure(.invalid("* can only be at the end."))
            }
            let head = String(body[..<star])
            guard head.allSatisfy(\.isASCIIDigit), !head.isEmpty else {
                return .failure(.invalid("Put # only after the fixed digits, or use a series rule."))
            }
            return allLengths ? .success(allLengthRanges(head)) : prefixRanges(head, override: override)
        }
        guard body.count <= PhoneNumbers.maxDigits, let first = body.first, first.isASCIIDigit else {
            return .failure(.invalid("A pattern must start with the country code."))
        }
        var out: [NumberRange] = []
        let chars = Array(body)
        func expand(_ fixed: String, _ index: Int) -> Bool {
            if index == chars.count {
                if let n = Int64(fixed) { out.append(NumberRange(single: n)) }
                return out.count <= maxPatternRanges
            }
            if chars[index] == "#" {
                if chars[index...].allSatisfy({ $0 == "#" }) {
                    if let r = range(prefix: fixed, totalLength: chars.count) { out.append(r) }
                    return out.count <= maxPatternRanges
                }
                for digit in 0...9 {
                    if !expand(fixed + String(digit), index + 1) { return false }
                }
                return true
            }
            return expand(fixed + String(chars[index]), index + 1)
        }
        guard expand("", 0) else { return .failure(.tooComplex) }
        return .success(out)
    }
}
