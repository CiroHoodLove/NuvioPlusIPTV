package com.nuvio.tv.livetv.mui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.SoundEffectConstants
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.tv.livetv.data.ForkHttp
import com.nuvio.tv.livetv.modern.ModernPrefs
import com.nuvio.tv.livetv.sports.League
import com.nuvio.tv.livetv.sports.SportsImages
import com.nuvio.tv.livetv.sports.TeamInfo
import com.nuvio.tv.livetv.sports.leagueColor
import com.nuvio.tv.livetv.sports.teamColor
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/*
 * Pieces shared by the Modern screens: the theme hook (AMOLED / Super AMOLED / accent), the
 * focus-move sound, the animated "playing" bars, league colours and logo colours.
 */

/**
 * Wraps a Modern screen so its colours follow the app's Appearance settings: AMOLED turns the
 * background pure black, Super AMOLED also darkens the cards, and the accent colour drives the
 * focus ring, selected pills, progress and icons. Reads the real app theme (not the legacy guide's).
 */
@Composable
internal fun MuiTheme(content: @Composable () -> Unit) {
    val c = NuvioTheme.colors
    val black = Color.Black
    val amoled = c.Background == black
    val deep = amoled && c.BackgroundCard == black
    val accent = c.Secondary
    val onAccent = c.OnSecondary
    remember(amoled, deep, accent, onAccent) { Mui.sync(amoled, deep, accent, onAccent) }
    content()
}

// ------------------------------------------------------------------ sound

/** Remembers the last D-pad key so the focus that follows it can click in the right direction. */
internal object MuiSound {
    @Volatile private var code = 0
    @Volatile private var at = 0L

    fun note(keyCode: Int) {
        code = keyCode
        at = System.currentTimeMillis()
    }

    /** The system click for the focus move that just happened, or null when no D-pad key caused it. */
    fun take(): Int? {
        if (System.currentTimeMillis() - at > 400L) return null
        at = 0L
        return when (code) {
            android.view.KeyEvent.KEYCODE_DPAD_UP -> SoundEffectConstants.NAVIGATION_UP
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> SoundEffectConstants.NAVIGATION_DOWN
            android.view.KeyEvent.KEYCODE_DPAD_LEFT -> SoundEffectConstants.NAVIGATION_LEFT
            android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> SoundEffectConstants.NAVIGATION_RIGHT
            else -> null
        }
    }
}

/** Put on a screen's root: notes the D-pad keys that move the focus (it never consumes them). */
internal fun Modifier.muiKeySound(): Modifier = this.onPreviewKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown) {
        val k = e.nativeKeyEvent.keyCode
        if (k == android.view.KeyEvent.KEYCODE_DPAD_UP || k == android.view.KeyEvent.KEYCODE_DPAD_DOWN ||
            k == android.view.KeyEvent.KEYCODE_DPAD_LEFT || k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
        ) MuiSound.note(k)
    }
    false
}

// ------------------------------------------------------------------ playing bars

