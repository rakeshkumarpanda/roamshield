import XCTest
@testable import RoamShieldKit

final class PhoneNumbersTests: XCTestCase {
    func testNormalisesIndianForms() {
        for raw in ["+91 98765 43210", "0091 9876543210", "09876543210", "9876543210", "919876543210", "+91-98765-43210", "(+91) 98765 43210"] {
            XCTAssertEqual(PhoneNumbers.normalizeNumber(raw, homeCountryCode: "91"), "919876543210", raw)
        }
    }

    func testNormalisesForeignNumbers() {
        XCTAssertEqual(PhoneNumbers.normalizeNumber("+971 50 123 4567", homeCountryCode: "91"), "971501234567")
        XCTAssertEqual(PhoneNumbers.normalizeNumber("00971501234567", homeCountryCode: "91"), "971501234567")
        XCTAssertEqual(PhoneNumbers.normalizeNumber("050 123 4567", homeCountryCode: "971"), "971501234567")
    }

    func testRejectsJunk() {
        XCTAssertNil(PhoneNumbers.normalizeNumber("call me", homeCountryCode: "91"))
        XCTAssertNil(PhoneNumbers.normalizeNumber("+91 98765 4321x", homeCountryCode: "91"))
        XCTAssertNil(PhoneNumbers.normalizeNumber("+1234567890123456", homeCountryCode: "91"))
        XCTAssertNil(PhoneNumbers.normalizeNumber("", homeCountryCode: "91"))
    }

    func testNormalisesSeries() {
        XCTAssertEqual(PhoneNumbers.normalizePrefix("140", homeCountryCode: "91"), "91140")
        XCTAssertEqual(PhoneNumbers.normalizePrefix("0140", homeCountryCode: "91"), "91140")
        XCTAssertEqual(PhoneNumbers.normalizePrefix("+91 140", homeCountryCode: "91"), "91140")
        XCTAssertEqual(PhoneNumbers.normalizePrefix("+92", homeCountryCode: "91"), "92")
    }

    func testSplitsCountryCodes() {
        XCTAssertEqual(PhoneNumbers.splitCountryCode("14155550123")?.countryCode, "1")
        XCTAssertEqual(PhoneNumbers.splitCountryCode("447700900123")?.countryCode, "44")
        XCTAssertEqual(PhoneNumbers.splitCountryCode("919876543210")?.countryCode, "91")
        XCTAssertEqual(PhoneNumbers.splitCountryCode("971501234567")?.countryCode, "971")
        XCTAssertNil(PhoneNumbers.splitCountryCode("0123"))
    }

    func testFormats() {
        XCTAssertEqual(PhoneNumbers.format("919876543210"), "+91 98765 43210")
        XCTAssertEqual(PhoneNumbers.format("971501234567"), "+971 50 123 4567")
        XCTAssertEqual(PhoneNumbers.formatPrefix("91140"), "+91 140")
        XCTAssertEqual(PhoneNumbers.formatPrefix("92"), "+92")
    }
}

final class ExpansionTests: XCTestCase {
    func rule(_ type: RuleType, _ value: String, _ action: RuleAction = .reject, length: Int? = nil) -> Rule {
        Rule(name: value, type: type, value: value, action: action, numberLength: length)
    }

    func testIndianSeriesIsTenMillionNumbers() throws {
        let ranges = try Expansion.blockRanges(for: rule(.prefix, "+91140")).get()
        XCTAssertEqual(ranges, [NumberRange(911_400_000_000, 911_409_999_999)])
        XCTAssertEqual(ranges[0].count, 10_000_000)
    }

    func testUAESeriesCoversBothLengths() throws {
        let ranges = try Expansion.blockRanges(for: rule(.prefix, "+97150")).get()
        XCTAssertEqual(ranges, [NumberRange(97_150_000_000, 97_150_999_999), NumberRange(971_500_000_000, 971_509_999_999)])
    }

    func testUnknownCountryNeedsLength() throws {
        XCTAssertThrowsError(try Expansion.blockRanges(for: rule(.prefix, "+49151")).get()) { error in
            XCTAssertEqual(error as? Expansion.Failure, .unknownLength(countryCode: "49"))
        }
        let ranges = try Expansion.blockRanges(for: rule(.prefix, "+49151", length: 13)).get()
        XCTAssertEqual(ranges.first?.count, 100_000_000)
    }

    func testExactAndCountry() throws {
        XCTAssertEqual(try Expansion.blockRanges(for: rule(.exact, "+919876543210")).get(), [NumberRange(single: 919_876_543_210)])
        let country = try Expansion.blockRanges(for: rule(.country, "+92")).get()
        XCTAssertEqual(country.first?.count, 10_000_000_000)
        XCTAssertThrowsError(try Expansion.blockRanges(for: rule(.country, "+9230")).get())
    }

