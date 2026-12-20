import SwiftUI

@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
                // A tilt game: the screen must not dim while the phone is held still.
                .onAppear { UIApplication.shared.isIdleTimerDisabled = true }
        }
    }
}
