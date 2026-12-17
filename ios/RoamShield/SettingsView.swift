import SwiftUI
import UniformTypeIdentifiers
import RoamShieldKit

struct SettingsView: View {
    @Environment(AppModel.self) private var model
    @State private var countryCode = ""
    @State private var exporting = false
    @State private var importing = false
    @State private var message: String?

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button("Open Call Blocking & Identification") {
                        Task { await model.openCallBlockingSettings() }
                    }
                    .cardRow()
                } footer: {
                    Text("RoamShield must be switched on there. iPhone shows it as Settings, Apps, Phone, Call Blocking & Identification.")
                }

                Section {
                    HStack {
                        Text("Home country code").foregroundStyle(Palette.onSurface)
                        Spacer()
                        Text("+").foregroundStyle(Palette.onSurfaceVariant)
                        TextField("91", text: $countryCode)
                            .keyboardType(.numberPad)
                            .frame(width: 56)
                            .multilineTextAlignment(.trailing)
                            .onSubmit(saveCountryCode)
                            .onChange(of: countryCode) { _, _ in saveCountryCode() }
                    }
                    .cardRow()
                } footer: {
                    Text("Used for numbers and series typed without a country code.")
                }

                Section {
                    Picker("Entry limit", selection: Binding(
                        get: { model.settings.entryLimit },
                        set: { limit in model.update { $0.entryLimit = limit } }
                    )) {
                        ForEach(AppSettings.entryLimitChoices, id: \.self) { limit in
                            Text(limit.grouped).tag(limit)
                        }
                    }
                    .cardRow()
                    LabeledContent("In use now", value: model.preview.snapshot.entryCount.grouped)
                        .cardRow()
                } header: {
                    Text("iPhone block list")
                } footer: {
                    Text("iPhone blocks single numbers only, so a series is loaded as every number in it. The +91 140 series alone is 10,000,000 numbers. If iPhone refuses a large list, RoamShield loads a smaller one and tells you which series were left out.")
                }

                Section {
                    Button("Export rules") { exporting = true }.cardRow()
                    Button("Import rules") { importing = true }.cardRow()
                } header: {
                    Text("Backup")
                } footer: {
                    Text("Backups use the same file format as RoamShield for Android, so rules move between phones.")
                }

                Section("What iPhone allows") {
                    LimitRow(icon: "checkmark.circle", text: "Blocks numbers and series before the phone rings, even with no internet.")
                    LimitRow(icon: "tag", text: "Shows a spam label under numbers you choose to label.")
                    LimitRow(icon: "person.crop.circle.badge.checkmark", text: "Saved contacts and numbers you have called always ring.")
                    LimitRow(icon: "clock", text: "No time-of-day rules, no call history and no spam score. iPhone does not show calls to apps.")
                    LimitRow(icon: "airplane", text: "iPhone does not tell apps when it is roaming, so you switch Roaming mode yourself.")
                }

                Section {
                    LabeledContent("Version", value: AppInfo.version).cardRow()
                    if !model.usingAppGroup {
                        Text("This build is not signed with the App Group, so the call blocker cannot read your rules. Install from Xcode with your Apple ID.")
                            .font(.footnote)
                            .foregroundStyle(Palette.error)
                            .cardRow()
                    }
                }
            }
            .listStyle(.insetGrouped)
            .screenBackground()
            .navigationTitle("Settings")
            .onAppear { countryCode = model.settings.homeCountryCode }
            .fileExporter(isPresented: $exporting, document: RulesDocument(data: (try? model.backupData()) ?? Data()),
                          contentType: .json, defaultFilename: "roamshield-rules.json") { result in
                if case .failure(let error) = result { message = error.localizedDescription }
            }
            .fileImporter(isPresented: $importing, allowedContentTypes: [.json]) { result in
                importFile(result)
            }
            .alert("Backup", isPresented: Binding(get: { message != nil }, set: { if !$0 { message = nil } })) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(message ?? "")
            }
        }
    }

    private func saveCountryCode() {
        let digits = countryCode.filter(\.isASCIIDigit)
        guard (1...3).contains(digits.count), PhoneNumbers.splitCountryCode(digits)?.national.isEmpty == true else { return }
        model.update { $0.homeCountryCode = digits }
    }

    private func importFile(_ result: Result<URL, Error>) {
        do {
            let url = try result.get()
            let scoped = url.startAccessingSecurityScopedResource()
            defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let added = try model.importBackup(try Data(contentsOf: url))
            message = added == 1 ? "1 rule added." : "\(added) rules added."
        } catch {
            message = (error as? LocalizedError)?.errorDescription ?? error.localizedDescription
        }
    }
}

private struct LimitRow: View {
    var icon: String
    var text: String

    var body: some View {
        Label {
            Text(text).font(.subheadline).foregroundStyle(Palette.onSurface)
        } icon: {
            Image(systemName: icon).foregroundStyle(Palette.primary)
        }
        .cardRow()
    }
}

/// The rules backup as a file for the share and save sheet.
struct RulesDocument: FileDocument {
    static var readableContentTypes: [UTType] { [.json] }
    var data: Data

    init(data: Data) {
        self.data = data
    }

    init(configuration: ReadConfiguration) throws {
        data = configuration.file.regularFileContents ?? Data()
    }

    func fileWrapper(configuration: WriteConfiguration) throws -> FileWrapper {
        FileWrapper(regularFileWithContents: data)
    }
}