    func testPatterns() throws {
        XCTAssertEqual(try Expansion.blockRanges(for: rule(.pattern, "+91 1600 ######")).get(),
                       [NumberRange(911_600_000_000, 911_600_999_999)])
        let middle = try Expansion.blockRanges(for: rule(.pattern, "+9198#6543210")).get()
        XCTAssertEqual(middle.count, 10)
        XCTAssertEqual(middle.first, NumberRange(single: 919_806_543_210))
        XCTAssertEqual(try Expansion.blockRanges(for: rule(.pattern, "+91140*")).get(),
                       try Expansion.blockRanges(for: rule(.prefix, "+91140")).get())
        XCTAssertThrowsError(try Expansion.blockRanges(for: rule(.pattern, "+91*140")).get())
    }

    func testAllowCoversEveryLength() {
        let ranges = Expansion.allowRanges(for: rule(.prefix, "+971", .allow))
        XCTAssertTrue(ranges.contains { $0.contains(97_150_123_456) })
        XCTAssertTrue(ranges.contains { $0.contains(971_501_234_567) })
    }
}

final class RangeTests: XCTestCase {
    func testInsertMergesOverlappingAndTouching() {
        var set = NumberRangeSet()
        set.insert(NumberRange(10, 20))
        set.insert(NumberRange(30, 40))
        set.insert(NumberRange(21, 29))
        XCTAssertEqual(set.ranges, [NumberRange(10, 40)])
        set.insert(NumberRange(5, 5))
        set.insert(NumberRange(50, 60))
        XCTAssertEqual(set.ranges, [NumberRange(5, 5), NumberRange(10, 40), NumberRange(50, 60)])
        set.insert(NumberRange(0, 100))
        XCTAssertEqual(set.ranges, [NumberRange(0, 100)])
        XCTAssertEqual(set.count, 101)
    }

    func testSubtracting() {
        let set = NumberRangeSet([NumberRange(0, 100), NumberRange(200, 300)])
        let cut = NumberRangeSet([NumberRange(50, 50), NumberRange(90, 210), NumberRange(300, 400)])
        XCTAssertEqual(set.subtracting(cut).ranges, [NumberRange(0, 49), NumberRange(51, 89), NumberRange(211, 299)])
        XCTAssertTrue(set.contains(250))
        XCTAssertFalse(set.contains(150))
    }

    func testRandomSetsMatchPlainSets() {
        var rng = SystemRandomNumberGenerator()
        for _ in 0..<200 {
            var a = NumberRangeSet(), b = NumberRangeSet()
            var plainA = Set<Int64>(), plainB = Set<Int64>()
            for _ in 0..<6 {
                let lo = Int64.random(in: 0...80, using: &rng), len = Int64.random(in: 0...15, using: &rng)
                a.insert(NumberRange(lo, lo + len)); plainA.formUnion(lo...(lo + len))
                let lo2 = Int64.random(in: 0...80, using: &rng), len2 = Int64.random(in: 0...15, using: &rng)
                b.insert(NumberRange(lo2, lo2 + len2)); plainB.formUnion(lo2...(lo2 + len2))
            }
            let diff = a.subtracting(b)
            XCTAssertEqual(diff.count, Int64(plainA.subtracting(plainB).count))
            for n in Int64(0)...100 {
                XCTAssertEqual(diff.contains(n), plainA.contains(n) && !plainB.contains(n))
            }
            // Ranges stay sorted, disjoint and not touching.
            for (x, y) in zip(diff.ranges, diff.ranges.dropFirst()) { XCTAssertLessThan(x.upper + 1, y.lower) }
        }
    }

    func testLabelPaintingNarrowWins() {
        var map = LabelMap()
        map.paint(NumberRange(0, 100), label: 0)
        map.paint(NumberRange(40, 60), label: 1)
        XCTAssertEqual(map.label(for: 39), 0)
        XCTAssertEqual(map.label(for: 40), 1)
        XCTAssertEqual(map.label(for: 61), 0)
        map.remove(NumberRangeSet([NumberRange(0, 10)]))
        XCTAssertNil(map.label(for: 5))
        XCTAssertEqual(map.count, 90)
    }
}

final class BuilderTests: XCTestCase {
    let list = SpamList(updatedAt: "2026-12-17T00:00:00Z", entries: [
        SpamListEntry(type: .prefix, value: "+91140", category: .telemarketing, label: "Telemarketing 140 series (TRAI)"),
        SpamListEntry(type: .exact, value: "+919000000001", category: .other, label: ""),
        SpamListEntry(type: .exact, value: "+919000000002", category: .scam, label: "Fake KYC call"),
    ])

