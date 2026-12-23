package com.skyla.assistant.core

import java.net.URI

internal object ProviderEndpoint {
    fun mayShareScreen(requested: String, selected: String, aiEnabled: Boolean, consent: Boolean) =
        aiEnabled && consent && requested == selected && valid(requested)

    fun valid(endpoint: String): Boolean = try {
        val uri = URI(endpoint)
        uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank() &&
            uri.userInfo == null && uri.rawQuery == null && uri.rawFragment == null &&
            (uri.port == -1 || uri.port in 1..65535)
    } catch (_: java.net.URISyntaxException) {
        false
    }
}
