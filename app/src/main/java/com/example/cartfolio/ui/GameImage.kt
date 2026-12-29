package com.example.cartfolio.ui

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import com.example.cartfolio.lookup.GameCatalog
import com.example.cartfolio.lookup.Platforms
import coil.size.Size
import coil.transform.Transformation

/** Whether white picture backgrounds should be removed (set from Settings). */
val LocalCutOut = compositionLocalOf { true }

/** Whether the front of the case starts with a white banner, as PlayStation 5 games do. */
enum class WhiteHeader {
    YES, MAYBE, NO;

    companion object {
        fun of(platform: String?, type: String?): WhiteHeader = when {
            type != null && !type.equals("Game", ignoreCase = true) -> NO
            platform.isNullOrBlank() -> MAYBE
            Platforms.find(platform)?.name == "PlayStation 5" -> YES
            else -> NO
        }
    }
}

/** Wraps an image source so the white background is removed when that's turned on. */
@Composable
fun rememberPictureModel(model: Any?, header: WhiteHeader): Any? {
    val cutOut = LocalCutOut.current
    val context = LocalContext.current
    return remember(model, cutOut, header) {
        // Covers fill their picture, and a white cover must not lose its edges
        if (model == null || !cutOut || (model is String && GameCatalog.isCover(model))) model
        else ImageRequest.Builder(context)
            .data(model)
            .allowHardware(false) // the pixels have to be readable
            .transformations(CutOutBackground(header))
            .build()
    }
}

/**
 * Product pictures usually show the game on plain white. This clears the white that
 * touches the edges and crops to what's left, so the game appears to stand on the shelf.
 * White inside the picture is kept because it isn't connected to the edge.
 * Ordinary photos have no white edge, so they come through unchanged.
 */
class CutOutBackground(private val header: WhiteHeader) : Transformation {
    override val cacheKey: String = "cut-out-v2-$header"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val w = input.width
        val h = input.height
        if (w < 8 || h < 8) return input
        val px = IntArray(w * h)
        input.getPixels(px, 0, w, 0, 0, w, h)
        val box = CutOut.apply(px, w, h, header) ?: return input
        val full = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        return Bitmap.createBitmap(full, box.left, box.top, box.width, box.height)
    }
}

/** The pixel work behind [CutOutBackground], on plain ARGB arrays. */
object CutOut {

    class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    private const val WHITE = 240        // every channel above this counts as background
    private const val SOFT = 215         // edge pixels above this are faded to avoid a white outline
    private const val EDGE_SHARE = 0.6   // share of the border that must be background to do anything

    private fun lightest(c: Int) = minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    private fun isClear(c: Int) = (c ushr 24) < 16
    private fun isBackground(c: Int) = isClear(c) || lightest(c) >= WHITE

    /**
     * Clears the background in [px] and returns the area to keep, or null to leave the picture alone.
     * A white banner across the top of a case looks like background, so it is put back. If a case that
     * must have one ([WhiteHeader.YES]) isn't seen straight on, the picture is left alone instead.
     */
    fun apply(px: IntArray, w: Int, h: Int, header: WhiteHeader = WhiteHeader.NO): Box? {
        val border = ArrayList<Int>(2 * (w + h))
        for (x in 0 until w) { border += x; border += (h - 1) * w + x }
        for (y in 1 until h - 1) { border += y * w; border += y * w + w - 1 }
        if (border.count { isBackground(px[it]) } < border.size * EDGE_SHARE) return null

        // Spread inward from the edges through connected background
        val cleared = BooleanArray(px.size)
        val stack = IntArray(px.size)
        var n = 0
        fun visit(i: Int) {
            if (!cleared[i] && isBackground(px[i])) { cleared[i] = true; stack[n++] = i }
        }
        border.forEach(::visit)
        while (n > 0) {
            val i = stack[--n]
            val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < px.size - w) visit(i + w)
        }

