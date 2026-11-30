@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.nuvio.tv.livetv.mui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.tv.livetv.modern.ModernPrefs
import com.nuvio.tv.ui.theme.NuvioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The Modern Interface's own building blocks (Live TV and Sports, written from scratch).
 * They read colours from the Nuvio theme and nothing from the classic Live TV or Sports screens.
 *
 * Motion rules (Settings > Live TV > Look > Motion):
 *   smooth = focus grows a little + short fades;  light = fades only;  off = nothing moves.
 * Every animated value here is read inside graphicsLayer / drawBehind, so a focus change redraws
 * one small layer instead of recomposing the list.
 */

internal object Mui {
    // Values sampled from the design (v3): canvas 0D0D0D, cards 242424, selected row 2D2D2D.
    val Bg = Color(0xFF0D0D0D)
    val Panel = Color(0xFF242424)
    val Card = Color(0xFF242424)
    val Raised = Color(0xFF2D2D2D)
    val Line = Color(0xFF2E2E2E)
    val Track = Color(0xFF444444)
    val Text = Color(0xFFFFFFFF)
    val Dim = Color(0xFF808080)
    val Live = Color(0xFFFF5A5F)
    val LiveBg = Color(0xFF3F2427)
    val Star = Color(0xFFF5B041)
    val Scrim = Color(0xCC000000)

    val accent: Color @Composable get() = Color.White

    /** OK held this long is a long press (also for remotes that send no key repeats). */
    const val LONG_PRESS_MS = 500L
}

/**
 * Lays everything inside out as if the screen were [designWidthDp] wide (the width the design was
 * drawn at), so sizes, text and spacing keep the design's proportions on a small TV.
 */
@Composable
internal fun MuiScale(designWidthDp: Float = 1200f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wDp = constraints.maxWidth / d.density
        val k = (wDp / designWidthDp).coerceIn(0.55f, 1.4f)
        CompositionLocalProvider(LocalDensity provides Density(d.density * k, d.fontScale)) { content() }
    }
}

@Composable
internal fun MuiText(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 14,
    color: Color = Mui.Text,
    weight: FontWeight = FontWeight.Normal,
    maxLines: Int = 1,
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = size.sp,
        fontWeight = weight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

private class PressState {
    var down = false
    var fired = false
    var job: Job? = null
}

/**
 * One focusable thing: draws a focus ring, grows a little when focused (Motion "smooth"), and
 * gives OK a short press ([onClick]) and a long press ([onLong]). The click fires when OK is
 * released, so the key-up never reaches whatever opened under it.
 */
@Composable
internal fun MuiFocusBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(14.dp),
    scale: Float = 1.04f,
    ring: Boolean = true,
    requester: FocusRequester? = null,
    onFocusChange: (Boolean) -> Unit = {},
    onLong: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    fill: Color? = null,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    // The focus fill fades in and out in the draw phase only (cheap); with Motion "Off" it just switches.
    val fillAlpha by animateFloatAsState(if (focused) 1f else 0f, if (ModernPrefs.animationsOn) tween(120) else snap(), label = "muiFill")
    val ringColor = Color.White
    val grow = ModernPrefs.scaleOn && scale != 1f
    val s by animateFloatAsState(if (focused && grow) scale else 1f, tween(130), label = "muiFocus")
    val scope = rememberCoroutineScope()
    val press = remember { PressState() }
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLong)
    val focusChange by rememberUpdatedState(onFocusChange)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = s; scaleY = s }
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .onFocusChanged {
                if (focused != it.isFocused) {
                    focused = it.isFocused
                    focusChange(it.isFocused)
                }
            }
            .drawBehind {
                if (fill != null && fillAlpha > 0f) {
                    drawOutline(shape.createOutline(size, layoutDirection, this), fill, alpha = fillAlpha)
                }
                if (focused && ring) {
                    val w = 2.5.dp.toPx()
                    val outline = shape.createOutline(size, layoutDirection, this)
                    drawOutline(outline, ringColor, style = Stroke(w))
                }
            }
            .onKeyEvent { e ->
                val code = e.nativeKeyEvent.keyCode
                val ok = code == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                    code == android.view.KeyEvent.KEYCODE_ENTER ||
                    code == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER
                if (!ok || (click == null && long == null)) return@onKeyEvent false
                when (e.type) {
                    KeyEventType.KeyDown -> {
                        if (e.nativeKeyEvent.repeatCount == 0) {
                            press.down = true
                            press.fired = false
                            press.job?.cancel()
                            if (long != null) {
                                press.job = scope.launch {
                                    delay(Mui.LONG_PRESS_MS)
                                    if (press.down && !press.fired) {
                                        press.fired = true
                                        long?.invoke()
                                    }
                                }
                            }
                        }
                        true
                    }
                    KeyEventType.KeyUp -> {
                        val was = press.down
                        press.down = false
                        press.job?.cancel()
                        if (was && !press.fired) click?.invoke()
                        was
                    }
                    else -> false
                }
            }
            .focusable(),
    ) { content(focused) }
}

