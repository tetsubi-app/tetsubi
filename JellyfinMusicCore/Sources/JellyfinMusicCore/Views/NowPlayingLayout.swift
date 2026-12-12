// MARK: - NowPlayingLayout — Now Playing's size rules (docs/redesign.md section 5)

import SwiftUI

/// Now Playing's layout rules in points, with no scaling. The width it is shown
/// at picks the layout through `WindowWidthClass`: compact is one column (the
/// queue below the controls), medium and expanded two (the player left, the
/// queue panel right), split equally. An iPhone is one column unless it is
/// unfolded (an iPhone Duo's inner screen): a phone on its side is too short.
/// Same numbers as Kotlin's `NowPlayingLayout`.
public enum NowPlayingLayout {
    /// The cover on one column (a phone): at most 300.
    public static let compactMaxArt: CGFloat = 300
    /// The cover in two columns: at most 420.
    public static let wideMaxArt: CGFloat = 420
    public static let minArt: CGFloat = 140
    /// Side room of the single column.
    public static let compactMargin: CGFloat = 16

    /// An iPhone this tall on its shorter side is unfolded (an iPhone Duo's
    /// inner screen, about 626 x 890), not an ordinary phone on its side (at
    /// most about 440 tall).
    public static let unfoldedPhoneMinHeight: CGFloat = 500

    /// Two columns from a medium width (600). On an iPhone only when it is
    /// unfolded: a phone on its side stays one column.
    public static func usesTwoColumns(width: CGFloat, height: CGFloat, isPhone: Bool) -> Bool {
        guard WindowWidthClass.of(width: width).isWide else { return false }
        return !isPhone || min(width, height) >= unfoldedPhoneMinHeight
    }

    /// Whether Now Playing covers the whole screen on iOS, not a sheet. On a
    /// wide screen a sheet is a card about 580 wide, under the 600 that two
    /// columns need: so an iPad always, and an iPhone while it is unfolded
    /// (`width` and `height` are the window's). An ordinary iPhone keeps the
    /// sheet, on its side too.
    public static func coversScreen(isPad: Bool, width: CGFloat, height: CGFloat) -> Bool {
        isPad || usesTwoColumns(width: width, height: height, isPhone: true)
    }

    /// The narrowest a column gets in two columns: room for the round buttons
    /// (five 44s and their gaps, 284) inside the column's side margins.
    public static let minColumnWidth: CGFloat = 320

    /// One column: as wide as fits between the margins, up to 300, and no more than 40% of the height.
    public static func compactArtSize(width: CGFloat, height: CGFloat) -> CGFloat {
        max(minArt, min(width - 2 * compactMargin, compactMaxArt, height * 0.4))
    }

    /// The left column's width in two columns: half the width, so the player
    /// and the queue are equal, but never under 320 (a 600 to 640 view gives
    /// the queue the rest).
    public static func leftColumnWidth(width: CGFloat) -> CGFloat {
        max(width / 2, minColumnWidth)
    }

    /// The two columns around a fold (an unfolded iPhone Duo held like a
    /// book): `fold` is the band the system keeps clear around it, in the
    /// view's own coordinates. The player column ends where the band starts
    /// and the queue starts where it ends, so the split sits on the fold and
    /// nothing is drawn across it. No fold, one that runs across the screen
    /// (taller than wide is down it), or one that would leave either column
    /// under 280: the plain equal halves (`leftColumnWidth`) with no gap.
    public static func columns(width: CGFloat, fold: CGRect?) -> (left: CGFloat, gap: CGFloat) {
        if let fold, fold.height > fold.width, fold.minX >= 280, width - fold.maxX >= 280 {
            return (fold.minX, fold.width)
        }
        return (leftColumnWidth(width: width), 0)
    }

    /// The player column's side margins: 32, or 16 in a column under 360 so
    /// the round buttons still fit.
    public static func columnMargin(columnWidth: CGFloat) -> CGFloat {
        columnWidth >= 360 ? 32 : 16
    }

    /// The cover in two columns: as big as fits, so the title, progress and
    /// buttons below it are all on screen without scrolling. `rest` is the
    /// height of everything else in the column (top bar, titles, progress,
    /// buttons, gaps and margins) as measured; until it has been, a cautious
    /// guess of 470 (550 with the visualiser).
    public static func wideArtSize(columnWidth: CGFloat, height: CGFloat, visualiser: Bool, rest: CGFloat? = nil) -> CGFloat {
        let others: CGFloat = rest ?? (visualiser ? 550 : 470)
        let byWidth = min(columnWidth - 2 * columnMargin(columnWidth: columnWidth), wideMaxArt)
        return max(minArt, min(byWidth, height - others))
    }

    /// Mac sheet: how wide it opens. The two columns when the window has room
    /// (leaving a margin each side), else the narrow card it always was.
    public static func macSheetIdealWidth(windowWidth: CGFloat) -> CGFloat {
        let room = min(windowWidth - 160, 1100)
        return room >= 700 ? room : 460
    }

    /// Mac sheet: how tall it opens. Most of the window, up to 880, never under 700.
    public static func macSheetIdealHeight(windowHeight: CGFloat) -> CGFloat {
        max(min(windowHeight - 80, 880), 700)
    }

    /// Mac sheet: its size in a window of this size (0: not measured yet), the
    /// ideal size but never bigger than the window. The sheet is held at
    /// exactly this, so it follows the window both ways: narrowing the window
    /// under 860 goes straight to the 460 card (never two columns with a
    /// squeezed queue), and widening it again brings the two columns back.
    public static func macSheetSize(window: CGSize) -> CGSize {
        CGSize(width: min(macSheetIdealWidth(windowWidth: window.width), window.width > 0 ? window.width : .infinity),
               height: min(macSheetIdealHeight(windowHeight: window.height), window.height > 0 ? window.height : .infinity))
    }
}
