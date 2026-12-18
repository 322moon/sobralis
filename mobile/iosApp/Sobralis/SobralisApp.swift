import SobralisShared
import SwiftUI

@main
struct SobralisApp: App {
    var body: some Scene {
        WindowGroup {
            SharedContent()
        }
    }
}

private struct SharedContent: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let apiURL = Bundle.main.object(forInfoDictionaryKey: "SobralisAPIURL") as? String
        return MainViewControllerKt.MainViewController(apiUrl: apiURL ?? "http://localhost:8080")
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
