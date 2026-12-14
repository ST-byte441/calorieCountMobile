package app.caloriecount.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** The downloaded file isn't the one that was published. */
class BadDownloadException : IOException("Download does not match the published file")

/** Downloads update APKs into [dir], keeping only complete files that match the published size and checksum. */
class ApkDownloader(
    private val client: OkHttpClient,
    private val dir: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** Returns the verified APK, downloading it unless a verified copy is already there. */
    suspend fun fetch(release: Release, onProgress: (Int) -> Unit): File = withContext(io) {
        val target = File(dir, "calorieCount-${release.version}.apk")
        dir.mkdirs()
        dir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        if (target.exists() && target.length() == release.sizeBytes && sha256(target) == release.sha256) {
            return@withContext target
        }
        target.delete()

        val part = File(dir, target.name + ".part")
        val call = client.newCall(Request.Builder().url(release.apkUrl).header("User-Agent", USER_AGENT).build())
        // A blocked read ignores coroutine cancellation, so closing the connection is what ends it.
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try { awaitCancellation() } finally { call.cancel() }
        }
        try {
            download(call, release, part, onProgress)
            if (!part.renameTo(target)) throw IOException("Couldn't save the download")
            target
        } catch (e: IOException) {
            ensureActive() // a cancelled call also fails with IOException
            throw e
        } finally {
            watcher.cancel()
            part.delete()
        }
    }

    fun clear() {
        dir.listFiles()?.forEach { it.delete() }
    }

    private fun CoroutineScope.download(call: Call, release: Release, part: File, onProgress: (Int) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        call.execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            part.outputStream().use { out ->
                var percent = -1
                readChunks(response.body!!.byteStream()) { buffer, n ->
                    ensureActive()
                    total += n
                    if (total > release.sizeBytes) {
                        call.cancel() // closing the body would otherwise read on to reuse the connection
                        throw BadDownloadException()
                    }
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                    val p = (total * 100 / release.sizeBytes).toInt()
                    if (p != percent) { percent = p; onProgress(p) }
                }
            }
        }
        if (total != release.sizeBytes || digest.hex() != release.sha256) throw BadDownloadException()
    }

    private fun readChunks(input: InputStream, onChunk: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return
            onChunk(buffer, n)
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { readChunks(it) { b, n -> digest.update(b, 0, n) } }
        return digest.hex()
    }

    private fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it) }
}
