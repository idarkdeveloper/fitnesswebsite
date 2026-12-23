package io.github.idarkdeveloper.mizan.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

/**
 * Progress photos (the web app's plus.js, which keeps them in the browser's own database). Only on this phone:
 * [dir] is inside noBackupFilesDir, which Android's cloud backup and device transfer leave out, and nothing about
 * photos is ever in the Store's synced or exported data. Each picture is "<id>.jpg"; "index.json" lists
 * { id, day, at, pose } (pose "front" | "side" | "back"). [capture] is where the camera writes before we re-encode.
 */
class Photos(private val dir: File, private val capture: File) {
    data class Shot(val id: String, val day: String, val at: String, val pose: String)

    /** Goes up on every change, so screens that read [list] redraw. */
    var version by mutableIntStateOf(0); private set

    private val index get() = File(dir, "index.json")
    fun file(shot: Shot) = File(dir, "${shot.id}.jpg")

    /** Oldest first, by day and then the time it was added. */
    fun list(): List<Shot> {
        version
        return read().sortedBy { it.day + it.at }
    }

    private fun read(): List<Shot> = runCatching {
        JSONArray(index.readText()).objects().map { Shot(it.str("id"), it.str("day"), it.str("at"), it.str("pose")) }.filter { it.id.isNotEmpty() && file(it).exists() }
    }.getOrDefault(emptyList())

    private fun write(all: List<Shot>) {
        dir.mkdirs()
        val next = File(dir, "index.tmp")
        next.writeText(JSONArray().also { a -> all.forEach { a.put(obj("id" to it.id, "day" to it.day, "at" to it.at, "pose" to it.pose)) } }.toString())
        next.renameTo(index)
        version++
    }

    @Synchronized fun add(jpeg: ByteArray, pose: String, day: String, at: String): Shot {
        dir.mkdirs()
        val shot = Shot(newId(), day, at, pose)
        file(shot).writeBytes(jpeg)
        write(read() + shot)
        return shot
    }

    /** Move a photo to another day, up to today. False when the day will not do. */
    @Synchronized fun redate(id: String, day: String, today: String): Boolean {
        if (day.isEmpty() || day > today) return false
        write(read().map { if (it.id == id) it.copy(day = day) else it })
        return true
    }

    @Synchronized fun delete(id: String) {
        val all = read()
        all.firstOrNull { it.id == id }?.let { file(it).delete() }
        write(all.filter { it.id != id })
    }

    /** A fresh, empty file for the camera. Anything an earlier, interrupted capture left is removed first. */
    fun captureFile(): File {
        capture.deleteRecursively(); capture.mkdirs()
        return File(capture, "photo.jpg").also { it.createNewFile() }
    }

    fun clearCapture() { capture.deleteRecursively() }

    @Synchronized fun wipe() {
        dir.deleteRecursively(); capture.deleteRecursively()
        version++
    }

    companion object {
        const val MAX_SIDE = 1280

        /**
         * The picture redrawn as a JPEG of at most [MAX_SIDE] pixels on the long side, turned the way the camera held
         * it. Redrawing drops everything the camera wrote into the file (place, device). Null when it is not a picture.
         */
        fun encode(open: () -> InputStream?): ByteArray? = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val long = maxOf(bounds.outWidth, bounds.outHeight)
            if (long <= 0) return null
            var sample = 1
            while (long / (sample * 2) >= MAX_SIDE) sample *= 2
            val source = open()?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
            val turn = runCatching { open()?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) } }.getOrNull() ?: 1
            val m = Matrix()
            val k = minOf(1f, MAX_SIDE.toFloat() / maxOf(source.width, source.height))
            m.postScale(k, k)
            when (turn) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            }
            val out = ByteArrayOutputStream()
            val drawn = Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
            if (!drawn.compress(Bitmap.CompressFormat.JPEG, 82, out)) return null
            out.toByteArray()
        }.getOrNull()
    }
}
