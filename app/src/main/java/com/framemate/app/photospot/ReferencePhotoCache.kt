package com.framemate.app.photospot

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.framemate.app.FRAMEMATE_USER_AGENT
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

/** Downloads an HTTPS-hosted photo (for example, a Firebase Storage download URL)
 * into the app cache and returns a content Uri that CameraScreen can display/analyze.
 * 앱 안에 넣은 사진([BUNDLED_PHOTO_PREFIX])은 내려받지 않고 assets에서 복사한다.
 */
suspend fun cacheReferencePhoto(context: Context, imageUrl: String): Uri? =
    withContext(Dispatchers.IO) {
        bundledPhotoName(imageUrl)?.let { name -> return@withContext copyBundledPhoto(context, name) }
        val url = runCatching { URL(imageUrl) }.getOrNull() ?: return@withContext null
        if (url.protocol != "https") return@withContext null

        val fileName = sha256(imageUrl) + ".image"
        val directory = File(context.cacheDir, "reference-photos")
        val destination = File(directory, fileName)
        if (destination.isFile && destination.length() in 1..MAX_IMAGE_BYTES) {
            return@withContext contentUri(context, destination)
        }

        val connection = runCatching { url.openConnection() as HttpsURLConnection }.getOrNull()
            ?: return@withContext null
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", FRAMEMATE_USER_AGENT)
            connection.connect()

            if (connection.responseCode !in 200..299) return@withContext null
            if (connection.contentType?.startsWith("image/") != true) return@withContext null
            if (connection.contentLengthLong > MAX_IMAGE_BYTES) return@withContext null

            directory.mkdirs()
            val temporary = File(directory, "$fileName.tmp")
            connection.inputStream.use { input ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var totalBytes = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        totalBytes += count
                        if (totalBytes > MAX_IMAGE_BYTES) {
                            temporary.delete()
                            return@withContext null
                        }
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (!temporary.renameTo(destination)) {
                temporary.delete()
                return@withContext null
            }
            contentUri(context, destination)
        } catch (_: Exception) {
            destination.delete()
            null
        } finally {
            connection.disconnect()
        }
    }

/** assets/photospots/[name]을 캐시 폴더로 복사한다. 앱을 업데이트하면 사진이 바뀔 수 있어서 매번 새로 복사한다. */
private fun copyBundledPhoto(context: Context, name: String): Uri? = runCatching {
    val directory = File(context.cacheDir, "reference-photos").apply { mkdirs() }
    val destination = File(directory, "bundled-$name")
    val temporary = File(directory, "bundled-$name.tmp")
    context.assets.open("photospots/$name").use { input ->
        temporary.outputStream().use { output -> input.copyTo(output) }
    }
    if (!temporary.renameTo(destination)) {
        temporary.delete()
        return@runCatching null
    }
    contentUri(context, destination)
}.getOrNull()

private fun contentUri(context: Context, file: File): Uri? = runCatching {
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}.getOrNull()

private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray())
    .joinToString("") { byte -> "%02x".format(byte) }

private const val CONNECT_TIMEOUT_MS = 8_000
private const val READ_TIMEOUT_MS = 12_000
private const val MAX_IMAGE_BYTES = 12L * 1024 * 1024
