import Foundation

/// An inclusive range of phone numbers in E.164 digit form, for example
/// 911400000000...911409999999 for the Indian 140 series.
public struct NumberRange: Hashable, Sendable, Codable, Comparable {
    public var lower: Int64
    public var upper: Int64

    public init(_ lower: Int64, _ upper: Int64) {
        precondition(lower <= upper, "empty range")
        self.lower = lower
        self.upper = upper
    }

    public init(single number: Int64) {
        self.init(number, number)
    }

    public var count: Int64 { upper - lower + 1 }

    public func contains(_ number: Int64) -> Bool { number >= lower && number <= upper }

    public static func < (a: NumberRange, b: NumberRange) -> Bool {
        a.lower == b.lower ? a.upper < b.upper : a.lower < b.lower
    }

    // Stored as [lower, upper] to keep the shared file small.
    public init(from decoder: Decoder) throws {
        var c = try decoder.unkeyedContainer()
        let lower = try c.decode(Int64.self)
        let upper = try c.decode(Int64.self)
        guard lower <= upper else {
            throw DecodingError.dataCorruptedError(in: c, debugDescription: "empty range")
        }
        self.init(lower, upper)
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.unkeyedContainer()
        try c.encode(lower)
        try c.encode(upper)
    }
}

/// A set of numbers kept as sorted, disjoint, non-touching ranges.
public struct NumberRangeSet: Hashable, Sendable {
    public private(set) var ranges: [NumberRange] = []

    public init() {}

    public init<S: Sequence>(_ ranges: S) where S.Element == NumberRange {
        for r in ranges { insert(r) }
    }

    public var isEmpty: Bool { ranges.isEmpty }

    /// How many numbers the set holds.
    public var count: Int64 { ranges.reduce(0) { $0 + $1.count } }

    /// Index of the first range whose upper end is at or after `number`.
    private func firstIndex(endingAtOrAfter number: Int64) -> Int {
        var low = 0
        var high = ranges.count
        while low < high {
            let mid = (low + high) / 2
            if ranges[mid].upper < number { low = mid + 1 } else { high = mid }
        }
        return low
    }

    public func contains(_ number: Int64) -> Bool {
        let i = firstIndex(endingAtOrAfter: number)
        return i < ranges.count && ranges[i].lower <= number
    }

    public mutating func insert(_ range: NumberRange) {
        // Ranges that overlap or touch the new one are merged into it.
        let touchFrom = range.lower == Int64.min ? range.lower : range.lower - 1
        let start = firstIndex(endingAtOrAfter: touchFrom)
        var lower = range.lower
        var upper = range.upper
        var end = start
        while end < ranges.count, ranges[end].lower <= (upper == Int64.max ? upper : upper + 1) {
            lower = min(lower, ranges[end].lower)
            upper = max(upper, ranges[end].upper)
            end += 1
        }
        ranges.replaceSubrange(start..<end, with: [NumberRange(lower, upper)])
    }

    public mutating func formUnion(_ other: NumberRangeSet) {
        for r in other.ranges { insert(r) }
    }

    public func union(_ other: NumberRangeSet) -> NumberRangeSet {
        var copy = self
        copy.formUnion(other)
        return copy
    }

    /// Numbers in this set that are not in `other`.
    public func subtracting(_ other: NumberRangeSet) -> NumberRangeSet {
        var result: [NumberRange] = []
        var j = 0
        for r in ranges {
            var lower = r.lower
            let upper = r.upper
            while j < other.ranges.count, other.ranges[j].upper < lower { j += 1 }
            var k = j
            var done = false
            while k < other.ranges.count, other.ranges[k].lower <= upper {
                let cut = other.ranges[k]
                if cut.lower > lower { result.append(NumberRange(lower, cut.lower - 1)) }
                if cut.upper >= upper { done = true; break }
                lower = cut.upper + 1
                k += 1
            }
            if !done { result.append(NumberRange(lower, upper)) }
        }
        var set = NumberRangeSet()
        set.ranges = result
        return set
    }

    /// How many numbers of `range` are not in the set yet.
    public func countMissing(from range: NumberRange) -> Int64 {
        NumberRangeSet([range]).subtracting(self).count
    }
}

/// Caller ID labels over ranges. Later paints win where ranges overlap.
public struct LabelMap: Sendable {
    public struct Segment: Hashable, Sendable {
        public var range: NumberRange
        public var label: Int
    }

    public private(set) var segments: [Segment] = []

    public init() {}

    public var count: Int64 { segments.reduce(0) { $0 + $1.range.count } }

    /// Puts `label` on every number of `range`, replacing labels already there.
    public mutating func paint(_ range: NumberRange, label: Int) {
        var out: [Segment] = []
        out.reserveCapacity(segments.count + 2)
        var placed = false
        for s in segments {
            if s.range.upper < range.lower {
                out.append(s)
                continue
            }
            if s.range.lower > range.upper {
                if !placed { out.append(Segment(range: range, label: label)); placed = true }
                out.append(s)
                continue
            }
            // Overlap: keep the parts outside the new range.
            if s.range.lower < range.lower {
                out.append(Segment(range: NumberRange(s.range.lower, range.lower - 1), label: s.label))
            }
            if !placed { out.append(Segment(range: range, label: label)); placed = true }
            if s.range.upper > range.upper {
                out.append(Segment(range: NumberRange(range.upper + 1, s.range.upper), label: s.label))
            }
        }
        if !placed { out.append(Segment(range: range, label: label)) }
        segments = out
    }

    /// Removes every number that is in `set`.
    public mutating func remove(_ set: NumberRangeSet) {
        var out: [Segment] = []
        for s in segments {
            for piece in NumberRangeSet([s.range]).subtracting(set).ranges {
                out.append(Segment(range: piece, label: s.label))
            }
        }
        segments = out
    }

    public func label(for number: Int64) -> Int? {
        var low = 0
        var high = segments.count
        while low < high {
            let mid = (low + high) / 2
            if segments[mid].range.upper < number { low = mid + 1 } else { high = mid }
        }
        guard low < segments.count, segments[low].range.lower <= number else { return nil }
        return segments[low].label
    }
}
