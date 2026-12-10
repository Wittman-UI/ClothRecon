package com.wit.clothrecon

import android.graphics.Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

// ============================================================
// The analysis backend
// ============================================================
//
// Talks to the ClothRecon backend (Python + FastAPI), which asks Google Cloud Vision
// what clothing an image shows. See backend/frontend.md for the full contract.
//
// Deliberately built on HttpURLConnection and org.json, both already in the platform,
// so this file needs no new Gradle dependency.

/** The backend. 10.0.2.2 is the development machine as seen from the Android emulator. */
private const val BACKEND_URL = "http://10.0.2.2:8000"

/** Longest side of the uploaded image. Vision needs no more than this, and it keeps uploads quick. */
const val ANALYSIS_MAX_SIDE = 1600

private const val JPEG_QUALITY = 90

/** The backend itself waits 20s for Vision, so the client has to wait longer than that. */
private const val TIMEOUT_MS = 30_000

/** One piece of clothing the backend recognized. [score] is 0f..1f, below 0.5f is already dropped. */
data class ClothingItem(val name: String, val score: Float)

sealed interface AnalysisResult {
    /** The backend answered. [items] is empty exactly when [hasClothing] is false. */
    data class Success(val hasClothing: Boolean, val items: List<ClothingItem>) : AnalysisResult

    /** It didn't work. [message] is ready to show to the user as it is. */
    data class Failure(val message: String) : AnalysisResult
}

/**
 * Sends [bitmap] to the backend as a JPEG and reports what clothing it shows.
 *
 * The bitmap is recompressed instead of uploading the cached file directly, even though the
 * cached file is the faster route: a gallery pick is a byte-for-byte copy of the original,
 * which on a current phone is often HEIC, and Google Vision cannot read HEIC.
 *
 * Never throws. Every failure, network included, comes back as [AnalysisResult.Failure].
 */
suspend fun analyzeImage(bitmap: Bitmap): AnalysisResult {
    val boundary = newBoundary()
    val body = withContext(Dispatchers.Default) {
        val jpeg = ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
        multipart(boundary) {
            write("Content-Disposition: form-data; name=\"image\"; filename=\"photo.jpg\"\r\n".toByteArray())
            write("Content-Type: image/jpeg\r\n\r\n".toByteArray())
            write(jpeg)
        }
    }
    return post(boundary, body)
}

/**
 * Sends a TikTok / Instagram [link] to the backend.
 *
 * The backend answers 501 until the link mode is built, and its message says so, so this
 * already gives the user a real answer instead of silence.
 */
suspend fun analyzeLink(link: String): AnalysisResult {
    val boundary = newBoundary()
    val body = multipart(boundary) {
        write("Content-Disposition: form-data; name=\"link\"\r\n\r\n".toByteArray())
        write(link.toByteArray())
    }
    return post(boundary, body)
}

// ============================================================
// HTTP
// ============================================================

private fun newBoundary() = "----ClothRecon${System.currentTimeMillis()}"

/** Wraps one form field in a multipart body. The backend expects multipart, not JSON. */
private fun multipart(boundary: String, field: ByteArrayOutputStream.() -> Unit): ByteArray =
    ByteArrayOutputStream().apply {
        write("--$boundary\r\n".toByteArray())
        field()
        write("\r\n--$boundary--\r\n".toByteArray())
    }.toByteArray()

private suspend fun post(boundary: String, body: ByteArray): AnalysisResult =
    withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("$BACKEND_URL/analyze").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setFixedLengthStreamingMode(body.size)
                setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            }
            connection.outputStream.use { it.write(body) }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() } ?: ""

            if (code in 200..299) parseResult(text) else AnalysisResult.Failure(errorMessage(code, text))
        } catch (_: Exception) {
            // No connection, wrong address, timeout, or cleartext HTTP blocked by the platform
            AnalysisResult.Failure("Could not reach the server. Is the backend running?")
        } finally {
            connection?.disconnect()
        }
    }

// ============================================================
// Reading the answer
// ============================================================

/** `{"has_clothing": bool, "items": [{"name": str, "score": float}]}` */
private fun parseResult(text: String): AnalysisResult =
    try {
        val json = JSONObject(text)
        val array = json.optJSONArray("items")
        val items = buildList {
            for (i in 0 until (array?.length() ?: 0)) {
                val item = array?.optJSONObject(i) ?: continue
                add(ClothingItem(item.optString("name"), item.optDouble("score").toFloat()))
            }
        }
        AnalysisResult.Success(json.optBoolean("has_clothing"), items)
    } catch (_: Exception) {
        AnalysisResult.Failure("The server's answer could not be read.")
    }

/** Every backend error carries a short, user-readable reason in "detail". */
private fun errorMessage(code: Int, text: String): String {
    val detail = try {
        JSONObject(text).optString("detail")
    } catch (_: Exception) {
        ""
    }
    return if (detail.isNotBlank()) detail else "The server returned an error ($code)."
}
