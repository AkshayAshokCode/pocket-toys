import UIKit
import SwiftUI
import BallPuzzle

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        BallPuzzleViewControllerKt.BallPuzzleViewController(makeGlass: liquidGlass())
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        ComposeView()
                .ignoresSafeArea()
    }
}
