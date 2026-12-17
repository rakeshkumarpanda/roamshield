import SwiftUI
import RoamShieldKit

@main
struct RoamShieldApp: App {
    @State private var model = AppModel.makeDefault()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(model)
                .tint(Palette.primary)
        }
        .onChange(of: scenePhase) { _, phase in
            guard phase == .active else { return }
            Task {
                await model.refreshExtensionState()
                await model.refreshSpamList(force: false)
                BackgroundRefresh.schedule()
            }
        }
        .backgroundTask(.appRefresh(AppInfo.refreshTaskID)) {
            BackgroundRefresh.schedule()
            if await model.refreshSpamList(force: false) {
                await model.applyNow()
            }
        }
    }
}

struct RootView: View {
    @Environment(AppModel.self) private var model

    var body: some View {
        @Bindable var model = model
        TabView(selection: $model.tab) {
            HomeView()
                .tabItem { Label("Home", systemImage: "shield.lefthalf.filled") }
                .tag(Tab.home)
            RulesView()
                .tabItem { Label("Rules", systemImage: "list.bullet.rectangle") }
                .tag(Tab.rules)
            SpamListView()
                .tabItem { Label("Spam list", systemImage: "person.crop.circle.badge.exclamationmark") }
                .tag(Tab.list)
            SettingsView()
                .tabItem { Label("Settings", systemImage: "gearshape") }
                .tag(Tab.settings)
        }
    }
}
