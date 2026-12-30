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
    override val cacheKey: String = "cut-out-v3-$header"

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

    /** [corner] is how far in from its corners a case may be rounded. */
    class Box(val left: Int, val top: Int, val width: Int, val height: Int, val corner: Int = 0) {
        fun isCorner(x: Int, y: Int, reach: Int = corner) =
            minOf(x - left, left + width - 1 - x) + minOf(y - top, top + height - 1 - y) < reach
    }

    private const val WHITE = 240        // every channel above this counts as background
    private const val SOFT = 215         // edge pixels above this are faded to avoid a white outline
    private const val EDGE_SHARE = 0.6   // share of the border that must be background to do anything

    private fun lightest(c: Int) = minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    private fun isClear(c: Int) = (c ushr 24) < 16
    private fun isBackground(c: Int) = isClear(c) || lightest(c) >= WHITE

    /**
     * Clears the background in [px] and returns the area to keep, or null to leave the picture alone.
     *
     * The white banner across the top of a PS5 case looks like background too. So when a [header] is
     * possible, the outline of the case is found first and nothing inside it is cleared. If a case that
     * must have a banner isn't seen straight on, only the margins are cropped.
     */
    fun apply(px: IntArray, w: Int, h: Int, header: WhiteHeader = WhiteHeader.NO): Box? {
        if (!hasWhiteEdges(px, w, h, header)) return null
        val cleared = findBackground(px, w, h)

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

        var case: Box? = null
        if (header != WhiteHeader.NO) {
            case = CaseFinder(px, cleared, w, h).find(header)
            if (case != null) {
                left = case.left; right = case.left + case.width - 1
                top = case.top; bottom = case.top + case.height - 1
                keepInside(cleared, w, case)
            } else if (header == WhiteHeader.YES) {
                val margin = (right - left) / 30
                left = maxOf(0, left - margin); right = minOf(w - 1, right + margin)
                top = maxOf(0, top - margin); bottom = minOf(h - 1, bottom + margin)
                return Box(left, top, right - left + 1, bottom - top + 1)
            }
        }

        for (y in top..bottom) for (x in left..right) {
            val i = y * w + x
            if (cleared[i]) { px[i] = 0; continue }
            val light = lightest(px[i])
            val touchesClear = (x > 0 && cleared[i - 1]) || (x < w - 1 && cleared[i + 1]) ||
                (y > 0 && cleared[i - w]) || (y < h - 1 && cleared[i + w])
            // A white banner runs right up to the side of its case, so only the corners are softened there
            val soften = case == null || case.isCorner(x, y, case.corner * 2)
            if (touchesClear && light > SOFT && soften) {
                val alpha = (px[i] ushr 24) * (255 - light) / (255 - SOFT)
                px[i] = (alpha.coerceIn(0, 255) shl 24) or (px[i] and 0xFFFFFF)
            }
        }
        return Box(left, top, right - left + 1, bottom - top + 1)
    }

    private fun hasWhiteEdges(px: IntArray, w: Int, h: Int, header: WhiteHeader): Boolean {
        val topAndBottom = (0 until w).count { isBackground(px[it]) } + (0 until w).count { isBackground(px[(h - 1) * w + it]) }
        val leftSide = (0 until h).count { isBackground(px[it * w]) }
        val rightSide = (0 until h).count { isBackground(px[it * w + w - 1]) }
        if (topAndBottom + leftSide + rightSide >= 2 * (w + h) * EDGE_SHARE) return true
        // A case as tall as its picture, with white only beside it
        return header == WhiteHeader.YES && minOf(leftSide, rightSide) >= h * 0.95
    }

    /** Spreads inward from the edges through connected background. */
    private fun findBackground(px: IntArray, w: Int, h: Int): BooleanArray {
        val cleared = BooleanArray(px.size)
        val stack = IntArray(px.size)
        var n = 0
        fun visit(i: Int) {
            if (!cleared[i] && isBackground(px[i])) { cleared[i] = true; stack[n++] = i }
        }
        for (x in 0 until w) { visit(x); visit((h - 1) * w + x) }
        for (y in 0 until h) { visit(y * w); visit(y * w + w - 1) }
        while (n > 0) {
            val i = stack[--n]
            val x = i % w
            if (x > 0) visit(i - 1)
            if (x < w - 1) visit(i + 1)
            if (i >= w) visit(i - w)
            if (i < px.size - w) visit(i + w)
        }
        return cleared
    }

    /** Puts back everything in [case] except its rounded corners. */
    private fun keepInside(cleared: BooleanArray, w: Int, case: Box) {
        for (y in case.top until case.top + case.height) for (x in case.left until case.left + case.width) {
            if (!case.isCorner(x, y)) cleared[y * w + x] = false
        }
    }

    /** Finds the front of an upright game case in a picture whose background is already known. */
    private class CaseFinder(val px: IntArray, val cleared: BooleanArray, val w: Int, val h: Int) {

        // Shadows and the pale specks of compressed pictures aren't part of the case
        private fun solid(x: Int, y: Int) = (y * w + x).let { !cleared[it] && lightest(px[it]) < 225 }

        fun find(header: WhiteHeader): Box? {
            val rows = IntArray(h)
            val columns = IntArray(w)
            for (y in 0 until h) for (x in 0 until w) if (solid(x, y)) { rows[y]++; columns[x]++ }
            val left = columns.indexOfFirst { it >= columns.max() * 0.6 }
            val right = columns.indexOfLast { it >= columns.max() * 0.6 }
            val top = rows.indexOfFirst { it >= rows.max() * 0.6 }
            val bottom = rows.indexOfLast { it >= rows.max() * 0.6 }
            val width = right - left + 1
            if (width < w / 10 || !isUpright(left, right, top, bottom)) return null

            val shape = (bottom - top + 1).toFloat() / width
            val start = when (shape) {
                in CASE_SHAPES -> top // the rim or a line above the banner was found
                in ART_SHAPES -> bannerTop(left, right, top, bottom, header) ?: return null
                else -> return null
            }
            // Only plastic cases are rounded; a cover without its rim has square corners
            return Box(left, start, width, bottom - start + 1, corner = if (start == top) width / 50 else 0)
        }

        /** True when the sides and the bottom are straight and level. The banner may be open at the sides. */
        private fun isUpright(left: Int, right: Int, top: Int, bottom: Int): Boolean {
            val slack = maxOf(2, (right - left) / 50)
            val body = top + (bottom - top) / 5..bottom
            val sides = body.count { y ->
                (left..left + slack).any { solid(it, y) } && (right - slack..right).any { solid(it, y) }
            }
            val base = (left..right).count { x -> (bottom - slack..bottom).any { solid(x, it) } }
            return sides >= body.count() * STRAIGHT && base >= (right - left + 1) * STRAIGHT
        }

        /** Where the banner above [art] starts, or null if there's no sign of one. */
        private fun bannerTop(left: Int, right: Int, art: Int, bottom: Int, header: WhiteHeader): Int? {
            val width = right - left + 1
            // The logos sit in the middle of the banner, so the space below them is repeated above
            val logos = (maxOf(0, art - width / 4) until art).filter { y ->
                (left..right).any { !cleared[y * w + it] && lightest(px[y * w + it]) < LOGO }
            }
            if (logos.isNotEmpty()) {
                val height = (art - logos.first()) + (art - 1 - logos.last())
                if (height.toFloat() / width in BANNER_SHAPES) return maxOf(0, art - height)
            }
            if (header != WhiteHeader.YES) return null
            // The logos were too faint to find: use the usual shape of the case
            return maxOf(0, bottom + 1 - (width * CASE_SHAPE).toInt()).takeIf { it < art }
        }
    }

    private const val STRAIGHT = 0.85
    private const val LOGO = 150
    private const val CASE_SHAPE = 1.25f            // height of a PS5 case front for a width of 1
    private val CASE_SHAPES = 1.2f..1.42f
    private val ART_SHAPES = 0.95f..1.2f            // the same without its banner
    private val BANNER_SHAPES = 0.05f..0.22f
}
