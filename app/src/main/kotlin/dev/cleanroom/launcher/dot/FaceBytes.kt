package dev.cleanroom.launcher.dot

import java.io.DataInputStream
import java.io.IOException

/** A picture in a saved face: its length is believed only as far as the file reaches, so a damaged one costs no memory. */
object FaceBytes {
    fun read(i: DataInputStream, length: Int, fileLength: Long): ByteArray {
        if (length < 0 || length > fileLength) throw IOException("damaged face")
        return ByteArray(length).also { i.readFully(it) }
    }
}
