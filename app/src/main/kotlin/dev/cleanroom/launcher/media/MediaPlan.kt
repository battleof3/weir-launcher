package dev.cleanroom.launcher.media

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Task 019 A2 to A4: where everything in the media controls stands, in px. Pure arithmetic. Positions count from the controls'
 * own start edge ([start] from the rows' start edge) and depend on the size step and the layout only, never on the track.
 */
class MediaPlan(
    val start: Int,
    val width: Int,
    val height: Int,
    /** The box a picture fits in. */
    val boxW: Int,
    val boxH: Int,
    /** From the picture's end to the text's start, whatever the picture's shape. */
    val textGap: Int,
    /** Between two touch targets. */
    val gap: Int,
    val playTarget: Int,
    val sideTarget: Int,
    /** The longer side of the drawn symbols. */
    val playSymbol: Float,
    val sideSymbol: Float,
    /** The room for the title and the artist, above the buttons. */
    val textH: Int,
    /** No room for the picture beside the buttons: it stands beside the texts only, wholly above them. */
    val above: Boolean = false,
) {
    /** A target's left edge from the row's left edge; the row keeps its order in both layout directions. */
    val playX get() = sideTarget + gap
    val nextX get() = playX + playTarget + gap
    val rowW get() = nextX + sideTarget

    /** The size a picture of [w] x [h] is shown at: whole and as large as fits; beyond 2:1 or 1:2 it is cropped to that. */
    fun picture(w: Int, h: Int): Pair<Int, Int> {
        val shape = (w.toFloat() / h).coerceIn(0.5f, 2f)
        return if (boxH * shape <= boxW) max(1, (boxH * shape).roundToInt()) to boxH else boxW to max(1, (boxW / shape).roundToInt())
    }

    companion object {
        private const val BOX_W = 96f
        private const val BOX_H = 72f
        /** Task 022 B. */
        const val PLAY = 30f
        const val SIDE = 23f
        const val PLAY_TARGET = 56f
        const val SIDE_TARGET = 48f
        private const val TEXT_GAP = 12f
        private const val MAX_GAP = 16f
        /** A4: 124 dp with the 8 dp to the first favorite. */
        private const val HEIGHT = 116f
        /** Where the width is short, a square picture stays this much larger than the one of 0.6.2. */
        private const val LARGER = 4f

        /** A picture this much larger is worth standing above the buttons. */
        private const val WORTH = 2f

        /** Beside a picture above the buttons the title keeps this many times its own line's height: about six letters. */
        private const val LETTERS = 3.5f

        /** The picture of 0.6.2 at the size [factor] on a screen [screenDp] wide, dp. */
        fun oldPicture(factor: Float, screenDp: Int) = when {
            screenDp < 400 -> min(40f * factor, 48f)
            factor >= 1.3f -> 40f * factor
            else -> 50f * factor
        }

        /**
         * Task 026 A3: the controls keep the sizes they have when they start at [wide], where the favorites' larger icons did. The texts have
         * the width the picture and the buttons leave, so a later start would cut a long title earlier: the controls start at
         * [inset], the icons' edge, only where that is no more than 1 dp later.
         */
        fun near(rowW: Int, inset: Int, wide: Int, earliest: Int, endClear: Int, factor: Float, screenDp: Int, density: Float, titleLine: Int, artistLine: Int): MediaPlan {
            fun at(x: Int) = of(rowW, x, earliest, endClear, factor, screenDp, density, titleLine, artistLine)
            val whole = at(min(inset, wide))
            val late = at(inset)
            return if (late.start - whole.start in 0..density.toInt() && late.above == whole.above && late.boxW == whole.boxW && late.boxH == whole.boxH && late.gap == whole.gap) late else whole
        }

        /**
         * [rowW]: the rows' width; [inset]: from their start edge to the icons; [earliest]: the first px the controls may start at;
         * [endClear]: kept free at the rows' end. [factor]: the size setting (the numbers are for its default). [titleLine],
         * [artistLine]: the height of a line of text.
         */
        fun of(rowW: Int, inset: Int, earliest: Int, endClear: Int, factor: Float, screenDp: Int, density: Float, titleLine: Int, artistLine: Int): MediaPlan {
            val k = factor / dev.cleanroom.launcher.ui.UiScale.forStep(dev.cleanroom.launcher.ui.UiScale.DEFAULT_STEP)
            fun px(dp: Float) = (dp * density).roundToInt()
            val play = px(PLAY_TARGET); val side = px(SIDE_TARGET); val targets = play + 2 * side
            val textGap = px(TEXT_GAP * k); val wide = px(BOX_W * k)
            var start = max(inset, earliest)
            val end = rowW - endClear
            // 1: the gaps shrink; 2: the box gets narrower; 3: the controls start before the icons.
            val rest = end - start - textGap - targets
            val gap = ((rest - wide) / 2).coerceIn(0, px(MAX_GAP))
            var box = min(wide, rest - 2 * gap)
            val least = min(wide, px(oldPicture(factor, screenDp) + LARGER))
            if (box < least) {
                val back = min(least - box, start - earliest).coerceAtLeast(0)
                start -= back; box += back
            }
            // What the targets take doesn't shrink with the size step, so neither does their part of the height.
            val most = px((HEIGHT - PLAY_TARGET) * k)
            val oneLine = titleLine + artistLine
            val textH = if (oneLine + titleLine <= most) oneLine + titleLine else oneLine
            // Where the picture would be smaller than the one of 0.6.2 even so (320 dp with the strip on both edges leaves 8 dp), it no longer
            // shares the width with the buttons: it stands beside the texts, as high as they are, and the buttons have the width below.
            // With very large letters the texts keep some width of their own, as long as the picture stays as large as in 0.6.2.
            // The same where that makes a square picture more than 2 dp larger (task 020 T10).
            val before = px(oldPicture(factor, screenDp))
            val beside = min(box, px(BOX_H * k))
            if (beside < px(BOX_H * k)) {
                val spare = end - max(earliest, 0) - textGap - (titleLine * LETTERS).roundToInt()
                val high = min(min(textH, px(BOX_H * k)), max(before, spare))
                val from = min(max(inset, earliest), end - max(targets, textGap + high + max(high, (titleLine * LETTERS).roundToInt()))).coerceAtLeast(earliest)
                val width = end - from
                val w = min((high * BOX_W / BOX_H).roundToInt(), max(high, width - textGap - (titleLine * LETTERS).roundToInt()))
                if (min(w, high) > if (box < before) box else beside + px(WORTH)) return MediaPlan(from, width, textH + play, w, high, textGap, ((width - targets) / 2).coerceIn(0, px(MAX_GAP)), play, side,
                    PLAY * k * density, SIDE * k * density, textH, above = true)
            }
            return MediaPlan(start, end - start, textH + play, max(box, 1), px(BOX_H * k), textGap, gap, play, side, PLAY * k * density, SIDE * k * density, textH)
        }
    }
}
