import Foundation

/// What the Call Directory extension loads: sorted, disjoint number ranges to block,
/// and sorted, disjoint ranges with a caller ID label.
public struct DirectorySnapshot: Codable, Sendable, Equatable {
    public struct LabelledRange: Codable, Sendable, Equatable {
        public var range: NumberRange
        public var label: Int

        public init(range: NumberRange, label: Int) {
            self.range = range
            self.label = label
        }

        // Stored as [lower, upper, labelIndex].
        public init(from decoder: Decoder) throws {
            var c = try decoder.unkeyedContainer()
            let lower = try c.decode(Int64.self)
            let upper = try c.decode(Int64.self)
            label = try c.decode(Int.self)
            guard lower <= upper else {
                throw DecodingError.dataCorruptedError(in: c, debugDescription: "empty range")
            }
            range = NumberRange(lower, upper)
        }

        public func encode(to encoder: Encoder) throws {
            var c = encoder.unkeyedContainer()
            try c.encode(range.lower)
            try c.encode(range.upper)
            try c.encode(label)
        }
    }

    public var builtAt: Date
    public var blocked: [NumberRange]
    public var labelled: [LabelledRange]
    public var labels: [String]

    public init(builtAt: Date = Date(), blocked: [NumberRange] = [], labelled: [LabelledRange] = [], labels: [String] = []) {
        self.builtAt = builtAt
        self.blocked = blocked
        self.labelled = labelled
        self.labels = labels
    }

    public var blockedCount: Int64 { blocked.reduce(0) { $0 + $1.count } }
    public var labelledCount: Int64 { labelled.reduce(0) { $0 + $1.range.count } }
    public var entryCount: Int64 { blockedCount + labelledCount }

    /// Calls `body` with every blocked number in ascending order, as the Call Directory requires.
    public func forEachBlockedNumber(_ body: (Int64) -> Void) {
        for r in blocked {
            var n = r.lower
            while true {
                body(n)
                if n == r.upper { break }
                n += 1
            }
        }
    }

    /// Calls `body` with every labelled number and its label in ascending order.
    public func forEachLabelledNumber(_ body: (Int64, String) -> Void) {
        for item in labelled {
            let text = labels.indices.contains(item.label) ? labels[item.label] : "Spam"
            var n = item.range.lower
            while true {
                body(n, text)
                if n == item.range.upper { break }
                n += 1
            }
        }
    }
}

/// Where a number range came from.
public enum Source: Hashable, Sendable {
    case rule(Int64)
    case listEntry(type: SpamListEntry.EntryType, value: String)
}

/// What happened to one rule or list entry in a build.
public struct SourceReport: Hashable, Sendable, Identifiable {
    public enum Status: Hashable, Sendable {
        /// Blocked, adding this many numbers that nothing else covered.
        case blocked(added: Int64)
        /// Labelled, adding this many numbers.
        case labelled(added: Int64)
        /// Allow rule in force.
        case allowing
        /// Turned off, or not in force for the current Roaming mode state.
        case inactive
        /// Would need this many more entries than the limit leaves.
        case overLimit(needed: Int64)
        case failed(Expansion.Failure)
    }

    public var source: Source
    public var title: String
    public var status: Status
    /// Numbers the rule or entry covers before overlaps are removed.
    public var size: Int64

    public var id: Source { source }
}

public struct BuildResult: Sendable {
    public var snapshot: DirectorySnapshot
    public var reports: [SourceReport]
    public var limit: Int

    public func report(for source: Source) -> SourceReport? {
        reports.first { $0.source == source }
    }

    /// Reports for rules and entries that were left out because of the limit or an error.
    public var problems: [SourceReport] {
        reports.filter {
            switch $0.status {
            case .overLimit, .failed: return true
            default: return false
            }
        }
    }
}

public enum DirectoryBuilder {
    struct Candidate {
        var source: Source
        var title: String
        var ranges: [NumberRange]
        var size: Int64
        var isUserRule: Bool
        var label: String?
    }

