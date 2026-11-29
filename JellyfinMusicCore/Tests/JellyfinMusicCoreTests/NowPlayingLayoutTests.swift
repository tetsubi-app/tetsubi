import XCTest
@testable import JellyfinMusicCore

/// Now Playing's layout rules (`NowPlayingLayout`): one column on compact
/// widths and on any iPhone, two columns from a medium width (600), sizes in
/// plain points. Kotlin's `NowPlayingLayout` uses the same numbers.
final class NowPlayingLayoutTests: XCTestCase {

    func testNarrowViewsKeepOneColumn() {
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 393, isPhone: true))     // an iPhone
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 466, isPhone: false))    // a narrow window
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 599, isPhone: false))
    }

    func testAnIphoneOnItsSideKeepsOneColumn() {
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 932, height: 430, isPhone: true))
    }

    func testWideViewsGetTwoColumns() {
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 600, isPhone: false))
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 834, isPhone: false))     // an iPad Pro 11 portrait
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 1194, isPhone: false))    // landscape
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 980, isPhone: false))     // a Mac sheet
    }

    func testTheMacsUIScaleDoesNotChangeTheThreshold() {
        let saved = UIScale.shared.factor
        defer { UIScale.shared.factor = saved }
        UIScale.shared.factor = 1.5
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 600, isPhone: false))
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 599, isPhone: false))
    }

    func testOneColumnCoverFitsTheWidthAnd40PercentOfTheHeight() {
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 393, height: 852), 300)   // up to 300
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 320, height: 900), 288)   // width less 2 x 16
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 393, height: 600), 240)   // 40% of the height
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 932, height: 300), 140)   // never tiny
    }

    func testTheLeftColumnIs46PercentBetween360And560() {
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 600), 360)
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 1000), 460, accuracy: 0.01)
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 2000), 560)
    }

    func testTheCoverShrinksSoTheControlsStayOnScreen() {
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 560, height: 1200, visualiser: false), 420)  // capped
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 1200, visualiser: false), 396)  // 460 - 64
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 700, visualiser: false), 230)   // 700 - 470
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 700, visualiser: true), 150)    // the visualiser takes 80
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 300, visualiser: false), 140)   // never tiny
    }

    func testMacSheetOpensWideOnlyWhenTheWindowHasRoom() {
        XCTAssertEqual(NowPlayingLayout.macSheetIdealWidth(windowWidth: 790), 460)     // too small for two columns
        XCTAssertEqual(NowPlayingLayout.macSheetIdealWidth(windowWidth: 860), 700)     // the smallest wide sheet
        XCTAssertEqual(NowPlayingLayout.macSheetIdealWidth(windowWidth: 1100), 940)    // the default window
        XCTAssertEqual(NowPlayingLayout.macSheetIdealWidth(windowWidth: 2000), 1100)   // capped
        XCTAssertEqual(NowPlayingLayout.macSheetIdealHeight(windowHeight: 760), 700)   // never below 700
        XCTAssertEqual(NowPlayingLayout.macSheetIdealHeight(windowHeight: 877), 797)   // window minus 80
        XCTAssertEqual(NowPlayingLayout.macSheetIdealHeight(windowHeight: 1500), 880)  // capped
    }

    func testMacSheetFollowsTheWindowBothWaysAndNeverSqueezesTheQueue() {
        func size(_ w: CGFloat, _ h: CGFloat) -> CGSize { NowPlayingLayout.macSheetSize(window: CGSize(width: w, height: h)) }
        XCTAssertEqual(size(1100, 800), CGSize(width: 940, height: 720))
        // Narrowed under 860: the card at once, not two columns on the way down.
        for width in stride(from: CGFloat(859), through: 460, by: -1) {
            XCTAssertEqual(size(width, 800).width, 460)
            XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: size(width, 800).width, isPhone: false))
        }
        // Widened again: two columns again, with room for the queue.
        XCTAssertEqual(size(860, 800).width, 700)
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 700, isPhone: false))
        XCTAssertGreaterThanOrEqual(700 - NowPlayingLayout.leftColumnWidth(width: 700), 340)
        // Never bigger than the window, down to its 360 x 480 minimum; a window not measured yet gets the card.
        XCTAssertEqual(size(360, 480), CGSize(width: 360, height: 480))
        XCTAssertEqual(size(0, 0), CGSize(width: 460, height: 700))
    }

    func testRepeatIconAndLabelFollowTheMode() {
        XCTAssertEqual(NowPlayingView.repeatIcon(.off), "repeat")
        XCTAssertEqual(NowPlayingView.repeatIcon(.all), "repeat")
        XCTAssertEqual(NowPlayingView.repeatIcon(.one), "repeat.1")
        XCTAssertEqual(NowPlayingView.repeatLabel(.off), "Off")
        XCTAssertEqual(NowPlayingView.repeatLabel(.one), "1")
        XCTAssertEqual(NowPlayingView.repeatLabel(.all), "All")
    }
}

private extension NowPlayingLayout {
    /// The rule does not look at the height (a phone on its side is a phone); this keeps a test's intent readable.
    static func usesTwoColumns(width: CGFloat, height: CGFloat, isPhone: Bool) -> Bool {
        usesTwoColumns(width: width, isPhone: isPhone)
    }
}
