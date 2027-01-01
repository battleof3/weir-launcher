package dev.cleanroom.launcher.preview

import dev.cleanroom.launcher.HomeActivity

/** Task 025 F4: the launcher's Home as a picture behind its settings. It lives inside their window ([HomeBehind]) and is never started by anyone else. */
class PreviewHome : HomeActivity() {
    override val inert get() = true
}