    func testAllowWinsAndSeriesIsBlocked() {
        let rules = [
            Rule(name: "Bank", type: .exact, value: "+911400000123", action: .allow),
            Rule(name: "One spammer", type: .exact, value: "+919999999999", action: .reject),
        ]
        let result = DirectoryBuilder.build(rules: rules, spamList: list, settings: AppSettings())
        let blocked = NumberRangeSet(result.snapshot.blocked)
        XCTAssertFalse(blocked.contains(911_400_000_123))
        XCTAssertTrue(blocked.contains(911_400_000_124))
        XCTAssertTrue(blocked.contains(919_999_999_999))
        XCTAssertTrue(blocked.contains(919_000_000_002))
        XCTAssertEqual(result.snapshot.blockedCount, 10_000_000 - 1 + 2)
        // OTHER is labelled by default.
        XCTAssertEqual(result.snapshot.labelledCount, 1)
        XCTAssertEqual(result.snapshot.labels, ["Spam: Spam"])
        XCTAssertTrue(result.problems.isEmpty)
    }

    func testLimitSkipsLargeSeriesButKeepsSmallEntries() {
        var settings = AppSettings()
        settings.entryLimit = 1_000_000
        let rules = [Rule(name: "Spammer", type: .exact, value: "+919999999999", action: .reject)]
        let result = DirectoryBuilder.build(rules: rules, spamList: list, settings: settings)
        XCTAssertEqual(result.snapshot.blockedCount, 2)
        XCTAssertEqual(result.problems.count, 1)
        XCTAssertEqual(result.problems.first?.status, .overLimit(needed: 10_000_000))
    }

    func testRoamingOnlyRules() {
        let rules = [Rule(name: "Unknown UAE", type: .prefix, value: "+9715", action: .reject, activeIn: .roamingOnly)]
        var settings = AppSettings()
        settings.sharedListEnabled = false
        settings.entryLimit = 200_000_000
        XCTAssertEqual(DirectoryBuilder.build(rules: rules, spamList: nil, settings: settings).snapshot.blockedCount, 0)
        settings.roamingMode = true
        XCTAssertEqual(DirectoryBuilder.build(rules: rules, spamList: nil, settings: settings).snapshot.blockedCount, 110_000_000)
    }

    func testCategoryActions() {
        var settings = AppSettings()
        settings.setAction(.label, for: .telemarketing)
        settings.setAction(.off, for: .other)
        let result = DirectoryBuilder.build(rules: [], spamList: list, settings: settings)
        XCTAssertEqual(result.snapshot.blockedCount, 1)
        XCTAssertEqual(result.snapshot.labelledCount, 10_000_000)
        XCTAssertEqual(result.snapshot.labels, ["Spam: Telemarketing 140 series (TRAI)"])
    }

    func testNumbersComeOutAscendingAndUnique() {
        let rules = [
            Rule(name: "a", type: .pattern, value: "+9198#6543210", action: .reject),
            Rule(name: "b", type: .exact, value: "+919806543210", action: .reject),
            Rule(name: "c", type: .exact, value: "+14155550123", action: .reject),
        ]
        var settings = AppSettings()
        settings.sharedListEnabled = false
        let snapshot = DirectoryBuilder.build(rules: rules, spamList: nil, settings: settings).snapshot
        var numbers: [Int64] = []
        snapshot.forEachBlockedNumber { numbers.append($0) }
        XCTAssertEqual(numbers.count, 11)
        XCTAssertEqual(numbers, numbers.sorted())
        XCTAssertEqual(Set(numbers).count, numbers.count)
    }

    func testSnapshotRoundTrip() throws {
        let snapshot = DirectoryBuilder.build(rules: [], spamList: list, settings: AppSettings()).snapshot
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        let store = SharedStore(directory: dir)
        try store.save(snapshot, to: .snapshot)
        let read = store.load(DirectorySnapshot.self, from: .snapshot)
        XCTAssertEqual(read?.blocked, snapshot.blocked)
        XCTAssertEqual(read?.labelled, snapshot.labelled)
        XCTAssertEqual(read?.labels, snapshot.labels)
        try? FileManager.default.removeItem(at: dir)
    }

