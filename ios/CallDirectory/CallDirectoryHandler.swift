import CallKit
import Foundation
import RoamShieldKit

/// Hands the block list and caller ID labels to iPhone.
///
/// The app builds the list (directory.json in the App Group) and asks iPhone to reload this
/// extension. iPhone then calls `beginRequest`, and every entry must be added in ascending order.
/// The list is always loaded in full: incremental loads remove everything first.
final class CallDirectoryHandler: CXCallDirectoryProvider {
    override func beginRequest(with context: CXCallDirectoryExtensionContext) {
        context.delegate = self

        guard let groupID = Bundle.main.object(forInfoDictionaryKey: "RSAppGroupID") as? String,
              let store = SharedStore.appGroup(groupID) else {
            // Not signed with the App Group: load an empty list rather than fail.
            if context.isIncremental {
                context.removeAllBlockingEntries()
                context.removeAllIdentificationEntries()
            }
            context.completeRequest()
            return
        }
        let snapshot = store.load(DirectorySnapshot.self, from: .snapshot) ?? DirectorySnapshot()

        if context.isIncremental {
            context.removeAllBlockingEntries()
            context.removeAllIdentificationEntries()
        }

        for range in snapshot.blocked {
            Self.inChunks(range) { number in
                context.addBlockingEntry(withNextSequentialPhoneNumber: number)
            }
        }
        for item in snapshot.labelled {
            let label = snapshot.labels.indices.contains(item.label) ? snapshot.labels[item.label] : "Spam"
            Self.inChunks(item.range) { number in
                context.addIdentificationEntry(withNextSequentialPhoneNumber: number, label: label)
            }
        }
        context.completeRequest()
    }

    /// Calls `body` for every number in `range`, in ascending order, draining the autorelease
    /// pool every 20,000 numbers so memory stays flat while loading millions of entries.
    private static func inChunks(_ range: NumberRange, _ body: (Int64) -> Void) {
        let chunk: Int64 = 20_000
        var start = range.lower
        while start <= range.upper {
            let end = range.upper - start < chunk ? range.upper : start + chunk - 1
            autoreleasepool {
                var n = start
                while n <= end {
                    body(n)
                    n += 1
                }
            }
            if end == range.upper { break }
            start = end + 1
        }
    }
}

extension CallDirectoryHandler: CXCallDirectoryExtensionContextDelegate {
    func requestFailed(for extensionContext: CXCallDirectoryExtensionContext, withError error: Error) {
        // iPhone reports the failure to the app, which retries with a smaller list.
        NSLog("RoamShield call directory load failed: \(error.localizedDescription)")
    }
}
