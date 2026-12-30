import ComposeApp
import SwiftUI
import UIKit

/// The whole UI is Compose. This wrapper exists only so SwiftUI has something to host.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    @State private var cover = AppSwitcherCover()

    var body: some View {
        ComposeView()
            // Compose pads for the status bar, home indicator and keyboard itself. Letting
            // SwiftUI inset as well would pad twice and leave the bars unpainted.
            .ignoresSafeArea()
            .onReceive(NotificationCenter.default.publisher(for: UIScene.willDeactivateNotification)) {
                cover.show(over: $0.object as? UIWindowScene)
            }
            .onReceive(NotificationCenter.default.publisher(for: UIScene.didActivateNotification)) { _ in
                cover.hide()
            }
    }
}

/// #25: with App lock on, the app switcher shows a blank screen, not the ledger. It is a window of its own
/// because Compose draws sheets and dialogs above every view in the app's window.
@MainActor
final class AppSwitcherCover {
    private var window: UIWindow?

    func show(over scene: UIWindowScene?) {
        // The key is the one UserDefaultsAppSettingsStore writes.
        guard window == nil, let scene, UserDefaults.standard.bool(forKey: "ptut-app-lock") else { return }
        let blank = UIViewController()
        blank.view.backgroundColor = .systemBackground
        let cover = UIWindow(windowScene: scene)
        cover.windowLevel = .alert + 1
        cover.rootViewController = blank
        cover.isHidden = false
        window = cover
    }

    func hide() {
        window?.isHidden = true
        window = nil
    }
}
