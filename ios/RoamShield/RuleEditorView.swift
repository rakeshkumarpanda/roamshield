import SwiftUI
import UIKit
import RoamShieldKit

/// Add or edit one rule.
struct RuleEditorView: View {
    @Environment(AppModel.self) private var model
    @Environment(\.dismiss) private var dismiss

    private let original: Rule?
    @State private var name: String
    @State private var type: RuleType
    @State private var value: String
    @State private var blocks: Bool
    @State private var activeIn: ActiveIn
    @State private var enabled: Bool
    @State private var numberLength: Int?

    init(rule: Rule?) {
        original = rule
        _name = State(initialValue: rule?.name ?? "")
        _type = State(initialValue: rule?.type ?? .prefix)
        _value = State(initialValue: rule.map(Self.editableValue) ?? "")
        _blocks = State(initialValue: rule?.action.blocks ?? true)
        _activeIn = State(initialValue: rule?.activeIn ?? .always)
        _enabled = State(initialValue: rule?.enabled ?? true)
        _numberLength = State(initialValue: rule?.numberLength)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    Picker("Type", selection: $type) {
                        Text("Series").tag(RuleType.prefix)
                        Text("Number").tag(RuleType.exact)
                        Text("Country").tag(RuleType.country)
                        Text("Pattern").tag(RuleType.pattern)
                    }
                    .pickerStyle(.segmented)
                    .listRowBackground(Color.clear)
                    .listRowInsets(EdgeInsets())
                }

                Section {
                    HStack {
                        TextField(placeholder, text: $value)
                            .keyboardType(type == .pattern ? .asciiCapable : .phonePad)
                            .autocorrectionDisabled()
                            .textInputAutocapitalization(.never)
                            .font(.body.monospacedDigit())
                        Button {
                            if let pasted = UIPasteboard.general.string { value = pasted }
                        } label: {
                            Image(systemName: "doc.on.clipboard")
                        }
                        .accessibilityLabel("Paste")
                    }
                    TextField("Name (optional)", text: $name)
                } header: {
                    Text(valueTitle)
                } footer: {
                    previewText
                }

                if needsLength {
                    Section {
                        Stepper(value: Binding(get: { numberLength ?? 12 }, set: { numberLength = $0 }), in: 7...15) {
                            Text("Full number length: \(numberLength ?? 12) digits")
                        }
                    } footer: {
                        Text("Count every digit with the country code, without the +. RoamShield blocks every number of this length that starts with the series.")
                    }
                }

                Section("Action") {
                    Picker("Action", selection: $blocks) {
                        Text("Block").tag(true)
                        Text("Always allow").tag(false)
                    }
                    .pickerStyle(.segmented)
                    Picker("In force", selection: $activeIn) {
                        Text("Always").tag(ActiveIn.always)
                        Text("Only in Roaming mode").tag(ActiveIn.roamingOnly)
                        Text("Only when not roaming").tag(ActiveIn.homeOnly)
                    }
                    Toggle("Rule is on", isOn: $enabled)
                }

                if original?.timeWindow != nil {
                    Section {
                        Text("This rule came from Android with a time window. iPhone cannot block by time of day, so here it applies all day.")
                            .font(.footnote)
                            .foregroundStyle(Palette.onSurfaceVariant)
                    }
                }

