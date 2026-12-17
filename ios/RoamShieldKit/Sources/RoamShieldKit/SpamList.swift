import Foundation

public enum SpamCategory: String, Codable, CaseIterable, Sendable, Identifiable {
    case telemarketing = "TELEMARKETING"
    case scam = "SCAM"
    case loan = "LOAN"
    case robocall = "ROBOCALL"
    case other = "OTHER"

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .telemarketing: return "Telemarketing"
        case .scam: return "Scam"
        case .loan: return "Loan and insurance sales"
        case .robocall: return "Robocall"
        case .other: return "Other spam"
        }
    }

    /// Short text for the caller ID label.
    public var shortTitle: String {
        switch self {
        case .telemarketing: return "Telemarketing"
        case .scam: return "Scam"
        case .loan: return "Loan sales"
        case .robocall: return "Robocall"
        case .other: return "Spam"
        }
    }
}

/// One entry of the shared online spam list.
public struct SpamListEntry: Codable, Hashable, Sendable {
    public enum EntryType: String, Codable, Sendable {
        case exact = "EXACT"
        case prefix = "PREFIX"
    }

    public var type: EntryType
    /// "+" then 2 to 15 digits.
    public var value: String
    public var category: SpamCategory
    public var label: String

    public init(type: EntryType, value: String, category: SpamCategory, label: String = "") {
        self.type = type
        self.value = value
        self.category = category
        self.label = label
    }

    enum CodingKeys: String, CodingKey { case type, value, category, label }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        type = try c.decode(EntryType.self, forKey: .type)
        value = try c.decode(String.self, forKey: .value)
        category = (try? c.decode(SpamCategory.self, forKey: .category)) ?? .other
        label = try c.decodeIfPresent(String.self, forKey: .label) ?? ""
    }

    public var digits: String { value.filter(\.isASCIIDigit) }

    /// Text for the caller ID label, for example "Spam: Telemarketing 140 series (TRAI)".
    public var callerIDLabel: String {
        let text = label.trimmingCharacters(in: .whitespacesAndNewlines)
        return "Spam: " + (text.isEmpty ? category.shortTitle : text)
    }
}

/// The shared spam list published at spam-list/v1/list.json in the RoamShield repository.
public struct SpamList: Codable, Sendable {
    public static let format = "roamshield-spam-list"
    public static let version = 1
    public static let defaultURL = URL(string: "https://raw.githubusercontent.com/rakeshkumarpanda/roamshield/main/spam-list/v1/list.json")!

    public var format: String
    public var version: Int
    public var updatedAt: String
    public var entries: [SpamListEntry]

    public init(updatedAt: String, entries: [SpamListEntry]) {
        self.format = SpamList.format
        self.version = SpamList.version
        self.updatedAt = updatedAt
        self.entries = entries
    }

    enum CodingKeys: String, CodingKey { case format, version, updatedAt, entries }

    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        format = try c.decode(String.self, forKey: .format)
        version = try c.decode(Int.self, forKey: .version)
        updatedAt = try c.decodeIfPresent(String.self, forKey: .updatedAt) ?? ""
        // An entry this version does not understand is skipped, not fatal.
        entries = try c.decode([Lossy<SpamListEntry>].self, forKey: .entries).compactMap(\.value)
    }

    public enum ReadError: LocalizedError, Equatable {
        case notASpamList
        case newerVersion

        public var errorDescription: String? {
            switch self {
            case .notASpamList: return "The downloaded file is not a RoamShield spam list."
            case .newerVersion: return "The spam list needs a newer version of RoamShield."
            }
        }
    }

    /// Reads and checks a list. Entries with a malformed value are dropped.
    public static func decode(_ data: Data) throws -> SpamList {
        var list: SpamList
        do {
            list = try JSONDecoder().decode(SpamList.self, from: data)
        } catch {
            throw ReadError.notASpamList
        }
        guard list.format == format else { throw ReadError.notASpamList }
        guard list.version <= version else { throw ReadError.newerVersion }
        list.entries = list.entries.filter { entry in
            let v = entry.value
            return v.hasPrefix("+") && v.dropFirst().allSatisfy(\.isASCIIDigit)
                && (2...PhoneNumbers.maxDigits).contains(v.count - 1)
        }
        return list
    }

    /// The list's update time, when it parses.
    public var updatedDate: Date? {
        let f = ISO8601DateFormatter()
        if let d = f.date(from: updatedAt) { return d }
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f.date(from: updatedAt)
    }
}

/// Decodes a value or nil, so one bad element does not fail a whole array.
struct Lossy<T: Decodable>: Decodable {
    let value: T?

    init(from decoder: Decoder) throws {
        value = try? T(from: decoder)
    }
}
