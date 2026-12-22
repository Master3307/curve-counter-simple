import UIKit
import Capacitor
import StoreKit

class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }

        window = UIWindow(windowScene: windowScene)
        window?.rootViewController = AppViewController()
        window?.makeKeyAndVisible()

        SceneDelegateProxy.shared.scene(scene, willConnectTo: session, options: connectionOptions)
    }

    func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        SceneDelegateProxy.shared.scene(scene, openURLContexts: URLContexts)
    }

    func scene(_ scene: UIScene, continue userActivity: NSUserActivity) {
        SceneDelegateProxy.shared.scene(scene, continue: userActivity)
    }
}

/// Registers the app's own plugins (kept in this file so the Xcode project needs no new entries).
class AppViewController: CAPBridgeViewController {
    override open func capacitorDidLoad() {
        bridge?.registerPluginInstance(StorePlugin())
        bridge?.registerPluginInstance(SetupPlugin())
    }
}

/// "Screen rotation" setting: turn with the phone, or stay upright / sideways.
@objc(SetupPlugin)
public class SetupPlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "SetupPlugin"
    public let jsName = "Setup"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "orient", returnType: CAPPluginReturnPromise),
    ]

    @objc func orient(_ call: CAPPluginCall) {
        let mode = call.getString("mode") ?? "auto"
        DispatchQueue.main.async { [weak self] in
            guard let vc = self?.bridge?.viewController as? CAPBridgeViewController else { return call.resolve() }
            let sideways: [UIInterfaceOrientation] = [.landscapeLeft, .landscapeRight]
            let allowed: [UIInterfaceOrientation]
            switch mode {
            case "portrait": allowed = [.portrait]
            case "landscape": allowed = sideways
            default: allowed = [.portrait, .portraitUpsideDown] + sideways
            }
            vc.supportedOrientations = allowed.map { $0.rawValue }
            if #available(iOS 16.0, *) {
                vc.setNeedsUpdateOfSupportedInterfaceOrientations()
                vc.view.window?.windowScene?.requestGeometryUpdate(.iOS(interfaceOrientations: vc.supportedInterfaceOrientations))
            } else {
                if mode != "auto" { UIDevice.current.setValue(allowed[0].rawValue, forKey: "orientation") }
                UIViewController.attemptRotationToDeviceOrientation()
            }
            call.resolve()
        }
    }
}

/// The one-time "unlock" purchase through the App Store (StoreKit 2). iOS has only the store
/// edition; the free dev edition is Android-only (GitHub Releases).
///
/// shortcut: the purchase is checked on the device only (StoreKit's signed transactions, no
/// server); fine for a 2 € unlock, upgrade to server-side checks if the app ever sells more.
@objc(StorePlugin)
public class StorePlugin: CAPPlugin, CAPBridgedPlugin {
    public let identifier = "StorePlugin"
    public let jsName = "Store"
    public let pluginMethods: [CAPPluginMethod] = [
        CAPPluginMethod(name: "info", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "product", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "buy", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "owned", returnType: CAPPluginReturnPromise),
        CAPPluginMethod(name: "restore", returnType: CAPPluginReturnPromise),
    ]
    static let productId = "unlock"
    private var updates: Task<Void, Never>?

    override public func load() {
        // purchases that finish outside the app (Ask to Buy, another device, refunds)
        updates = Task { [weak self] in
            for await result in Transaction.updates {
                guard case .verified(let t) = result, t.productID == Self.productId else { continue }
                await t.finish()
                self?.notifyListeners("owned", data: ["owned": t.revocationDate == nil])
            }
        }
    }

    deinit { updates?.cancel() }

    @objc func info(_ call: CAPPluginCall) {
        call.resolve(["edition": "store"])
    }

    @objc func product(_ call: CAPPluginCall) {
        Task {
            do {
                let product = try await Product.products(for: [Self.productId]).first
                call.resolve(["price": product?.displayPrice as Any])
            } catch {
                call.reject(error.localizedDescription, "UNAVAILABLE")
            }
        }
    }

    @objc func buy(_ call: CAPPluginCall) {
        Task {
            do {
                guard let product = try await Product.products(for: [Self.productId]).first else {
                    call.reject("The unlock is not available", "UNAVAILABLE")
                    return
                }
                switch try await product.purchase() {
                case .success(let verification):
                    guard case .verified(let t) = verification else {
                        call.reject("The purchase could not be verified", "UNVERIFIED")
                        return
                    }
                    await t.finish()
                    call.resolve(["owned": true, "cancelled": false, "pending": false])
                case .userCancelled:
                    call.resolve(["owned": false, "cancelled": true, "pending": false])
                case .pending:
                    call.resolve(["owned": false, "cancelled": false, "pending": true])
                @unknown default:
                    call.resolve(["owned": false, "cancelled": false, "pending": false])
                }
            } catch {
                call.reject(error.localizedDescription, "UNAVAILABLE")
            }
        }
    }

    @objc func owned(_ call: CAPPluginCall) {
        Task { call.resolve(["owned": await Self.isOwned()]) }
    }

    /// "Restore purchase": asks the App Store to sync (may show a sign-in), then checks again.
    @objc func restore(_ call: CAPPluginCall) {
        Task {
            do {
                try await AppStore.sync()
            } catch {
                call.reject(error.localizedDescription, "UNAVAILABLE")
                return
            }
            call.resolve(["owned": await Self.isOwned()])
        }
    }

    static func isOwned() async -> Bool {
        for await result in Transaction.currentEntitlements {
            if case .verified(let t) = result, t.productID == productId, t.revocationDate == nil { return true }
        }
        return false
    }
}