    /// Builds what iPhone should block and label.
    ///
    /// Allow rules win over everything. Block entries are added smallest first, so single numbers
    /// and short series always fit, and a series that would pass `limit` is skipped and reported.
    /// Labels use what the limit leaves after blocking.
    public static func build(
        rules: [Rule],
        spamList: SpamList?,
        settings: AppSettings,
        limit: Int? = nil,
        now: Date = Date()
    ) -> BuildResult {
        let limit = limit ?? settings.entryLimit
        var reports: [SourceReport] = []
        var allow = NumberRangeSet()
        var blockCandidates: [Candidate] = []
        var labelCandidates: [Candidate] = []

        for rule in rules {
            let source = Source.rule(rule.id)
            guard rule.isActive(roaming: settings.roamingMode) else {
                reports.append(SourceReport(source: source, title: rule.name, status: .inactive, size: 0))
                continue
            }
            if rule.action == .allow {
                let ranges = Expansion.allowRanges(for: rule)
                for r in ranges { allow.insert(r) }
                reports.append(SourceReport(source: source, title: rule.name, status: .allowing,
                                            size: NumberRangeSet(ranges).count))
                continue
            }
            switch Expansion.blockRanges(for: rule) {
            case .success(let ranges):
                blockCandidates.append(Candidate(source: source, title: rule.name, ranges: ranges,
                                                 size: NumberRangeSet(ranges).count, isUserRule: true, label: nil))
            case .failure(let failure):
                reports.append(SourceReport(source: source, title: rule.name, status: .failed(failure), size: 0))
            }
        }

        if settings.sharedListEnabled, let list = spamList {
            var seen = Set<Source>()
            for entry in list.entries {
                let source = Source.listEntry(type: entry.type, value: entry.value)
                guard seen.insert(source).inserted else { continue }
                let title = entry.label.isEmpty ? entry.category.title : entry.label
                let action = settings.action(for: entry.category)
                if action == .off {
                    reports.append(SourceReport(source: source, title: title, status: .inactive, size: 0))
                    continue
                }
                switch Expansion.ranges(for: entry) {
                case .success(let ranges):
                    let candidate = Candidate(source: source, title: title, ranges: ranges,
                                              size: NumberRangeSet(ranges).count, isUserRule: false,
                                              label: entry.callerIDLabel)
                    if action == .block { blockCandidates.append(candidate) } else { labelCandidates.append(candidate) }
                case .failure(let failure):
                    reports.append(SourceReport(source: source, title: title, status: .failed(failure), size: 0))
                }
            }
        }

        // Smallest first. On a tie your own rules come before the shared list.
        let order: (Candidate, Candidate) -> Bool = { a, b in
            if a.size != b.size { return a.size < b.size }
            return a.isUserRule && !b.isUserRule
        }

        var used: Int64 = 0
        var blocked = NumberRangeSet()
        for c in blockCandidates.sorted(by: order) {
            let fresh = NumberRangeSet(c.ranges).subtracting(allow).subtracting(blocked)
            let added = fresh.count
            if used + added > Int64(limit) {
                reports.append(SourceReport(source: c.source, title: c.title, status: .overLimit(needed: added), size: c.size))
                continue
            }
            blocked.formUnion(fresh)
            used += added
            reports.append(SourceReport(source: c.source, title: c.title, status: .blocked(added: added), size: c.size))
        }

        // Labels: pick what fits smallest first, then paint widest first so narrower entries win.
        let excluded = allow.union(blocked)
        var labelled = NumberRangeSet()
        var accepted: [Candidate] = []
        for c in labelCandidates.sorted(by: order) {
            let fresh = NumberRangeSet(c.ranges).subtracting(excluded).subtracting(labelled)
            let added = fresh.count
            if used + added > Int64(limit) {
                reports.append(SourceReport(source: c.source, title: c.title, status: .overLimit(needed: added), size: c.size))
                continue
            }
            labelled.formUnion(fresh)
            used += added
            accepted.append(c)
            reports.append(SourceReport(source: c.source, title: c.title, status: .labelled(added: added), size: c.size))
        }
        var labels: [String] = []
        var labelIndex: [String: Int] = [:]
        var map = LabelMap()
        for c in accepted.sorted(by: { order($1, $0) }) {
            let text = c.label ?? "Spam"
            let index: Int
            if let known = labelIndex[text] {
                index = known
            } else {
                index = labels.count
                labels.append(text)
                labelIndex[text] = index
            }
            for r in c.ranges { map.paint(r, label: index) }
        }
        map.remove(excluded)

        let snapshot = DirectorySnapshot(
            builtAt: now,
            blocked: blocked.ranges,
            labelled: map.segments.map { DirectorySnapshot.LabelledRange(range: $0.range, label: $0.label) },
            labels: labels
        )
        return BuildResult(snapshot: snapshot, reports: reports, limit: limit)
    }
}
