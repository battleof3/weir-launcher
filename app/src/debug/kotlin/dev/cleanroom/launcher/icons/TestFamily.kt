package dev.cleanroom.launcher.icons

import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.icons.Families.KEY_BLACK
import dev.cleanroom.launcher.icons.Families.KEY_DAYNIGHT
import dev.cleanroom.launcher.icons.Families.KEY_NORMAL
import dev.cleanroom.launcher.icons.Families.KEY_YOU

/** Debug builds only: the test packs of task 010 F1 (testpacks module), one family, same keys as Arcticons. */
object TestFamily {
    val VARIANTS = listOf(
        Variant(KEY_NORMAL, "dev.cleanroom.testpack.light", R.string.icons_test_light, R.string.icons_var_normal_desc, 26, Tone.LIGHT),
        Variant(KEY_BLACK, "dev.cleanroom.testpack.dark", R.string.icons_test_dark, R.string.icons_var_black_desc, 26, Tone.DARK),
        Variant(KEY_YOU, "dev.cleanroom.testpack.you", R.string.icons_test_you, R.string.icons_var_you_desc, 26, Tone.MULTI),
        Variant(KEY_DAYNIGHT, "dev.cleanroom.testpack.daynight", R.string.icons_test_daynight, R.string.icons_var_daynight_desc, 29, Tone.FOLLOWS_NIGHT),
    )
}