/** Three rounded bars that move while a channel plays (still when Motion is Off). Drawn only, nothing recomposes. */
@Composable
internal fun MuiPlayingBars(modifier: Modifier = Modifier, color: Color = Mui.Text, size: Dp = 24.dp) {
    if (!ModernPrefs.animationsOn) {
        BarsCanvas(modifier, color, size, 0.55f, 1f, 0.75f)
        return
    }
    val t = rememberInfiniteTransition(label = "playingBars")
    val a by t.animateFloat(0.3f, 1f, infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b by t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(640, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    val c by t.animateFloat(0.45f, 0.95f, infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse), label = "c")
    Canvas(modifier.size(size)) { drawBars(color, a, b, c) }
}

@Composable
private fun BarsCanvas(modifier: Modifier, color: Color, size: Dp, a: Float, b: Float, c: Float) {
    Canvas(modifier.size(size)) { drawBars(color, a, b, c) }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBars(color: Color, a: Float, b: Float, c: Float) {
    val bw = size.width * 0.24f
    val gap = (size.width - bw * 3f) / 2f
    val hs = floatArrayOf(a, b, c)
    for (i in 0..2) {
        val h = size.height * hs[i]
        drawRoundRect(
            color, topLeft = Offset(i * (bw + gap), size.height - h), size = Size(bw, h),
            cornerRadius = CornerRadius(bw / 2f, bw / 2f),
        )
    }
}

// ------------------------------------------------------------------ league marks and colours

/** A league or team logo drawn in one colour (white on the cards), at the size it is shown. */
@Composable
internal fun MuiLeagueMark(url: String, size: Dp, modifier: Modifier = Modifier, tint: Color? = Color.White) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val small = remember(url, px) { SportsImages.sized(url, px) }
    var failed by remember(url) { mutableStateOf(false) }
    AsyncImage(
        model = if (small != null && !failed) small else url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        colorFilter = if (tint != null) ColorFilter.tint(tint) else null,
        modifier = modifier.size(size),
        onError = { if (small != null) failed = true },
    )
}

private val OFFICIAL = mapOf(
    "soccer/fra.1" to 0xFF0033FFL,
    "soccer/eng.1" to 0xFF37003CL,
    "soccer/esp.1" to 0xFFFF4B44L,
    "soccer/ita.1" to 0xFF008FD7L,
    "soccer/ger.1" to 0xFFD20515L,
    "soccer/uefa.champions" to 0xFF0A1E5EL,
    "soccer/uefa.europa" to 0xFFF26B21L,
    "soccer/uefa.europa.conf" to 0xFF00A859L,
    "soccer/usa.1" to 0xFF13294BL,
    "soccer/usa.nwsl" to 0xFF1B2A5CL,
    "soccer/mex.1" to 0xFF0B7A3EL,
    "soccer/fifa.world" to 0xFF6B0F3AL,
    "soccer/eng.2" to 0xFF1B3A5CL,
    "soccer/eng.fa" to 0xFFB0102AL,
    "soccer/eng.league_cup" to 0xFF1F4E2EL,
    "soccer/sco.1" to 0xFF0B2B5BL,
    "basketball/nba" to 0xFF1D428AL,
    "basketball/wnba" to 0xFFE8531FL,
    "football/nfl" to 0xFF013369L,
    "hockey/nhl" to 0xFF2A2F3AL,
    "baseball/mlb" to 0xFF041E42L,
    "mma/ufc" to 0xFFD20A0AL,
    "mma/pfl" to 0xFF1E6FD9L,
    "racing/f1" to 0xFFE10600L,
    "racing/irl" to 0xFF0A4DA2L,
    "racing/nascar-premier" to 0xFF1A1A1AL,
    "golf/pga" to 0xFF0A2240L,
    "golf/lpga" to 0xFF0072BCL,
    "tennis/atp" to 0xFF0C2D57L,
    "tennis/wta" to 0xFF5B2A86L,
)

/** The league's official colour (its own badge colour when we do not know it). */
internal fun officialLeagueColor(l: League?): Color = l?.let { OFFICIAL[it.id] }?.let { Color(it) } ?: leagueColor(l)

/** The same colour a shade lighter (the bottom of the league badges). */
internal fun lighter(c: Color, by: Float = 0.24f): Color = androidx.compose.ui.graphics.lerp(c, Color.White, by)

/**
 * The main colour of a logo, found once and kept (a small copy of the image is read and its most
 * common vivid colour taken). A team's card then follows its logo, not a colour the feed guessed.
 */
internal object MuiLogoColors {
    private val cache = android.util.LruCache<String, Int>(600)
    private const val NONE = 0

    fun peek(url: String): Color? = cache.get(url)?.let { if (it == NONE) null else Color(it) }

    suspend fun dominant(url: String): Color? {
        cache.get(url)?.let { return if (it == NONE) null else Color(it) }
        val c = withContext(Dispatchers.IO) { runCatching { compute(url) }.getOrNull() }
        cache.put(url, c ?: NONE)
        return c?.let { Color(it) }
    }

    private fun compute(url: String): Int? {
        val address = SportsImages.sized(url, 64) ?: url
        val bytes = ForkHttp.base.newCall(Request.Builder().url(address).build()).execute().use { r ->
            if (!r.isSuccessful) return null
            val body = r.body ?: return null
            if (body.contentLength() > 500_000L) return null
            body.bytes()
        }
        val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val longest = maxOf(full.width, full.height).coerceAtLeast(1)
        val bmp = if (longest > 48) {
            val k = 48f / longest
            Bitmap.createScaledBitmap(full, (full.width * k).toInt().coerceAtLeast(1), (full.height * k).toInt().coerceAtLeast(1), true)
        } else full
        val w = bmp.width
        val h = bmp.height
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, 0, 0, w, h)
        val hsv = FloatArray(3)
        val weight = FloatArray(12)
        val sr = FloatArray(12)
        val sg = FloatArray(12)
        val sb = FloatArray(12)
        var opaque = 0
        var vivid = 0f
        var lumSum = 0f
        for (p in px) {
            val a = (p ushr 24) and 0xFF
            if (a < 140) continue
            opaque++
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            lumSum += (0.299f * r + 0.587f * g + 0.114f * b) / 255f
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            if (hsv[1] < 0.38f || hsv[2] < 0.28f) continue
            val bin = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
            val wt = hsv[1] * hsv[2]
            weight[bin] += wt
            sr[bin] += r * wt
            sg[bin] += g * wt
            sb[bin] += b * wt
            vivid += wt
        }
        if (opaque == 0) return null
        var best = 0
        for (i in 1 until 12) if (weight[i] > weight[best]) best = i
        if (weight[best] > opaque * 0.04f && vivid > 0f) {
            val wt = weight[best]
            val r = (sr[best] / wt).toInt().coerceIn(0, 255)
            val g = (sg[best] / wt).toInt().coerceIn(0, 255)
            val b = (sb[best] / wt).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        // No vivid colour (black, white or grey marks): dark marks give a dark grey, light ones nothing.
        val avg = lumSum / opaque
        if (avg > 0.72f) return null
        val v = (avg * 255f).toInt().coerceIn(40, 120)
        return (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
}

/** A team's card colour: the main colour of its logo, else the one the feed gave. */
@Composable
internal fun rememberTeamPaint(team: TeamInfo): Color {
    val url = team.logo
    val logo by produceState<Color?>(if (url.isNullOrBlank()) null else MuiLogoColors.peek(url), url) {
        value = if (url.isNullOrBlank()) null else MuiLogoColors.dominant(url)
    }
    return logo ?: teamColor(team)
}
