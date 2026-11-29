// MARK: - SelectedTab — telling a page its tab is in front again

import SwiftUI

public extension EnvironmentValues {
    /// False inside a tab the Mac's shell keeps built out of sight (`MacShell`).
    /// Always true on iPhone and iPad, where the system's `TabView` shows tabs.
    @Entry var isSelectedTab: Bool = true
}

extension View {
    /// Runs `action` each time this page's tab becomes the selected one again.
    ///
    /// The system's `TabView` runs `onAppear` and `.task` every time a tab is
    /// shown, and pages reload from there. The Mac's shell keeps visited tabs
    /// built, so there they run once: a page that reloads on appearing adds
    /// this to keep doing so on the Mac. It never runs on iPhone and iPad.
    func onTabSelected(perform action: @escaping () -> Void) -> some View {
        modifier(OnTabSelected(action: action))
    }
}

private struct OnTabSelected: ViewModifier {
    @Environment(\.isSelectedTab) private var isSelected
    let action: () -> Void

    func body(content: Content) -> some View {
        content.onChange(of: isSelected) { _, selected in
            if selected { action() }
        }
    }
}
