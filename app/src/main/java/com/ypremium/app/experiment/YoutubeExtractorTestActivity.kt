package com.ypremium.app.experiment

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.view.Gravity
import androidx.media3.common.MediaItem
import android.content.ComponentName
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import java.util.concurrent.Executor
import androidx.media3.ui.PlayerView
import java.util.concurrent.Executors

/**
 * Standalone diagnostic screen. It does not replace or modify the app's current YouTube player.
 */
class YoutubeExtractorTestActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private var mediaController: MediaController? = null
    private lateinit var status: TextView
    private lateinit var playerContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(15, 15, 15)
        window.navigationBarColor = Color.BLACK

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(16))
            setBackgroundColor(Color.rgb(15, 15, 15))
        }
        root.addView(TextView(this).apply {
            text = "اختبار محرك البث التجريبي"
            textSize = 21f
            setTextColor(Color.WHITE)
        })
        root.addView(TextView(this).apply {
            text = "أدخل رابط فيديو عام من YouTube لاختبار استخراج البث وتشغيله بمشغل Media3."
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(10), 0, dp(12))
        })
        val urlInput = EditText(this).apply {
            hint = "https://www.youtube.com/watch?v=..."
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundColor(Color.rgb(38, 38, 38))
        }
        root.addView(urlInput, LinearLayout.LayoutParams(-1, dp(52)))

        val testButton = Button(this).apply { text = "استخراج البث وتشغيله" }
        root.addView(testButton, LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(10)
        })
        status = TextView(this).apply {
            text = "هذه تجربة تقنية للفيديوهات العامة فقط. قد لا تعمل بعض الفيديوهات."
            textSize = 13f
            setTextColor(Color.LTGRAY)
            setPadding(0, dp(12), 0, dp(12))
        }
        root.addView(status)
        playerContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        root.addView(playerContainer, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(TextView(this).apply {
            text = "تنبيه: مكتبة الاستخراج NewPipe Extractor مرخصة GPL-3.0؛ يجب مراجعة متطلبات الترخيص قبل توزيع نسخة عامة."
            textSize = 11f
            setTextColor(Color.GRAY)
            setPadding(0, dp(10), 0, 0)
        })
        setContentView(root)

        testButton.setOnClickListener {
            val url = urlInput.text.toString().trim()
            if (url.isBlank()) {
                status.text = "أدخل رابط فيديو أولاً."
                return@setOnClickListener
            }
            testButton.isEnabled = false
            status.text = "جارٍ استخراج معلومات الفيديو وروابط البث…"
            worker.execute {
                try {
                    val result = YoutubeExtractorProbe.extractPublicVideo(url)
                    val streamUrl = result.audioStreamUrls.firstOrNull()
                        ?: result.videoStreamUrls.firstOrNull()
                        ?: error("لم يتم العثور على رابط بث مباشر.")
                    runOnUiThread {
                        testButton.isEnabled = true
                        status.text = "تم الاستخراج: ${result.title}\nالمعرّف: ${result.videoId}\nسيبدأ الصوت عبر خدمة الخلفية التجريبية."
                        startBackgroundPlayback(streamUrl, result.title)
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        testButton.isEnabled = true
                        status.text = "فشل الاستخراج أو التشغيل: ${error.message ?: error.javaClass.simpleName}"
                    }
                }
            }
        }
    }

    private fun startBackgroundPlayback(streamUrl: String, title: String) {
        playerContainer.removeAllViews()
        val view = PlayerView(this).apply {
            useController = true
        }
        playerContainer.addView(view, LinearLayout.LayoutParams(-1, dp(230)))

        status.text = "جارٍ الاتصال بخدمة التشغيل الخلفية…"
        val token = SessionToken(
            this,
            ComponentName(this, YPremiumPlaybackService::class.java)
        )
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({
            if (isFinishing || isDestroyed) {
                future.get().release()
                return@addListener
            }
            try {
                val controller = future.get()
                mediaController?.release()
                mediaController = controller
                view.player = controller
                val item = MediaItem.Builder()
                    .setUri(streamUrl)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                    .build()
                controller.setMediaItem(item)
                controller.prepare()
                controller.play()
                status.text = "يعمل الصوت عبر خدمة الخلفية. اخرج للشاشة الرئيسية لاختبار الاستمرار، وستظهر تحكمات الوسائط عند دعم النظام."
            } catch (error: Exception) {
                status.text = "تعذر بدء خدمة التشغيل: ${error.message ?: error.javaClass.simpleName}"
            }
        }, Executor { command -> runOnUiThread(command) })
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        mediaController?.release()
        mediaController = null
        worker.shutdownNow()
        super.onDestroy()
    }
}
