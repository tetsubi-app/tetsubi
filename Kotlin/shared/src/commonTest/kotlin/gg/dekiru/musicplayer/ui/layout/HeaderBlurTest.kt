package gg.dekiru.musicplayer.ui.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeaderBlurTest {
    @Test
    fun androidBlursFromApi31() {
        assertEquals(31, HeaderBlur.MIN_ANDROID_SDK)
        // minSdk (Android 8.1) up to Android 11: the tinted bar.
        for (sdk in 27..30) assertFalse(HeaderBlur.isEnabled(BlurDevice(androidSdk = sdk)), "API $sdk")
        for (sdk in listOf(31, 32, 33, 34, 35, 36, 37)) assertTrue(HeaderBlur.isEnabled(BlurDevice(androidSdk = sdk)), "API $sdk")
    }

    @Test
    fun lowRamAndroidNeverBlurs() {
        assertFalse(HeaderBlur.isEnabled(BlurDevice(androidSdk = 31, lowRam = true)))
        assertFalse(HeaderBlur.isEnabled(BlurDevice(androidSdk = 37, lowRam = true)))
        assertFalse(HeaderBlur.isEnabled(BlurDevice(androidSdk = 30, lowRam = true)))
    }

    @Test
    fun desktopBlursUnlessItDrawsInSoftware() {
        assertTrue(HeaderBlur.isEnabled(BlurDevice(androidSdk = null)))
        assertFalse(HeaderBlur.isEnabled(BlurDevice(androidSdk = null, softwareRendering = true)))
        // The low-RAM flag is Android's; it is never set off Android.
        assertTrue(HeaderBlur.isEnabled(BlurDevice(androidSdk = null, lowRam = false)))
    }
}
