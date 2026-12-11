package com.aya.youtube

import android.app.Activity
import android.app.PictureInPictureParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView
    private lateinit var results: LinearLayout
    private lateinit var youtubePlayer: WebView
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
    }

    private fun buildHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 28, 20, 20)
            setBackgroundColor(0xFF101114.toInt())
        }
        root.addView(TextView(this).apply {
            text = "مشغّل الفيديو"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(-1)
        }, matchWidth())

        val searchInput = EditText(this).apply {
            hint = "ابحث عن فيديوهات YouTube"
            setSingleLine(true)
            setTextColor(-1)
            setHintTextColor(0xFF9297A2.toInt())
        }
        root.addView(searchInput, matchWidth())
        root.addView(Button(this).apply {
            text = "بحث"
            setOnClickListener { searchYouTube(searchInput.text.toString().trim()) }
        }, matchWidth())

        status = TextView(this).apply {
            text = if (BuildConfig.YOUTUBE_API_KEY.isBlank()) "مفتاح البحث غير موجود في إعدادات البناء." else "ابحث عن فيديو لعرض النتائج هنا."
            setTextColor(0xFFB8BBC3.toInt())
            setPadding(0, 10, 0, 10)
        }
        root.addView(status, matchWidth())

        youtubePlayer = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webChromeClient = WebChromeClient()
            webViewClient = WebViewClient()
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, 230)
        }
        root.addView(youtubePlayer)
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(results, matchWidth())

        root.addView(TextView(this).apply {
            text = "— تشغيل رابط فيديو مباشر —"
            gravity = Gravity.CENTER
            setTextColor(0xFFB8BBC3.toInt())
            setPadding(0, 16, 0, 6)
        }, matchWidth())
        val directInput = EditText(this).apply {
            hint = "رابط MP4 أو بث مباشر تملك حق الوصول إليه"
            setSingleLine(true)
            setTextColor(-1)
            setHintTextColor(0xFF9297A2.toInt())
        }
        root.addView(directInput, matchWidth())
        root.addView(Button(this).apply {
            text = "تشغيل الرابط داخل التطبيق"
            setOnClickListener { playDirectUrl(directInput.text.toString().trim()) }
        }, matchWidth())
        playerView = PlayerView(this).apply {
            useController = true
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(-1, 230)
        }
        root.addView(playerView)
        setContentView(root)
    }

    private fun searchYouTube(query: String) {
        if (query.isBlank()) { status.text = "اكتب عبارة البحث أولاً."; return }
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            status.text = "لم يصل مفتاح API إلى البناء. تحقق من GitHub Secret باسم YOUTUBE_API_KEY."
            return
        }
        status.text = "جارٍ البحث عن الفيديوهات…"
        results.removeAllViews()
        executor.execute {
            try {
                val encoded = URLEncoder.encode(query, "UTF-8")
                val endpoint = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=15&q=$encoded&key=${BuildConfig.YOUTUBE_API_KEY}"
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val items = JSONObject(response).optJSONArray("items")
                runOnUiThread {
                    results.removeAllViews()
                    if (items == null || items.length() == 0) {
                        status.text = "لم نعثر على نتائج."
                        return@runOnUiThread
                    }
                    status.text = "نتائج البحث: ${items.length()}"
                    for (i in 0 until items.length()) {
                        val item = items.getJSONObject(i)
                        val id = item.getJSONObject("id").optString("videoId")
                        val snippet = item.getJSONObject("snippet")
                        results.addView(Button(this).apply {
                            text = "${snippet.optString("title")}\n${snippet.optString("channelTitle")}"
                            isAllCaps = false
                            setOnClickListener { playYouTube(id) }
                        }, matchWidth())
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "تعذر البحث. تحقق من المفتاح والحصة والاتصال." }
            }
        }
    }

    private fun playYouTube(videoId: String) {
        if (videoId.isBlank()) return
        playerView.visibility = View.GONE
        youtubePlayer.visibility = View.VISIBLE
        youtubePlayer.loadDataWithBaseURL(
            "https://www.youtube.com",
            """<!doctype html><html><body style="margin:0;background:#000">
            <iframe width="100%" height="230" src="https://www.youtube.com/embed/$videoId?playsinline=1"
            title="YouTube video player" frameborder="0"
            allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
            allowfullscreen></iframe></body></html>""",
            "text/html", "UTF-8", null
        )
        status.text = "الفيديو يعمل عبر مشغّل YouTube الرسمي."
    }

    private fun matchWidth() = LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun playDirectUrl(rawUrl: String) {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull()
        if (uri == null || (uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) {
            status.text = "أدخل رابط فيديو مباشر صحيحاً."
            return
        }
        youtubePlayer.visibility = View.GONE
        runCatching {
            if (player == null) {
                player = ExoPlayer.Builder(this).build().also {
                    playerView.player = it
                    it.addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            status.text = when (playbackState) {
                                Player.STATE_BUFFERING -> "جارٍ تحميل الفيديو…"
                                Player.STATE_READY -> "الفيديو جاهز للتشغيل"
                                Player.STATE_ENDED -> "انتهى الفيديو"
                                else -> status.text
                            }
                        }
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            status.text = "تعذر تشغيل الرابط أو أن تنسيقه غير مدعوم."
                        }
                    })
                }
            }
            playerView.visibility = View.VISIBLE
            player?.setMediaItem(MediaItem.fromUri(uri))
            player?.prepare()
            player?.playWhenReady = true
        }.onFailure { status.text = "تعذر فتح مشغل الفيديو." }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            enterPictureInPictureMode(PictureInPictureParams.Builder()
                .setAspectRatio(android.util.Rational(16, 9)).build())
        }
    }

    override fun onDestroy() {
        playerView.player = null
        player?.release()
        youtubePlayer.destroy()
        executor.shutdownNow()
        super.onDestroy()
    }
}