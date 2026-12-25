package dev.cleanroom.launcher.ui

import android.graphics.HardwareRenderer
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Task 011 A1: the platform's render thread connects to the GPU when a process draws for the first time, and the main thread waits for
 * it in the middle of its first frame. Here a tiny picture nobody sees is drawn right at the process start, on a thread of its own, so
 * that this happens while the main thread is still building Home. Android 10 and later; earlier versions start as before.
 */
object RenderWarmUp {
    @Volatile private var close: (() -> Unit)? = null

    fun start() {
        if (Build.VERSION.SDK_INT >= 29) Thread({ try { draw() } catch (e: Throwable) { /* the first frame does it then */ } }, "render-warm-up").start()
    }

    /** Home's first frame is out: what the picture took is given back. */
    fun done() { close?.let { close = null; Thread({ try { it() } catch (e: Throwable) { } }, "render-warm-up").start() } }

    @RequiresApi(29)
    private fun draw() {
        val reader = ImageReader.newInstance(SIZE, SIZE, PixelFormat.RGBA_8888, 2, HardwareBuffer.USAGE_GPU_COLOR_OUTPUT or HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE)
        val node = RenderNode("warm-up").apply { setPosition(0, 0, SIZE, SIZE) }
        node.beginRecording().drawBitmap(android.graphics.Bitmap.createBitmap(SIZE, SIZE, android.graphics.Bitmap.Config.ARGB_8888), 0f, 0f, null)
        node.endRecording()
        val r = HardwareRenderer()
        r.setName("warm-up"); r.setSurface(reader.surface); r.setContentRoot(node)
        r.createRenderRequest().setWaitForPresent(false).syncAndDraw()
        close = { r.destroy(); reader.close() }
    }

    /**
     * Whether the platform has the GPU programs of an earlier run of this app. After an install, an update or cleared data it has none,
     * and some GPUs' drivers (the emulator's) never let it keep any. Each program then takes several milliseconds, so the processor
     * draws the first frame instead (RootLayout.drawFirstAsPicture), which needs a single one.
     */
    fun hasPrograms(c: android.content.Context): Boolean = try {
        c.createDeviceProtectedStorageContext().codeCacheDir.listFiles()?.any { it.name.contains("shaders_cache") && it.length() > 0 } == true
    } catch (e: Exception) { false }

    private const val SIZE = 64
}
