package dev.cleanroom.launcher.companion

import android.graphics.Path
import dev.cleanroom.launcher.theme.CompanionInk

/** Task 018 E2: the cat's poses in a frame of 32 units, outline 1.6. Original line art of this project. */
internal object CatArt {
    private const val W = 1.6f

    fun draw(pen: Pen, i: CompanionInk, pose: CatPose, step: Int) {
        val d = Draw(pen, i)
        when (pose) {
            CatPose.SIT -> d.sitting(Eyes.LINES, 0f, step)
            CatPose.STARTLED -> d.sitting(Eyes.ROUND, -2f, step, tailUp = true)
            CatPose.YAWN -> d.sitting(Eyes.SHUT, 0f, step, mouth = true)
            CatPose.SCRATCH_SELF -> d.scratchSelf(step)
            CatPose.SIDE -> d.side(step)
            CatPose.TOWARD -> d.toward(step)
            CatPose.AWAY -> d.away(step)
            CatPose.SLEEP -> d.sleep(step)
            CatPose.SCRATCH_EDGE -> d.scratchEdge(step)
        }
    }

    private enum class Eyes { LINES, ROUND, SHUT, WINK, NONE }

    private class Draw(val pen: Pen, val i: CompanionInk) {
        private fun body(p: Path) = pen.shape(p, i.main, i.line, W)

        /** A limb or tail: a thick stroke in the line color with the fill inside it. */
        private fun limb(p: Path, width: Float) {
            pen.line(p, i.line, width + W)
            pen.innerLine(p, i.main, width - W * 0.6f)
        }

        /** Head with its two ears, the chin at cy + 6. */
        private fun head(cx: Float, cy: Float, eyes: Eyes) {
            body(poly(cx - 7f, cy - 1f, cx - 6.2f, cy - 9f, cx - 1.5f, cy - 5f))
            body(poly(cx + 7f, cy - 1f, cx + 6.2f, cy - 9f, cx + 1.5f, cy - 5f))
            body(oval(cx, cy, 15f, 12.5f))
            for (side in intArrayOf(-1, 1)) {
                val x = cx + side * 3f
                when {
                    eyes == Eyes.LINES || eyes == Eyes.WINK && side < 0 -> pen.innerLine(seg(x, cy - 1.6f, x, cy + 0.6f), i.detail, 1.6f)
                    eyes == Eyes.ROUND -> pen.inner(circle(x, cy - 0.5f, 1.9f), i.detail)
                    eyes == Eyes.SHUT || eyes == Eyes.WINK -> pen.innerLine(seg(x - 1.4f, cy, x + 1.4f, cy), i.detail, 1.2f)
                }
            }
        }

        private fun bell(lift: Float) = Path().apply {
            moveTo(12.5f, 15f + lift)
            cubicTo(11f, 21f + lift, 7.5f, 24f + lift, 8f, 27f + lift)
            quadTo(8.5f, 29.5f + lift, 11.5f, 29.5f + lift)
            lineTo(20.5f, 29.5f + lift)
            quadTo(23.5f, 29.5f + lift, 24f, 27f + lift)
            cubicTo(24.5f, 24f + lift, 21f, 21f + lift, 19.5f, 15f + lift)
            close()
        }

        fun sitting(eyes: Eyes, lift: Float, step: Int, tailUp: Boolean = false, mouth: Boolean = false) {
            if (tailUp) limb(Path().apply { moveTo(22f, 26f); quadTo(27.5f, 22f, 26.5f, 5f) }, 3f)
            else limb(Path().apply { moveTo(21f, 28f); cubicTo(30f, 30f, 31f, 23f, 27f, 21f) }, 3f)
            body(bell(lift))
            // The front paws.
            pen.innerLine(seg(14f, 25f + lift, 14f, 29f + lift), i.line, 1f)
            pen.innerLine(seg(18f, 25f + lift, 18f, 29f + lift), i.line, 1f)
            head(16f, 11f + lift, eyes)
            if (mouth) pen.inner(circle(16f, 14.2f + lift, 1.9f), i.detail)
        }

        fun scratchSelf(step: Int) {
            limb(Path().apply { moveTo(11f, 28f); cubicTo(2f, 30f, 1f, 24f, 4f, 21.5f) }, 3f)
            body(bell(0f))
            pen.innerLine(seg(13.5f, 24f, 13.5f, 29f), i.line, 1f)
            head(15f, 11f, Eyes.WINK)
            // One hind leg comes up to the neck.
            val y = if (step == 0) 14.5f else 17.5f
            val x = if (step == 0) 22f else 23.5f
            limb(Path().apply { moveTo(20f, 27f); quadTo(29f, 24f, x, y) }, 3.4f)
        }

