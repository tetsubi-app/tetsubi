import XCTest
import SwiftUI
@testable import JellyfinMusicCore

/// The Mac shell's rules: what sits beside the tabs, which tabs stay built,
/// and what a pick in the rail or sidebar does.
final class MacShellTests: XCTestCase {
    func testNavigationFollowsTheWindowWidth() {
        func navigation(_ width: CGFloat) -> ShellNavigation {
            MacShellLogic.navigation(for: WindowWidthClass.of(width: width))
        }
        XCTAssertEqual(navigation(360), .bar)
        XCTAssertEqual(navigation(599), .bar)
        XCTAssertEqual(navigation(600), .rail)
        XCTAssertEqual(navigation(1023), .rail)
        XCTAssertEqual(navigation(1024), .sidebar)
        // The compact bar and the rail or sidebar are never both shown.
        for windowClass in [WindowWidthClass.compact, .medium, .expanded] {
            XCTAssertEqual(MacShellLogic.navigation(for: windowClass) == .bar, windowClass.usesTabBar)
        }
    }

    func testTheHeaderBarSpansTheColumnBesideTheSidebar() {
        func overflow(_ window: CGFloat) -> CGFloat {
            MacShellLogic.headerBarOverflow(
                windowWidth: window,
                navigationWidth: MacShellLogic.navigationWidth(for: WindowWidthClass.of(width: window)))
        }
        // The page fills its column until the column passes 1600 pt.
        XCTAssertEqual(overflow(500), 0)
        XCTAssertEqual(overflow(1100), 0)
        XCTAssertEqual(overflow(1840), 0)
        // Then the page is centred, and the bar runs out to the column's edges.
        XCTAssertEqual(overflow(2100), 130)
        XCTAssertEqual(MacShellLogic.headerBarOverflow(windowWidth: 2100, navigationWidth: 240 * 1.5), 70)
    }

    func testATabIsBuiltWhenFirstSelectedAndThenKept() {
        var alive = MacShellLogic.alive([], selected: .home)
        XCTAssertEqual(alive, [.home])
        alive = MacShellLogic.alive(alive, selected: .search)
        XCTAssertEqual(alive, [.home, .search])
        // Going back builds nothing new and drops nothing.
        alive = MacShellLogic.alive(alive, selected: .home)
        XCTAssertEqual(alive, [.home, .search])
    }

    func testPickingAnotherDestinationSelectsItAndKeepsEveryPath() {
        let page = JellyfinPlaylist(id: "a", name: "A")
        var selection = AppTab.home
        var paths: [AppTab: NavigationPath] = [.home: NavigationPath([page]), .search: NavigationPath([page])]
        MacShellLogic.apply(.tab(.search), selection: &selection, paths: &paths)
        XCTAssertEqual(selection, .search)
        XCTAssertEqual(paths[.home]?.count, 1)
        XCTAssertEqual(paths[.search]?.count, 1)
    }

    func testPickingTheOpenDestinationPopsOnlyThatTabToItsRoot() {
        let page = JellyfinPlaylist(id: "a", name: "A")
        var selection = AppTab.library
        var paths: [AppTab: NavigationPath] = [.library: NavigationPath([page, page]), .home: NavigationPath([page])]
        MacShellLogic.apply(.tab(.library), selection: &selection, paths: &paths)
        XCTAssertEqual(selection, .library)
        XCTAssertEqual(paths[.library]?.count, 0)
        XCTAssertEqual(paths[.home]?.count, 1)
    }

    func testPickingAPlaylistMakesItLibrarysOnlyPage() {
        let first = JellyfinPlaylist(id: "1", name: "One")
        let second = JellyfinPlaylist(id: "2", name: "Two")
        var selection = AppTab.search
        var paths: [AppTab: NavigationPath] = [.library: NavigationPath([first, first]), .search: NavigationPath([first])]

        MacShellLogic.apply(.playlist(second), selection: &selection, paths: &paths)
        XCTAssertEqual(selection, .library)
        XCTAssertEqual(paths[.library], NavigationPath([second]))
        // The tab it was picked from keeps its pages.
        XCTAssertEqual(paths[.search]?.count, 1)

        // Another, then the same one twice: still one page.
        MacShellLogic.apply(.playlist(first), selection: &selection, paths: &paths)
        MacShellLogic.apply(.playlist(first), selection: &selection, paths: &paths)
        XCTAssertEqual(paths[.library], NavigationPath([first]))
    }
}
