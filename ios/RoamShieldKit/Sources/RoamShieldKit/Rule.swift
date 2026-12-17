import Foundation

/// Rule types, named as in the Android app so that rule backups move between phones.
public enum RuleType: String, Codable, CaseIterable, Sendable {
    /// Every number that starts with the value, for example +91140 (a whole series).
    case prefix = "PREFIX"
    /// Every number with this country calling code, for example +92.
    case country = "COUNTRY"
    /// One number.
    case exact = "EXACT"
    /// Wildcard. `#` is one digit, `*` at the end is any digits.
    case pattern = "PATTERN"
}

/// What happens when a rule matches. iPhone blocks REJECT and SILENCE rules the same way.
public enum RuleAction: String, Codable, CaseIterable, Sendable {
    case reject = "REJECT"
    case silence = "SILENCE"
    case allow = "ALLOW"

    public var blocks: Bool { self != .allow }
}

/// When a rule is in force. On iPhone "roaming" means the app's Roaming mode switch is on.
public enum ActiveIn: String, Codable, CaseIterable, Sendable {
    case always = "ALWAYS"
    case roamingOnly = "ROAMING_ONLY"
    case homeOnly = "HOME_ONLY"
}

/// A daily time window. Kept so Android backups round-trip, but iPhone cannot apply it.
public struct TimeWindow: Codable, Hashable, Sendable {
    public var startMinute: Int
    public var endMinute: Int

    public init(startMinute: Int, endMinute: Int) {
        self.startMinute = startMinute
        self.endMinute = endMinute
    }
}

public struct Rule: Codable, Hashable, Identifiable, Sendable {
    public var id: Int64
    public var name: String
    public var type: RuleType
    /// E.164 with plus, for example "+91140". Patterns may hold `#` and a final `*`.
    public var value: String
    public var action: RuleAction
    public var activeIn: ActiveIn
    public var timeWindow: TimeWindow?
    public var enabled: Bool
    public var createdAt: Int64
    /// iPhone only: full number length (with country code) used to expand a series
    /// for a country whose number length the app does not know. Android ignores it.
    public var numberLength: Int?

    public init(
        id: Int64 = Rule.newID(),
        name: String,
        type: RuleType,
        value: String,
        action: RuleAction,
        activeIn: ActiveIn = .always,
        timeWindow: TimeWindow? = nil,
        enabled: Bool = true,
        createdAt: Int64 = Int64(Date().timeIntervalSince1970 * 1000),
        numberLength: Int? = nil
    ) {
        self.id = id
        self.name = name
        self.type = type
        self.value = value
        self.action = action
        self.activeIn = activeIn
        self.timeWindow = timeWindow
        self.enabled = enabled
        self.createdAt = createdAt
        self.numberLength = numberLength
    }

    enum CodingKeys: String, CodingKey {
        case id, name, type, value, action, activeIn, timeWindow, enabled, createdAt, numberLength
    }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decodeIfPresent(Int64.self, forKey: .id) ?? Rule.newID()
        name = try c.decode(String.self, forKey: .name)
        type = try c.decode(RuleType.self, forKey: .type)
        value = try c.decode(String.self, forKey: .value)
        action = try c.decode(RuleAction.self, forKey: .action)
        activeIn = try c.decodeIfPresent(ActiveIn.self, forKey: .activeIn) ?? .always
        timeWindow = try c.decodeIfPresent(TimeWindow.self, forKey: .timeWindow)
        enabled = try c.decodeIfPresent(Bool.self, forKey: .enabled) ?? true
        createdAt = try c.decodeIfPresent(Int64.self, forKey: .createdAt) ?? 0
        numberLength = try c.decodeIfPresent(Int.self, forKey: .numberLength)
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(id, forKey: .id)
        try c.encode(name, forKey: .name)
        try c.encode(type, forKey: .type)
        try c.encode(value, forKey: .value)
        try c.encode(action, forKey: .action)
        try c.encode(activeIn, forKey: .activeIn)
        try c.encodeIfPresent(timeWindow, forKey: .timeWindow)
        try c.encode(enabled, forKey: .enabled)
        try c.encode(createdAt, forKey: .createdAt)
        try c.encodeIfPresent(numberLength, forKey: .numberLength)
    }

    /// A positive id that will not clash with other rules made on this phone.
    public static func newID() -> Int64 {
        Int64(Date().timeIntervalSince1970 * 1000) * 1000 + Int64.random(in: 0..<1000)
    }

    /// True when the rule is enabled and in force for this Roaming mode state.
    public func isActive(roaming: Bool) -> Bool {
        guard enabled else { return false }
        switch activeIn {
        case .always: return true
        case .roamingOnly: return roaming
        case .homeOnly: return !roaming
        }
    }

    /// The rule's value without the plus sign and punctuation.
    public var digits: String { value.filter(\.isASCIIDigit) }
}

/// The rules backup file. Same format as the Android app, so a backup made on one phone opens on the other.
public struct RulesBackup: Codable, Sendable {
    public static let format = "roamshield-rules"
    public static let version = 1

    public var format: String
    public var version: Int
    public var exportedAt: Int64
    public var rules: [Rule]

    public init(rules: [Rule], exportedAt: Date = Date()) {
        self.format = RulesBackup.format
        self.version = RulesBackup.version
        self.exportedAt = Int64(exportedAt.timeIntervalSince1970 * 1000)
        self.rules = rules
    }

    public enum ReadError: LocalizedError, Equatable {
        case notABackup
        case newerVersion

        public var errorDescription: String? {
            switch self {
            case .notABackup: return "This file is not a RoamShield rules backup."
            case .newerVersion: return "This backup was made by a newer version of RoamShield."
            }
        }
    }

    public func encoded() throws -> Data {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(self)
    }

    public static func decode(_ data: Data) throws -> RulesBackup {
        let backup: RulesBackup
        do {
            backup = try JSONDecoder().decode(RulesBackup.self, from: data)
        } catch {
            throw ReadError.notABackup
        }
        guard backup.format == format else { throw ReadError.notABackup }
        guard backup.version <= version else { throw ReadError.newerVersion }
        return backup
    }
}
