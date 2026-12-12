package com.ypremium.app.experiment

import androidx.annotation.WorkerThread
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.net.HttpURLConnection
import java.net.URL

/**
 * Isolated proof-of-concept only. Call from a worker thread.
 * It extracts public stream metadata; it does not modify or replace the current player.
 */
object YoutubeExtractorProbe {
    data class Result(
        val title: String,
        val videoId: String,
        val videoStreamUrls: List<String>,
        val audioStreamUrls: List<String>
    )

    @Volatile
    private var initialized = false

    @Synchronized
    private fun ensureInitialized() {
        if (initialized) return
        NewPipe.init(ProbeDownloader())
        initialized = true
    }

    @WorkerThread
    @JvmStatic
    fun extractPublicVideo(url: String): Result {
        require(url.startsWith("https://www.youtube.com/") ||
            url.startsWith("https://youtu.be/")) {
            "Only public YouTube URLs are accepted by this experiment."
        }
        ensureInitialized()
        val info = StreamInfo.getInfo(url)
        return Result(
            title = info.name,
            videoId = info.id,
            videoStreamUrls = info.videoStreams.map { it.content }.filter { it.startsWith("http") },
            audioStreamUrls = info.audioStreams.map { it.content }.filter { it.startsWith("http") }
        )
    }

    private class ProbeDownloader : Downloader() {
        override fun execute(request: Request): Response {
            val connection = (URL(request.url()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 25_000
                instanceFollowRedirects = true
                requestMethod = request.httpMethod()
                setRequestProperty("User-Agent", USER_AGENT)
                request.headers().forEach { (name, values) ->
                    values.forEach { value -> setRequestProperty(name, value) }
                }
                request.dataToSend()?.let { body ->
                    doOutput = true
                    outputStream.use { it.write(body) }
                }
            }
            try {
                val code = connection.responseCode
                val stream = if (code >= 400) connection.errorStream else connection.inputStream
                val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
                val headers = connection.headerFields
                    .filterKeys { it != null }
                    .mapKeys { it.key!! }
                    .mapValues { it.value ?: emptyList() }
                return Response(
                    code,
                    connection.responseMessage ?: "",
                    headers,
                    body,
                    connection.url.toString()
                )
            } finally {
                connection.disconnect()
            }
        }

        companion object {
            private const val USER_AGENT =
                "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36"
        }
    }
}
