import XCTest
@testable import JellyfinMusicCore

/// Now Playing's layout rules (`NowPlayingLayout`): one column on compact
/// widths and on an iPhone that isn't unfolded, two equal columns from a
/// medium width (600), sizes in plain points. Kotlin's `NowPlayingLayout` uses the same numbers.
final class NowPlayingLayoutTests: XCTestCase {

    func testNarrowViewsKeepOneColumn() {
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 393, height: 852, isPhone: true))     // an iPhone
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 466, height: 800, isPhone: false))    // a narrow window
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 599, height: 800, isPhone: false))
    }

    func testAnIphoneOnItsSideKeepsOneColumn() {
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 932, height: 430, isPhone: true))
    }

    func testAnUnfoldedIphoneGetsTwoColumns() {
        // An iPhone Duo's inner screen, both ways round (less its safe areas).
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 626, height: 850, isPhone: true))
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 830, height: 600, isPhone: true))
        // Folded, or one half of a split: one column.
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 466, height: 640, isPhone: true))
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 445, height: 600, isPhone: true))
    }

    func testNowPlayingCoversTheScreenOnAnIpadAndAnUnfoldedIphone() {
        // A sheet on a wide screen is a card too narrow for two columns.
        XCTAssertTrue(NowPlayingLayout.coversScreen(isPad: true, width: 834, height: 1194))
        XCTAssertTrue(NowPlayingLayout.coversScreen(isPad: true, width: 320, height: 800))    // an iPad in a narrow split
        XCTAssertTrue(NowPlayingLayout.coversScreen(isPad: false, width: 626, height: 890))   // an unfolded iPhone Duo
        XCTAssertTrue(NowPlayingLayout.coversScreen(isPad: false, width: 890, height: 626))
        // An ordinary iPhone keeps the sheet, on its side too, and before the window is measured.
        XCTAssertFalse(NowPlayingLayout.coversScreen(isPad: false, width: 393, height: 852))
        XCTAssertFalse(NowPlayingLayout.coversScreen(isPad: false, width: 932, height: 430))
        XCTAssertFalse(NowPlayingLayout.coversScreen(isPad: false, width: 0, height: 0))
    }

    func testWideViewsGetTwoColumns() {
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 600, height: 800, isPhone: false))
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 834, height: 800, isPhone: false))     // an iPad Pro 11 portrait
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 1194, height: 800, isPhone: false))    // landscape
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 980, height: 800, isPhone: false))     // a Mac sheet
    }

    func testTheMacsUIScaleDoesNotChangeTheThreshold() {
        let saved = UIScale.shared.factor
        defer { UIScale.shared.factor = saved }
        UIScale.shared.factor = 1.5
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 600, height: 800, isPhone: false))
        XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: 599, height: 800, isPhone: false))
    }

    func testOneColumnCoverFitsTheWidthAnd40PercentOfTheHeight() {
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 393, height: 852), 300)   // up to 300
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 320, height: 900), 288)   // width less 2 x 16
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 393, height: 600), 240)   // 40% of the height
        XCTAssertEqual(NowPlayingLayout.compactArtSize(width: 932, height: 300), 140)   // never tiny
    }

    func testTheColumnsAreEqualFrom640() {
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 600), 320)    // never under 320
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 640), 320)
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 890), 445)    // an unfolded iPhone Duo on its side
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 1000), 500)
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 2000), 1000)  // no cap
    }

    func testTheSplitSitsOnTheFold() {
        // An unfolded iPhone Duo held like a book: a 40 band down the middle.
        let band = CGRect(x: 455, y: 0, width: 40, height: 669)
        XCTAssertEqual(NowPlayingLayout.columns(width: 951, fold: band).left, 455)
        XCTAssertEqual(NowPlayingLayout.columns(width: 951, fold: band).gap, 40)
        // Off centre (a safe area on one side): still on the fold.
        let off = CGRect(x: 420, y: 0, width: 40, height: 669)
        XCTAssertEqual(NowPlayingLayout.columns(width: 900, fold: off).left, 420)
    }

    func testAFoldAcrossTheScreenOrNoneGivesEqualHalves() {
        let across = CGRect(x: 0, y: 455, width: 669, height: 40)
        XCTAssertEqual(NowPlayingLayout.columns(width: 669, fold: across).left, 334.5)
        XCTAssertEqual(NowPlayingLayout.columns(width: 669, fold: across).gap, 0)
        XCTAssertEqual(NowPlayingLayout.columns(width: 1000, fold: nil).left, 500)
        // A fold that would squeeze a column under 280 is ignored.
        let nearEdge = CGRect(x: 200, y: 0, width: 40, height: 669)
        XCTAssertEqual(NowPlayingLayout.columns(width: 951, fold: nearEdge).left, 475.5)
    }

    func testANarrowColumnHasNarrowerMarginsSoTheButtonsFit() {
        XCTAssertEqual(NowPlayingLayout.columnMargin(columnWidth: 320), 16)
        XCTAssertEqual(NowPlayingLayout.columnMargin(columnWidth: 359), 16)
        XCTAssertEqual(NowPlayingLayout.columnMargin(columnWidth: 360), 32)
        // Five 44 buttons and four 16 gaps fit in the narrowest column.
        XCTAssertGreaterThanOrEqual(NowPlayingLayout.minColumnWidth - 2 * NowPlayingLayout.columnMargin(columnWidth: NowPlayingLayout.minColumnWidth), 5 * 44 + 4 * 16)
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 320, height: 1200, visualiser: false), 288)  // 320 - 2 x 16
    }

    func testTheCoverShrinksSoTheControlsStayOnScreen() {
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 560, height: 1200, visualiser: false), 420)  // capped
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 1200, visualiser: false), 396)  // 460 - 64
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 700, visualiser: false), 230)   // 700 - 470
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 700, visualiser: true), 150)    // the visualiser takes 80
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 460, height: 300, visualiser: false), 140)   // never tiny
        // Measured: the rest of the column, not the guess. An unfolded iPhone Duo is 635 tall.
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 455, height: 635, visualiser: false), 165)
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 455, height: 635, visualiser: false, rest: 400), 235)
        XCTAssertEqual(NowPlayingLayout.wideArtSize(columnWidth: 455, height: 1200, visualiser: false, rest: 400), 391)  // still by the width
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
            XCTAssertFalse(NowPlayingLayout.usesTwoColumns(width: size(width, 800).width, height: 800, isPhone: false))
        }
        // Widened again: two columns again, with room for the queue.
        XCTAssertEqual(size(860, 800).width, 700)
        XCTAssertTrue(NowPlayingLayout.usesTwoColumns(width: 700, height: 800, isPhone: false))
        XCTAssertEqual(NowPlayingLayout.leftColumnWidth(width: 700), 350)   // half each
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
