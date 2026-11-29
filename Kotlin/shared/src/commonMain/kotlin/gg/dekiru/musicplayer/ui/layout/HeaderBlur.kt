package gg.dekiru.musicplayer.ui.layout

import androidx.compose.runtime.Composable

/**
 * What the blur rule needs to know about where the app runs. [androidSdk] is the Android API level,
 * or null off Android (the desktop app). [lowRam] is Android's own low-memory flag (Android Go
 * devices). [softwareRendering] is the desktop app drawing on the CPU instead of the GPU.
 */
data class BlurDevice(val androidSdk: Int?, val lowRam: Boolean = false, val softwareRendering: Boolean = false)

/**
 * The one rule for the pinned header's backdrop blur (docs/redesign.md section 4). Every device pins
 * the header; this only decides whether what scrolls beneath it is blurred or just tinted over.
 */
object HeaderBlur {
    /** Android 12: the first release with a GPU blur for a layer (`RenderEffect`). */
    const val MIN_ANDROID_SDK = 31

    /**
     * Blur where the GPU does it: Android 12 and later unless the device is flagged low-RAM (those
     * have the weakest GPUs, and the blur redraws on every scrolled frame), and the desktop app
     * unless it draws in software. Everything else gets the tinted bar with no blur.
     */
    fun isEnabled(device: BlurDevice): Boolean = when {
        device.softwareRendering -> false
        device.androidSdk == null -> true
        else -> device.androidSdk >= MIN_ANDROID_SDK && !device.lowRam
    }
}

/** This device, for [HeaderBlur]. */
@Composable
expect fun rememberBlurDevice(): BlurDevice
