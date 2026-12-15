package id.lajur.mobile

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun labController(): UIViewController = ComposeUIViewController {
    BalanceTrial(dark = isSystemInDarkTheme())
}
