import UIKit
import SwiftUI
import Shared

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Self.Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Self.Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
            .ignoresSafeArea()
            // A pairing link opened from the Camera app, Messages or Safari. The scheme was
            // registered, but nothing read the link, so the app opened and did nothing.
            .onOpenURL { url in
                MainViewControllerKt.openLink(url: url.absoluteString)
            }
    }
}