                if let original {
                    Section {
                        Button("Delete rule", role: .destructive) {
                            model.delete(original)
                            dismiss()
                        }
                    }
                }
            }
            .scrollContentBackground(.hidden)
            .background(Palette.surface)
            .navigationTitle(original == nil ? "New rule" : "Edit rule")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Save", action: save)
                        .disabled(draft == nil)
                }
            }
        }
        .presentationCornerRadius(Metrics.sheetRadius)
    }

    // MARK: Draft

    private var home: String { model.settings.homeCountryCode }

    /// The rule as it would be saved, or nil when the value cannot be read.
    private var draft: Rule? {
        guard let normalised = Self.normalise(value, type: type, home: home) else { return nil }
        var rule = original ?? Rule(name: "", type: type, value: normalised, action: .reject)
        rule.type = type
        rule.value = normalised
        if blocks {
            if !rule.action.blocks { rule.action = .reject }
        } else {
            rule.action = .allow
        }
        rule.activeIn = activeIn
        rule.enabled = enabled
        rule.numberLength = (type != .exact && needsLength) ? (numberLength ?? 12) : nil
        let trimmed = name.trimmingCharacters(in: .whitespacesAndNewlines)
        rule.name = trimmed.isEmpty ? RuleText.value(rule) : trimmed
        return rule
    }

    private var expansion: Result<[NumberRange], Expansion.Failure>? {
        guard let rule = draft else { return nil }
        return Expansion.blockRanges(for: rule)
    }

    private var needsLength: Bool {
        guard type == .prefix || type == .country || type == .pattern, blocks,
              let normalised = Self.normalise(value, type: type, home: home) else { return false }
        if numberLength != nil { return true }
        var probe = Rule(name: "", type: type, value: normalised, action: .reject)
        probe.numberLength = nil
        if case .failure(.unknownLength) = Expansion.blockRanges(for: probe) { return true }
        return false
    }

    @ViewBuilder
    private var previewText: some View {
        if value.trimmingCharacters(in: .whitespaces).isEmpty {
            Text(hint)
        } else if let rule = draft {
            switch expansion {
            case .success(let ranges)?:
                let count = NumberRangeSet(ranges).count
                Text("\(RuleText.value(rule)): \(count == 1 ? "1 number" : "\(count.grouped) numbers").")
                    + Text(count > Int64(model.settings.entryLimit) ? " This is more than the entry limit, so it will not load." : "")
            case .failure(let failure)?:
                if blocks {
                    Text(failure.explanation).foregroundStyle(Palette.error)
                } else {
                    Text(RuleText.value(rule))
                }
            case nil:
                Text(hint)
            }
        } else {
            Text(type == .exact ? "Enter a full phone number." : "Use digits only, with an optional + and country code.")
                .foregroundStyle(Palette.error)
        }
    }

    private var valueTitle: String {
        switch type {
        case .prefix: return "Series"
        case .exact: return "Phone number"
        case .country: return "Country code"
        case .pattern: return "Pattern"
        }
    }

    private var placeholder: String {
        switch type {
        case .prefix: return "+91 140"
        case .exact: return "+91 98765 43210"
        case .country: return "+92"
        case .pattern: return "+91 1409 ######"
        }
    }

    private var hint: String {
        switch type {
        case .prefix: return "Every number that starts with these digits. Without + the series is read as a +\(home) number."
        case .exact: return "One number. Without + it is read as a +\(home) number."
        case .country: return "Every number from this country. Countries hold billions of numbers, so blocking one rarely fits iPhone's limits. Allowing one always works."
        case .pattern: return "# is one digit, * at the end is any digits."
        }
    }

    private func save() {
        guard let rule = draft else { return }
        model.save(rule)
        dismiss()
    }

    // MARK: Value handling

    static func editableValue(_ rule: Rule) -> String {
        switch rule.type {
        case .exact: return PhoneNumbers.format(rule.digits)
        case .prefix, .country: return PhoneNumbers.formatPrefix(rule.digits)
        case .pattern: return rule.value
        }
    }

    /// The stored form: "+" and digits, or the cleaned pattern.
    static func normalise(_ raw: String, type: RuleType, home: String) -> String? {
        switch type {
        case .exact:
            return PhoneNumbers.normalizeNumber(raw, homeCountryCode: home).map { "+" + $0 }
        case .prefix:
            return PhoneNumbers.normalizePrefix(raw, homeCountryCode: home).map { "+" + $0 }
        case .country:
            var digits = raw.filter(\.isASCIIDigit)
            if digits.hasPrefix("00") { digits.removeFirst(2) }
            guard let split = PhoneNumbers.splitCountryCode(digits), split.national.isEmpty else { return nil }
            return "+" + digits
        case .pattern:
            var body = raw.filter { !$0.isWhitespace && $0 != "-" }
            guard !body.isEmpty, body.allSatisfy({ $0.isASCIIDigit || $0 == "#" || $0 == "*" || $0 == "+" }) else { return nil }
            if body.hasPrefix("+") {
                body.removeFirst()
            } else if body.hasPrefix("00") {
                body.removeFirst(2)
            } else if body.hasPrefix("0") {
                body = home + body.dropFirst()
            } else {
                body = home + body
            }
            guard !body.contains("+"), Expansion.isValidPattern("+" + body) else { return nil }
            return "+" + body
        }
    }
}
