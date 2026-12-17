import SwiftUI
import UIKit
import RoamShieldKit

struct HomeView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: Metrics.screenPadding) {
                    ProtectionCard()
                    if !model.preview.problems.isEmpty {
                        ProblemsCard()
                    }
                    RoamingCard()
                    CheckNumberCard()
                    SharedListCard()
                    ContactsNoteCard()
                }
                .padding(Metrics.screenPadding)
            }
            .screenBackground()
            .navigationTitle("RoamShield")
            .refreshable {
                await model.refreshExtensionState()
                await model.refreshSpamList(force: true)
            }
        }
    }
}

/// Is iPhone using RoamShield, and how many numbers does it block?
private struct ProtectionCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let look = self.look
        Card(background: look.background) {
            HStack(alignment: .top, spacing: 14) {
                IconBadge(systemName: look.icon, foreground: look.iconForeground, background: look.iconBackground, size: 52)
                VStack(alignment: .leading, spacing: 4) {
                    Text(look.title)
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(Palette.onSurface)
                    Text(look.detail)
                        .font(.subheadline)
                        .foregroundStyle(Palette.onSurfaceVariant)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            if model.isApplying {
                HStack(spacing: 10) {
                    ProgressView()
                    Text("Loading the block list into iPhone. Large series can take a few minutes.")
                        .font(.footnote)
                        .foregroundStyle(Palette.onSurfaceVariant)
                }
            }
            if let message = model.loadStatus?.message, model.loadStatus?.succeeded == true {
                Text(message)
                    .font(.footnote)
                    .foregroundStyle(Palette.warning)
            }
            HStack(spacing: 10) {
                if model.extensionState == .disabled {
                    Button("Turn on in Settings") {
                        Task { await model.openCallBlockingSettings() }
                    }
                    .buttonStyle(.filled)
                }
                Button(model.isApplying ? "Updating" : "Update iPhone now") {
                    Task { await model.applyNow() }
                }
                .buttonStyle(.tonal)
                .disabled(model.isApplying || model.isDemo)
            }
        }
    }

    private struct Look {
        var icon: String
        var title: String
        var detail: String
        var background = Palette.surfaceContainerLow
        var iconForeground = Palette.onPrimaryContainer
        var iconBackground = Palette.primaryContainer
    }

    private var look: Look {
        let status = model.loadStatus
        let counts = countsText(status)
        switch model.extensionState {
        case .disabled:
            return Look(icon: "shield.slash", title: "Call blocking is off",
                        detail: "Turn on RoamShield in Settings, Apps, Phone, Call Blocking & Identification.",
                        background: Palette.errorContainer.opacity(0.55),
                        iconForeground: Palette.onErrorContainer, iconBackground: Palette.errorContainer)
        case .unavailable(let text) where !model.isDemo:
            return Look(icon: "exclamationmark.shield", title: "Call blocking is not available", detail: text,
                        iconForeground: Palette.onWarningContainer, iconBackground: Palette.warningContainer)
        default:
            break
        }
        if let status, !status.succeeded {
            return Look(icon: "exclamationmark.shield", title: "The last update did not load",
                        detail: status.message ?? "iPhone did not accept the block list.",
                        iconForeground: Palette.onWarningContainer, iconBackground: Palette.warningContainer)
        }
        if status == nil {
            return Look(icon: "shield", title: "Getting ready",
                        detail: "Add a rule or update the spam list, and RoamShield will load it into iPhone.")
        }
        return Look(icon: "checkmark.shield.fill", title: "Protection is on", detail: counts)
    }

    private func countsText(_ status: LoadStatus?) -> String {
        guard let status else { return "" }
        var parts = ["\(status.blockedCount.grouped) numbers blocked"]
        if status.labelledCount > 0 { parts.append("\(status.labelledCount.grouped) labelled") }
        let when = status.date.formatted(.relative(presentation: .named))
        return parts.joined(separator: ", ") + ". Updated \(when)."
    }
}

/// Rules or list entries that could not be loaded.
private struct ProblemsCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        let problems = model.preview.problems
        Card(background: Palette.warningContainer.opacity(0.6)) {
            Label(problems.count == 1 ? "1 rule left out" : "\(problems.count) rules left out", systemImage: "exclamationmark.triangle.fill")
                .font(.headline)
                .foregroundStyle(Palette.onWarningContainer)
            ForEach(problems.prefix(4)) { report in
                VStack(alignment: .leading, spacing: 2) {
                    Text(report.title).font(.subheadline.weight(.semibold))
                    Text(report.status.explanation).font(.footnote)
                }
                .foregroundStyle(Palette.onWarningContainer)
            }
            Button("Change the entry limit") { model.tab = .settings }
                .buttonStyle(.tonal)
        }
    }
}

private struct RoamingCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        Card {
            HStack(alignment: .top, spacing: 14) {
                IconBadge(systemName: model.roamingMode ? "airplane.departure" : "house",
                          foreground: model.roamingMode ? Palette.onWarningContainer : Palette.onPrimaryContainer,
                          background: model.roamingMode ? Palette.warningContainer : Palette.primaryContainer)
                Toggle(isOn: $model.roamingMode) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Roaming mode").font(.headline).foregroundStyle(Palette.onSurface)
                        Text(model.roamingMode
                             ? "Your roaming rules are in force."
                             : "Turn on when you travel. iPhone does not tell apps when it is roaming.")
                            .font(.subheadline)
                            .foregroundStyle(Palette.onSurfaceVariant)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }
            if model.roamingMode {
                Text("For the strongest protection abroad, also set Settings, Apps, Phone, Screen Unknown Callers to Silence. Saved contacts still ring.")
                    .font(.footnote)
                    .foregroundStyle(Palette.onSurfaceVariant)
            }
        }
    }
}

