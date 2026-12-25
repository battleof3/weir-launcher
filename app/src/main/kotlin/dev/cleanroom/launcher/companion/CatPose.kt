package dev.cleanroom.launcher.companion

/** E2's poses. [pictures]: how many alternate. Sideways poses are drawn facing right. */
enum class CatPose(val pictures: Int) {
    SIT(1), STARTLED(1), SIDE(2), TOWARD(2), AWAY(2), YAWN(1), SLEEP(2), SCRATCH_SELF(2), SCRATCH_EDGE(2)
}
