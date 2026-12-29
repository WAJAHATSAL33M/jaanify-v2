import SwiftUI
import Shared

struct SharedRoot: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

@main
struct JaanifyIOSApp: App {
    var body: some Scene {
        WindowGroup {
            SharedRoot().ignoresSafeArea(.container)
        }
    }
}
