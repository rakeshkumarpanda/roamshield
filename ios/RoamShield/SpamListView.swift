import SwiftUI
import RoamShieldKit

struct SpamListView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Toggle(isOn: Binding(
                        get: { model.settings.sharedListEnabled },
                        set: { on in model.update { $0.sharedListEnabled = on } }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Use the shared spam list").foregroundStyle(Palette.onSurface)
                            Text(status).font(.footnote).foregroundStyle(Palette.onSurfaceVariant)
                        }
                    }
                    .cardRow()
                    Button {
                        Task { await model.refreshSpamList(force: true) }
                    } label: {
                        HStack {
                            Text("Update now")
                            Spacer()
                            if model.isRefreshingList { ProgressView() }
                        }
                    }
                    .disabled(model.isRefreshingList)
                    .cardRow()
                    if let error = model.listMeta.lastError {
                        Text(error).font(.footnote).foregroundStyle(Palette.error).cardRow()
                    }
                } footer: {
                    Text("RoamShield downloads the list at most twice a day and blocks offline after that. The list lives in the RoamShield GitHub repository, so the Android and iPhone apps share it.")
                }

                if model.settings.sharedListEnabled {
                    Section {
                        ForEach(SpamCategory.allCases) { category in
                            Picker(selection: Binding(
                                get: { model.settings.action(for: category) },
                                set: { action in model.update { $0.setAction(action, for: category) } }
                            )) {
                                ForEach(SharedListAction.allCases) { Text($0.title).tag($0) }
                            } label: {
                                Text(category.title).foregroundStyle(Palette.onSurface)
                            }
                            .cardRow()
                        }
                    } header: {
                        Text("Each category")
                    } footer: {
                        Text("Label only lets the call ring and shows the spam label under the number.")
                    }
                }

                if let list = model.spamList, !list.entries.isEmpty {
                    Section("Entries (\(list.entries.count))") {
                        ForEach(list.entries, id: \.self) { entry in
                            EntryRow(entry: entry, report: model.report(for: entry))
                                .cardRow()
                        }
                    }
                }
            }
            .listStyle(.insetGrouped)
            .screenBackground()
            .navigationTitle("Spam list")
            .refreshable { await model.refreshSpamList(force: true) }
        }
    }

    private var status: String {
        guard let list = model.spamList else { return "Not downloaded yet." }
        var parts: [String] = []
        if let date = list.updatedDate { parts.append("Published \(date.formatted(date: .abbreviated, time: .omitted))") }
        if let checked = model.listMeta.lastChecked { parts.append("checked \(checked.formatted(.relative(presentation: .named)))") }
        return parts.isEmpty ? "Downloaded." : parts.joined(separator: ", ") + "."
    }
}

private struct EntryRow: View {
    var entry: SpamListEntry
    var report: SourceReport?

    var body: some View {
        HStack(alignment: .top, spacing: 14) {
            IconBadge(systemName: entry.type == .prefix ? "number" : "phone",
                      foreground: Palette.onErrorContainer, background: Palette.errorContainer, size: 40)
            VStack(alignment: .leading, spacing: 4) {
                Text(entry.label.isEmpty ? entry.category.title : entry.label)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Palette.onSurface)
                Text(entry.type == .prefix
                     ? PhoneNumbers.formatPrefix(entry.digits) + " series"
                     : PhoneNumbers.format(entry.digits))
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(Palette.onSurfaceVariant)
                HStack(spacing: 6) {
                    Chip(text: entry.category.shortTitle)
                    if let chip = statusChip { Chip(text: chip.0, kind: chip.1) }
                }
            }
        }
        .padding(.vertical, 4)
    }

    private var statusChip: (String, ChipKind)? {
        guard let report else { return nil }
        switch report.status {
        case .blocked: return ("Blocked", .blocked)
        case .labelled: return ("Labelled", .warning)
        case .inactive: return ("Off", .neutral)
        case .overLimit: return ("Over limit", .warning)
        case .failed: return ("Not loaded", .warning)
        case .allowing: return nil
        }
    }
}
