package gg.dekiru.musicplayer.ui.layout

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberBlurDevice(): BlurDevice {
    val context = LocalContext.current
    return remember(context) {
        val activity = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        BlurDevice(androidSdk = Build.VERSION.SDK_INT, lowRam = activity?.isLowRamDevice == true)
    }
}
