import SwiftUI
import UIKit
import LajurShared

private struct BalanceScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        EntryKt.labController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

@main
struct LajurLabApp: App {
    var body: some Scene {
        WindowGroup {
            // The shared view handles the keyboard and safe drawing insets.
            BalanceScreen().ignoresSafeArea()
        }
    }
}
