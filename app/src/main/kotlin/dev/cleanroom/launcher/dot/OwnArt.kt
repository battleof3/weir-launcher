package dev.cleanroom.launcher.dot

import androidx.annotation.DrawableRes
import dev.cleanroom.launcher.R

/**
 * Task 027: where the shapes of the launcher's own drawings lie in their boxes, measured beforehand (DEBUG_SETTINGS `own_art` prints this table), so
 * that the button's symbol is there in the first frame. OwnArtTest fails when a drawing changes and its line here doesn't.
 */
object OwnArt {
    private fun s(l: Float, t: Float, r: Float, b: Float) = IconShape(l, t, r, b, 0f, 0f)
    val TABLE: Map<Int, IconShape> = mapOf(
        R.drawable.ic_appcat_general to s(0.1042f, 0.1042f, 0.8958f, 0.8958f),
        R.drawable.ic_dot_agenda to s(0.125f, 0.1042f, 0.875f, 0.875f),
        R.drawable.ic_dot_apps to s(0.1667f, 0.1667f, 0.8333f, 0.8333f),
        R.drawable.ic_dot_camera to s(0.125f, 0.1875f, 0.875f, 0.8333f),
        R.drawable.ic_dot_flashlight to s(0.2917f, 0.0833f, 0.7083f, 0.9167f),
        R.drawable.ic_dot_flip to s(0.125f, 0.125f, 0.875f, 0.875f),
        R.drawable.ic_dot_lock to s(0.2083f, 0.1458f, 0.7917f, 0.8958f),
        R.drawable.ic_dot_quick to s(0.125f, 0.2083f, 0.875f, 0.7917f),
        R.drawable.ic_dot_search to s(0.1667f, 0.1667f, 0.875f, 0.875f),
        R.drawable.ic_dot_shade to s(0.125f, 0.1667f, 0.875f, 0.8333f),
        R.drawable.ic_dot_unset to s(0.125f, 0.125f, 0.875f, 0.875f),
        R.drawable.ic_dot_work to s(0.125f, 0.1875f, 0.875f, 0.8542f),
        R.drawable.ic_role_browser to s(0.125f, 0.125f, 0.875f, 0.875f),
        R.drawable.ic_role_mail to s(0.125f, 0.2083f, 0.875f, 0.7917f),
        R.drawable.ic_role_map to s(0.2083f, 0.125f, 0.7917f, 0.9167f),
        R.drawable.ic_role_message to s(0.125f, 0.1667f, 0.875f, 0.875f),
        R.drawable.ic_role_music to s(0.1667f, 0.125f, 0.8333f, 0.8333f),
        R.drawable.ic_role_phone to s(0.1458f, 0.125f, 0.8125f, 0.8125f),
        R.drawable.ic_role_photo to s(0.125f, 0.1667f, 0.875f, 0.8333f),
        R.drawable.ic_settings to s(0.125f, 0.1458f, 0.875f, 0.7708f),
        R.drawable.ic_sym_bolt to s(0.2083f, 0.105f, 0.7708f, 0.895f),
        R.drawable.ic_sym_diamond to s(0.1667f, 0.125f, 0.8333f, 0.875f),
        R.drawable.ic_sym_dot to s(0.25f, 0.25f, 0.75f, 0.75f),
        R.drawable.ic_sym_drop to s(0.2417f, 0.125f, 0.7583f, 0.8333f),
        R.drawable.ic_sym_heart to s(0.1667f, 0.23f, 0.8333f, 0.8542f),
        R.drawable.ic_sym_moon to s(0.14f, 0.1875f, 0.8125f, 0.86f),
        R.drawable.ic_sym_plus to s(0.1667f, 0.1667f, 0.8333f, 0.8333f),
        R.drawable.ic_sym_ring to s(0.1875f, 0.1875f, 0.8125f, 0.8125f),
        R.drawable.ic_sym_star to s(0.1333f, 0.1342f, 0.8667f, 0.8375f),
        R.drawable.ic_sym_sun to s(0.0833f, 0.0833f, 0.9167f, 0.9167f),
    )
    fun shape(@DrawableRes res: Int): IconShape? = TABLE[res]
}
