package vip.mystery0.pixel.geo.util

import androidx.compose.ui.text.AnnotatedString
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.Foundation.*
import platform.UIKit.*

internal fun activeScene(): UIWindowScene? =
    UIApplication.sharedApplication.connectedScenes.filterIsInstance<UIWindowScene>()
        .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }

@OptIn(ExperimentalForeignApi::class)
actual fun shareText(text: String) {
    val windows = activeScene()?.windows?.filterIsInstance<UIWindow>() ?: return
    val window = windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull() ?: return
    var presenter = window.rootViewController ?: return
    while (true) presenter = presenter.presentedViewController ?: break
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    sheet.popoverPresentationController?.let { popover ->
        val anchor = presenter.view
        popover.sourceView = anchor
        popover.sourceRect = anchor.bounds.useContents {
            CGRectMake(size.width / 2.0, size.height / 2.0, 1.0, 1.0)
        }
        popover.permittedArrowDirections = 0u
    }
    presenter.presentViewController(sheet, animated = true, completion = null)
}

actual fun copyToClipboard(text: AnnotatedString) {
    UIPasteboard.generalPasteboard.string = text.text
}

actual fun openInMaps(latitude: Double, longitude: Double, label: String): Boolean {
    val parts = NSURLComponents()
    parts.scheme = "https"
    parts.host = "maps.apple.com"
    parts.path = "/"
    parts.queryItems = listOf(
        NSURLQueryItem(name = "ll", value = "$latitude,$longitude"),
        NSURLQueryItem(name = "q", value = label)
    )
    val url = parts.URL ?: return false
    val app = UIApplication.sharedApplication
    if (!app.canOpenURL(url)) return false
    app.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
    return true
}