        /** From the side, facing right. */
        fun side(step: Int) {
            limb(Path().apply { moveTo(7f, 19f); cubicTo(1f, 18f, 2f, 12f, 4.5f, 8f) }, 2.8f)
            if (step == 0) { // stretched out
                limb(seg(10f, 22f, 5f, 27.5f), 2.6f); limb(seg(13f, 23f, 11f, 28f), 2.6f)
                limb(seg(19f, 23f, 21.5f, 28f), 2.6f); limb(seg(22f, 22f, 27.5f, 26.5f), 2.6f)
            } else { // gathered under the body
                limb(seg(10f, 22f, 13.5f, 27.5f), 2.6f); limb(seg(13f, 23f, 16f, 26.5f), 2.6f)
                limb(seg(21f, 23f, 18.5f, 27.5f), 2.6f); limb(seg(22f, 22f, 22f, 28f), 2.6f)
            }
            body(oval(15f, 20f, 20f, 10f))
            body(poly(19.5f, 14f, 20f, 6.5f, 24.5f, 10.5f))
            body(poly(30.5f, 14f, 30f, 6.5f, 25.5f, 10.5f))
            body(oval(25f, 15f, 12f, 10.5f))
            pen.innerLine(seg(27.5f, 13.5f, 27.5f, 15.5f), i.detail, 1.6f)
        }

        fun toward(step: Int) {
            val up = if (step == 0) 0f else -1.5f
            body(oval(16f, 21f + up, 14f, 12f))
            body(oval(11.5f, 27.5f + if (step == 0) 0f else -1.5f, 5.5f, 4.5f))
            body(oval(20.5f, 27.5f + if (step == 0) -1.5f else 0f, 5.5f, 4.5f))
            head(16f, 13f + up, Eyes.LINES)
        }

        fun away(step: Int) {
            val up = if (step == 0) 0f else -1.5f
            body(oval(11.5f, 27.5f + if (step == 0) 0f else -1.5f, 5f, 4.5f))
            body(oval(20.5f, 27.5f + if (step == 0) -1.5f else 0f, 5f, 4.5f))
            head(16f, 11.5f + up, Eyes.NONE)
            body(oval(16f, 21.5f + up, 14f, 12f))
            val s = if (step == 0) 1f else -1f
            limb(Path().apply { moveTo(16f, 24f + up); cubicTo(16f, 18f + up, 16f + 8f * s, 20f + up, 16f + 7f * s, 12f + up) }, 3f)
        }

        /** Curled low, the head resting at the left end. */
        fun sleep(step: Int) {
            val rise = if (step == 0) 0f else 1f
            body(oval(18f, 23f - rise / 2f, 23f, 12f + rise))
            body(poly(3.5f, 22f, 4f, 15.5f, 8.5f, 19f))
            body(poly(15f, 21f, 14.5f, 15f, 10f, 18.5f))
            body(oval(9.5f, 23.5f, 13f, 11f))
            pen.innerLine(seg(5.5f, 23.5f, 8f, 23.5f), i.detail, 1.2f)
            pen.innerLine(seg(11f, 23.5f, 13.5f, 23.5f), i.detail, 1.2f)
            limb(Path().apply { moveTo(28f, 25f); cubicTo(28f, 29.5f, 22f, 28.5f, 15f, 28.5f) }, 2.8f)
        }

        /** From behind, standing against the edge above it. */
        fun scratchEdge(step: Int) {
            val l = if (step == 0) 3.5f else 7f
            val r = if (step == 0) 7f else 3.5f
            limb(Path().apply { moveTo(16f, 27f); cubicTo(22f, 32f, 28f, 29f, 26f, 23f) }, 2.8f)
            limb(seg(12f, 20f, 7.5f, l), 3.2f)
            limb(seg(20f, 20f, 24.5f, r), 3.2f)
            body(oval(12.5f, 28f, 5f, 4f))
            body(oval(19.5f, 28f, 5f, 4f))
            body(oval(16f, 21.5f, 11f, 14f))
            head(16f, 12f, Eyes.NONE)
        }
    }
}
