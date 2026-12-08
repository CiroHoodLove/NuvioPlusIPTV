package com.nuvio.tv.livetv.mui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AColor
import android.util.LruCache
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.nuvio.tv.livetv.sports.SportsLogoResolver
import com.nuvio.tv.livetv.sports.TeamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/*
 * Two masks made from a crest's own pixels (v8.5), each worked out once on a small 128 x 128 copy, off the main thread, two
 * at a time, and kept on disk:
 *   - the OUTLINE for the Split Ghost card: only the lines of the crest (its edge and the contrast inside it), no solid fill,
 *     so a solid shield still shows its lion, star and border;
 *   - the SHADOW under a crest: the crest's own alpha, blurred, drawn a little lower and tinted black.
 * The working copy is always decoded with allowHardware(false): a hardware bitmap cannot be read pixel by pixel.
 */
internal object CrestMasks {
    class Outline(val bitmap: Bitmap, /** True when the crest has no clean inner lines: only its outer contour, at a low opacity. */ val contourOnly: Boolean)

    private const val N = 128
    private val workers = Semaphore(2)
    private val outlines = LruCache<String, Outline>(40)
    private val shadows = LruCache<String, Bitmap>(80)

    private fun hash(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)

    /** The crest as a readable 128 x 128 ARGB bitmap (never a hardware bitmap), or null. */
    private suspend fun working(ctx: Context, url: String): Bitmap? {
        val req = ImageRequest.Builder(ctx).data(url).size(Size(N, N)).allowHardware(false).build()
        val img = (SingletonImageLoader.get(ctx).execute(req) as? SuccessResult)?.image ?: return null
        val bmp = img.toBitmap(N, N)
        return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
    }

    // ------------------------------------------------------------------ outline

