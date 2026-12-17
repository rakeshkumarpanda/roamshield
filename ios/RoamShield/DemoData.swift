import Foundation
import RoamShieldKit

/// Sample rules and list for screenshots. Start the app with the launch arguments
/// `-RSDemo YES` (and optionally `-RSTab rules`) to use it. Nothing is written to the App Group.
enum DemoData {
    @MainActor
    static func makeModel() -> AppModel {
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("RoamShieldDemo", isDirectory: true)
        try? FileManager.default.removeItem(at: dir)
        let store = SharedStore(directory: dir)
        let rules = [
            Rule(name: "Bank and insurer calls", type: .prefix, value: "+911600", action: .allow),
            Rule(name: "Promo series 1409", type: .prefix, value: "+911409", action: .reject),
            Rule(name: "Loan agent", type: .exact, value: "+919876500011", action: .reject),
            Rule(name: "Unknown UAE mobiles", type: .prefix, value: "+97156", action: .reject, activeIn: .roamingOnly),
            Rule(name: "Old courier scam", type: .exact, value: "+918800012345", action: .reject, enabled: false),
        ]
        let list = SpamList(updatedAt: "2026-12-17T00:00:00Z", entries: [
            SpamListEntry(type: .prefix, value: "+91140", category: .telemarketing, label: "Telemarketing 140 series (TRAI)"),
            SpamListEntry(type: .exact, value: "+919000000002", category: .scam, label: "Fake KYC call"),
            SpamListEntry(type: .exact, value: "+917000000003", category: .loan, label: "Personal loan offers"),
            SpamListEntry(type: .exact, value: "+918000000004", category: .other, label: "Survey calls"),
        ])
        try? store.saveRules(rules)
        try? store.save(list, to: .spamList)
        try? store.save(SpamListMeta(lastChecked: Date(), lastChanged: Date().addingTimeInterval(-3600)), to: .spamListMeta)
        let model = AppModel(store: store, usingAppGroup: true, isDemo: true)
        let snapshot = model.preview.snapshot
        model.record(LoadStatus(date: Date().addingTimeInterval(-300), succeeded: true, blockedCount: snapshot.blockedCount,
                                labelledCount: snapshot.labelledCount, limitUsed: AppSettings.defaultEntryLimit))
        model.extensionState = .enabled
        return model
    }
}
