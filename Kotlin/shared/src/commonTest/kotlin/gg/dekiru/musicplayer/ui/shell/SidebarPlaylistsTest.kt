package gg.dekiru.musicplayer.ui.shell

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Picking a playlist in the sidebar: the same one again opens nothing, anything else replaces Library's pages. */
class SidebarPlaylistsTest {
    @Test
    fun onlyAPlaylistShownOnItsOwnCountsAsOpen() {
        assertTrue(SidebarPlaylists.isShowing(listOf("a"), "a"))
        assertFalse(SidebarPlaylists.isShowing(emptyList(), "a"), "Library's first page")
        assertFalse(SidebarPlaylists.isShowing(listOf("b"), "a"), "another playlist")
        assertFalse(SidebarPlaylists.isShowing(listOf("a", null), "a"), "a page opened from it is on top")
        assertFalse(SidebarPlaylists.isShowing(listOf(null, "a"), "a"), "opened from another page")
        assertFalse(SidebarPlaylists.isShowing(listOf(null), "a"), "an album page")
    }
}
