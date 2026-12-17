import Foundation

/// What to do with calls from a shared spam list category.
public enum SharedListAction: String, Codable, CaseIterable, Sendable, Identifiable {
    case block
    case label
    case off

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .block: return "Block"
        case .label: return "Label only"
        case .off: return "Off"
        }
    }
}

public struct AppSettings: Codable, Equatable, Sendable {
    /// Country code used for numbers typed without one. India by default.
    public var homeCountryCode: String
    /// iPhone cannot tell the app when it is roaming. This switch stands in for it.
    public var roamingMode: Bool
    public var sharedListEnabled: Bool
    /// Keyed by SpamCategory raw value.
    public var categoryActions: [String: SharedListAction]
    /// Most numbers handed to iPhone. Series that do not fit are skipped and listed.
    public var entryLimit: Int

    public static let entryLimitChoices = [1_000_000, 2_000_000, 5_000_000, 12_000_000]
    public static let defaultEntryLimit = 12_000_000

    public init(
        homeCountryCode: String = "91",
        roamingMode: Bool = false,
        sharedListEnabled: Bool = true,
        categoryActions: [String: SharedListAction] = [:],
        entryLimit: Int = AppSettings.defaultEntryLimit
    ) {
        self.homeCountryCode = homeCountryCode
        self.roamingMode = roamingMode
        self.sharedListEnabled = sharedListEnabled
        self.categoryActions = categoryActions
        self.entryLimit = entryLimit
    }

    public static func defaultAction(for category: SpamCategory) -> SharedListAction {
        category == .other ? .label : .block
    }

    public func action(for category: SpamCategory) -> SharedListAction {
        categoryActions[category.rawValue] ?? AppSettings.defaultAction(for: category)
    }

    public mutating func setAction(_ action: SharedListAction, for category: SpamCategory) {
        categoryActions[category.rawValue] = action
    }

    enum CodingKeys: String, CodingKey {
        case homeCountryCode, roamingMode, sharedListEnabled, categoryActions, entryLimit
    }

    // Missing keys take their defaults, so older settings files keep working.
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let d = AppSettings()
        homeCountryCode = try c.decodeIfPresent(String.self, forKey: .homeCountryCode) ?? d.homeCountryCode
        roamingMode = try c.decodeIfPresent(Bool.self, forKey: .roamingMode) ?? d.roamingMode
        sharedListEnabled = try c.decodeIfPresent(Bool.self, forKey: .sharedListEnabled) ?? d.sharedListEnabled
        categoryActions = try c.decodeIfPresent([String: SharedListAction].self, forKey: .categoryActions) ?? [:]
        entryLimit = try c.decodeIfPresent(Int.self, forKey: .entryLimit) ?? d.entryLimit
    }
}
