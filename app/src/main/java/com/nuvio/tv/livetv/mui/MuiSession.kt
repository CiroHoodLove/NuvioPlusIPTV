package com.nuvio.tv.livetv.mui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** "Classic Live TV / Classic Sports" picked from the Modern screens: shows the original screen until you leave the page. */
internal object MuiSession {
    var liveClassic by mutableStateOf(false)
    var sportsClassic by mutableStateOf(false)
}
