import SwiftUI
import UIKit
import BilimiaoShared

@MainActor
private final class IosSystemBarsObserver: ObservableObject {
    @Published var isStatusBarHidden: Bool = MainViewControllerKt.IsStatusBarHidden()
    @Published var isNavigationBarHidden: Bool = MainViewControllerKt.IsNavigationBarHidden()
    @Published var isLightStatusBar: Bool = MainViewControllerKt.IsLightStatusBar()

    init() {
        MainViewControllerKt.SetOnSystemBarsChangedListener { [weak self] in
            Task { @MainActor [weak self] in
                self?.refresh()
            }
        }
    }

    func refresh() {
        isStatusBarHidden = MainViewControllerKt.IsStatusBarHidden()
        isNavigationBarHidden = MainViewControllerKt.IsNavigationBarHidden()
        isLightStatusBar = MainViewControllerKt.IsLightStatusBar()
    }
}

struct ComposeRootView: View {
    @StateObject private var systemBars = IosSystemBarsObserver()

    var body: some View {
        BilimiaoComposeViewControllerRepresentable(systemBars: systemBars)
            .ignoresSafeArea(.all)
            .statusBarHidden(systemBars.isStatusBarHidden)
            .persistentSystemOverlays(systemBars.isNavigationBarHidden ? .hidden : .automatic)
            .accessibilityIdentifier("bilimiaoComposeRoot")
    }
}

private final class SystemBarsContainerViewController: UIViewController {
    private let contentViewController: UIViewController
    var statusBarHidden: Bool = false
    var lightStatusBar: Bool = true
    var homeIndicatorAutoHidden: Bool = false

    init(contentViewController: UIViewController) {
        self.contentViewController = contentViewController
        super.init(nibName: nil, bundle: nil)
    }

    @available(*, unavailable)
    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    override func viewDidLoad() {
        super.viewDidLoad()
        addChild(contentViewController)
        contentViewController.view.frame = view.bounds
        contentViewController.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(contentViewController.view)
        contentViewController.didMove(toParent: self)
    }

    override var childForStatusBarHidden: UIViewController? { nil }
    override var childForStatusBarStyle: UIViewController? { nil }
    override var childForHomeIndicatorAutoHidden: UIViewController? { nil }

    override var prefersStatusBarHidden: Bool { statusBarHidden }
    override var preferredStatusBarUpdateAnimation: UIStatusBarAnimation { .fade }
    override var preferredStatusBarStyle: UIStatusBarStyle {
        lightStatusBar ? .darkContent : .lightContent
    }
    override var prefersHomeIndicatorAutoHidden: Bool { homeIndicatorAutoHidden }

    func updateSystemBars(
        statusBarHidden: Bool,
        lightStatusBar: Bool,
        homeIndicatorAutoHidden: Bool
    ) {
        let statusChanged = self.statusBarHidden != statusBarHidden || self.lightStatusBar != lightStatusBar
        let homeChanged = self.homeIndicatorAutoHidden != homeIndicatorAutoHidden
        self.statusBarHidden = statusBarHidden
        self.lightStatusBar = lightStatusBar
        self.homeIndicatorAutoHidden = homeIndicatorAutoHidden
        if statusChanged {
            setNeedsStatusBarAppearanceUpdate()
        }
        if homeChanged {
            setNeedsUpdateOfHomeIndicatorAutoHidden()
        }
    }
}

private struct BilimiaoComposeViewControllerRepresentable: UIViewControllerRepresentable {
    @ObservedObject var systemBars: IosSystemBarsObserver

    func makeUIViewController(context: Context) -> SystemBarsContainerViewController {
        let vc = SystemBarsContainerViewController(
            contentViewController: MainViewControllerKt.MainViewController()
        )
        vc.updateSystemBars(
            statusBarHidden: systemBars.isStatusBarHidden,
            lightStatusBar: systemBars.isLightStatusBar,
            homeIndicatorAutoHidden: systemBars.isNavigationBarHidden
        )
        return vc
    }

    func updateUIViewController(_ uiViewController: SystemBarsContainerViewController, context: Context) {
        uiViewController.updateSystemBars(
            statusBarHidden: systemBars.isStatusBarHidden,
            lightStatusBar: systemBars.isLightStatusBar,
            homeIndicatorAutoHidden: systemBars.isNavigationBarHidden
        )
    }
}
