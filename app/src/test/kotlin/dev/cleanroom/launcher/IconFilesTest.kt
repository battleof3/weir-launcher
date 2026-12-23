package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.IconFiles
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconFilesTest {
    private val png = ByteArray(40) { it.toByte() } + byteArrayOf(0, 0, 0, 0, 0x49, 0x45, 0x4E, 0x44, 0xAE.toByte(), 0x42, 0x60, 0x82.toByte())

    @Test fun aCutOffPictureIsNotComplete() {
        assertTrue(IconFiles.complete(png))
        for (n in 0 until png.size) assertFalse(IconFiles.complete(png.copyOf(n)))
    }
}
