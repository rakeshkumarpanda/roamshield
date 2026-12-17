import Foundation
import Observation
import RoamShieldKit

enum Tab: String, Hashable, CaseIterable {
    case home, rules, list, settings
}

/// App state. Every change is saved to the App Group and handed to iPhone shortly after.
@MainActor
@Observable
final class AppModel {
    let store: SharedStore
    /// False when the app could not open the App Group (unsigned simulator builds).
    let usingAppGroup: Bool
    let isDemo: Bool

    var tab: Tab = .home

    private(set) var rules: [Rule]
    private(set) var settings: AppSettings
    private(set) var spamList: SpamList?
    private(set) var listMeta: SpamListMeta
    private(set) var loadStatus: LoadStatus?
    /// What the current rules, list and settings produce. Shown in the app before and after loading.
    private(set) var preview: BuildResult

    var extensionState: ExtensionState = .unknown
    private(set) var isApplying = false
    private(set) var isRefreshingList = false

    @ObservationIgnored private let callDirectory = CallDirectoryService()
    @ObservationIgnored private let listService = SpamListService()
    @ObservationIgnored private var applyTask: Task<Void, Never>?

    init(store: SharedStore, usingAppGroup: Bool, isDemo: Bool = false) {
        self.store = store
        self.usingAppGroup = usingAppGroup
        self.isDemo = isDemo
        let rules = store.loadRules()
        let settings = store.load(AppSettings.self, from: .settings) ?? AppSettings()
        let list = store.loadSpamList()
        self.rules = rules
        self.settings = settings
        self.spamList = list
        self.listMeta = store.load(SpamListMeta.self, from: .spamListMeta) ?? SpamListMeta()
        self.loadStatus = store.load(LoadStatus.self, from: .loadStatus)
        self.preview = DirectoryBuilder.build(rules: rules, spamList: list, settings: settings)
    }

    /// The app's model, using the App Group when the build is signed with it.
    static func makeDefault() -> AppModel {
        let defaults = UserDefaults.standard
        if defaults.bool(forKey: "RSDemo") {
            let model = DemoData.makeModel()
            if let tab = defaults.string(forKey: "RSTab").flatMap(Tab.init(rawValue:)) { model.tab = tab }
            return model
        }
        if let store = SharedStore.appGroup(AppInfo.appGroupID) {
            return AppModel(store: store, usingAppGroup: true)
        }
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return AppModel(store: SharedStore(directory: support.appendingPathComponent("RoamShield")), usingAppGroup: false)
    }

    // MARK: Rules

    func save(_ rule: Rule) {
        if let i = rules.firstIndex(where: { $0.id == rule.id }) {
            rules[i] = rule
        } else {
            rules.append(rule)
        }
        rulesChanged()
    }

    func delete(_ rule: Rule) {
        rules.removeAll { $0.id == rule.id }
        rulesChanged()
    }

    func setEnabled(_ rule: Rule, _ enabled: Bool) {
        var copy = rule
        copy.enabled = enabled
        save(copy)
    }

    /// Adds the rules from a backup. Rules with the same type, value and action are skipped.
    /// Returns how many were added.
    @discardableResult
    func importBackup(_ data: Data) throws -> Int {
        let backup = try RulesBackup.decode(data)
        var added = 0
        for var rule in backup.rules {
            let duplicate = rules.contains { $0.type == rule.type && $0.value == rule.value && $0.action == rule.action }
            if duplicate { continue }
            if rules.contains(where: { $0.id == rule.id }) { rule.id = Rule.newID() }
            rules.append(rule)
            added += 1
        }
        rulesChanged()
        return added
    }

    func backupData() throws -> Data {
        try RulesBackup(rules: rules).encoded()
    }

    private func rulesChanged() {
        try? store.saveRules(rules)
        changed()
    }

    // MARK: Settings

    func update(_ change: (inout AppSettings) -> Void) {
        var copy = settings
        change(&copy)
        guard copy != settings else { return }
        settings = copy
        try? store.save(settings, to: .settings)
        changed()
    }

    var roamingMode: Bool {
        get { settings.roamingMode }
        set { update { $0.roamingMode = newValue } }
    }

    // MARK: Building and loading

    private func changed() {
        preview = DirectoryBuilder.build(rules: rules, spamList: spamList, settings: settings)
        scheduleApply()
    }