/// "What happens if this number calls?"
private struct CheckNumberCard: View {
    @Environment(AppModel.self) private var model
    @State private var text = ""
    @State private var result: NumberCheck?
    @State private var invalid = false
    @FocusState private var focused: Bool

    var body: some View {
        Card {
            Text("Test a number").font(.headline).foregroundStyle(Palette.onSurface)
            HStack(spacing: 8) {
                TextField("+91 98765 43210", text: $text)
                    .keyboardType(.phonePad)
                    .textContentType(.telephoneNumber)
                    .focused($focused)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 11)
                    .background(Palette.surfaceContainerHigh, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                Button {
                    if let pasted = UIPasteboard.general.string { text = pasted; run() }
                } label: {
                    Image(systemName: "doc.on.clipboard")
                }
                .buttonStyle(.tonal)
                .accessibilityLabel("Paste")
                Button("Check", action: run)
                    .buttonStyle(.filled)
                    .disabled(text.isEmpty)
            }
            if invalid {
                Text("That does not look like a phone number.")
                    .font(.footnote)
                    .foregroundStyle(Palette.error)
            } else if let result {
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Text(result.number).font(.subheadline.monospacedDigit().weight(.semibold))
                        Spacer()
                        Chip(text: result.outcome.title, kind: result.outcome.kind, systemImage: result.outcome.icon)
                    }
                    Text(result.reason)
                        .font(.footnote)
                        .foregroundStyle(Palette.onSurfaceVariant)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(12)
                .background(Palette.surfaceContainer, in: RoundedRectangle(cornerRadius: 12, style: .continuous))
            }
        }
    }

    private func run() {
        focused = false
        result = model.check(text)
        invalid = result == nil
    }
}

private struct SharedListCard: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        Card {
            HStack(alignment: .top, spacing: 14) {
                IconBadge(systemName: "cloud")
                VStack(alignment: .leading, spacing: 4) {
                    Text("Shared spam list").font(.headline).foregroundStyle(Palette.onSurface)
                    Text(summary)
                        .font(.subheadline)
                        .foregroundStyle(Palette.onSurfaceVariant)
                    if let error = model.listMeta.lastError {
                        Text(error).font(.footnote).foregroundStyle(Palette.error)
                    }
                }
            }
            HStack(spacing: 10) {
                Button {
                    Task { await model.refreshSpamList(force: true) }
                } label: {
                    if model.isRefreshingList { ProgressView() } else { Text("Update now") }
                }
                .buttonStyle(.tonal)
                .disabled(model.isRefreshingList)
                Button("See the list") { model.tab = .list }
                    .buttonStyle(.tonal)
            }
        }
    }

    private var summary: String {
        guard let list = model.spamList else {
            return model.settings.sharedListEnabled ? "Not downloaded yet." : "Turned off."
        }
        var text = list.entries.count == 1 ? "1 entry" : "\(list.entries.count) entries"
        if let date = list.updatedDate { text += ", published \(date.formatted(date: .abbreviated, time: .omitted))" }
        if let checked = model.listMeta.lastChecked {
            text += ". Checked \(checked.formatted(.relative(presentation: .named)))."
        }
        if !model.settings.sharedListEnabled { text += " Not in use." }
        return text
    }
}

private struct ContactsNoteCard: View {
    var body: some View {
        Card(background: Palette.surfaceContainer) {
            Label {
                Text("Saved contacts and numbers you have called always ring. iPhone decides this, so a rule cannot block them.")
                    .font(.footnote)
                    .foregroundStyle(Palette.onSurfaceVariant)
            } icon: {
                Image(systemName: "info.circle").foregroundStyle(Palette.primary)
            }
        }
    }
}

// MARK: - Text for results and reports

extension NumberCheck.Outcome {
    var title: String {
        switch self {
        case .blocked: return "Blocked"
        case .labelled: return "Labelled"
        case .rings: return "Rings"
        }
    }

    var kind: ChipKind {
        switch self {
        case .blocked: return .blocked
        case .labelled: return .warning
        case .rings: return .allowed
        }
    }

    var icon: String {
        switch self {
        case .blocked: return "nosign"
        case .labelled: return "tag.fill"
        case .rings: return "phone.fill"
        }
    }
}

extension SourceReport.Status {
    var explanation: String {
        switch self {
        case .blocked(let added): return "\(added.grouped) numbers blocked."
        case .labelled(let added): return "\(added.grouped) numbers labelled."
        case .allowing: return "Always rings."
        case .inactive: return "Not in force right now."
        case .overLimit(let needed): return "Needs \(needed.grouped) entries, more than the entry limit leaves."
        case .failed(let failure): return failure.explanation
        }
    }

    var chip: (String, ChipKind)? {
        switch self {
        case .overLimit: return ("Over limit", .warning)
        case .failed: return ("Not loaded", .warning)
        case .inactive: return ("Not in force", .neutral)
        default: return nil
        }
    }
}

extension Expansion.Failure {
    var explanation: String {
        switch self {
        case .invalid(let text): return text
        case .unknownLength(let code): return "RoamShield does not know how long +\(code) numbers are. Edit the rule and set the number length."
        case .tooComplex: return "The pattern has too many # in the middle. Split it into several rules."
        }
    }
}