/** A rounded button / tab: white when selected (like the design), a dark pill otherwise, with an optional icon. */
@Composable
internal fun MuiPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    requester: FocusRequester? = null,
    icon: String? = null,
    vector: ImageVector? = null,
    onFocusChange: (Boolean) -> Unit = {},
    onLong: (() -> Unit)? = null,
    onClick: () -> Unit,
    height: Dp = 50.dp,
    off: Color = Mui.Card,
) {
    MuiFocusBox(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        scale = 1.04f,
        requester = requester,
        onFocusChange = onFocusChange,
        onLong = onLong,
        onClick = onClick,
    ) { focused ->
        val bg = if (selected) Color.White else off
        val fg = if (selected) Color.Black else Mui.Text
        Row(
            Modifier.height(height).clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (vector != null) {
                Icon(vector, null, tint = fg, modifier = Modifier.size(17.dp))
                Spacer(Modifier.size(10.dp))
            } else if (icon != null) {
                MuiText(icon, size = 15)
                Spacer(Modifier.size(10.dp))
            }
            MuiText(text, size = 17, weight = FontWeight.SemiBold, color = fg)
        }
    }
}

/** A round icon-only button (the design's back / replay buttons). */
@Composable
internal fun MuiRoundButton(
    vector: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    onClick: () -> Unit,
) {
    MuiFocusBox(modifier = modifier, shape = CircleShape, scale = 1f, onClick = onClick) { _ ->
        Box(Modifier.size(size).clip(CircleShape).background(Mui.Card), contentAlignment = Alignment.Center) {
            Icon(vector, null, tint = Mui.Text, modifier = Modifier.size(size * 0.42f))
        }
    }
}

/** A channel logo on a white rounded tile (any logo reads on black); a blank tile when there is none. */
@Composable
internal fun MuiLogo(url: String?, height: Dp, modifier: Modifier = Modifier, wide: Float = 1.62f) {
    val ok = !url.isNullOrBlank() && !com.nuvio.tv.livetv.ui.DeadLogos.isDead(url)
    Box(
        modifier.size(width = height * wide, height = height).clip(RoundedCornerShape(9.dp))
            .background(if (ok) Color.White else Mui.Raised),
        contentAlignment = Alignment.Center,
    ) {
        if (ok) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(4.dp),
                onError = { com.nuvio.tv.livetv.ui.DeadLogos.failed(url!!, it.result.throwable) },
            )
        }
    }
}

@Composable
internal fun MuiLiveTag(modifier: Modifier = Modifier, text: String = "LIVE", dot: Boolean = false, solid: Boolean = false) {
    Row(
        modifier.clip(RoundedCornerShape(6.dp)).background(if (solid) Color(0xCC000000) else Mui.LiveBg).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(Mui.Live))
            Spacer(Modifier.size(6.dp))
        }
        MuiText(text, size = 14, weight = FontWeight.Bold, color = Mui.Live)
    }
}

/** The small grey NEXT chip. */
@Composable
internal fun MuiNextTag(modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Mui.Raised).padding(horizontal = 9.dp, vertical = 3.dp)) {
        MuiText("NEXT", size = 13, weight = FontWeight.Bold, color = Mui.Dim)
    }
}

/** A thin progress bar. */
@Composable
internal fun MuiProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, color: Color = Color.White) {
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(Mui.Track, size = size, cornerRadius = r)
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(color, size = Size(w, size.height), cornerRadius = r)
    }
}

// ------------------------------------------------------------------ flags

private val flagBitmaps = android.util.LruCache<String, ImageBitmap>(300)

/** A round country flag (the bundled 56 px circle flag, decoded once and kept). */
@Composable
internal fun MuiFlag(code: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val bitmap by produceState<ImageBitmap?>(flagBitmaps.get(code), code) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { context.assets.open("flags/$code.png").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull()
            }
            if (loaded != null) {
                flagBitmaps.put(code, loaded)
                value = loaded
            }
        }
    }
    val shown = bitmap
    if (shown != null) Image(shown, null, modifier.size(size).clip(CircleShape)) else Spacer(modifier.size(size))
}

/** A small globe for International / World / 4K / Sports categories that name no country. */
@Composable
internal fun MuiGlobe(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val c = Offset(this.size.width / 2f, this.size.height / 2f)
        val r = this.size.minDimension / 2f
        val w = r * 0.12f
        drawCircle(Mui.Raised, r)
        drawCircle(Mui.Dim, r - w / 2f, style = Stroke(w))
        drawLine(Mui.Dim, Offset(c.x - r, c.y), Offset(c.x + r, c.y), w * 0.7f)
        drawOval(Mui.Dim, Offset(c.x - r * 0.45f, c.y - r), Size(r * 0.9f, r * 2f), style = Stroke(w * 0.7f))
    }
}

/** The flag (or globe) for a category or channel title, or nothing when it names no country. */
@Composable
internal fun MuiFlagFor(title: String, size: Dp, modifier: Modifier = Modifier) {
    if (!ModernPrefs.flags) return
    when (val f = MuiFlags.detect(title)) {
        null -> Unit
        MuiFlags.GLOBE -> MuiGlobe(size, modifier)
        else -> MuiFlag(f, size, modifier)
    }
}

// ------------------------------------------------------------------ scrolling without animation

/**
 * Inside this, moving the focus scrolls lists with a jump instead of a glide (used for the
 * Sports page: leagues and games scroll vertically without animation).
 */
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
@Composable
internal fun MuiInstantScroll(content: @Composable () -> Unit) {
    val spec = remember {
        object : BringIntoViewSpec {
            override val scrollAnimationSpec: AnimationSpec<Float> = snap()
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val end = offset + size
                return when {
                    offset >= 0f && end <= containerSize -> 0f
                    offset < 0f && end > containerSize -> 0f
                    kotlin.math.abs(offset) < kotlin.math.abs(end - containerSize) -> offset
                    else -> end - containerSize
                }
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}
