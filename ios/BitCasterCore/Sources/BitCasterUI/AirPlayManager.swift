import SwiftUI
import Combine
#if os(iOS)
import UIKit
import AVKit
#endif

// MARK: - AirPlay & External Display Manager

/// Observes connected external displays (AirPlay Mirroring / HDMI / USB-C display) on iOS
/// and hosts a dedicated full-screen game window on the TV while the phone switches into
/// full-width Controller Mode with a Link Monitor.
///
/// On macOS, provides a clean stub reporting `isCasting = false`.
@MainActor
public final class AirPlayManager: ObservableObject {
    @Published public private(set) var isExternalDisplayConnected: Bool = false
    @Published public private(set) var externalScreenName: String? = nil
    @Published public var preferPhoneDisplay: Bool = false

    /// True when the game should render on the external TV and the device acts as a controller.
    public var isCasting: Bool {
        isExternalDisplayConnected && !preferPhoneDisplay
    }

    #if os(iOS)
    private var externalWindow: UIWindow?
    private var contentProvider: (() -> AnyView)?
    private var observers: [NSObjectProtocol] = []
    #endif

    public init() {
        #if os(iOS)
        setupObservers()
        refreshExternalScreens()
        #endif
    }

    deinit {
        #if os(iOS)
        for token in observers {
            NotificationCenter.default.removeObserver(token)
        }
        #endif
    }

    /// Attaches SwiftUI content (e.g. `MetalVideoView`) to the external TV display whenever casting is active.
    public func attachExternalContent<Content: View>(@ViewBuilder _ content: @escaping () -> Content) {
        #if os(iOS)
        contentProvider = { AnyView(content()) }
        updateExternalWindow()
        #endif
    }

    /// Detaches any active external TV content and tears down the secondary window.
    public func detachExternalContent() {
        #if os(iOS)
        contentProvider = nil
        teardownExternalWindow()
        #endif
    }

    /// Toggles between showing the game on the connected external display or keeping it on the phone.
    public func toggleDisplayTarget() {
        guard isExternalDisplayConnected else { return }
        preferPhoneDisplay.toggle()
        #if os(iOS)
        updateExternalWindow()
        #endif
    }

    #if os(iOS)
    private func setupObservers() {
        let nc = NotificationCenter.default
        observers.append(
            nc.addObserver(forName: UIScreen.didConnectNotification, object: nil, queue: .main) { [weak self] _ in
                Task { @MainActor in
                    self?.preferPhoneDisplay = false
                    self?.refreshExternalScreens()
                }
            }
        )
        observers.append(
            nc.addObserver(forName: UIScreen.didDisconnectNotification, object: nil, queue: .main) { [weak self] _ in
                Task { @MainActor in
                    self?.preferPhoneDisplay = false
                    self?.refreshExternalScreens()
                }
            }
        )
        observers.append(
            nc.addObserver(forName: UIScene.didActivateNotification, object: nil, queue: .main) { [weak self] _ in
                Task { @MainActor in
                    self?.refreshExternalScreens()
                }
            }
        )
        observers.append(
            nc.addObserver(forName: UIScene.didDisconnectNotification, object: nil, queue: .main) { [weak self] _ in
                Task { @MainActor in
                    self?.refreshExternalScreens()
                }
            }
        )
    }

    private func externalWindowScene() -> UIWindowScene? {
        UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { scene in
                scene.session.role == .windowExternalDisplayNonInteractive
            }
    }

    private func refreshExternalScreens() {
        if let scene = externalWindowScene() {
            isExternalDisplayConnected = true
            let w = Int(scene.screen.bounds.width * scene.screen.scale)
            let h = Int(scene.screen.bounds.height * scene.screen.scale)
            externalScreenName = "TV Display (\(w)×\(h))"
            updateExternalWindow()
            return
        }

        if UIScreen.screens.count > 1, let ext = UIScreen.screens.dropFirst().first {
            isExternalDisplayConnected = true
            let w = Int(ext.bounds.width * ext.scale)
            let h = Int(ext.bounds.height * ext.scale)
            externalScreenName = "AirPlay TV (\(w)×\(h))"
            updateExternalWindow()
            return
        }

        isExternalDisplayConnected = false
        externalScreenName = nil
        teardownExternalWindow()
    }

    private func updateExternalWindow() {
        guard isCasting, let provider = contentProvider else {
            teardownExternalWindow()
            return
        }

        let host = UIHostingController(rootView: provider().ignoresSafeArea().background(Color.black))
        host.view.backgroundColor = .black

        if let scene = externalWindowScene() {
            let win = externalWindow ?? UIWindow(windowScene: scene)
            win.windowScene = scene
            win.frame = scene.screen.bounds
            win.backgroundColor = .black
            win.rootViewController = host
            win.isHidden = false
            externalWindow = win
        } else if let extScreen = UIScreen.screens.dropFirst().first {
            let win = externalWindow ?? UIWindow(frame: extScreen.bounds)
            win.frame = extScreen.bounds
            win.backgroundColor = .black
            win.rootViewController = host
            win.isHidden = false
            externalWindow = win
        }
    }

    private func teardownExternalWindow() {
        externalWindow?.isHidden = true
        externalWindow?.rootViewController = nil
        externalWindow = nil
    }
    #endif
}

// MARK: - AirPlay Route Picker Button

#if os(iOS)
public struct AirPlayRoutePickerView: UIViewRepresentable {
    public var tintColor: Color
    public var activeTintColor: Color

    public init(tintColor: Color = AstraTheme.violet, activeTintColor: Color = AstraTheme.mint) {
        self.tintColor = tintColor
        self.activeTintColor = activeTintColor
    }

    public func makeUIView(context: Context) -> AVRoutePickerView {
        let picker = AVRoutePickerView()
        picker.prioritizesVideoDevices = true
        picker.tintColor = UIColor(tintColor)
        picker.activeTintColor = UIColor(activeTintColor)
        picker.backgroundColor = .clear
        return picker
    }

    public func updateUIView(_ uiView: AVRoutePickerView, context: Context) {
        uiView.tintColor = UIColor(tintColor)
        uiView.activeTintColor = UIColor(activeTintColor)
    }
}
#else
public struct AirPlayRoutePickerView: View {
    public var tintColor: Color
    public var activeTintColor: Color

    public init(tintColor: Color = AstraTheme.violet, activeTintColor: Color = AstraTheme.mint) {
        self.tintColor = tintColor
        self.activeTintColor = activeTintColor
    }

    public var body: some View {
        AstraCastIconView(isCasting: false, size: 18, idleColor: tintColor)
            .opacity(0.6)
            .help("AirPlay TV casting is available on iPhone and iPad")
    }
}
#endif
