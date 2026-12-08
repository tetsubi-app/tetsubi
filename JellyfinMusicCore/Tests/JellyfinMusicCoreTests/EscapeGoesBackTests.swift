import XCTest
import SwiftUI
#if os(macOS)
import AppKit
#endif
@testable import JellyfinMusicCore

/// Esc goes back a page like the Back button, but never takes a key that a
/// text field, sheet or menu needs.
final class EscapeGoesBackTests: XCTestCase {
    func testGoingBackPopsOnlyTheSelectedTabsTopPage() {
        let first = JellyfinPlaylist(id: "1", name: "One")
        let second = JellyfinPlaylist(id: "2", name: "Two")
        var paths: [AppTab: NavigationPath] = [.library: NavigationPath([first, second]), .home: NavigationPath([first])]
        XCTAssertTrue(KeyboardBack.goBack(selection: .library, paths: &paths))
        XCTAssertEqual(paths[.library], NavigationPath([first]))
        XCTAssertEqual(paths[.home]?.count, 1)
        XCTAssertTrue(KeyboardBack.goBack(selection: .library, paths: &paths))
        XCTAssertEqual(paths[.library]?.count, 0)
    }

    func testATabsFirstPageLeavesTheKeyAlone() {
        var paths: [AppTab: NavigationPath] = [.library: NavigationPath()]
        XCTAssertFalse(KeyboardBack.goBack(selection: .library, paths: &paths))
        XCTAssertFalse(KeyboardBack.goBack(selection: .search, paths: &paths))
        XCTAssertNil(paths[.search])
    }

    #if os(macOS)
    private func goesBack(keyCode: UInt16 = EscapeKeyRule.escapeKeyCode,
                          modifiers: NSEvent.ModifierFlags = [],
                          isRepeat: Bool = false,
                          inWindow: Bool = true,
                          firstResponder: NSResponder? = NSView()) -> Bool {
        EscapeKeyRule.shouldGoBack(keyCode: keyCode, modifiers: modifiers, isRepeat: isRepeat,
                                   inMainWindowWithNothingOver: inWindow, firstResponder: firstResponder)
    }

    func testEscGoesBackWhenNothingTakesIt() {
        XCTAssertTrue(goesBack())
        XCTAssertTrue(goesBack(firstResponder: nil))
        XCTAssertTrue(goesBack(firstResponder: NSTableView()))
        XCTAssertTrue(goesBack(firstResponder: NSButton()))
    }

    func testOtherKeysAreLeftAlone() {
        XCTAssertFalse(goesBack(keyCode: 49))  // space
        XCTAssertFalse(goesBack(keyCode: 51))  // delete
    }

    func testATextFieldKeepsItsEsc() {
        XCTAssertFalse(goesBack(firstResponder: NSTextView()))   // a field editor
        XCTAssertFalse(goesBack(firstResponder: NSText()))
    }

    func testModifiedEscIsAnotherShortcut() {
        for flag: NSEvent.ModifierFlags in [.command, .option, .control, .shift] {
            XCTAssertFalse(goesBack(modifiers: flag))
        }
    }

    func testAHeldKeyGoesBackOnce() {
        XCTAssertFalse(goesBack(isRepeat: true))
    }

    func testASheetOrAnotherWindowTakesIt() {
        XCTAssertFalse(goesBack(inWindow: false))
    }
    #endif
}
