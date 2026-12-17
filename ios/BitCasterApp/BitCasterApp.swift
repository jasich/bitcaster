import SwiftUI
import BitCasterCore
import BitCasterAV
import BitCasterUI

/// Native iOS / iPadOS BitCaster app entry point.
///
/// - Launches `LibraryView` backed by `GamesStore`, `SettingsStore`, and `AirPlayManager`.
/// - Imports `.nes`, `.gb`, `.gbc`, and `.zip` ROMs opened from the Files app or AirDrop via `.onOpenURL`.
/// - Supports AirPlay / external display TV casting managed by `AirPlayManager` while turning
///   the iPhone into a full-width Astra controller with Link Monitor.
/// - Preserves saves across backgrounding/inactivity via `scenePhase` inside `GamePlayView`.
@main
struct BitCasterApp: App {
    private let store = GamesStore()
    @StateObject private var settings = SettingsStore()
    @StateObject private var airPlay = AirPlayManager()
    @ViewState private var pendingImportURL: URL?

    var body: some Scene {
        WindowGroup {
            LibraryView(
                store: store,
                settings: settings,
                airPlay: airPlay,
                externalImportURL: $pendingImportURL
            )
            .preferredColorScheme(.dark)
            .onOpenURL { url in
                pendingImportURL = url
            }
        }
    }
}