    func testNumberCheck() {
        var settings = AppSettings()
        let rules = [
            Rule(name: "Bank", type: .exact, value: "+911400000123", action: .allow),
            Rule(name: "UAE when away", type: .prefix, value: "+9715", action: .reject, activeIn: .roamingOnly),
        ]
        let result = DirectoryBuilder.build(rules: rules, spamList: list, settings: settings)
        func check(_ n: String) -> NumberCheck? {
            NumberCheck.check(n, rules: rules, spamList: list, settings: settings, result: result)
        }
        XCTAssertEqual(check("1400000123")?.outcome, .rings)
        XCTAssertEqual(check("1401234567")?.outcome, .blocked)
        XCTAssertEqual(check("+91 1401234567")?.reason, "Blocked by the shared spam list: Telemarketing 140 series (TRAI).")
        XCTAssertEqual(check("9000000001")?.outcome, .labelled("Spam: Spam"))
        XCTAssertTrue(check("+971501234567")?.reason.contains("Roaming mode") ?? false)
        XCTAssertEqual(check("9876543210")?.outcome, .rings)
        XCTAssertNil(check("hello"))

        settings.entryLimit = 1_000_000
        let small = DirectoryBuilder.build(rules: rules, spamList: list, settings: settings)
        let skipped = NumberCheck.check("1401234567", rules: rules, spamList: list, settings: settings, result: small)
        XCTAssertEqual(skipped?.outcome, .rings)
        XCTAssertTrue(skipped?.reason.contains("entry limit") ?? false)
    }
}

final class FileFormatTests: XCTestCase {
    func testReadsAndroidBackup() throws {
        let json = """
        {"format":"roamshield-rules","version":1,"exportedAt":1765965600000,"rules":[
          {"id":3,"name":"Telemarketing 140","type":"PREFIX","value":"+91140","action":"REJECT","activeIn":"ALWAYS","timeWindow":null,"enabled":true,"createdAt":1},
          {"id":4,"name":"Night","type":"PATTERN","value":"+911600######","action":"SILENCE","activeIn":"ROAMING_ONLY","timeWindow":{"startMinute":1320,"endMinute":420},"enabled":false,"createdAt":2}
        ]}
        """
        let backup = try RulesBackup.decode(Data(json.utf8))
        XCTAssertEqual(backup.rules.count, 2)
        XCTAssertEqual(backup.rules[1].timeWindow, TimeWindow(startMinute: 1320, endMinute: 420))
        XCTAssertEqual(backup.rules[1].action, .silence)
        let again = try RulesBackup.decode(try backup.encoded())
        XCTAssertEqual(again.rules, backup.rules)
        XCTAssertThrowsError(try RulesBackup.decode(Data("{\"format\":\"other\",\"version\":1,\"exportedAt\":0,\"rules\":[]}".utf8)))
    }

    func testReadsSpamListAndSkipsUnknownEntries() throws {
        let json = """
        {"format":"roamshield-spam-list","version":1,"updatedAt":"2026-12-17T00:00:00Z","entries":[
          {"type":"PREFIX","value":"+91140","category":"TELEMARKETING","label":"Telemarketing 140 series (TRAI)"},
          {"type":"WILDCARD","value":"+91","category":"SCAM","label":""},
          {"type":"EXACT","value":"+91 98","category":"SCAM","label":""},
          {"type":"EXACT","value":"+919000000002","category":"NEW_THING"}
        ]}
        """
        let list = try SpamList.decode(Data(json.utf8))
        XCTAssertEqual(list.entries.count, 2)
        XCTAssertEqual(list.entries[1].category, .other)
        XCTAssertNotNil(list.updatedDate)
        XCTAssertThrowsError(try SpamList.decode(Data("{\"format\":\"roamshield-spam-list\",\"version\":2,\"entries\":[]}".utf8)))
    }

    func testReadsRepositorySpamList() throws {
        // ios/RoamShieldKit/Tests/RoamShieldKitTests -> repository root
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent().deletingLastPathComponent()
        let url = root.appendingPathComponent("spam-list/v1/list.json")
        guard let data = try? Data(contentsOf: url) else { throw XCTSkip("spam list not found at \(url.path)") }
        let list = try SpamList.decode(data)
        XCTAssertFalse(list.entries.isEmpty)
    }

    func testSettingsDefaultsForMissingKeys() throws {
        let settings = try JSONDecoder().decode(AppSettings.self, from: Data("{\"roamingMode\":true}".utf8))
        XCTAssertTrue(settings.roamingMode)
        XCTAssertEqual(settings.homeCountryCode, "91")
        XCTAssertEqual(settings.entryLimit, AppSettings.defaultEntryLimit)
        XCTAssertEqual(settings.action(for: .scam), .block)
        XCTAssertEqual(settings.action(for: .other), .label)
    }
}
