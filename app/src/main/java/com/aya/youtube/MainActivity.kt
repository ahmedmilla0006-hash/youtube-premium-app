package com.aya.youtube

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

class MainActivity : Activity() {
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildHome()
    }

    private fun buildHome() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 36, 24, 24)
            setBackgroundColor(0xFF101114.toInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val title = TextView(this).apply {
            text = "مشغّل الفيديو"
            textSize = 27f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
        }
        val subtitle = TextView(this).apply {
            text = "ابحث عن فيديوهات YouTube أو شغّل رابط فيديو مباشر تملك حق الوصول إليه."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFB8BBC3.toInt())
            setPadding(0, 12, 0, 22)
        }
        val searchInput = EditText(this).apply {
            hint = "ابحث في YouTube"
            setSingleLine(true)
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9297A2.toInt())
        }
        val searchButton = Button(this).apply {
            text = "بحث في YouTube"
            setOnClickListener {
                val term = searchInput.text.toString().trim()
                if (term.isNotEmpty()) {
                    openExternal("https://www.youtube.com/results?search_query=" + Uri.encode(term))
                }
            }
        }

        val divider = TextView(this).apply {
            text = "— تشغيل داخل التطبيق —"
            gravity = Gravity.CENTER
            textSize = 14f
            setTextColor(0xFFB8BBC3.toInt())
            setPadding(0, 24, 0, 8)
        }
        val urlInput = EditText(this).apply {
            hint = "ألصق رابط MP4 أو رابط بث مباشر"
            setSingleLine(true)
            textSize = 15f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9297A2.toInt())
            setPadding(14, 12, 14, 12)
        }
        val playButton = Button(this).apply {
            text = "تشغيل داخل التطبيق"
            setOnClickListener { playDirectUrl(urlInput.text.toString().trim()) }
        }

        status = TextView(this).apply {
            text = "المشغّل الداخلي جاهز للروابط المباشرة المتوافقة."
            textSize = 13f
            setTextColor(0xFFB8BBC3.toInt())
            setPadding(0, 12, 0, 12)
        }
        playerView = PlayerView(this).apply {
            useController = true
            setBackgroundColor(0xFF000000.toInt())
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                230
            )
        }

        root.addView(title)
        root.addView(subtitle)
        root.addView(searchInput, matchWidth())
        root.addView(searchButton, matchWidth())
        root.addView(divider, matchWidth())
        root.addView(urlInput, matchWidth())
        root.addView(playButton, matchWidth())
        root.addView(status, matchWidth())
        root.addView(playerView, matchWidth())
        setContentView(root)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.WRAP_CONTENT
    )

    private fun playDirectUrl(rawUrl: String) {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull()
        if (uri == null || (uri.scheme != "https" && uri.scheme != "http") || uri.host.isNullOrBlank()) {
            status.text = "أدخل رابط فيديو مباشر صحيحاً يبدأ بـ https:// أو http://"
            return
        }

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
                            status.text = "تعذّر تشغيل الرابط. تحقق من صلاحية الرابط وتنسيق الفيديو."
                        }
                    })
                }
            }
            playerView.visibility = View.VISIBLE
            player?.setMediaItem(MediaItem.fromUri(uri))
            player?.prepare()
            player?.playWhenReady = true
        }.onFailure {
            status.text = "تعذّر فتح مشغّل الفيديو."
        }
    }

    private fun openExternal(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && player?.isPlaying == true) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onDestroy() {
        playerView.player = null
        player?.release()
        player = null
        super.onDestroy()
    }
}
