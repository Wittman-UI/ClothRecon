package com.wit.clothrecon

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.core.graphics.scale
import androidx.core.content.edit

// ============================================================
// Data types
// ============================================================

/** The three frame shapes. Every photo is forced into exactly one of them. */
enum class FrameMode(val ratio: Float) {
    Portrait(9f / 16f),
    Square(1f),
    Landscape(16f / 9f);

    companion object {
        /** Closest frame to a width/height ratio, compared on a log scale. */
        fun closestTo(width: Int, height: Int): FrameMode {
            if (width <= 0 || height <= 0) return Square
            val r = width.toFloat() / height.toFloat()
            return entries.minBy { abs(ln(r / it.ratio)) }
        }
    }
}

/** The image that is shown and analyzed. For videos, this is the chosen frame. */
@Immutable
data class PickedPhoto(
    val uri: Uri,
    val width: Int,
    val height: Int,
    val mode: FrameMode
)

/** A picked video, stored in the cache. */
@Immutable
data class PickedVideo(val uri: Uri, val durationMs: Long)

// ============================================================
// ViewModel
// ============================================================

class PhotoViewModel(app: Application) : AndroidViewModel(app) {

    // ---------- State the UI reads ----------

    /** The current image (a photo, or the chosen frame of a video). */
    var photo by mutableStateOf<PickedPhoto?>(null)
        private set

    /** Text in the link box. */
    var link by mutableStateOf("")
        private set

    /** The current video, if any. */
    var video by mutableStateOf<PickedVideo?>(null)
        private set

    /** Slider position, 0f..1f, always snapped to a thumbnail step. */
    var scrubFraction by mutableFloatStateOf(0f)
        private set

    /** Small preview shown in the bubble while the slider is held. */
    var scrubPreview by mutableStateOf<Bitmap?>(null)
        private set

    // ---------- Storage ----------

    private val prefs = app.getSharedPreferences("upload_cache", Context.MODE_PRIVATE)
    private val resolver get() = getApplication<Application>().contentResolver
    private val cacheDir get() = File(getApplication<Application>().cacheDir, "uploads")

    // ---------- Thumbnail settings and state ----------

    private val stepMs = 500L        // two thumbnails per second
    private val windowHalf = 60      // thumbnails kept ready on each side of the toggle
    private val thumbSize = 360f     // longest side of a thumbnail, in px

    private var scrubbing = false
    private var shownIndex = -1      // which thumbnail the bubble shows right now
    private var thumbsJob: Job? = null
    private var frameJob: Job? = null
    private val thumbCenter = MutableStateFlow(0)
    private val failedThumbs = HashSet<Int>()

    // Capped at 40 MB. Thumbnails far from the toggle are dropped and rebuilt when needed.
    private val thumbCache = object : LruCache<Int, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    // ---------- Restore after the app was killed ----------

    init {
        link = prefs.getString("link", "") ?: ""

        val photoName = prefs.getString("photo_file", null)
        if (photoName != null) {
            val file = File(cacheDir, photoName)
            if (file.exists()) {
                viewModelScope.launch {
                    val uri = Uri.fromFile(file)
                    val (w, h) = withContext(Dispatchers.IO) { readSize(uri) }
                    // A link arrived while this was loading (for example from a share): don't bring the photo back
                    if (link.isNotBlank() || !file.exists()) return@launch
                    photo = PickedPhoto(uri, w, h, FrameMode.closestTo(w, h))
                }
            } else {
                prefs.edit { remove("photo_file") }
            }
        }

        val videoName = prefs.getString("video_file", null)
        if (videoName != null) {
            val file = File(cacheDir, videoName)
            if (file.exists()) {
                viewModelScope.launch {
                    val duration = withContext(Dispatchers.IO) { readDuration(file) }
                    // Same check: a link came in meanwhile, or the file was already deleted
                    if (link.isNotBlank() || !file.exists()) return@launch
                    val restored = PickedVideo(Uri.fromFile(file), duration)
                    video = restored
                    scrubFraction = prefs.getFloat("video_fraction", 0f)
                    buildThumbnails(restored)
                }
            } else {
                prefs.edit { remove("video_file").remove("video_fraction") }
            }
        }
    }

