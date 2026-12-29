package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.TextView

/** A text of a few words that gets smaller rather than break inside a word where the longest one is wider than the line. */
@SuppressLint("ViewConstructor", "AppCompatCustomView")
class WholeWords(context: Context, private val sp: Float) : TextView(context) {
    init { setTextSize(TypedValue.COMPLEX_UNIT_SP, sp) }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val room = View.MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
        if (View.MeasureSpec.getMode(widthMeasureSpec) != View.MeasureSpec.UNSPECIFIED && room > 0) {
            val full = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, resources.displayMetrics)
            val was = paint.textSize; paint.textSize = full
            val longest = text.split(' ', '\n').maxOf { paint.measureText(it) }
            paint.textSize = was
            val to = full * fit(longest, room.toFloat())
            if (to != textSize) setTextSize(TypedValue.COMPLEX_UNIT_PX, to)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    companion object {
        /** The share of its size at which a word [longest] wide fits into [room]; never below half. */
        fun fit(longest: Float, room: Float): Float = if (longest <= room) 1f else ((room - 1f) / longest).coerceAtLeast(0.5f)
    }
}