    suspend fun outline(ctx: Context, url: String): Outline? {
        val key = hash(url)
        outlines.get(key)?.let { return it }
        return workers.withPermit {
            outlines.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.Default) {
                val dir = ctx.cacheDir
                val plain = File(dir, "ghost_outline_$key.png")
                val contour = File(dir, "ghost_outline_${key}_f.png")
                val cached = when { plain.exists() -> plain to false; contour.exists() -> contour to true; else -> null }
                cached?.let { (f, flag) -> android.graphics.BitmapFactory.decodeFile(f.path)?.let { Outline(it, flag).also { o -> outlines.put(key, o) } } }
                    ?: make(ctx, url, plain, contour)?.also { outlines.put(key, it) }
            }
        }
    }

    private suspend fun make(ctx: Context, url: String, plain: File, contour: File): Outline? {
        val src = working(ctx, url) ?: return null
        val px = IntArray(N * N)
        src.getPixels(px, 0, N, 0, 0, N, N)
        val a = FloatArray(N * N) { (px[it] ushr 24 and 0xFF) / 255f }
        val l = FloatArray(N * N) { i ->
            val c = px[i]
            // Luminance counted where the crest is: a see-through pixel has no contrast of its own.
            (0.299f * (c shr 16 and 0xFF) + 0.587f * (c shr 8 and 0xFF) + 0.114f * (c and 0xFF)) / 255f * a[i]
        }
        // A 3 x 3 Sobel on the alpha (the crest's edge) and on the luminance (the lines inside it).
        val edge = FloatArray(N * N)
        var opaque = 0
        for (i in a.indices) if (a[i] > 0.5f) opaque++
        for (y in 1 until N - 1) for (x in 1 until N - 1) {
            fun sobel(p: FloatArray): Float {
                val i = y * N + x
                val gx = -p[i - N - 1] - 2 * p[i - 1] - p[i + N - 1] + p[i - N + 1] + 2 * p[i + 1] + p[i + N + 1]
                val gy = -p[i - N - 1] - 2 * p[i - N] - p[i - N + 1] + p[i + N - 1] + 2 * p[i + N] + p[i + N + 1]
                return kotlin.math.sqrt(gx * gx + gy * gy) / 4f
            }
            edge[y * N + x] = maxOf(sobel(a), sobel(l) * 0.9f)
        }
        // Thin crisp lines only: strength is kept above a threshold and stretched, nothing is filled.
        val out = IntArray(N * N)
        var lines = 0
        for (i in edge.indices) {
            val e = edge[i]
            if (e > 0.12f) {
                lines++
                out[i] = AColor.argb(((e * 2.2f).coerceIn(0.35f, 1f) * 255).toInt(), 255, 255, 255)
            }
        }
        val ratio = if (opaque > 0) lines.toFloat() / opaque else 0f
        // No clean inner lines (a flat disc, or a photo-like badge full of noise): the outer contour alone.
        val noisy = ratio > 0.45f || ratio < 0.03f
        val bmp = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        if (!noisy) {
            bmp.setPixels(out, 0, N, 0, 0, N, N)
        } else {
            val ring = IntArray(N * N)
            for (y in 1 until N - 1) for (x in 1 until N - 1) {
                val i = y * N + x
                var mx = 0f; var mn = 1f
                for (dy in -1..1) for (dx in -1..1) { val v = a[i + dy * N + dx]; if (v > mx) mx = v; if (v < mn) mn = v }
                // dilated alpha minus eroded alpha
                val d = mx - mn
                if (d > 0.2f) ring[i] = AColor.argb((d.coerceIn(0f, 1f) * 255).toInt(), 255, 255, 255)
            }
            bmp.setPixels(ring, 0, N, 0, 0, N, N)
        }
        runCatching { (if (noisy) contour else plain).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return Outline(bmp, noisy)
    }

    // ------------------------------------------------------------------ silhouette

    private val silhouettes = LruCache<String, Outline>(40)

    /**
     * A team's monochrome footylogos crest (white, solid): the ghost's shape, recognisable as the crest itself
     * instead of just its outline. Null when the team has no footylogos slug or no white version, and the caller
     * falls back to [outline].
     */
    suspend fun silhouette(ctx: Context, team: TeamInfo): Outline? {
        val slug = SportsLogoResolver.footySlug(ctx, team) ?: return null
        val url = "https://assets.footylogos.com/logos/$slug-white-logo-footylogos.svg"
        val key = hash(url)
        silhouettes.get(key)?.let { return it }
        return workers.withPermit {
            silhouettes.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.Default) {
                val f = File(ctx.cacheDir, "ghost_silhouette_$key.png")
                val disk = if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path) else null
                val bmp = disk ?: working(ctx, url)?.also { runCatching { f.outputStream().use { o -> it.compress(Bitmap.CompressFormat.PNG, 100, o) } } }
                bmp?.let { Outline(it, false).also { o -> silhouettes.put(key, o) } }
            }
        }
    }

    // ------------------------------------------------------------------ shadow

    /** The crest's alpha, blurred: an ALPHA_8 128 x 128 bitmap to be tinted and drawn under the crest. */
    suspend fun shadow(ctx: Context, url: String): Bitmap? {
        val key = hash(url)
        shadows.get(key)?.let { return it }
        return workers.withPermit {
            shadows.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.Default) {
                val f = File(ctx.cacheDir, "crest_shadow_$key.png")
                val disk = if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path) else null
                val bmp = (disk ?: makeShadow(working(ctx, url), f))?.let { toAlpha8(it) }
                bmp?.also { shadows.put(key, it) }
            }
        }
    }

    private fun toAlpha8(b: Bitmap): Bitmap {
        if (b.config == Bitmap.Config.ALPHA_8) return b
        val out = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ALPHA_8)
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        // ALPHA_8 keeps only alpha: copy it over by drawing the alpha into a canvas-free pass.
        val bytes = java.nio.ByteBuffer.allocate(px.size)
        for (c in px) bytes.put((c ushr 24).toByte())
        bytes.rewind()
        out.copyPixelsFromBuffer(bytes)
        return out
    }

    /** A league mark file's alpha, blurred: the same shadow as [shadow], but built from a local PNG file, not a URL. */
    suspend fun shadowForFile(ctx: Context, file: File): Bitmap? {
        val key = hash(file.absolutePath)
        shadows.get(key)?.let { return it }
        return workers.withPermit {
            shadows.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.Default) {
                val f = File(ctx.cacheDir, "mark_shadow_$key.png")
                val disk = if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.path) else null
                val bmp = (disk ?: makeShadow(decode128(file), f))?.let { toAlpha8(it) }
                bmp?.also { shadows.put(key, it) }
            }
        }
    }

    /** A mark PNG decoded to a readable 128 x 128 ARGB bitmap, or null. */
    private fun decode128(file: File): Bitmap? {
        val decoded = android.graphics.BitmapFactory.decodeFile(file.path) ?: return null
        val argb = if (decoded.config == Bitmap.Config.ARGB_8888) decoded else decoded.copy(Bitmap.Config.ARGB_8888, false)
        return if (argb.width == N && argb.height == N) argb else Bitmap.createScaledBitmap(argb, N, N, true)
    }

    private suspend fun makeShadow(src: Bitmap?, file: File): Bitmap? {
        val s = src ?: return null
        val px = IntArray(N * N)
        s.getPixels(px, 0, N, 0, 0, N, N)
        var a = FloatArray(N * N) { (px[it] ushr 24 and 0xFF) / 255f }
        // Three box blurs of radius 3 make a soft, round falloff that follows the crest's own shape.
        repeat(3) { a = boxBlur(a, 3) }
        val out = IntArray(N * N) { AColor.argb((a[it].coerceIn(0f, 1f) * 255).toInt(), 0, 0, 0) }
        val bmp = Bitmap.createBitmap(N, N, Bitmap.Config.ARGB_8888)
        bmp.setPixels(out, 0, N, 0, 0, N, N)
        runCatching { file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return bmp
    }

    private fun boxBlur(src: FloatArray, r: Int): FloatArray {
        val tmp = FloatArray(N * N); val dst = FloatArray(N * N)
        val k = 2 * r + 1
        for (y in 0 until N) for (x in 0 until N) {
            var s = 0f
            for (dx in -r..r) s += src[y * N + (x + dx).coerceIn(0, N - 1)]
            tmp[y * N + x] = s / k
        }
        for (y in 0 until N) for (x in 0 until N) {
            var s = 0f
            for (dy in -r..r) s += tmp[(y + dy).coerceIn(0, N - 1) * N + x]
            dst[y * N + x] = s / k
        }
        return dst
    }
}
