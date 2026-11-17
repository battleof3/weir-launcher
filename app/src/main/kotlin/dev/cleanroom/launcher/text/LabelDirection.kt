package dev.cleanroom.launcher.text

import android.view.View

/**
 * Text direction for an app label or other user text shown in a TextView (QA r9 visual 4).
 *
 * The locale direction forced "#Tags" into a right-to-left paragraph in Hebrew, where the leading "#" is drawn at the far end
 * ("Tags#"). User text follows its own first strong letter instead (Latin: left-to-right, Hebrew: right-to-left), and a label
 * with no strong letter at all (emoji, digits) follows the layout, like the app list's rows do.
 */
object LabelDirection {
    fun textDirection(rtlLayout: Boolean): Int =
        if (rtlLayout) View.TEXT_DIRECTION_FIRST_STRONG_RTL else View.TEXT_DIRECTION_FIRST_STRONG_LTR
}
