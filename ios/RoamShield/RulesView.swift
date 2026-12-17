import SwiftUI
import RoamShieldKit

struct RulesView: View {
    @Environment(AppModel.self) private var model
    @State private var editing: Rule?
    @State private var creating = false

    var body: some View {
        NavigationStack {
            List {
                if model.rules.isEmpty {
                    Section {
                        EmptyRulesCard(onAdd: { creating = true })
                            .listRowInsets(EdgeInsets())
                            .listRowBackground(Color.clear)
                    }
                }
                section("Block", rules: model.rules.filter { $0.action.blocks })
                section("Always allow", rules: model.rules.filter { !$0.action.blocks })
            }
            .listStyle(.insetGrouped)
            .screenBackground()
            .navigationTitle("Rules")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button { creating = true } label: { Image(systemName: "plus") }
                        .accessibilityLabel("Add rule")
                }
            }
            .sheet(isPresented: $creating) {
                RuleEditorView(rule: nil)
            }
            .sheet(item: $editing) { rule in
                RuleEditorView(rule: rule)
            }
        }
    }

    @ViewBuilder
    private func section(_ title: String, rules: [Rule]) -> some View {
        if !rules.isEmpty {
            Section(title) {
                ForEach(rules) { rule in
                    Button { editing = rule } label: {
                        RuleRow(rule: rule, report: model.report(for: rule))
                    }
                    .buttonStyle(.plain)
                    .cardRow()
                    .swipeActions(edge: .trailing) {
                        Button(role: .destructive) { model.delete(rule) } label: {
                            Label("Delete", systemImage: "trash")
                        }
                    }
                    .swipeActions(edge: .leading) {
                        Button { model.setEnabled(rule, !rule.enabled) } label: {
                            Label(rule.enabled ? "Turn off" : "Turn on", systemImage: rule.enabled ? "pause.circle" : "play.circle")
                        }
                        .tint(Palette.primary)
                    }
                }
            }
        }
    }
}

struct RuleRow: View {
    var rule: Rule
    var report: SourceReport?

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            IconBadge(systemName: icon,
                      foreground: rule.action.blocks ? Palette.onErrorContainer : Palette.onPrimaryContainer,
                      background: rule.action.blocks ? Palette.errorContainer : Palette.primaryContainer,
                      size: 40)
                .opacity(rule.enabled ? 1 : 0.5)
            VStack(alignment: .leading, spacing: 4) {
                Text(rule.name)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Palette.onSurface)
                Text(RuleText.value(rule))
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(Palette.onSurfaceVariant)
                chips
            }
            Spacer(minLength: 0)
        }
        .padding(.vertical, 4)
        .contentShape(Rectangle())
    }

    private var icon: String {
        switch rule.type {
        case .exact: return "phone"
        case .prefix: return "number"
        case .country: return "globe"
        case .pattern: return "asterisk"
        }
    }

    @ViewBuilder
    private var chips: some View {
        let items = chipItems
        if !items.isEmpty {
            HStack(spacing: 6) {
                ForEach(items, id: \.0) { item in
                    Chip(text: item.0, kind: item.1)
                }
            }
            .padding(.top, 2)
        }
    }

    private var chipItems: [(String, ChipKind)] {
        var items: [(String, ChipKind)] = []
        if !rule.enabled { items.append(("Off", .neutral)) }
        if rule.type != .exact, let report, report.size > 1 {
            items.append(("\(report.size.grouped) numbers", .neutral))
        }
        switch rule.activeIn {
        case .roamingOnly: items.append(("Roaming only", .warning))
        case .homeOnly: items.append(("At home only", .neutral))
        case .always: break
        }
        if rule.enabled, let chip = report?.status.chip, chip.0 != "Not in force" { items.append(chip) }
        return items
    }
}

enum RuleText {
    static func value(_ rule: Rule) -> String {
        let digits = rule.digits
        switch rule.type {
        case .exact: return PhoneNumbers.format(digits)
        case .prefix: return PhoneNumbers.formatPrefix(digits) + " series"
        case .country: return "Country code +" + digits
        case .pattern: return rule.value
        }
    }
}

private struct EmptyRulesCard: View {
    @Environment(AppModel.self) private var model
    var onAdd: () -> Void

    var body: some View {
        Card {
            IconBadge(systemName: "list.bullet.rectangle")
            Text("No rules yet").font(.title3.weight(.semibold)).foregroundStyle(Palette.onSurface)
            Text("Block a single number, a whole series such as +91 140, or a country code. Allow rules always win.")
                .font(.subheadline)
                .foregroundStyle(Palette.onSurfaceVariant)
            Button("Add a rule", action: onAdd).buttonStyle(.filled)
            Button("Allow bank and insurer calls (+91 1600)") {
                model.save(Rule(name: "Bank and insurer calls", type: .prefix, value: "+911600", action: .allow))
            }
            .buttonStyle(.tonal)
        }
    }
}
