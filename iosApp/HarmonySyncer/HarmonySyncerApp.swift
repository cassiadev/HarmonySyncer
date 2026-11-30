import HarmonySyncerShared
import SwiftUI

@main
struct HarmonySyncerApp: App {
    var body: some Scene {
        WindowGroup {
            HarmonySyncerScreen().ignoresSafeArea(.container)
        }
    }
}

private struct HarmonySyncerScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        IosAppKt.makeHarmonySyncerViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
