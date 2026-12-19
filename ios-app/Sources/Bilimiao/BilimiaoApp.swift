import SwiftUI
import UIKit
import BilimiaoShared

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        supportedInterfaceOrientationsFor window: UIWindow?
    ) -> UIInterfaceOrientationMask {
        UIInterfaceOrientationMask(
            rawValue: UInt(MainViewControllerKt.SupportedInterfaceOrientationsMask())
        )
    }
}

@main
struct BilimiaoApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
