import Foundation

/// Files shared by the app and the Call Directory extension, kept in the App Group container.
public struct SharedStore: Sendable {
    public enum File: String, Sendable {
        case rules = "rules.json"
        case settings = "settings.json"
        case spamList = "spam-list.json"
        case spamListMeta = "spam-list-meta.json"
        case snapshot = "directory.json"
        case loadStatus = "load-status.json"
    }

    public let directory: URL

    public init(directory: URL) {
        self.directory = directory
    }

    #if canImport(Darwin)
    /// The App Group container, or nil when the app is not signed with the App Group
    /// (for example an unsigned simulator build).
    public static func appGroup(_ identifier: String) -> SharedStore? {
        guard let url = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: identifier) else {
            return nil
        }
        return SharedStore(directory: url.appendingPathComponent("RoamShield", isDirectory: true))
    }
    #endif

    public func url(_ file: File) -> URL {
        directory.appendingPathComponent(file.rawValue)
    }

    public func read(_ file: File) -> Data? {
        try? Data(contentsOf: url(file))
    }

    public func write(_ data: Data, to file: File) throws {
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        try data.write(to: url(file), options: [.atomic])
    }

    public func load<T: Decodable>(_ type: T.Type, from file: File) -> T? {
        guard let data = read(file) else { return nil }
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return try? decoder.decode(type, from: data)
    }

    public func save<T: Encodable>(_ value: T, to file: File) throws {
        let encoder = JSONEncoder()
        encoder.dateEncodingStrategy = .iso8601
        try write(try encoder.encode(value), to: file)
    }

    // MARK: Typed helpers

    public func loadRules() -> [Rule] {
        guard let data = read(.rules), let backup = try? RulesBackup.decode(data) else { return [] }
        return backup.rules
    }

    public func saveRules(_ rules: [Rule]) throws {
        try write(try RulesBackup(rules: rules).encoded(), to: .rules)
    }

    public func loadSpamList() -> SpamList? {
        guard let data = read(.spamList) else { return nil }
        return try? SpamList.decode(data)
    }
}

/// Download bookkeeping for the shared spam list.
public struct SpamListMeta: Codable, Equatable, Sendable {
    public var lastChecked: Date?
    public var lastChanged: Date?
    public var etag: String?
    public var lastError: String?

    public init(lastChecked: Date? = nil, lastChanged: Date? = nil, etag: String? = nil, lastError: String? = nil) {
        self.lastChecked = lastChecked
        self.lastChanged = lastChanged
        self.etag = etag
        self.lastError = lastError
    }
}

/// The result of the last time iPhone loaded the block list.
public struct LoadStatus: Codable, Equatable, Sendable {
    public var date: Date
    public var succeeded: Bool
    public var blockedCount: Int64
    public var labelledCount: Int64
    /// Entry limit the loaded list was built with. Lower than the setting when iPhone refused a bigger list.
    public var limitUsed: Int
    public var message: String?

    public init(date: Date, succeeded: Bool, blockedCount: Int64, labelledCount: Int64, limitUsed: Int, message: String? = nil) {
        self.date = date
        self.succeeded = succeeded
        self.blockedCount = blockedCount
        self.labelledCount = labelledCount
        self.limitUsed = limitUsed
        self.message = message
    }
}
