import Foundation

/// Phone number helpers. Every number is kept as E.164 digits without the plus sign,
/// for example "919876543210", because that is the form the Call Directory uses.
public enum PhoneNumbers {
    /// Two digit country calling codes. Codes that start with 1 or 7 have one digit.
    /// Every other code has three digits.
    static let twoDigitCodes: Set<String> = [
        "20", "27", "30", "31", "32", "33", "34", "36", "39", "40", "41", "43", "44", "45",
        "46", "47", "48", "49", "51", "52", "53", "54", "55", "56", "57", "58", "60", "61",
        "62", "63", "64", "65", "66", "81", "82", "84", "86", "90", "91", "92", "93", "94",
        "95", "98",
    ]

    /// Length of the national number (after the country code) for countries where it is fixed
    /// or has a small set of values. Series can only be expanded when the length is known.
    static let nationalLengths: [String: [Int]] = [
        "1": [10],      // US, Canada and the NANP
        "7": [10],      // Russia, Kazakhstan
        "20": [10],     // Egypt mobiles
        "27": [9],      // South Africa
        "33": [9],      // France
        "44": [10],     // UK
        "60": [9, 10],  // Malaysia
        "61": [9],      // Australia
        "63": [10],     // Philippines
        "65": [8],      // Singapore
        "66": [9],      // Thailand
        "86": [11],     // China mobiles
        "91": [10],     // India
        "92": [10],     // Pakistan
        "93": [9],      // Afghanistan
        "94": [9],      // Sri Lanka
        "234": [10],    // Nigeria
        "880": [10],    // Bangladesh
        "960": [7],     // Maldives
        "965": [8],     // Kuwait
        "966": [9],     // Saudi Arabia
        "968": [8],     // Oman
        "971": [8, 9],  // UAE: landlines 8, mobiles 9
        "973": [8],     // Bahrain
        "974": [8],     // Qatar
        "977": [8, 10], // Nepal
    ]

    /// Longest E.164 number.
    public static let maxDigits = 15

    /// Splits E.164 digits into country code and the rest. Returns nil when no code can be read.
    public static func splitCountryCode(_ digits: String) -> (countryCode: String, national: String)? {
        guard let first = digits.first, first != "0", digits.allSatisfy(\.isASCIIDigit) else { return nil }
        let size: Int
        if first == "1" || first == "7" {
            size = 1
        } else if digits.count >= 2, twoDigitCodes.contains(String(digits.prefix(2))) {
            size = 2
        } else {
            size = 3
        }
        guard digits.count >= size else { return nil }
        return (String(digits.prefix(size)), String(digits.dropFirst(size)))
    }

    /// Known national number lengths for a country code, or nil when unknown.
    public static func nationalLengths(forCountryCode code: String) -> [Int]? {
        nationalLengths[code]
    }

    /// Known full lengths (country code plus national number) for numbers that start with these digits.
    public static func fullLengths(forPrefix digits: String) -> [Int]? {
        guard let split = splitCountryCode(digits), let lengths = nationalLengths[split.countryCode] else { return nil }
        return lengths.map { $0 + split.countryCode.count }
    }

    private static let allowedPunctuation: Set<Character> = [" ", "-", "(", ")", ".", "/", "\u{00A0}"]

    /// Strips punctuation. Returns the digits and whether the text started with a plus sign,
    /// or nil when the text holds anything other than digits and phone punctuation.
    static func cleanDigits(_ raw: String) -> (digits: String, plus: Bool)? {
        let text = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        var plus = false
        var digits = ""
        for (index, ch) in text.enumerated() {
            if ch.isASCIIDigit {
                digits.append(ch)
            } else if ch == "+" && index == 0 {
                plus = true
            } else if !allowedPunctuation.contains(ch) {
                return nil
            }
        }
        return digits.isEmpty ? nil : (digits, plus)
    }

    /// Normalises a full phone number to E.164 digits. Local numbers get the home country code.
    /// Accepts "+91 98765 43210", "0091 9876543210", "09876543210" and "9876543210" (home India).
    public static func normalizeNumber(_ raw: String, homeCountryCode: String) -> String? {
        guard let cleaned = cleanDigits(raw) else { return nil }
        let digits = cleaned.digits
        let plus = cleaned.plus
        let home = homeCountryCode.filter(\.isASCIIDigit)
        let homeLengths = nationalLengths[home] ?? []
        let result: String
        if plus {
            result = digits
        } else if digits.hasPrefix("00") {
            result = String(digits.dropFirst(2))
        } else if digits.hasPrefix("0") {
            result = home + digits.dropFirst()
        } else if homeLengths.contains(digits.count) {
            result = home + digits
        } else if digits.hasPrefix(home), homeLengths.contains(digits.count - home.count) {
            result = digits
        } else {
            result = home + digits
        }
        guard result.count >= 7, result.count <= maxDigits, splitCountryCode(result) != nil else { return nil }
        return result
    }

    /// Normalises the start of a number series, such as "+91 140" or "140" (home India).
    /// A series without a plus or 00 is read as a national series of the home country.
    public static func normalizePrefix(_ raw: String, homeCountryCode: String) -> String? {
        guard let cleaned = cleanDigits(raw) else { return nil }
        let digits = cleaned.digits
        let plus = cleaned.plus
        let home = homeCountryCode.filter(\.isASCIIDigit)
        let result: String
        if plus {
            result = digits
        } else if digits.hasPrefix("00") {
            result = String(digits.dropFirst(2))
        } else if digits.hasPrefix("0") {
            result = home + digits.dropFirst()
        } else {
            result = home + digits
        }
        guard !result.isEmpty, result.count <= maxDigits, splitCountryCode(result) != nil else { return nil }
        return result
    }

    /// Readable form, for example "+91 98765 43210" or "+971 50 123 4567".
    public static func format(_ digits: String) -> String {
        guard let split = splitCountryCode(digits) else { return "+" + digits }
        let national = split.national
        var groups: [String] = []
        switch (split.countryCode, national.count) {
        case ("91", 10), ("92", 10):
            groups = [String(national.prefix(5)), String(national.dropFirst(5))]
        case ("1", 10):
            groups = [String(national.prefix(3)), String(national.dropFirst(3).prefix(3)), String(national.dropFirst(6))]
        case ("971", 9), ("966", 9):
            groups = [String(national.prefix(2)), String(national.dropFirst(2).prefix(3)), String(national.dropFirst(5))]
        default:
            var rest = Substring(national)
            while rest.count > 4 {
                groups.append(String(rest.prefix(3)))
                rest = rest.dropFirst(3)
            }
            if !rest.isEmpty { groups.append(String(rest)) }
        }
        return (["+" + split.countryCode] + groups.filter { !$0.isEmpty }).joined(separator: " ")
    }

    /// Readable form of a series start, for example "+91 140".
    public static func formatPrefix(_ digits: String) -> String {
        guard let split = splitCountryCode(digits) else { return "+" + digits }
        return split.national.isEmpty ? "+" + split.countryCode : "+\(split.countryCode) \(split.national)"
    }
}

extension Character {
    /// 0 to 9 only, unlike `isNumber`, which also accepts other scripts' digits.
    public var isASCIIDigit: Bool { ("0"..."9").contains(self) }
}
