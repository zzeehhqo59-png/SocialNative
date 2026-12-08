package com.socialnative.app

import java.net.URI
object WebPolicy {
    const val HOME = "https://m.facebook.com/"
    const val MESSAGES = "https://www.facebook.com/messages/"
    const val NOTIFICATIONS = "https://m.facebook.com/notifications.php"
    const val MENU = "https://m.facebook.com/menu/"
    const val SEARCH = "https://m.facebook.com/search/"
    fun trusted(url: String): Boolean = runCatching {
        val uri = URI(url)
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return false
        uri.scheme.equals("https", true) && uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            (host == "facebook.com" || host.endsWith(".facebook.com"))
    }.getOrDefault(false)
}
