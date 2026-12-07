package com.nuvio.tv.livetv.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Where Back from Settings goes: the page the user came from (Live TV, Sports...), not Home.
 * MainActivity records the root page just before Settings opens and gives [go] the navigation to get back to it.
 */
object SettingsReturn {
    /** The root route the user was on before Settings (null until Settings has been opened from a page). */
    var target: String? by mutableStateOf(null)
    var go: ((String) -> Unit)? = null
}
