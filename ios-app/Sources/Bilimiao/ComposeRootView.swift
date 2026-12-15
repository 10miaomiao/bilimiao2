import SwiftUI
import UIKit
import BilimiaoShared

struct ComposeRootView: View {
    var body: some View {
        BilimiaoComposeViewControllerRepresentable()
            .ignoresSafeArea(.all)
            .accessibilityIdentifier("bilimiaoComposeRoot")
    }
}

private struct BilimiaoComposeViewControllerRepresentable: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