    // ============================================================
    // Picking
    // ============================================================

    /** Called by the picker. Videos get the frame slider, everything else is a photo. */
    fun onMediaPicked(uri: Uri) {
        val type = resolver.getType(uri) ?: ""
        if (type.startsWith("video/")) onVideoPicked(uri) else onPhotoPicked(uri)
    }

    fun onPhotoPicked(uri: Uri) {
        viewModelScope.launch {
            // Copies into the cache and deletes everything cached before
            val file = withContext(Dispatchers.IO) { copyToCache(uri, "photo_") } ?: return@launch
            val cachedUri = Uri.fromFile(file)
            val (w, h) = withContext(Dispatchers.IO) { readSize(cachedUri) }

            forgetVideo()
            updateLink("")
            photo = PickedPhoto(cachedUri, w, h, FrameMode.closestTo(w, h))
            prefs.edit { putString("photo_file", file.name) }
        }
    }

    private fun onVideoPicked(uri: Uri) {
        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { copyToCache(uri, "video_") } ?: return@launch
            val duration = withContext(Dispatchers.IO) { readDuration(file) }
            val picked = PickedVideo(Uri.fromFile(file), duration)
            val first = withContext(Dispatchers.IO) { fullFrame(picked, 0) }
            if (first == null) {
                file.delete()
                return@launch
            }

            forgetVideo()
            updateLink("")
            video = picked
            scrubFraction = 0f
            prefs.edit {
                putString("video_file", file.name)
                    .putFloat("video_fraction", 0f)
            }

            setFrame(first)
            buildThumbnails(picked) // in the background, after the upload
        }
    }

    // ============================================================
    // Link
    // ============================================================

    fun onLinkChanged(value: String) {
        updateLink(value)
        // A link and a photo/video are separate modes, so a link removes the media
        if (value.isNotBlank()) {
            forgetVideo()
            photo = null
            deleteCachedFiles()
            prefs.edit {remove("photo_file") }
        }
    }
    /** Removes the current photo or video, including its cached files. */
    fun clearMedia() {
        forgetVideo()
        photo = null
        deleteCachedFiles()
        prefs.edit {remove("photo_file") }
    }

    private fun updateLink(value: String) {
        link = value
        prefs.edit {putString("link", value) }
    }

    // ============================================================
    // Video slider
    // ============================================================

    /** Slider is moving: snap to a step, show its thumbnail if ready, steer the worker here. */
    fun onScrub(fraction: Float) {
        val v = video ?: return
        val idx = indexFor(fraction, v)
        scrubFraction = fractionFor(idx, v)
        scrubbing = true
        thumbCenter.value = idx
        thumbCache.get(idx)?.let {
            scrubPreview = it
            shownIndex = idx
        }
    }

    /** Slider released: load the full-quality frame of exactly the thumbnail being shown. */
    fun onScrubFinished() {
        val v = video ?: return
        scrubbing = false
        val idx = if (scrubPreview != null && shownIndex >= 0) shownIndex else indexFor(scrubFraction, v)
        scrubFraction = fractionFor(idx, v)

        frameJob?.cancel()
        frameJob = viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) { fullFrame(v, idx) } ?: return@launch
            setFrame(bmp)
            if (!scrubbing) {
                scrubPreview = null
                shownIndex = -1
            }
            prefs.edit {putFloat("video_fraction", scrubFraction) }
        }
    }

    private fun lastIndex(v: PickedVideo): Int = (v.durationMs / stepMs).toInt()

    private fun indexFor(fraction: Float, v: PickedVideo): Int =
        if (v.durationMs <= 0) 0
        else (fraction * v.durationMs / stepMs).roundToInt().coerceIn(0, lastIndex(v))

    private fun fractionFor(index: Int, v: PickedVideo): Float =
        if (v.durationMs <= 0) 0f else (index * stepMs).toFloat() / v.durationMs

    /** The one moment in the video that step [index] stands for. Thumbnail and full frame both use it. */
    private fun timeUsFor(index: Int, v: PickedVideo): Long =
        (index * stepMs * 1000).coerceAtMost((v.durationMs * 1000 - 1).coerceAtLeast(0))

    // ============================================================
    // Thumbnails (built around the toggle)
    // ============================================================

    /** Background worker: always builds the missing thumbnail nearest the toggle first. */
    private fun buildThumbnails(v: PickedVideo) {
        thumbsJob?.cancel()
        thumbCache.evictAll()
        failedThumbs.clear()
        shownIndex = -1
        thumbCenter.value = indexFor(scrubFraction, v)

        thumbsJob = viewModelScope.launch {
            val retriever = withContext(Dispatchers.IO) {
                try {
                    MediaMetadataRetriever().apply { setDataSource(v.uri.path) }
                } catch (_: Exception) {
                    null
                }
            } ?: return@launch

            try {
                while (isActive) {
                    val idx = nextMissing(v)
                    if (idx == null) {
                        // Everything near the toggle is ready. Sleep until it moves.
                        val seen = thumbCenter.value
                        thumbCenter.first { it != seen }
                        continue
                    }

                    val bmp = withContext(Dispatchers.IO) {
                        try { scaledFrame(retriever, timeUsFor(idx, v)) } catch (_: Exception) { null }
                    }
                    if (bmp != null) thumbCache.put(idx, bmp) else failedThumbs.add(idx)

                    // The one the toggle is waiting for just arrived: show it
                    if (bmp != null && scrubbing && idx == thumbCenter.value) {
                        scrubPreview = bmp
                        shownIndex = idx
                    }
                }
            } finally {
                retriever.release()
            }
        }
    }

    /** The closest thumbnail to the toggle that doesn't exist yet, searching outward both ways. */
    private fun nextMissing(v: PickedVideo): Int? {
        val center = thumbCenter.value
        val last = lastIndex(v)
        for (d in 0..windowHalf) {
            val after = center + d
            if (after <= last && thumbCache.get(after) == null && after !in failedThumbs) return after
            val before = center - d
            if (d > 0 && before >= 0 && thumbCache.get(before) == null && before !in failedThumbs) return before
        }
        return null
    }

    private fun clearThumbnails() {
        thumbsJob?.cancel()
        thumbCache.evictAll()
        failedThumbs.clear()
        shownIndex = -1
    }

    /** Drops every trace of the current video (state only, files are handled separately). */
    private fun forgetVideo() {
        frameJob?.cancel()
        clearThumbnails()
        video = null
        scrubPreview = null
        scrubbing = false
        prefs.edit {remove("video_file").remove("video_fraction") }
    }

    // ============================================================
    // Access points for image processing
    // ============================================================

    /** The full image as a Bitmap, correctly rotated. Longest side is about [maxSide]. */
    suspend fun loadOriginalBitmap(maxSide: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            photo?.let { decode(it.uri, maxSide) }
        }

    /** The image cropped to exactly what the frame shows (9:16, 1:1 or 16:9). */
    suspend fun loadFramedBitmap(maxSide: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            photo?.let { p -> decode(p.uri, maxSide)?.centerCropTo(p.mode.ratio) }
        }

    // ============================================================
    // Cache files
    // ============================================================

    /** Copies [uri] into the cache and deletes every other cached file. */
    private fun copyToCache(uri: Uri, prefix: String): File? {
        return try {
            cacheDir.mkdirs()
            val file = File(cacheDir, "$prefix${System.currentTimeMillis()}")
            val input = resolver.openInputStream(uri) ?: return null
            input.use { source -> file.outputStream().use { source.copyTo(it) } }
            cacheDir.listFiles()?.filter { it != file }?.forEach { it.delete() }
            file
        } catch (_: Exception) {
            null
        }
    }

    private fun deleteCachedFiles() {
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    /** Saves the chosen frame as a JPEG in the cache and makes it the current photo. */
    private suspend fun setFrame(bmp: Bitmap) {
        val file = withContext(Dispatchers.IO) {
            cacheDir.mkdirs()
            cacheDir.listFiles()?.filter { it.name.startsWith("frame_") }?.forEach { it.delete() }
            File(cacheDir, "frame_${System.currentTimeMillis()}.jpg").also { f ->
                f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            }
        }
        photo = PickedPhoto(
            Uri.fromFile(file), bmp.width, bmp.height,
            FrameMode.closestTo(bmp.width, bmp.height)
        )
        prefs.edit { putString("photo_file", file.name) }
    }

    // ============================================================
    // Video frames
    // ============================================================

    private fun readDuration(file: File): Long {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(file.path)
            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            r.release()
        }
    }

    /** Full-quality frame at exactly step [index]. */
    private fun fullFrame(v: PickedVideo, index: Int): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(v.uri.path)
            r.getFrameAtTime(timeUsFor(index, v), MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (_: Exception) {
            null
        } finally {
            r.release()
        }
    }

    /** One small frame at exactly [timeUs], using a retriever that stays open. */
    private fun scaledFrame(r: MediaMetadataRetriever, timeUs: Long): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_CLOSEST

        if (Build.VERSION.SDK_INT >= 27) {
            var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) { val t = w; w = h; h = t }
            if (w > 0 && h > 0) {
                val s = thumbSize / maxOf(w, h)
                return r.getScaledFrameAtTime(
                    timeUs, option,
                    (w * s).toInt().coerceAtLeast(1), (h * s).toInt().coerceAtLeast(1)
                )
            }
        }

        // Older Android: grab the frame, then shrink it
        val f = r.getFrameAtTime(timeUs, option) ?: return null
        val s = thumbSize / maxOf(f.width, f.height)
        return if (s >= 1f) f else f.scale(
            (f.width * s).toInt().coerceAtLeast(1),
            (f.height * s).toInt().coerceAtLeast(1)
        )
    }

    // ============================================================
    // Photo decoding
    // ============================================================

    private fun readOrientation(uri: Uri): Int =
        try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

    /** Real size of the image, with EXIF rotation applied. Doesn't load the pixels. */
    private fun readSize(uri: Uri): Pair<Int, Int> {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val swap = when (readOrientation(uri)) {
                ExifInterface.ORIENTATION_ROTATE_90,
                ExifInterface.ORIENTATION_ROTATE_270,
                ExifInterface.ORIENTATION_TRANSPOSE,
                ExifInterface.ORIENTATION_TRANSVERSE -> true
                else -> false
            }
            if (swap) bounds.outHeight to bounds.outWidth else bounds.outWidth to bounds.outHeight
        } catch (_: Exception) {
            0 to 0
        }
    }

    private fun decode(uri: Uri, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2

        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null

        val matrix = matrixFor(readOrientation(uri)) ?: return raw
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    private fun matrixFor(orientation: Int): Matrix? {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return null
        }
        return m
    }
}

/** Center-crops a bitmap to the given width/height ratio. */
fun Bitmap.centerCropTo(ratio: Float): Bitmap {
    val current = width.toFloat() / height.toFloat()
    val newW: Int
    val newH: Int
    if (current > ratio) {
        newH = height
        newW = (height * ratio).roundToInt().coerceIn(1, width)
    } else {
        newW = width
        newH = (width / ratio).roundToInt().coerceIn(1, height)
    }
    return Bitmap.createBitmap(this, (width - newW) / 2, (height - newH) / 2, newW, newH)
}