        var left = w; var right = -1; var top = h; var bottom = -1
        for (y in 0 until h) for (x in 0 until w) {
            if (cleared[y * w + x]) continue
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            if (y > bottom) bottom = y
        }
        // Nearly everything was white: more likely a pale picture than a background
        if (right - left < w / 10 || bottom - top < h / 10) return null

        var bannerEnd = -1 // rows above this one, from top, belong to the banner
        if (header != WhiteHeader.NO) {
            val art = artTop(cleared, w, left, right, top, bottom)
            val start = art?.let { bannerTop(px, cleared, w, left, right, top, bottom, it, header) }
            if (start != null) {
                top = start
                bannerEnd = art
            } else if (header == WhiteHeader.YES && !hasOwnBanner(cleared, w, left, right, top, bottom)) {
                return null
            }
        }

        for (y in top..bottom) for (x in left..right) {
            val i = y * w + x
            if (y < bannerEnd) continue
            if (cleared[i]) { px[i] = 0; continue }
            val light = lightest(px[i])
            val touchesClear = (x > 0 && cleared[i - 1]) || (x < w - 1 && cleared[i + 1]) ||
                (y > 0 && cleared[i - w]) || (y < h - 1 && cleared[i + w])
            if (touchesClear && light > SOFT) {
                val alpha = (px[i] ushr 24) * (255 - light) / (255 - SOFT)
                px[i] = (alpha.coerceIn(0, 255) shl 24) or (px[i] and 0xFFFFFF)
            }
        }
        return Box(left, top, right - left + 1, bottom - top + 1)
    }

    private fun kept(cleared: BooleanArray, w: Int, left: Int, right: Int, y: Int) =
        (left..right).count { !cleared[y * w + it] }

    /** The first row of the artwork, when what's left below it is one upright, straight-sided block. */
    private fun artTop(cleared: BooleanArray, w: Int, left: Int, right: Int, top: Int, bottom: Int): Int? {
        val width = right - left + 1
        val solid = (top..bottom).filter { kept(cleared, w, left, right, it) >= width * SOLID }
        val first = solid.firstOrNull() ?: return null
        return first.takeIf { solid.size >= (bottom - first + 1) * SOLID }
    }

    /** Where the banner above [art] starts, or null if there's no sign of one. */
    private fun bannerTop(
        px: IntArray, cleared: BooleanArray, w: Int, left: Int, right: Int, top: Int, bottom: Int, art: Int,
        header: WhiteHeader,
    ): Int? {
        val width = right - left + 1
        if ((bottom - art + 1).toFloat() / width !in ART_SHAPE) return null
        // The logos sit in the middle of the banner, so the space below them is repeated above
        // Only dark pixels count: compressed pictures have pale specks around the artwork
        val logos = (top until art).filter { y ->
            (left..right).any { !cleared[y * w + it] && lightest(px[y * w + it]) < LOGO }
        }
        if (logos.isNotEmpty()) {
            val height = (art - logos.first()) + (art - 1 - logos.last())
            if (height.toFloat() / width in BANNER_SHAPE) return maxOf(0, art - height)
        }
        if (header != WhiteHeader.YES) return null
        // The logos were too faint to find: use the usual shape of the case
        return maxOf(0, bottom + 1 - (width * CASE_SHAPE).toInt()).takeIf { it < art && it <= top }
    }

    /** True when the banner was not mistaken for background: a full-height block is left. */
    private fun hasOwnBanner(cleared: BooleanArray, w: Int, left: Int, right: Int, top: Int, bottom: Int): Boolean {
        val art = artTop(cleared, w, left, right, top, bottom) ?: return false
        return art - top <= (bottom - top) / 50 && (bottom - art + 1).toFloat() / (right - left + 1) > ART_SHAPE.endInclusive
    }

    private const val SOLID = 0.95f
    private const val LOGO = 150
    private const val CASE_SHAPE = 1.25f            // height of a PS5 case front for a width of 1
    private val ART_SHAPE = 0.95f..1.2f             // the same without its banner
    private val BANNER_SHAPE = 0.05f..0.22f
}
