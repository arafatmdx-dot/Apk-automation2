package com.ckleaner.app.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max

object Photos {

    private data class P(val file: File, val size: Long, val date: Long)

    /** Groups of visually similar photos (burst shots, near-duplicates). Best (largest) first. */
    suspend fun similar(ctx: Context, onProgress: (String) -> Unit): List<List<FEntry>> =
        withContext(Dispatchers.IO) {
            val photos = mutableListOf<P>()
            val proj = arrayOf(
                MediaStore.Images.Media.DATA, MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_TAKEN, MediaStore.Images.Media.DATE_MODIFIED
            )
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, proj, null, null,
                MediaStore.Images.Media.DATE_MODIFIED + " DESC"
            )?.use { c ->
                while (c.moveToNext() && photos.size < 5000) {
                    val path = c.getString(0) ?: continue
                    val date = c.getLong(2).takeIf { it > 0 } ?: (c.getLong(3) * 1000)
                    photos += P(File(path), c.getLong(1), date)
                }
            }
            photos.sortBy { it.date }
            val n = photos.size
            val hashes = LongArray(n)
            val ok = BooleanArray(n)
            for (i in 0 until n) {
                if (i % 25 == 0) onProgress("ছবি বিশ্লেষণ ${i + 1}/$n")
                val h = dHash(photos[i].file)
                if (h != null) { hashes[i] = h; ok[i] = true }
            }
            val parent = IntArray(n) { it }
            fun find(x: Int): Int { var a = x; while (parent[a] != a) { parent[a] = parent[parent[a]]; a = parent[a] }; return a }
            for (i in 0 until n) {
                if (!ok[i]) continue
                for (j in i + 1 until minOf(n, i + 40)) {
                    if (!ok[j]) continue
                    if (abs(photos[j].date - photos[i].date) > 3_600_000L) break
                    if (java.lang.Long.bitCount(hashes[i] xor hashes[j]) <= 8) parent[find(j)] = find(i)
                }
            }
            (0 until n).filter { ok[it] }.groupBy { find(it) }.values
                .filter { it.size >= 2 }
                .map { g -> g.map { FEntry(photos[it].file, photos[it].size) }.sortedByDescending { it.size } }
                .sortedByDescending { g -> g.drop(1).sumOf { it.size } }
        }

    private fun lum(c: Int) = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000

    private fun dHash(f: File): Long? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) null else {
            var s = 1
            while (o.outWidth / (s * 2) >= 64 && o.outHeight / (s * 2) >= 64) s *= 2
            val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
            if (bmp == null) null else {
                val small = Bitmap.createScaledBitmap(bmp, 9, 8, true)
                if (small !== bmp) bmp.recycle()
                var h = 0L
                var bit = 0
                for (y in 0 until 8) for (x in 0 until 8) {
                    if (lum(small.getPixel(x, y)) > lum(small.getPixel(x + 1, y))) h = h or (1L shl bit)
                    bit++
                }
                small.recycle()
                h
            }
        }
    } catch (e: Throwable) { null }

    /** Large JPEG photos worth compressing. */
    suspend fun optimizable(ctx: Context, minBytes: Long = 1_500_000L, onProgress: (String) -> Unit): List<FEntry> =
        withContext(Dispatchers.IO) {
            onProgress("বড় ছবি খোঁজা হচ্ছে…")
            val out = mutableListOf<FEntry>()
            ctx.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Images.Media.DATA, MediaStore.Images.Media.SIZE),
                "${MediaStore.Images.Media.MIME_TYPE}=? AND ${MediaStore.Images.Media.SIZE}>=?",
                arrayOf("image/jpeg", minBytes.toString()),
                MediaStore.Images.Media.SIZE + " DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val f = File(c.getString(0) ?: continue)
                    if (f.exists()) out += FEntry(f, f.length())
                }
            }
            out
        }

    /** Re-encodes photos (max side 2560px, JPEG 82%). Keeps date & GPS. Returns bytes saved. */
    suspend fun optimize(ctx: Context, files: List<File>, onProgress: (String) -> Unit): Long =
        withContext(Dispatchers.IO) {
            var saved = 0L
            val done = mutableListOf<String>()
            files.forEachIndexed { i, f ->
                onProgress("অপ্টিমাইজ ${i + 1}/${files.size}")
                try {
                    val before = f.length()
                    val exif = ExifInterface(f.path)
                    val orient = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    val dtOrig = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    val dt = exif.getAttribute(ExifInterface.TAG_DATETIME)
                    val make = exif.getAttribute(ExifInterface.TAG_MAKE)
                    val model = exif.getAttribute(ExifInterface.TAG_MODEL)
                    val latLong = exif.latLong

                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.path, o)
                    val maxSide = 2560
                    var s = 1
                    while (max(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
                    var bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
                        ?: return@forEachIndexed
                    val m = Matrix()
                    val big = max(bmp.width, bmp.height)
                    if (big > maxSide) { val k = maxSide.toFloat() / big; m.postScale(k, k) }
                    when (orient) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
                        ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
                        ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
                        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
                    }
                    if (!m.isIdentity) {
                        val t = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                        if (t !== bmp) bmp.recycle()
                        bmp = t
                    }
                    val tmp = File(f.parentFile, ".ck_${f.name}.tmp")
                    FileOutputStream(tmp).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                    bmp.recycle()
                    if (tmp.length() in 1 until (before * 0.9).toLong()) {
                        val ne = ExifInterface(tmp.path)
                        dtOrig?.let { ne.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, it) }
                        dt?.let { ne.setAttribute(ExifInterface.TAG_DATETIME, it) }
                        make?.let { ne.setAttribute(ExifInterface.TAG_MAKE, it) }
                        model?.let { ne.setAttribute(ExifInterface.TAG_MODEL, it) }
                        latLong?.let { ne.setLatLong(it[0], it[1]) }
                        ne.saveAttributes()
                        val lm = f.lastModified()
                        val newSize = tmp.length()
                        if (tmp.renameTo(f)) {
                            f.setLastModified(lm)
                            saved += before - newSize
                            done += f.path
                        } else tmp.delete()
                    } else tmp.delete()
                } catch (e: Throwable) { /* skip this photo */ }
            }
            rescanMedia(ctx, done)
            saved
        }
}
