import UIKit

/// Apple's Liquid Glass for the game's buttons, handed to Kotlin when the app starts
/// (see `AppleGlass.kt`). Shared by every app in `ios/`.
///
/// It is made here, not in Kotlin, because Swift checks the iOS version properly: on iOS
/// before 26, or built with an Xcode before 26, this is nil and Kotlin draws its own glass.
///
/// The closure takes the glass's tint (nil: clear) and its corner radius in points (nil:
/// fully round ends).
@MainActor
func liquidGlass() -> ((UIColor?, NSNumber?) -> UIVisualEffectView)? {
    #if compiler(>=6.2)
    if #available(iOS 26.0, *) {
        return { tint, radius in
            // Clear, not regular: regular glass is nearly solid over the games' backdrops.
            let glass = UIGlassEffect(style: .clear)
            // Flexes and shines under a finger.
            glass.isInteractive = true
            glass.tintColor = tint
            let view = UIVisualEffectView(effect: glass)
            if let radius {
                view.cornerConfiguration = .corners(radius: .fixed(radius.doubleValue))
            } else {
                view.cornerConfiguration = .capsule()
            }
            return view
        }
    }
    #endif
    return nil
}
