import BackgroundTasks
import CallKit
import Foundation
import RoamShieldKit

/// Identifiers that depend on the signing team. They come from Info.plist, which Xcode fills in
/// from the build settings in Config/Signing.xcconfig.
enum AppInfo {
    static var appGroupID: String {
        Bundle.main.object(forInfoDictionaryKey: "RSAppGroupID") as? String ?? "group.com.roamshield.ios"
    }

    static var callDirectoryID: String {
        Bundle.main.object(forInfoDictionaryKey: "RSCallDirectoryID") as? String ?? "com.roamshield.ios.CallDirectory"
    }

    static var refreshTaskID: String {
        (Bundle.main.bundleIdentifier ?? "com.roamshield.ios") + ".refresh"
    }

    static var version: String {
        let short = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "?"
        let build = Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String ?? "?"
        return "\(short) (\(build))"
    }
}

/// State of the Call Directory extension in iPhone Settings.
enum ExtensionState: Equatable {
    case unknown
    case enabled
    case disabled
    case unavailable(String)
}

/// Talks to iPhone's Call Directory manager.
struct CallDirectoryService {
    var identifier: String = AppInfo.callDirectoryID

    func state() async -> ExtensionState {
        do {
            let status = try await CXCallDirectoryManager.sharedInstance.enabledStatusForExtension(withIdentifier: identifier)
            switch status {
            case .enabled: return .enabled
            case .disabled: return .disabled
            default: return .unknown
            }
        } catch {
            return .unavailable(Self.describe(error))
        }
    }

    func reload() async throws {
        try await CXCallDirectoryManager.sharedInstance.reloadExtension(withIdentifier: identifier)
    }

    func openSettings() async {
        try? await CXCallDirectoryManager.sharedInstance.openSettings()
    }

    /// Errors after which a smaller list may load.
    static func isSizeProblem(_ error: Error) -> Bool {
        guard let e = error as? CXErrorCodeCallDirectoryManagerError else { return false }
        switch e.code {
        case .maximumEntriesExceeded, .loadingInterrupted, .unknown: return true
        default: return false
        }
    }

    static func isBusy(_ error: Error) -> Bool {
        (error as? CXErrorCodeCallDirectoryManagerError)?.code == .currentlyLoading
    }

    static func isDisabled(_ error: Error) -> Bool {
        (error as? CXErrorCodeCallDirectoryManagerError)?.code == .extensionDisabled
    }

    static func describe(_ error: Error) -> String {
        guard let e = error as? CXErrorCodeCallDirectoryManagerError else { return error.localizedDescription }
        switch e.code {
        case .noExtensionFound: return "iPhone could not find the RoamShield call blocker. Reinstall the app from Xcode."
        case .extensionDisabled: return "RoamShield is turned off in Call Blocking & Identification."
        case .maximumEntriesExceeded: return "The block list is larger than iPhone accepts."
        case .loadingInterrupted: return "iPhone stopped loading the block list before it finished."
        case .entriesOutOfOrder, .duplicateEntries: return "The block list was not in the order iPhone needs. Please report this."
        case .currentlyLoading: return "iPhone is still loading the previous block list."
        default: return "iPhone could not load the block list (code \(e.code.rawValue))."
        }
    }
}

/// Downloads the shared spam list.
struct SpamListService {
    enum Outcome {
        case notModified
        case updated(SpamList, data: Data, etag: String?)
    }

    var url: URL = SpamList.defaultURL

    func fetch(etag: String?) async throws -> Outcome {
        var request = URLRequest(url: url, cachePolicy: .reloadIgnoringLocalCacheData, timeoutInterval: 20)
        if let etag { request.setValue(etag, forHTTPHeaderField: "If-None-Match") }
        let (data, response) = try await URLSession.shared.data(for: request)
        let http = response as? HTTPURLResponse
        if http?.statusCode == 304 { return .notModified }
        guard let code = http?.statusCode, (200..<300).contains(code) else {
            throw URLError(.badServerResponse)
        }
        let list = try SpamList.decode(data)
        return .updated(list, data: data, etag: http?.value(forHTTPHeaderField: "ETag"))
    }
}

/// Daily background check for a new spam list.
enum BackgroundRefresh {
    static func schedule() {
        let request = BGAppRefreshTaskRequest(identifier: AppInfo.refreshTaskID)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 12 * 60 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
}