    /// Waits a moment so several quick edits load once.
    func scheduleApply(after delay: Duration = .milliseconds(800)) {
        applyTask?.cancel()
        applyTask = Task { [weak self] in
            try? await Task.sleep(for: delay)
            guard !Task.isCancelled else { return }
            await self?.apply()
        }
    }

    /// Loads now instead of waiting for a scheduled load. Used by the background refresh.
    func applyNow() async {
        applyTask?.cancel()
        applyTask = nil
        await apply()
    }

    /// Writes the block list and asks iPhone to load it. When iPhone refuses a large list,
    /// tries again with smaller entry limits so that at least single numbers and small series work.
    func apply() async {
        if isDemo { return }
        isApplying = true
        defer { isApplying = false }

        let wanted = settings.entryLimit
        let limits = [wanted] + AppSettings.entryLimitChoices.filter { $0 < wanted }.sorted(by: >)
        var lastError: Error?
        for limit in limits {
            let result = DirectoryBuilder.build(rules: rules, spamList: spamList, settings: settings, limit: limit)
            do {
                try store.save(result.snapshot, to: .snapshot)
                try await reloadWithRetry()
                let message = limit < wanted
                    ? "iPhone could not load \(wanted.grouped) entries, so RoamShield loaded a list of up to \(limit.grouped)."
                    : nil
                record(LoadStatus(date: Date(), succeeded: true, blockedCount: result.snapshot.blockedCount,
                                  labelledCount: result.snapshot.labelledCount, limitUsed: limit, message: message))
                extensionState = .enabled
                return
            } catch {
                lastError = error
                if CallDirectoryService.isDisabled(error) {
                    extensionState = .disabled
                    break
                }
                if !CallDirectoryService.isSizeProblem(error) { break }
            }
        }
        let text = lastError.map(CallDirectoryService.describe) ?? "The block list could not be saved."
        record(LoadStatus(date: Date(), succeeded: false, blockedCount: 0, labelledCount: 0,
                          limitUsed: wanted, message: text))
    }

    private func reloadWithRetry() async throws {
        for attempt in 0..<5 {
            do {
                try await callDirectory.reload()
                return
            } catch let error where CallDirectoryService.isBusy(error) && attempt < 4 {
                try await Task.sleep(for: .seconds(3))
            }
        }
    }

    func record(_ status: LoadStatus) {
        loadStatus = status
        try? store.save(status, to: .loadStatus)
    }

    func refreshExtensionState() async {
        if isDemo { return }
        extensionState = await callDirectory.state()
    }

    func openCallBlockingSettings() async {
        await callDirectory.openSettings()
    }

    // MARK: Shared spam list

    /// Downloads the list when it was last checked more than 12 hours ago, or always with `force`.
    /// Returns true when a new list was loaded.
    @discardableResult
    func refreshSpamList(force: Bool) async -> Bool {
        if isDemo || isRefreshingList { return false }
        if !force, let last = listMeta.lastChecked, Date().timeIntervalSince(last) < 12 * 60 * 60 { return false }
        isRefreshingList = true
        defer { isRefreshingList = false }
        var meta = listMeta
        do {
            switch try await listService.fetch(etag: spamList == nil ? nil : meta.etag) {
            case .notModified:
                meta.lastChecked = Date()
                meta.lastError = nil
                saveMeta(meta)
                return false
            case .updated(let list, let data, let etag):
                try store.write(data, to: .spamList)
                meta.lastChecked = Date()
                meta.lastChanged = Date()
                meta.etag = etag
                meta.lastError = nil
                saveMeta(meta)
                spamList = list
                changed()
                return true
            }
        } catch {
            meta.lastChecked = Date()
            meta.lastError = (error as? LocalizedError)?.errorDescription ?? "Could not download the list. Check the internet connection."
            saveMeta(meta)
            return false
        }
    }

    private func saveMeta(_ meta: SpamListMeta) {
        listMeta = meta
        try? store.save(meta, to: .spamListMeta)
    }

    // MARK: Checking a number

    func check(_ raw: String) -> NumberCheck? {
        NumberCheck.check(raw, rules: rules, spamList: spamList, settings: settings, result: preview)
    }

    func report(for rule: Rule) -> SourceReport? {
        preview.report(for: .rule(rule.id))
    }

    func report(for entry: SpamListEntry) -> SourceReport? {
        preview.report(for: .listEntry(type: entry.type, value: entry.value))
    }
}
