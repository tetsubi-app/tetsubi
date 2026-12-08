// MARK: - EscapeGoesBack — Mac: Esc goes back a page

import SwiftUI
#if os(macOS)
import AppKit
#endif

/// Going back a page from the keyboard: the page's Back button, as a rule.
public enum KeyboardBack {
    /// Pops the selected tab's top page. False (nothing done) on a tab's
    /// first page: there is no page to go back to, and the key is left alone.
    @discardableResult
    public static func goBack(selection: AppTab, paths: inout [AppTab: NavigationPath]) -> Bool {
        guard var path = paths[selection], !path.isEmpty else { return false }
        path.removeLast()
        paths[selection] = path
        return true
    }
}

#if os(macOS)
/// What decides whether an Esc press goes back a page. Kept apart from the
/// event handling so it can be tested.
enum EscapeKeyRule {
    static let escapeKeyCode: UInt16 = 53

    /// - Parameters:
    ///   - inMainWindowWithNothingOver: the key went to the app's window, and
    ///     no sheet (Now Playing, Add to Playlist, a confirmation) or modal
    ///     window is over it. Those take Esc themselves, as do menus and
    ///     popovers, which are windows of their own.
    ///   - firstResponder: what has the keyboard in that window.
    static func shouldGoBack(keyCode: UInt16,
                             modifiers: NSEvent.ModifierFlags,
                             isRepeat: Bool,
                             inMainWindowWithNothingOver: Bool,
                             firstResponder: NSResponder?) -> Bool {
        // A held key goes back one page, not all the way.
        guard keyCode == escapeKeyCode, !isRepeat, inMainWindowWithNothingOver else { return false }
        guard modifiers.intersection([.command, .option, .control, .shift]).isEmpty else { return false }
        // A text field (the Search box, a playlist's name) uses Esc to clear or cancel.
        if firstResponder is NSText || firstResponder is NSTextInputClient { return false }
        return true
    }
}

/// Watches key presses for the app and turns a bare Esc into the page's Back
/// button, as in Music and Finder. A text field, a sheet, a menu or a popover
/// gets Esc first; on a tab's first page the key is left alone.
@MainActor
final class EscapeKeyMonitor {
    var selection: Binding<AppTab>?
    var paths: Binding<[AppTab: NavigationPath]>?
    private var monitor: Any?

    func start() {
        guard monitor == nil else { return }
        monitor = NSEvent.addLocalMonitorForEvents(matching: .keyDown) { [weak self] event in
            // Local monitors run on the main thread.
            guard let self, let selection = self.selection, let paths = self.paths else { return event }
            let window = event.window
            let nothingOver = window?.isMainWindow == true
                && window?.attachedSheet == nil
                && NSApp.modalWindow == nil
            guard EscapeKeyRule.shouldGoBack(
                keyCode: event.keyCode,
                modifiers: event.modifierFlags,
                isRepeat: event.isARepeat,
                inMainWindowWithNothingOver: nothingOver,
                firstResponder: window?.firstResponder
            ) else { return event }
            var current = paths.wrappedValue
            guard KeyboardBack.goBack(selection: selection.wrappedValue, paths: &current) else { return event }
            paths.wrappedValue = current
            return nil   // handled: no beep
        }
    }

    func stop() {
        if let monitor { NSEvent.removeMonitor(monitor) }
        monitor = nil
    }

    deinit {
        if let monitor { NSEvent.removeMonitor(monitor) }
    }
}

private struct EscapeGoesBack: ViewModifier {
    let selection: Binding<AppTab>
    let paths: Binding<[AppTab: NavigationPath]>
    @State private var keys = EscapeKeyMonitor()

    func body(content: Content) -> some View {
        content
            .onAppear {
                keys.selection = selection
                keys.paths = paths
                keys.start()
            }
            .onDisappear { keys.stop() }
    }
}
#endif

extension View {
    /// Mac: Esc goes back a page on the selected tab, like the page's Back
    /// button, unless a text field, sheet, menu or popover takes it first.
    /// No effect on iOS.
    func escapeGoesBack(selection: Binding<AppTab>, paths: Binding<[AppTab: NavigationPath]>) -> some View {
        #if os(macOS)
        modifier(EscapeGoesBack(selection: selection, paths: paths))
        #else
        self
        #endif
    }
}
