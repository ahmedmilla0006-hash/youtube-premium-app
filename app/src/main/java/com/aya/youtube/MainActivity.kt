package com.ypremium.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.CancellationSignal
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialManagerCallback
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ScaleGestureDetector
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

private data class VideoItem(
    val id: String,
    val title: String,
    val channel: String,
    val views: String,
    val age: String,
    val thumbnail: String,
    val channelId: String = ""
)

class MainActivity : Activity() {
    private val bg = Color.rgb(15, 15, 15)
    private val panel = Color.rgb(24, 24, 24)
    private val chip = Color.rgb(39, 39, 39)
    private val white = Color.WHITE
    private val muted = Color.rgb(170, 170, 170)
    private val red = Color.rgb(255, 0, 0)
    private val executor = Executors.newFixedThreadPool(5)
    private val credentialManager by lazy { CredentialManager.create(this) }
    private val mainExecutor = java.util.concurrent.Executor { command -> runOnUiThread(command) }
    private val webClientId = "613363252350-7omn91ocjhsb0gtrpli9972as6trnpc4.apps.googleusercontent.com"
    private val youtubeReadonlyScope = Scope("https://www.googleapis.com/auth/youtube.readonly")
    // Explicit user-granted scope for ratings, comments, subscriptions and playlist management.
    private val youtubeWriteScope = Scope("https://www.googleapis.com/auth/youtube.force-ssl")
    private val authorizationClient by lazy { Identity.getAuthorizationClient(this) }
    private var youtubeAccessToken: String? = null
    private var subscriptionsStatus: TextView? = null
    private var subscriptionsList: LinearLayout? = null
    private val youtubeAuthorizationRequestCode = 7401

    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var searchRow: LinearLayout
    private lateinit var contentArea: FrameLayout
    private lateinit var suggestionsPanel: LinearLayout
    private var isSearchMode = false
    private val searchHandler = Handler(Looper.getMainLooper())
    private var suggestionTicket = 0
    private lateinit var miniBar: LinearLayout
    private lateinit var miniHost: FrameLayout
    private lateinit var miniTitle: TextView
    private lateinit var searchBox: EditText
    private lateinit var nav: LinearLayout
    private lateinit var navFrame: FrameLayout
    private var startupIcon: ImageView? = null
    private var startupAnimator: android.animation.ValueAnimator? = null
    private var playerWeb: WebView? = null
    private var customPlayerView: View? = null
    private var customPlayerCallback: WebChromeClient.CustomViewCallback? = null
    private var previousSystemUiVisibility: Int = 0
    private var previousOrientation: Int = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    private var currentVideo: VideoItem? = null
    private var currentTab = "الرئيسية"
    private var playerExpanded = false
    private var requestNumber = 0
    private var homeFeedTicket = 0
    private var subscriptionFeedTicket = 0
    private var playerZoom = 1f
    private var usingWatchPageTest = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = Color.BLACK
        // Keep Android's status bar and system navigation buttons visible.
        // The app content must be laid out strictly between these system bars.
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_VISIBLE
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        CookieManager.getInstance().setAcceptCookie(true)
        buildAppShell()
        showStartupProgress(true)
        showHome()
        restoreYoutubeAuthorizationSilently()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Float) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius.toInt()).toFloat()
        }

    private fun label(text: String, size: Float = 14f, color: Int = white, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun buildAppShell() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }

        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(6))
        }
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        brand.addView(TextView(this).apply {
            text = "▶"
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(red, 6f)
            layoutParams = LinearLayout.LayoutParams(dp(27), dp(20))
        })
        brand.addView(label("YouTube", 21f, white, true).apply {
            setPadding(dp(5), 0, 0, 0)
        })
        topBar.addView(brand, LinearLayout.LayoutParams(0, dp(44), 1f))
        topBar.addView(topAction("▣") { showNotice("البث إلى التلفزيون", "اختر جهازاً متوافقاً لعرض الفيديو عليه.") })
        topBar.addView(topAction("♧") { showNotice("الإشعارات", "ستظهر إشعارات قنواتك عند ربط حساب YouTube.") })
        topBar.addView(topAction("⌕") { showSearchMode() })
        topBar.addView(topAction("●") { selectTab("أنت") })
        root.addView(topBar)

        searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(2), dp(8), dp(8))
            visibility = View.GONE
        }
        searchBox = EditText(this).apply {
            hint = "بحث"
            textSize = 15f
            setTextColor(white)
            setHintTextColor(muted)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(dp(16), 0, dp(16), 0)
            background = rounded(chip, 28f)
            setOnEditorActionListener { _, action, event ->
                if (action == EditorInfo.IME_ACTION_SEARCH ||
                    (event?.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)) {
                    searchVideos(text.toString())
                    true
                } else false
            }
        }
        searchRow.addView(searchBox, LinearLayout.LayoutParams(0, dp(45), 1f))
        searchRow.addView(label("⌕", 25f, white, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(12), 0)
            setOnClickListener { searchVideos(searchBox.text.toString()) }
        }, LinearLayout.LayoutParams(dp(48), dp(45)))
        searchRow.addView(label("×", 25f, white).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { exitSearchMode(); showHome() }
        }, LinearLayout.LayoutParams(dp(42), dp(45)))
        root.addView(searchRow)

        suggestionsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(panel, 12f)
            visibility = View.GONE
            elevation = dp(12).toFloat()
            setPadding(0, dp(5), 0, dp(5))
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                requestSearchSuggestions(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        searchBox.setOnFocusChangeListener { _, focused ->
            if (!focused) suggestionsPanel.visibility = View.GONE
            else requestSearchSuggestions(searchBox.text.toString())
        }

        root.addView(suggestionsPanel, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(8)
            rightMargin = dp(8)
        })
        contentArea = FrameLayout(this)
        root.addView(contentArea, LinearLayout.LayoutParams(-1, 0, 1f))

        miniBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(0xFF292929.toInt())
            visibility = View.GONE
            setPadding(dp(8), dp(5), dp(10), dp(5))
        }
        miniHost = FrameLayout(this)
        miniBar.addView(miniHost, LinearLayout.LayoutParams(dp(126), dp(71)))
        miniTitle = label("", 12f, white, true).apply {
            maxLines = 2
            setPadding(dp(10), 0, dp(5), 0)
            setOnClickListener { expandPlayer() }
        }
        miniBar.addView(miniTitle, LinearLayout.LayoutParams(0, -1, 1f))
        miniBar.addView(label("×", 25f, white).apply {
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(5), 0)
            setOnClickListener { closePlayer() }
        })
        miniBar.setOnClickListener { expandPlayer() }
        root.addView(miniBar, LinearLayout.LayoutParams(-1, dp(81)))

        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            // Android's own navigation buttons remain below the app; do not
            // reserve their height a second time inside this navigation bar.
            setPadding(dp(3), dp(2), dp(3), dp(2))
        }
        navFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = false
            addView(nav, FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(navFrame, LinearLayout.LayoutParams(-1, dp(60)))
        setContentView(root)
        updateNavigation()
    }

    private fun showSearchMode() {
        isSearchMode = true
        topBar.visibility = View.GONE
        searchRow.visibility = View.VISIBLE
        searchBox.requestFocus()
        searchBox.post {
            (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .showSoftInput(searchBox, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun exitSearchMode() {
        isSearchMode = false
        suggestionTicket++
        searchHandler.removeCallbacksAndMessages(null)
        suggestionsPanel.visibility = View.GONE
        searchBox.clearFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(searchBox.windowToken, 0)
        searchRow.visibility = View.GONE
        topBar.visibility = View.VISIBLE
    }

    private fun topAction(symbol: String, action: () -> Unit): TextView =
        label(symbol, 23f, white, true).apply {
            gravity = Gravity.CENTER
            // A fixed 48dp touch target prevents the search icon from becoming
            // a tiny glyph-sized target on different screen densities.
            minWidth = dp(48)
            minHeight = dp(48)
            isClickable = true
            isFocusable = true
            background = android.util.TypedValue().let {
                val out = android.util.TypedValue()
                theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, out, true)
                if (out.resourceId != 0) getDrawable(out.resourceId) else rounded(chip, 24f)
            }
            contentDescription = when (symbol) {
                "⌕" -> "بحث"
                "▣" -> "البث إلى التلفزيون"
                "♧" -> "الإشعارات"
                else -> "الحساب"
            }
            setOnClickListener { action() }
        }

    private fun showStartupProgress(show: Boolean) {
        startupAnimator?.cancel()
        startupIcon?.let { navFrame.removeView(it) }
        startupIcon = null
        if (!show || isFinishing) return

        // Show the app icon large first, then shrink it once while it travels
        // along the bottom navigation bar. Keep the movement subtle afterward.
        val icon = ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
            elevation = dp(8).toFloat()
            pivotX = 0f
            pivotY = 0f
            scaleX = 1.8f
            scaleY = 1.8f
        }
        startupIcon = icon
        navFrame.addView(
            icon,
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP or Gravity.START)
        )

        navFrame.post {
            if (startupIcon !== icon || !icon.isAttachedToWindow) return@post
            val maxX = (navFrame.width - dp(40)).coerceAtLeast(0).toFloat()
            startupAnimator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 2600L
                repeatCount = 0
                addUpdateListener { animator ->
                    val progress = animator.animatedValue as Float
                    // Shrink only during the opening part; never grow back.
                    val shrinkProgress = (progress / 0.28f).coerceIn(0f, 1f)
                    val scale = 1.8f - (0.8f * shrinkProgress)
                    icon.scaleX = minOf(icon.scaleX, scale)
                    icon.scaleY = minOf(icon.scaleY, scale)
                    icon.translationX = maxX * progress
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        if (startupIcon === icon) {
                            navFrame.removeView(icon)
                            startupIcon = null
                            startupAnimator = null
                        }
                    }
                })
                start()
            }
        }
    }
    private fun updateNavigation() {
        nav.removeAllViews()
        val tabs = listOf(
            Triple("الرئيسية", "⌂", "الرئيسية"),
            Triple("Shorts", "▣", "Shorts"),
            Triple("المكتبة", "▤", "المكتبة"),
            Triple("الاشتراكات", "▤", "الاشتراكات"),
            Triple("أنت", "◉", "أنت")
        )
        tabs.forEach { (title, icon, key) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setOnClickListener {
                    selectTab(key)
                }
            }
            item.addView(label(icon, if (key == currentTab) 23f else 21f, if (key == currentTab) white else 0xFFBBBBBB.toInt()).apply {
                gravity = Gravity.CENTER
            })
            item.addView(label(title, 10f, if (key == currentTab) white else 0xFFBBBBBB.toInt()).apply {
                gravity = Gravity.CENTER
            })
            nav.addView(item, LinearLayout.LayoutParams(0, -1, 1f))
        }
    }

    private fun selectTab(tab: String) {
        if (tab != "الرئيسية" && ::navFrame.isInitialized) showStartupProgress(false)
        if (playerExpanded && currentVideo != null) {
            playerExpanded = false
            miniHost.removeAllViews()
            movePlayerTo(miniHost)
            miniBar.visibility = View.VISIBLE
        }
        if (isSearchMode) exitSearchMode()
        currentTab = tab
        updateNavigation()
        when (tab) {
            "الرئيسية" -> showHome()
            "Shorts" -> showShorts()
            "الاشتراكات" -> showSubscriptionsPage()
            "المكتبة" -> showLibraryPage()
            else -> showAccountPage()
        }
        if (currentVideo != null && !playerExpanded) miniBar.visibility = View.VISIBLE
    }

    private fun showHome() {
        currentTab = "الرئيسية"
        updateNavigation()
        val page = newFeedPage()
        addCategoryChips(page)
        addSectionTitle(page, "مقترحة لك")
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))

        val token = youtubeAccessToken
        if (token.isNullOrBlank()) {
            val connect = label("اربط حساب YouTube لمزامنة اشتراكاتك", 13f, white, true).apply {
                gravity = Gravity.CENTER
                background = rounded(chip, 10f)
                setPadding(dp(14), dp(11), dp(14), dp(11))
                setOnClickListener { requestYoutubeAuthorization() }
            }
            page.addView(connect, LinearLayout.LayoutParams(-1, -2).apply {
                setMargins(dp(12), 0, dp(12), dp(10))
            })
        }

        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            addInfoCard(page, "يلزم إعداد مفتاح YouTube Data API لعرض الفيديوهات العامة.")
        } else {
            // Render the public home feed immediately; subscription recommendations
            // load independently below instead of blocking the first screen.
            loadRecommendedHome(page)
        }

        if (!token.isNullOrBlank()) {
            val subscriptionSection = newFeedPage()
            addSectionTitle(subscriptionSection, "أحدث الفيديوهات من قنوات اشتراكك")
            addInfoCard(subscriptionSection, "جارٍ تحميل فيديوهات اشتراكاتك…")
            page.addView(subscriptionSection)
            loadSubscribedFeed(token, subscriptionSection)
        }
    }

    private fun loadSubscribedFeed(accessToken: String, page: LinearLayout) {
        val ticket = ++subscriptionFeedTicket
        executor.execute {
            try {
                val channelIds = LinkedHashSet<String>()
                var pageToken: String? = null
                var pages = 0
                do {
                    val url = buildString {
                        append("https://www.googleapis.com/youtube/v3/subscriptions?part=snippet&mine=true&maxResults=50")
                        if (!pageToken.isNullOrBlank()) append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
                    }
                    val json = fetchYoutubeJson(url, accessToken)
                    val items = json.optJSONArray("items")
                    if (items != null) for (i in 0 until items.length()) {
                        val id = items.optJSONObject(i)?.optJSONObject("snippet")
                            ?.optJSONObject("resourceId")?.optString("channelId").orEmpty()
                        if (id.isNotBlank() && id != "null") channelIds.add(id)
                    }
                    pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
                    pages++
                } while (pageToken != null && pages < 1)

                if (channelIds.isEmpty()) throw IllegalStateException("No subscribed channels")
                val uploadsByChannel = LinkedHashMap<String, Pair<String, String>>()
                channelIds.toList().chunked(50).forEach { group ->
                    val url = "https://www.googleapis.com/youtube/v3/channels?part=contentDetails,snippet&id=" +
                        URLEncoder.encode(group.joinToString(","), "UTF-8")
                    val json = fetchYoutubeJson(url, accessToken)
                    val items = json.optJSONArray("items") ?: return@forEach
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        val id = item.optString("id")
                        val uploads = item.optJSONObject("contentDetails")
                            ?.optJSONObject("relatedPlaylists")?.optString("uploads").orEmpty()
                        val title = item.optJSONObject("snippet")?.optString("title").orEmpty()
                        if (id.isNotBlank() && uploads.isNotBlank()) uploadsByChannel[id] = Pair(uploads, title)
                    }
                }

                val videos = java.util.Collections.synchronizedList(ArrayList<VideoItem>())
                val playlists = uploadsByChannel.entries.take(12).toList()
                playlists.chunked(4).forEach { batch ->
                    val latch = java.util.concurrent.CountDownLatch(batch.size)
                    batch.forEach { entry ->
                        executor.execute {
                            try {
                                val url = "https://www.googleapis.com/youtube/v3/playlistItems?part=snippet&playlistId=" +
                                    URLEncoder.encode(entry.value.first, "UTF-8") + "&maxResults=4"
                                val json = fetchYoutubeJson(url, accessToken)
                                val items = json.optJSONArray("items")
                                if (items != null) for (i in 0 until items.length()) {
                                    val snippet = items.optJSONObject(i)?.optJSONObject("snippet") ?: continue
                                    val videoId = snippet.optJSONObject("resourceId")?.optString("videoId").orEmpty()
                                    if (videoId.isBlank() || videoId == "null") continue
                                    val thumbs = snippet.optJSONObject("thumbnails")
                                    val thumb = thumbs?.optJSONObject("high")?.optString("url") ?: thumbs?.optJSONObject("medium")?.optString("url") ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
                                    videos.add(VideoItem(videoId, snippet.optString("title", "فيديو"), snippet.optString("channelTitle", entry.value.second), "", snippet.optString("publishedAt").take(10), thumb, snippet.optString("videoOwnerChannelId")))
                                }
                            } catch (_: Exception) {
                            } finally { latch.countDown() }
                        }
                    }
                    latch.await(12, java.util.concurrent.TimeUnit.SECONDS)
                }
                val ordered = synchronized(videos) {
                    videos.distinctBy { it.id }.sortedByDescending { it.age }.take(30)
                }
                runOnUiThread {
                    if (ticket != subscriptionFeedTicket || isFinishing || currentTab != "الرئيسية") return@runOnUiThread
                    if (youtubeAccessToken != accessToken) return@runOnUiThread
                    if (page.childCount > 1) page.removeViews(1, page.childCount - 1)
                    if (ordered.isEmpty()) {
                        addInfoCard(page, "لم نعثر على فيديوهات حديثة من قنوات اشتراكك.")
                    } else {
                        addInfoCard(page, "من ${channelIds.size} قناة تتابعها.")
                        ordered.forEach { addVideoCard(page, it) }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (ticket == subscriptionFeedTicket && !isFinishing && currentTab == "الرئيسية") {
                        if (e.message.orEmpty().contains("HTTP 401")) youtubeAccessToken = null
                        if (page.childCount > 1) page.removeViews(1, page.childCount - 1)
                        addInfoCard(page, "تعذر تحميل مقترحات الاشتراكات. يمكنك إعادة ربط حساب YouTube من صفحة الاشتراكات.")
                    }
                }
            }
        }
    }

    private fun fetchYoutubeJson(endpoint: String, accessToken: String): JSONObject {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Cache-Control", "no-cache, no-store")
                connection.setRequestProperty("Pragma", "no-cache")
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "{}")
            if (code !in 200..299) {
                val message = json.optJSONObject("error")?.optString("message").orEmpty()
                throw IllegalStateException("YouTube API HTTP $code: $message")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    private fun newFeedPage() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, 0, 0, dp(18))
    }

    private fun wrapScroll(page: View): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        setBackgroundColor(bg)
        addView(page)
    }

    private fun addCategoryChips(page: LinearLayout) {
        val horizontal = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setPadding(0, dp(2), 0, dp(10))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        listOf("الكل", "موسيقى", "مباشر", "ألعاب", "بودكاست", "رياضة", "أخبار", "تعليم").forEachIndexed { index, value ->
            val item = label(value, 13f, if (index == 0) Color.BLACK else white, index == 0).apply {
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(8), dp(16), dp(8))
                background = rounded(if (index == 0) white else chip, 9f)
                setOnClickListener { if (index != 0) searchVideos(value) }
            }
            row.addView(item, LinearLayout.LayoutParams(-2, dp(36)).apply {
                rightMargin = dp(8)
            })
        }
        horizontal.addView(row)
        page.addView(horizontal)
    }

    private fun addSectionTitle(page: LinearLayout, title: String) {
        page.addView(label(title, 19f, white, true).apply {
            setPadding(dp(14), dp(5), dp(14), dp(11))
        })
    }

    private fun addInfoCard(page: LinearLayout, text: String) {
        page.addView(label(text, 14f, muted).apply {
            setPadding(dp(16), dp(18), dp(16), dp(20))
        })
    }

    private fun searchVideos(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        rememberSearch(q)
        suggestionTicket++
        searchHandler.removeCallbacksAndMessages(null)
        suggestionsPanel.visibility = View.GONE
        // Hide the soft keyboard after submitting the search.
        searchBox.clearFocus()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
            .hideSoftInputFromWindow(searchBox.windowToken, 0)
        searchYoutubeResources(q, "video")
    }

    private fun requestSearchSuggestions(raw: String) {
        val query = raw.trim()
        suggestionTicket++
        val ticket = suggestionTicket
        searchHandler.removeCallbacksAndMessages(null)
        if (query.length < 2 || !searchBox.hasFocus() || !isSearchMode) {
            suggestionsPanel.removeAllViews()
            suggestionsPanel.visibility = View.GONE
            return
        }
        searchHandler.postDelayed({
            executor.execute {
                try {
                    val encoded = URLEncoder.encode(query, "UTF-8")
                    // Firefox-style endpoint returns plain JSON (not JSONP),
                    // and explicitly request UTF-8 so Arabic suggestions are
                    // never decoded using a server/default legacy charset.
                    val url = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=ar&gl=TR&q=$encoded")
                    val connection = url.openConnection() as HttpURLConnection
                    connection.connectTimeout = 7000
                    connection.readTimeout = 7000
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("Accept-Charset", "UTF-8")
                    connection.setRequestProperty("Accept-Language", "ar,en;q=0.8")
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                    val rawResponse = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    connection.disconnect()

                    val suggestions = ArrayList<String>()
                    val response = org.json.JSONArray(rawResponse)
                    val entries = response.optJSONArray(1)
                    if (entries != null) {
                        for (i in 0 until entries.length()) {
                            val value = entries.optString(i).trim()
                            if (value.isNotBlank() && value !in suggestions) suggestions.add(value)
                        }
                    }
                    runOnUiThread {
                        if (ticket != suggestionTicket || !isSearchMode ||
                            !searchBox.hasFocus() || searchBox.text.toString().trim() != query) return@runOnUiThread
                        suggestionsPanel.removeAllViews()
                        suggestions.take(7).forEachIndexed { index, suggestion ->
                            val row = LinearLayout(this).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                                setPadding(dp(15), dp(10), dp(15), dp(10))
                                isClickable = true
                                isFocusable = true
                                setOnClickListener {
                                    searchBox.setText(suggestion)
                                    searchBox.setSelection(suggestion.length)
                                    searchVideos(suggestion)
                                }
                            }
                            row.addView(label("⌕", 21f, muted).apply {
                                gravity = Gravity.CENTER
                                setPadding(0, 0, dp(14), 0)
                            })
                            row.addView(label(suggestion, 14f, white).apply {
                                maxLines = 1
                                ellipsize = android.text.TextUtils.TruncateAt.END
                                textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                            }, LinearLayout.LayoutParams(0, -2, 1f))
                            row.addView(label("↖", 17f, muted).apply { gravity = Gravity.CENTER })
                            suggestionsPanel.addView(row)
                            if (index < suggestions.take(7).lastIndex) {
                                suggestionsPanel.addView(View(this).apply { setBackgroundColor(0xFF303030.toInt()) },
                                    LinearLayout.LayoutParams(-1, dp(1)).apply {
                                        leftMargin = dp(50)
                                        rightMargin = dp(12)
                                    })
                            }
                        }
                        suggestionsPanel.visibility = if (suggestions.isEmpty()) View.GONE else View.VISIBLE
                    }
                } catch (_: Exception) {
                    runOnUiThread {
                        if (ticket == suggestionTicket) {
                            suggestionsPanel.removeAllViews()
                            suggestionsPanel.visibility = View.GONE
                        }
                    }
                }
            }
        }, 300L)
    }

    private fun searchYoutubeResources(query: String, type: String, order: String = "relevance", durationIndex: Int = 0, dateIndex: Int = 0) {
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            showNotice("البحث", "مفتاح YouTube Data API غير مضاف إلى إعدادات البناء.")
            return
        }
        val page = newFeedPage()
        val title = when (type) { "channel" -> "القنوات"; "playlist" -> "قوائم التشغيل"; else -> "الفيديوهات" }
        if (type != "video") addSectionTitle(page, "نتائج $title: $query")
        suggestionsPanel.visibility = View.GONE
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        miniBar.visibility = if (currentVideo != null) View.VISIBLE else View.GONE
        val encoded = URLEncoder.encode(query, "UTF-8")
        val duration = listOf("", "short", "medium", "long")[durationIndex.coerceIn(0, 3)]
        val publishedAfter = when (dateIndex) {
            1 -> java.time.Instant.now().minusSeconds(3600).toString()
            2 -> java.time.Instant.now().minusSeconds(86400).toString()
            3 -> java.time.Instant.now().minusSeconds(7 * 86400L).toString()
            4 -> java.time.Instant.now().minusSeconds(30 * 86400L).toString()
            5 -> java.time.Instant.now().minusSeconds(365 * 86400L).toString()
            else -> ""
        }
        val filters = (if (duration.isNotBlank() && type == "video") "&videoDuration=$duration" else "") +
            (if (publishedAfter.isNotBlank() && type == "video") "&publishedAfter=$publishedAfter" else "")
        val endpoint = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=$type&order=$order&maxResults=25&q=$encoded&regionCode=TR$filters&key=${BuildConfig.YOUTUBE_API_KEY}"
        val ticket = ++requestNumber
        executor.execute {
            try {
                val connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val json = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "{}")
                connection.disconnect()
                if (code !in 200..299) throw IllegalStateException("HTTP $code")
                val items = json.optJSONArray("items")
                val results = ArrayList<VideoItem>()
                if (items != null) for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val snippet = item.optJSONObject("snippet") ?: continue
                    val id = item.optJSONObject("id") ?: continue
                    val resourceId = when (type) {
                        "channel" -> id.optString("channelId")
                        "playlist" -> id.optString("playlistId")
                        else -> id.optString("videoId")
                    }
                    if (resourceId.isBlank() || resourceId == "null") continue
                    val thumbs = snippet.optJSONObject("thumbnails")
                    val thumbnail = thumbs?.optJSONObject("maxres")?.optString("url")
                        ?.takeIf { !it.isNullOrBlank() }
                        ?: thumbs?.optJSONObject("high")?.optString("url")
                            ?.takeIf { !it.isNullOrBlank() }
                        ?: thumbs?.optJSONObject("medium")?.optString("url").orEmpty()
                    val channelId = snippet.optString("channelId")
                    val published = snippet.optString("publishedAt").take(10)
                    results.add(
                        VideoItem(
                            resourceId,
                            snippet.optString("title", "YouTube"),
                            snippet.optString("channelTitle", "YouTube"),
                            "",
                            published,
                            thumbnail,
                            channelId
                        )
                    )
                }
                runOnUiThread {
                    if (ticket != requestNumber || isFinishing) return@runOnUiThread
                    if (results.isEmpty()) {
                        addInfoCard(page, "لا توجد نتائج مطابقة.")
                    } else if (type == "video") {
                        results.forEach { video -> addVideoCard(page, video) }
                    } else {
                        results.forEach { resultItem ->
                            page.addView(label("▶  " + resultItem.title + "\\n" + resultItem.channel, 14f, white, true).apply {
                                setPadding(dp(13), dp(13), dp(13), dp(13))
                                background = rounded(panel, 12f)
                                setOnClickListener {
                                    if (type == "channel") openChannel(resultItem.id, resultItem.title)
                                    else openPlaylist(resultItem.id, resultItem.title)
                                }
                            }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (ticket == requestNumber && !isFinishing) addInfoCard(page, "تعذر البحث الآن. تحقق من الاتصال وحصة YouTube API.")
                }
            }
        }
    }

    private var shortsVideos: List<VideoItem> = emptyList()
    private var shortsIndex = 0
    private var shortsHost: FrameLayout? = null
    private var shortsInfo: TextView? = null
    private var shortsLoadingTicket = 0
    private var shortsNextPageToken: String? = null
    private var shortsLoadingMore = false
    private val shortsLoadedIds = LinkedHashSet<String>()
    private val shortsQueries = listOf("#شورتس", "كوميديا عربية", "طبخ عربي", "رياضة عربية", "قرآن قصير", "تقنية بالعربية")
    private val shortsPageTokens = LinkedHashMap<String, String>()
    private val homeRecommendationQueries = listOf("ترند عربي", "تقنية بالعربية", "كوميديا عربية", "طبخ عربي", "رياضة عربية", "محتوى عربي")
    private val recommendationPrefs by lazy { getSharedPreferences("ypremium_recommendations", MODE_PRIVATE) }

    private fun readSeenIds(key: String): LinkedHashSet<String> =
        recommendationPrefs.getString(key, "").orEmpty().split("\\n")
            .filter { it.isNotBlank() }.toCollection(LinkedHashSet())

    private fun rememberSeenIds(key: String, ids: Collection<String>) {
        val merged = readSeenIds(key)
        ids.forEach { if (it.isNotBlank()) merged.add(it) }
        recommendationPrefs.edit().putString(key, merged.toList().takeLast(300).joinToString("\\n")).apply()
    }

    private fun mixRecommendationGroups(groups: List<List<VideoItem>>): List<VideoItem> {
        val result = LinkedHashMap<String, VideoItem>()
        val maxSize = groups.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxSize) {
            groups.forEach { group -> group.getOrNull(i)?.let { result.putIfAbsent(it.id, it) } }
        }
        return result.values.toList()
    }

    private fun recommendationCache(key: String): Pair<List<VideoItem>, String?>? {
        val raw = recommendationPrefs.getString("cache_$key", null) ?: return null
        return try {
            val json = JSONObject(raw)
            val items = json.optJSONArray("items") ?: return null
            val videos = ArrayList<VideoItem>()
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                videos.add(VideoItem(item.optString("id"), item.optString("title"),
                    item.optString("channel"), item.optString("views"), item.optString("age"),
                    item.optString("thumbnail"), item.optString("channelId")))
            }
            videos to json.optString("next").takeIf { it.isNotBlank() && it != "null" }
        } catch (_: Exception) { null }
    }

    private fun saveRecommendationCache(key: String, result: Pair<List<VideoItem>, String?>) {
        val items = org.json.JSONArray()
        result.first.forEach { video ->
            items.put(JSONObject().put("id", video.id).put("title", video.title)
                .put("channel", video.channel).put("views", video.views).put("age", video.age)
                .put("thumbnail", video.thumbnail).put("channelId", video.channelId))
        }
        recommendationPrefs.edit().putString("cache_$key",
            JSONObject().put("items", items).put("next", result.second ?: "").toString())
            .putLong("cache_time_$key", System.currentTimeMillis()).apply()
    }

    private fun takeRecommendationRequestSlot(): Boolean = synchronized(recommendationPrefs) {
        val now = System.currentTimeMillis()
        val start = recommendationPrefs.getLong("request_window_start", 0L)
        val count = if (now - start >= 24L * 60L * 60L * 1000L || now < start) 0
            else recommendationPrefs.getInt("request_window_count", 0)
        if (count >= 4) return@synchronized false
        recommendationPrefs.edit().putLong("request_window_start", if (count == 0) now else start)
            .putInt("request_window_count", count + 1).commit()
    }

    private fun loadCachedOrFetchRecommendation(query: String, cacheKey: String, pageToken: String? = null,
                                                 shortOnly: Boolean = false): Pair<List<VideoItem>, String?> {
        val cached = recommendationCache(cacheKey)
        val cachedAt = recommendationPrefs.getLong("cache_time_$cacheKey", 0L)
        val freshCache = cached != null && System.currentTimeMillis() - cachedAt < 12L * 60L * 60L * 1000L
        if (freshCache && pageToken == null) return cached!!
        if (!takeRecommendationRequestSlot()) {
            if (cached != null) return cached
            throw IllegalStateException("انتهت حصة طلبات المقترحات المؤقتة؛ ستُعاد المحاولة بعد تجددها.")
        }
        return try {
            fetchRecommendationGroup(query, pageToken, shortOnly).also {
                if (pageToken == null) saveRecommendationCache(cacheKey, it)
            }
        } catch (error: Exception) {
            if (cached != null) cached else throw error
        }
    }

    private fun fetchRecommendationGroup(query: String, pageToken: String? = null, shortOnly: Boolean = false): Pair<List<VideoItem>, String?> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val tokenPart = pageToken?.let { "&pageToken=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val shortPart = if (shortOnly) "&videoDuration=short" else ""
        val url = "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&order=relevance&relevanceLanguage=ar&maxResults=10&regionCode=TR$shortPart&q=$encoded$tokenPart&key=${BuildConfig.YOUTUBE_API_KEY}"
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10000
            connection.readTimeout = 12000
            connection.setRequestProperty("Accept", "application/json")
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "")
            if (code !in 200..299) {
                val message = json.optJSONObject("error")?.optString("message").orEmpty()
                throw IllegalStateException("Recommendation search failed: $message")
            }
            val videos = ArrayList<VideoItem>()
            val items = json.optJSONArray("items")
            if (items != null) for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val id = item.optJSONObject("id")?.optString("videoId").orEmpty()
                val snippet = item.optJSONObject("snippet") ?: continue
                if (id.isBlank() || id == "null") continue
                val thumbs = snippet.optJSONObject("thumbnails")
                val thumb = thumbs?.optJSONObject("high")?.optString("url")
                    ?: thumbs?.optJSONObject("medium")?.optString("url")
                    ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
                videos.add(VideoItem(id, snippet.optString("title", "فيديو"),
                    snippet.optString("channelTitle", "YouTube"), "",
                    snippet.optString("publishedAt").take(10), thumb, snippet.optString("channelId")))
            }
            val next = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
            return videos to next
        } finally {
            connection.disconnect()
        }
    }

    private fun loadRecommendedHome(page: LinearLayout) {
        val ticket = ++homeFeedTicket
        executor.execute {
            try {
                val queryIndex = recommendationPrefs.getInt("home_query_index", 0).mod(homeRecommendationQueries.size)
                val query = homeRecommendationQueries[queryIndex]
                recommendationPrefs.edit().putInt("home_query_index", (queryIndex + 1) % homeRecommendationQueries.size).apply()
                val result = loadCachedOrFetchRecommendation(query, "home_feed")
                val mixed = result.first
                val seen = readSeenIds("home_seen")
                val fresh = mixed.filterNot { it.id in seen }
                val selected = (if (fresh.isNotEmpty()) fresh else mixed).take(24)
                rememberSeenIds("home_seen", selected.map { it.id })
                runOnUiThread {
                    if (ticket != homeFeedTicket || isFinishing || currentTab != "الرئيسية") return@runOnUiThread
                    if (selected.isEmpty()) addInfoCard(page, "لم نعثر على فيديوهات جديدة. حاول التحديث لاحقاً.")
                    else selected.forEach { addVideoCard(page, it) }
                }
            } catch (error: Exception) {
                val detail = error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
                runOnUiThread {
                    if (ticket == homeFeedTicket && !isFinishing) {
                        addInfoCard(page, "تعذر تحميل المقترحات: $detail")
                    }
                }
            }
        }
    }

    private fun showShorts() {
        currentTab = "Shorts"
        playerExpanded = true
        miniBar.visibility = View.GONE
        val host = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        shortsHost = host
        shortsInfo = label("جارٍ تحميل مقاطع Shorts…", 15f, white, true).apply {
            gravity = Gravity.CENTER
        }
        host.addView(shortsInfo, FrameLayout.LayoutParams(-1, -1))
        contentArea.removeAllViews()
        contentArea.addView(host, FrameLayout.LayoutParams(-1, -1))
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            shortsInfo?.text = "يلزم إعداد مفتاح YouTube Data API لعرض Shorts."
            return
        }
        shortsVideos = emptyList()
        shortsLoadedIds.clear()
        shortsPageTokens.clear()
        shortsNextPageToken = null
        shortsLoadingMore = false
        loadShortsVideos(loadMore = false)
    }

    private fun loadShortsVideos(loadMore: Boolean = false) {
        if (shortsLoadingMore) return
        if (loadMore && shortsPageTokens.values.none { !it.isNullOrBlank() }) return
        val ticket = if (loadMore) shortsLoadingTicket else ++shortsLoadingTicket
        shortsLoadingMore = true
        executor.execute {
            try {
                val queryIndex = recommendationPrefs.getInt("shorts_query_index", 0).mod(shortsQueries.size)
                val query = shortsQueries[queryIndex]
                val token = if (loadMore) shortsPageTokens[query] else null
                val result = if (loadMore && token.isNullOrBlank()) emptyList<VideoItem>() to null
                    else loadCachedOrFetchRecommendation(query, "shorts_$queryIndex", token, shortOnly = true)
                val groups = listOf(query to result)
                val mixed = result.first
                val seen = readSeenIds("shorts_seen")
                val fresh = mixed.filterNot { it.id in seen || it.id in shortsLoadedIds }
                val selected = (if (fresh.isNotEmpty()) fresh else mixed.filterNot { it.id in shortsLoadedIds }).toMutableList()
                groups.forEach { (query, result) ->
                    result.second?.let { shortsPageTokens[query] = it } ?: shortsPageTokens.remove(query)
                }
                if (!loadMore) recommendationPrefs.edit()
                    .putInt("shorts_query_index", (queryIndex + 1) % shortsQueries.size).apply()
                val nextExists = shortsPageTokens.isNotEmpty()
                runOnUiThread {
                    if (ticket != shortsLoadingTicket || isFinishing || currentTab != "Shorts") return@runOnUiThread
                    shortsLoadingMore = false
                    shortsNextPageToken = if (nextExists) "multi-query" else null
                    selected.forEach { shortsLoadedIds.add(it.id) }
                    shortsVideos = if (loadMore) shortsVideos + selected else selected
                    if (shortsVideos.isEmpty()) {
                        shortsInfo?.text = "لم نعثر على مقاطع جديدة. حاول لاحقاً."
                    } else if (!loadMore) {
                        shortsIndex = 0
                        showShortAt(0)
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (ticket == shortsLoadingTicket && !isFinishing && currentTab == "Shorts") {
                        shortsLoadingMore = false
                        if (shortsVideos.isEmpty()) shortsInfo?.text = "تعذر تحميل المقترحات. تحقق من الإنترنت ومفتاح API."
                    }
                }
            }
        }
    }

    private fun durationSeconds(value: String): Int {
        val match = Regex("PT(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?").matchEntire(value) ?: return 0
        val hours = match.groupValues[1].toIntOrNull() ?: 0
        val minutes = match.groupValues[2].toIntOrNull() ?: 0
        val seconds = match.groupValues[3].toIntOrNull() ?: 0
        return hours * 3600 + minutes * 60 + seconds
    }

    private fun showShortAt(index: Int) {
        if (shortsVideos.isEmpty() || index !in shortsVideos.indices) return
        shortsIndex = index
        if (index >= shortsVideos.lastIndex - 3 && !shortsNextPageToken.isNullOrBlank()) {
            loadShortsVideos(loadMore = true)
        }
        val video = shortsVideos[index]
        currentVideo = video
        usingWatchPageTest = false
        rememberVideo(video)
        rememberSeenIds("shorts_seen", listOf(video.id))
        playerExpanded = true
        miniBar.visibility = View.GONE
        val host = shortsHost ?: return
        host.removeAllViews()
        val web = ensurePlayer()
        movePlayerTo(null)
        host.addView(web, FrameLayout.LayoutParams(-1, -1))

        val topShade = label("‹  Shorts", 18f, white, true).apply {
            setPadding(dp(16), dp(16), dp(16), dp(16))
            setShadowLayer(5f, 1f, 1f, Color.BLACK)
            setOnClickListener { selectTab("الرئيسية") }
        }
        host.addView(topShade, FrameLayout.LayoutParams(-1, dp(58), Gravity.TOP))

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(8), dp(86), dp(20))
            setBackgroundColor(0x33000000)
        }
        details.addView(label(video.title, 15f, white, true).apply { maxLines = 3 })
        details.addView(label("@${video.channel}", 13f, white).apply {
            setPadding(0, dp(7), 0, 0)
        })
        host.addView(details, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(8), dp(5), dp(18))
        }
        listOf("♡", "تعليق", "↗", "⋮").forEach { symbol ->
            actions.addView(label(symbol, 23f, white, true).apply {
                gravity = Gravity.CENTER
                setShadowLayer(5f, 1f, 1f, Color.BLACK)
                setPadding(dp(8), dp(12), dp(8), dp(12))
                setOnClickListener {
                    if (symbol == "↗") {
                        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, "https://www.youtube.com/shorts/${video.id}")
                        }
                        startActivity(android.content.Intent.createChooser(send, "مشاركة المقطع"))
                    } else if (symbol == "♡") {
                        rateVideo(video.id)
                    } else if (symbol == "تعليق") {
                        openVideo(video)
                    } else {
                        showPlaylistPicker(video)
                    }
                }
            })
        }
        host.addView(actions, FrameLayout.LayoutParams(dp(68), -2, Gravity.END or Gravity.BOTTOM))

        var downY = 0f
        web.setOnTouchListener { _, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> downY = event.y
                android.view.MotionEvent.ACTION_UP -> {
                    val delta = downY - event.y
                    if (kotlin.math.abs(delta) > dp(75)) {
                        if (delta > 0 && shortsIndex < shortsVideos.lastIndex) {
                            showShortAt(shortsIndex + 1)
                        } else if (delta > 0 && shortsIndex == shortsVideos.lastIndex) {
                            loadShortsVideos(loadMore = true)
                        } else if (delta < 0 && shortsIndex > 0) {
                            showShortAt(shortsIndex - 1)
                        }
                    }
                }
            }
            false
        }
        loadEmbeddedVideo(video.id)
    }

    private fun loadVideoList(endpoint: String, page: LinearLayout) {
        val ticket = ++homeFeedTicket
        executor.execute {
            var connection: HttpURLConnection? = null
            try {
                connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
                val json = JSONObject(body)
                val items = json.optJSONArray("items")
                val videos = ArrayList<VideoItem>()
                if (items != null) {
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        val snippet = item.optJSONObject("snippet") ?: continue
                        val idObject = item.optJSONObject("id")
                        val id = idObject?.optString("videoId")?.takeIf { !it.isNullOrBlank() && it != "null" }
                            ?: item.optString("id").takeIf { it.isNotBlank() && it != "null" }
                            ?: continue
                        val thumbs = snippet.optJSONObject("thumbnails")
                        val thumb = thumbs?.optJSONObject("maxres")?.optString("url")
                            ?: thumbs?.optJSONObject("high")?.optString("url")
                            ?: thumbs?.optJSONObject("medium")?.optString("url")
                            ?: thumbs?.optJSONObject("default")?.optString("url").orEmpty()
                        val stats = item.optJSONObject("statistics")
                        videos.add(
                            VideoItem(
                                id,
                                snippet.optString("title", "فيديو"),
                                snippet.optString("channelTitle", "YouTube"),
                                stats?.optString("viewCount").orEmpty(),
                                snippet.optString("publishedAt").take(10),
                                thumb,
                                snippet.optString("channelId")
                            )
                        )
                    }
                }
                runOnUiThread {
                    if (ticket != homeFeedTicket || isFinishing) return@runOnUiThread
                    if (videos.isEmpty()) {
                        addInfoCard(page, "لم نعثر على نتائج. تحقق من اتصال الإنترنت وحصة YouTube API.")
                    } else {
                        videos.forEach { addVideoCard(page, it) }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (ticket == homeFeedTicket && !isFinishing) {
                        addInfoCard(page, "تعذر تحميل الفيديوهات. تحقق من الإنترنت ومفتاح API.")
                    }
                }
            } finally {
                connection?.disconnect()
            }
        }
    }

    private fun addVideoCard(page: LinearLayout, video: VideoItem) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(14))
        }
        val image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(chip, 12f)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(-1, dp(210))
            contentDescription = video.title
        }
        card.addView(image)
        image.post {
            val availableWidth = image.width
            if (availableWidth > 0) {
                val targetHeight = (availableWidth * 9f / 16f).toInt()
                image.layoutParams = image.layoutParams.apply { height = targetHeight }
            }
        }
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(12), dp(9), dp(12), 0)
            gravity = Gravity.TOP
        }
        val avatar = TextView(this).apply {
            text = video.channel.take(1).uppercase()
            textSize = 16f
            setTextColor(white)
            gravity = Gravity.CENTER
            background = rounded(0xFF454545.toInt(), 24f)
        }
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textColumn.addView(label(video.title, 14f, white, true).apply {
            maxLines = 2
            textSize = 15f
            setPadding(dp(10), 0, dp(4), dp(5))
        })
        val metadata = buildString {
            append(video.channel)
            if (video.views.isNotBlank()) append("  •  ").append(formatViews(video.views)).append(" مشاهدة")
            if (video.age.isNotBlank()) append("  •  ").append(video.age)
        }
        textColumn.addView(label(metadata, 11f, muted).apply {
            setPadding(dp(10), 0, dp(4), 0)
            maxLines = 1
        })
        details.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
        details.addView(label("⋮", 20f, muted).apply {
            gravity = Gravity.TOP
            setPadding(dp(10), 0, dp(6), 0)
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle(video.title)
                    .setItems(arrayOf("مشاهدة لاحقاً", "إضافة إلى قائمة تشغيل", "مشاركة", "فتح القناة")) { _, which ->
                        when (which) {
                            0 -> {
                                val saved = toggleWatchLater(video)
                                showNotice(if (saved) "أُضيف إلى المشاهدة لاحقاً" else "أُزيل من المشاهدة لاحقاً", video.title)
                            }
                            1 -> showPlaylistPicker(video)
                            2 -> {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=${video.id}")
                                }
                                startActivity(Intent.createChooser(send, "مشاركة الفيديو"))
                            }
                            3 -> openChannel(video.channelId, video.channel)
                        }
                    }
                    .show()
            }
        })
        card.addView(details)
        card.setOnClickListener { openVideo(video) }
        image.setOnClickListener { openVideo(video) }
        page.addView(card)
        if (video.thumbnail.isNotBlank()) {
            executor.execute {
                try {
                    val conn = URL(video.thumbnail).openConnection()
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    val bitmap = BitmapFactory.decodeStream(conn.getInputStream())
                    runOnUiThread { if (bitmap != null && !isFinishing) image.setImageBitmap(bitmap) }
                } catch (_: Exception) { }
            }
        }
    }

    private fun formatViews(raw: String): String = try {
        val value = raw.toLong()
        when {
            value >= 1_000_000 -> String.format("%.1f مليون", value / 1_000_000.0)
            value >= 1_000 -> String.format("%.1f ألف", value / 1_000.0)
            else -> value.toString()
        }
    } catch (_: Exception) { "" }


    private fun youtubeApiCall(path: String, method: String = "GET", body: JSONObject? = null): Pair<Int, JSONObject> {
        val token = youtubeAccessToken ?: throw IllegalStateException("يجب ربط حساب YouTube أولاً.")
        val connection = (URL("https://www.googleapis.com/youtube/v3/$path").openConnection() as HttpURLConnection)
        try {
            connection.requestMethod = method
            connection.connectTimeout = 12000
            connection.readTimeout = 15000
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "{}")
            return code to json
        } finally { connection.disconnect() }
    }

    private fun rateVideo(videoId: String) {
        if (youtubeAccessToken.isNullOrBlank()) { requestYoutubeAuthorization(); return }
        executor.execute {
            try {
                val (code, _) = youtubeApiCall("videos/rate?id=${URLEncoder.encode(videoId, "UTF-8")}&rating=like", "POST")
                runOnUiThread {
                    showNotice(if (code in 200..299) "تم تسجيل الإعجاب" else "تعذر تسجيل الإعجاب",
                        if (code == 204) "أُرسل الإعجاب إلى YouTube." else "رمز الاستجابة: $code. قد تحتاج إعادة منح الصلاحية.")
                }
            } catch (e: Exception) { runOnUiThread { showNotice("الإعجاب", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun subscribeToChannel(channelId: String) {
        if (channelId.isBlank()) { showNotice("الاشتراك", "معرّف القناة غير متاح لهذا الفيديو."); return }
        if (youtubeAccessToken.isNullOrBlank()) { requestYoutubeAuthorization(); return }
        executor.execute {
            try {
                val body = JSONObject().put("snippet", JSONObject().put("resourceId",
                    JSONObject().put("kind", "youtube#channel").put("channelId", channelId)))
                val (code, json) = youtubeApiCall("subscriptions?part=snippet", "POST", body)
                runOnUiThread {
                    showNotice(if (code in 200..299) "تم الاشتراك" else "تعذر الاشتراك",
                        if (code in 200..299) "أصبحت مشتركاً في القناة." else json.optJSONObject("error")?.optString("message") ?: "HTTP $code")
                }
            } catch (e: Exception) { runOnUiThread { showNotice("الاشتراك", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun loadVideoComments(videoId: String, target: LinearLayout) {
        val token = youtubeAccessToken ?: return
        executor.execute {
            try {
                val (code, json) = youtubeApiCall("commentThreads?part=snippet,replies&videoId=${URLEncoder.encode(videoId, "UTF-8")}&maxResults=15&order=relevance")
                val rows = mutableListOf<Pair<String, String>>()
                if (code in 200..299) {
                    val items = json.optJSONArray("items")
                    for (i in 0 until (items?.length() ?: 0)) {
                        val top = items!!.optJSONObject(i)?.optJSONObject("snippet")?.optJSONObject("topLevelComment")?.optJSONObject("snippet") ?: continue
                        rows.add(top.optString("authorDisplayName") to top.optString("textDisplay"))
                    }
                }
                runOnUiThread {
                    if (target.parent == null) return@runOnUiThread
                    target.removeAllViews()
                    if (code !in 200..299) target.addView(label("تعذر جلب التعليقات. قد تكون مغلقة أو تتطلب صلاحية إضافية.", 12f, muted))
                    else if (rows.isEmpty()) target.addView(label("لا توجد تعليقات ظاهرة.", 12f, muted))
                    rows.forEach { (author, comment) ->
                        target.addView(label("$author\\n$comment", 13f, white).apply { setPadding(dp(8), dp(8), dp(8), dp(8)) })
                    }
                }
            } catch (_: Exception) { runOnUiThread { if (target.parent != null) target.addView(label("تعذر تحميل التعليقات.", 12f, muted)) } }
        }
    }

    private fun postVideoComment(videoId: String, comment: String, target: LinearLayout) {
        if (comment.isBlank()) return
        if (youtubeAccessToken.isNullOrBlank()) { requestYoutubeAuthorization(); return }
        executor.execute {
            try {
                val snippet = JSONObject().put("videoId", videoId).put("topLevelComment",
                    JSONObject().put("snippet", JSONObject().put("textOriginal", comment)))
                val (code, json) = youtubeApiCall("commentThreads?part=snippet", "POST", JSONObject().put("snippet", snippet))
                runOnUiThread {
                    if (code in 200..299) {
                        showNotice("تم نشر التعليق", "أُرسل تعليقك إلى YouTube.")
                        loadVideoComments(videoId, target)
                    } else showNotice("تعذر نشر التعليق", json.optJSONObject("error")?.optString("message") ?: "HTTP $code")
                }
            } catch (e: Exception) { runOnUiThread { showNotice("التعليقات", e.message ?: "تعذر الاتصال") } }
        }
    }


    private fun showPlaylistPicker(video: VideoItem) {
        if (youtubeAccessToken.isNullOrBlank()) { requestYoutubeAuthorization(); return }
        executor.execute {
            try {
                val (code, json) = youtubeApiCall("playlists?part=snippet&mine=true&maxResults=50")
                val choices = mutableListOf<Pair<String, String>>()
                val items = json.optJSONArray("items")
                if (code in 200..299 && items != null) for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    choices.add(item.optString("id") to item.optJSONObject("snippet")?.optString("title").orEmpty())
                }
                runOnUiThread {
                    if (code !in 200..299) {
                        showNotice("قوائم التشغيل", json.optJSONObject("error")?.optString("message") ?: "تعذر تحميل القوائم.")
                        return@runOnUiThread
                    }
                    val labels = choices.map { it.second }.toMutableList().apply { add("＋ إنشاء قائمة جديدة") }
                    AlertDialog.Builder(this)
                        .setTitle("إضافة إلى قائمة تشغيل")
                        .setItems(labels.toTypedArray()) { _, which ->
                            if (which == choices.size) promptCreatePlaylist(video)
                            else addVideoToPlaylist(video.id, choices[which].first)
                        }.setNegativeButton("إلغاء", null).show()
                }
            } catch (e: Exception) { runOnUiThread { showNotice("قوائم التشغيل", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun promptCreatePlaylist(video: VideoItem) {
        val input = EditText(this).apply { hint = "اسم قائمة التشغيل"; setTextColor(white) }
        AlertDialog.Builder(this).setTitle("إنشاء قائمة تشغيل")
            .setView(input).setNegativeButton("إلغاء", null)
            .setPositiveButton("إنشاء وإضافة") { _, _ ->
                val title = input.text.toString().trim()
                if (title.isNotBlank()) createPlaylist(title, video.id)
            }.show()
    }

    private fun createPlaylist(title: String, videoId: String) {
        executor.execute {
            try {
                val body = JSONObject().put("snippet", JSONObject().put("title", title))
                    .put("status", JSONObject().put("privacyStatus", "private"))
                val (code, json) = youtubeApiCall("playlists?part=snippet,status", "POST", body)
                val playlistId = json.optString("id")
                if (code in 200..299 && playlistId.isNotBlank()) addVideoToPlaylist(videoId, playlistId)
                else runOnUiThread { showNotice("إنشاء قائمة", json.optJSONObject("error")?.optString("message") ?: "HTTP $code") }
            } catch (e: Exception) { runOnUiThread { showNotice("إنشاء قائمة", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun addVideoToPlaylist(videoId: String, playlistId: String) {
        executor.execute {
            try {
                val body = JSONObject().put("snippet", JSONObject()
                    .put("playlistId", playlistId)
                    .put("resourceId", JSONObject().put("kind", "youtube#video").put("videoId", videoId)))
                val (code, json) = youtubeApiCall("playlistItems?part=snippet", "POST", body)
                runOnUiThread {
                    showNotice(if (code in 200..299) "أُضيف إلى قائمة التشغيل" else "تعذرت الإضافة",
                        if (code in 200..299) "تم حفظ الفيديو في حساب YouTube." else json.optJSONObject("error")?.optString("message") ?: "HTTP $code")
                }
            } catch (e: Exception) { runOnUiThread { showNotice("قوائم التشغيل", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun openVideo(video: VideoItem) {
        // Leaving search results for a selected video must close the entire
        // search UI, not merely hide the suggestion list or keyboard.
        exitSearchMode()
        suggestionsPanel.removeAllViews()
        suggestionsPanel.visibility = View.GONE
        currentVideo = video
        rememberVideo(video)
        playerExpanded = true
        miniBar.visibility = View.GONE
        miniTitle.text = video.title
        val web = ensurePlayer()
        movePlayerTo(null)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        val playerFrame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(web, FrameLayout.LayoutParams(-1, -1))
        }
        // Restore the previous embedded YouTube IFrame player.
        usingWatchPageTest = false
        page.addView(playerFrame, LinearLayout.LayoutParams(-1, dp(224)))
        page.addView(label(video.title, 17f, white, true).apply {
            setPadding(dp(14), dp(12), dp(14), dp(4))
        })
        page.addView(label("فيديو على YouTube  •  ${video.channel}", 12f, muted).apply {
            setPadding(dp(14), 0, dp(14), dp(10))
        })
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(5), dp(8), dp(10))
        }
        val actionItems = listOf(
            label("♡ إعجاب", 12f, white, true).apply {
                gravity = Gravity.CENTER; background = rounded(chip, 22f)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setOnClickListener { rateVideo(video.id) }
            },
            label("↗ مشاركة", 12f, white, true).apply {
                gravity = Gravity.CENTER; background = rounded(chip, 22f)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setOnClickListener {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "https://www.youtube.com/watch?v=${video.id}")
                    }
                    startActivity(Intent.createChooser(send, "مشاركة الفيديو"))
                }
            },
            label(if (isInWatchLater(video.id)) "✓ محفوظ" else "▣ لاحقاً", 12f, white, true).apply {
                gravity = Gravity.CENTER; background = rounded(chip, 22f)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setOnClickListener {
                    val saved = toggleWatchLater(video)
                    text = if (saved) "✓ محفوظ" else "▣ لاحقاً"
                    showNotice(if (saved) "أُضيف إلى المشاهدة لاحقاً" else "أُزيل من المشاهدة لاحقاً", video.title)
                }
            }
        )
        actionItems.forEach { action ->
            actions.addView(action, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginStart = dp(4); marginEnd = dp(4)
            })
        }
        page.addView(label("＋ إضافة إلى قائمة تشغيل", 13f, white, true).apply {
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setOnClickListener { showPlaylistPicker(video) }
        })
        page.addView(actions)

        val channelRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        channelRow.addView(label("●", 26f, 0xFFBDBDBD.toInt()).apply {
            setOnClickListener { openChannel(video.channelId, video.channel) }
        })
        val channelInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        channelInfo.addView(label(video.channel, 14f, white, true).apply {
            setOnClickListener { openChannel(video.channelId, video.channel) }
        })
        channelInfo.addView(label("قناة YouTube", 11f, muted))
        channelRow.addView(channelInfo, LinearLayout.LayoutParams(0, -2, 1f))
        channelRow.addView(label("اشتراك", 13f, Color.BLACK, true).apply {
            background = rounded(white, 22f)
            setPadding(dp(15), dp(8), dp(15), dp(8))
            setOnClickListener { subscribeToChannel(video.channelId) }
        })
        page.addView(channelRow)
        page.addView(label("فتح القناة", 12f, muted).apply {
            setPadding(dp(14), dp(4), dp(14), dp(8))
            setOnClickListener { openChannel(video.channelId, video.channel) }
        })
        page.addView(label("التعليقات", 16f, white, true).apply {
            setPadding(dp(14), dp(15), dp(14), dp(6))
        })
        val commentsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, dp(14), dp(18)) }
        val commentInput = EditText(this).apply {
            hint = "اكتب تعليقاً…"
            setTextColor(white); setHintTextColor(muted); setSingleLine(false)
            minLines = 1; maxLines = 3
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = rounded(chip, 10f)
        }
        page.addView(commentInput, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), 0, dp(14), dp(8)) })
        page.addView(label("نشر التعليق", 13f, Color.BLACK, true).apply {
            gravity = Gravity.CENTER; background = rounded(white, 20f)
            setPadding(dp(16), dp(9), dp(16), dp(9))
            setOnClickListener { postVideoComment(video.id, commentInput.text.toString(), commentsBox); commentInput.text.clear() }
        }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(14), 0, dp(14), dp(8)) })
        page.addView(commentsBox)
        if (youtubeAccessToken != null) loadVideoComments(video.id, commentsBox)
        else commentsBox.addView(label("اربط حساب YouTube لعرض التعليقات وكتابتها.", 12f, muted))
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        loadEmbeddedVideo(video.id)
    }

    private fun ensurePlayer(): WebView {
        val existing = playerWeb
        if (existing != null) return existing
        val web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            // Keep the official YouTube watch page inside the app WebView.
            // Restrict unnecessary WebView capabilities while preserving playback,
            // browser storage, and YouTube's required third-party cookies.
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = true
            }
            val zoomDetector = ScaleGestureDetector(this@MainActivity, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    playerZoom = (playerZoom * detector.scaleFactor).coerceIn(1f, 2.5f)
                    scaleX = playerZoom
                    scaleY = playerZoom
                    return true
                }
            })
            setOnTouchListener { _, event ->
                zoomDetector.onTouchEvent(event)
                zoomDetector.isInProgress
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (view == null) { callback?.onCustomViewHidden(); return }
                    if (customPlayerView != null) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    customPlayerView = view
                    customPlayerCallback = callback
                    previousSystemUiVisibility = window.decorView.systemUiVisibility
                    previousOrientation = requestedOrientation
                    (window.decorView as? FrameLayout)?.addView(view, FrameLayout.LayoutParams(-1, -1))
                    window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                        or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
                    requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                }

                override fun onHideCustomView() {
                    hideCustomPlayerView()
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    super.onReceivedTitle(view, title)
                    if (title != null && title.startsWith("YT_ERROR_")) {
                        val code = title.removePrefix("YT_ERROR_")
                        runOnUiThread {
                            showNotice("تعذر تشغيل الفيديو", "مشغل YouTube أعاد رمز الخطأ $code. قد يكون الفيديو غير قابل للتضمين أو أن YouTube رفض تعريف التطبيق.")
                        }
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) {
                        runOnUiThread {
                            showNotice("تعذر تشغيل الفيديو", "تحقق من الاتصال. بعض الفيديوهات يمنع أصحابها تشغيلها داخل مشغلات خارج YouTube.")
                        }
                    }
                }
            }
        }
        playerWeb = web
        return web
    }

    private fun hideCustomPlayerView() {
        val view = customPlayerView ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        customPlayerView = null
        window.decorView.systemUiVisibility = previousSystemUiVisibility
        requestedOrientation = previousOrientation
        customPlayerCallback?.onCustomViewHidden()
        customPlayerCallback = null
    }

    private fun loadEmbeddedVideo(videoId: String) {
        val autoplayEnabled = getSharedPreferences("ypremium_settings", MODE_PRIVATE).getBoolean("autoplay", true)
        val autoplayFlag = if (autoplayEnabled) 1 else 0
        val captionsFlag = if (getSharedPreferences("ypremium_settings", MODE_PRIVATE).getBoolean("captions", false)) 1 else 0
        val readyAction = if (autoplayEnabled) "e.target.playVideo();" else ""
        val html = """
            <!doctype html><html><head>
            <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1">
            <meta name="referrer" content="origin">
            <style>html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden}
            #player{position:absolute;inset:0;width:100%;height:100%}</style>
            </head><body><div id="player"></div>
            <script>
            var tag=document.createElement('script');
            tag.src='https://www.youtube.com/iframe_api';
            document.head.appendChild(tag);
            var player;
            function onYouTubeIframeAPIReady(){
              player=new YT.Player('player',{
                width:'100%',height:'100%',videoId:'$videoId',
                playerVars:{playsinline:1,controls:1,rel:0,iv_load_policy:3,cc_load_policy:$captionsFlag,autoplay:$autoplayFlag,origin:'https://ahmedmilla0006-hash.github.io'},
                events:{onReady:function(e){$readyAction},
                onError:function(e){document.title='YT_ERROR_'+e.data;}}
              });
            }
            </script></body></html>
        """.trimIndent()
        // Use the app HTTPS origin as the embedded player's client identity.
        playerWeb?.loadDataWithBaseURL("https://ahmedmilla0006-hash.github.io/", html, "text/html", "UTF-8", null)
    }

    private fun movePlayerTo(host: FrameLayout?) {
        val web = playerWeb ?: return
        (web.parent as? ViewGroup)?.removeView(web)
        if (host != null) host.addView(web, FrameLayout.LayoutParams(-1, -1))
    }

    private fun minimizePlayer() {
        val video = currentVideo ?: return
        playerExpanded = false
        miniTitle.text = video.title
        contentArea.removeAllViews()
        when (currentTab) {
            "Shorts" -> showShorts()
            "الاشتراكات" -> showSubscriptionsPage()
            "أنت" -> showAccountPage()
            "المكتبة" -> showLibraryPage()
            else -> showHome()
        }
        miniHost.removeAllViews()
        movePlayerTo(miniHost)
        miniBar.visibility = View.VISIBLE
    }

    private fun expandPlayer() {
        val video = currentVideo ?: return
        playerExpanded = true
        openVideo(video)
    }

    private fun closePlayer() {
        playerWeb?.stopLoading()
        playerWeb?.loadUrl("about:blank")
        (playerWeb?.parent as? ViewGroup)?.removeView(playerWeb)
        playerWeb?.destroy()
        playerWeb = null
        currentVideo = null
        miniBar.visibility = View.GONE
        playerExpanded = false
        showHome()
    }



    private fun unsubscribe(subscriptionId: String) {
        if (subscriptionId.isBlank()) return
        executor.execute {
            try {
                val (code, json) = youtubeApiCall("subscriptions?id=${URLEncoder.encode(subscriptionId, "UTF-8")}", "DELETE")
                runOnUiThread {
                    showNotice(if (code in 200..299) "تم إلغاء الاشتراك" else "تعذر إلغاء الاشتراك",
                        if (code in 200..299) "تم تحديث اشتراكات حسابك." else json.optJSONObject("error")?.optString("message") ?: "HTTP $code")
                    if (code in 200..299) showSubscriptionsPage()
                }
            } catch (e: Exception) { runOnUiThread { showNotice("الاشتراكات", e.message ?: "تعذر الاتصال") } }
        }
    }

    private fun openPlaylist(playlistId: String, title: String) {
        val page = newFeedPage()
        addSectionTitle(page, title)
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        executor.execute {
            try {
                val (code, json) = youtubeApiCall("playlistItems?part=snippet,contentDetails&playlistId=${URLEncoder.encode(playlistId, "UTF-8")}&maxResults=50")
                val videos = mutableListOf<VideoItem>()
                val items = json.optJSONArray("items")
                if (code in 200..299 && items != null) for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    val sn = item.optJSONObject("snippet") ?: continue
                    val resource = sn.optJSONObject("resourceId")
                    val id = resource?.optString("videoId").orEmpty()
                    if (id.isBlank()) continue
                    val thumbs = sn.optJSONObject("thumbnails")
                    val thumb = thumbs?.optJSONObject("high")?.optString("url")
                        ?: thumbs?.optJSONObject("medium")?.optString("url").orEmpty()
                    videos.add(VideoItem(id, sn.optString("title"), sn.optString("channelTitle"),
                        "", "", thumb, sn.optString("videoOwnerChannelId")))
                }
                runOnUiThread {
                    if (code !in 200..299) addInfoCard(page, json.optJSONObject("error")?.optString("message") ?: "تعذر تحميل القائمة.")
                    else if (videos.isEmpty()) addInfoCard(page, "هذه القائمة لا تحتوي فيديوهات ظاهرة.")
                    else videos.forEach { addVideoCard(page, it) }
                }
            } catch (e: Exception) { runOnUiThread { addInfoCard(page, e.message ?: "تعذر تحميل القائمة.") } }
        }
    }

    private fun loadMyPlaylists(target: LinearLayout) {
        if (youtubeAccessToken.isNullOrBlank()) {
            target.addView(label("اربط حساب YouTube لعرض قوائم التشغيل.", 12f, muted))
            return
        }
        executor.execute {
            try {
                val (code, json) = youtubeApiCall("playlists?part=snippet,contentDetails&mine=true&maxResults=50")
                val rows = mutableListOf<Pair<String, String>>()
                val items = json.optJSONArray("items")
                if (code in 200..299 && items != null) for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: continue
                    rows.add(item.optString("id") to item.optJSONObject("snippet")?.optString("title").orEmpty())
                }
                runOnUiThread {
                    if (target.parent == null) return@runOnUiThread
                    if (code !in 200..299) target.addView(label("تعذر جلب قوائم YouTube.", 12f, muted))
                    else if (rows.isEmpty()) target.addView(label("لا توجد قوائم تشغيل في حسابك.", 12f, muted))
                    rows.forEach { (id, title) ->
                        target.addView(label("▤  $title", 14f, white).apply {
                            setPadding(dp(10), dp(10), dp(10), dp(10))
                            setOnClickListener { openPlaylist(id, title) }
                        })
                    }
                }
            } catch (_: Exception) { runOnUiThread { if (target.parent != null) target.addView(label("تعذر تحميل قوائم التشغيل.", 12f, muted)) } }
        }
    }

    private fun openChannel(channelId: String, channelName: String) {
        if (channelId.isBlank()) { showNotice("القناة", "معرّف القناة غير متاح."); return }
        val page = newFeedPage()
        addSectionTitle(page, channelName)
        addInfoCard(page, "أحدث فيديوهات القناة")
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        loadVideoList("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&channelId=${URLEncoder.encode(channelId, "UTF-8")}&order=date&maxResults=25&key=${BuildConfig.YOUTUBE_API_KEY}", page)
    }

    private fun showSubscriptionsPage() {
        val page = newFeedPage()
        addSectionTitle(page, "اشتراكاتك على YouTube")
        subscriptionsStatus = label(
            "لإظهار القنوات التي اشتركت بها، امنح التطبيق إذن قراءة الاشتراكات من حساب YouTube.",
            13f, muted
        ).apply { setPadding(dp(16), dp(8), dp(16), dp(14)) }
        page.addView(subscriptionsStatus)
        val refresh = label(
            if (youtubeAccessToken.isNullOrBlank()) "ربط حساب YouTube وعرض الاشتراكات" else "تحديث الاشتراكات",
            14f, Color.BLACK, true
        ).apply {
            gravity = Gravity.CENTER
            background = rounded(white, 24f)
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setOnClickListener {
                val token = youtubeAccessToken
                if (token.isNullOrBlank()) requestYoutubeAuthorization()
                else loadYoutubeSubscriptions(token)
            }
        }
        page.addView(refresh, LinearLayout.LayoutParams(-1, dp(48)).apply {
            setMargins(dp(14), 0, dp(14), dp(12))
        })
        subscriptionsList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(4), dp(12), dp(16))
        }
        page.addView(subscriptionsList)
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        if (currentVideo != null && !playerExpanded) miniBar.visibility = View.VISIBLE
        youtubeAccessToken?.let { loadYoutubeSubscriptions(it) }
    }

    // Reuse an already-granted YouTube permission on app launch without showing consent UI.
    private fun restoreYoutubeAuthorizationSilently() {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(youtubeReadonlyScope, youtubeWriteScope))
            .build()
        authorizationClient.authorize(request)
            .addOnSuccessListener { result ->
                if (!result.hasResolution()) {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        youtubeAccessToken = token
                        if (currentTab == "الرئيسية") showHome()
                    }
                }
                // If Google requires a new consent screen, wait for the user to tap Connect.
            }
    }

    private fun requestYoutubeAuthorization() {
        subscriptionsStatus?.text = "بانتظار موافقتك على صلاحية قراءة اشتراكات YouTube…"
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(youtubeReadonlyScope, youtubeWriteScope))
            .build()
        authorizationClient.authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    try {
                        startIntentSenderForResult(
                            result.pendingIntent!!.intentSender,
                            youtubeAuthorizationRequestCode,
                            null, 0, 0, 0
                        )
                    } catch (_: android.content.IntentSender.SendIntentException) {
                        subscriptionsStatus?.text = "تعذر فتح نافذة إذن YouTube. حاول مرة أخرى."
                    }
                } else {
                    val token = result.accessToken
                    if (token.isNullOrBlank()) {
                        subscriptionsStatus?.text = "لم يصل رمز الوصول من Google. حاول منح الإذن مجدداً."
                    } else {
                        youtubeAccessToken = token
                        loadYoutubeSubscriptions(token)
                        if (currentTab == "الرئيسية") showHome()
                    }
                }
            }
            .addOnFailureListener {
                subscriptionsStatus?.text =
                    "تعذر طلب صلاحية YouTube. تحقق من إعداد OAuth واتصال الإنترنت ثم حاول مجدداً."
            }
    }

    private fun loadYoutubeSubscriptions(accessToken: String) {
        subscriptionsStatus?.text = "جارٍ تحميل اشتراكات قنواتك…"
        subscriptionsList?.removeAllViews()
        executor.execute {
            var connection: HttpURLConnection? = null
            val subscriptions = ArrayList<JSONObject>()
            var errorMessage: String? = null
            var pageToken: String? = null
            var pageCount = 0
            try {
                do {
                    val query = buildString {
                        append("https://www.googleapis.com/youtube/v3/subscriptions")
                        append("?part=snippet,contentDetails&mine=true&maxResults=50")
                        if (!pageToken.isNullOrBlank()) {
                            append("&pageToken=").append(URLEncoder.encode(pageToken, "UTF-8"))
                        }
                    }
                    connection = URL(query).openConnection() as HttpURLConnection
                    connection.connectTimeout = 12000
                    connection.readTimeout = 15000
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("Authorization", "Bearer $accessToken")
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val json = JSONObject(stream?.bufferedReader()?.use { it.readText() } ?: "{}")
                    if (code !in 200..299) {
                        val apiMessage = json.optJSONObject("error")?.optString("message").orEmpty()
                        errorMessage = when (code) {
                            401 -> "انتهت صلاحية إذن YouTube. اضغط زر الربط مرة أخرى."
                            403 -> "رفض YouTube الطلب. تحقق من تفعيل YouTube Data API ومن صلاحية الحساب. $apiMessage"
                            else -> "تعذر جلب الاشتراكات (HTTP $code). $apiMessage"
                        }
                        break
                    }
                    val items = json.optJSONArray("items")
                    if (items != null) {
                        for (i in 0 until items.length()) {
                            items.optJSONObject(i)?.let { subscriptions.add(it) }
                        }
                    }
                    pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() && it != "null" }
                    pageCount++
                } while (pageToken != null && pageCount < 20)
            } catch (_: Exception) {
                errorMessage = "تعذر الاتصال بـ YouTube. تحقق من الإنترنت ثم حاول التحديث."
            } finally {
                connection?.disconnect()
            }

            runOnUiThread {
                if (isFinishing || youtubeAccessToken != accessToken) return@runOnUiThread
                val status = subscriptionsStatus ?: return@runOnUiThread
                val list = subscriptionsList ?: return@runOnUiThread
                if (errorMessage != null) {
                    status.text = errorMessage
                    if (errorMessage!!.contains("انتهت صلاحية")) youtubeAccessToken = null
                    return@runOnUiThread
                }
                list.removeAllViews()
                if (subscriptions.isEmpty()) {
                    status.text = "لم يعثر YouTube على اشتراكات ظاهرة لهذا الحساب."
                } else {
                    status.text = "تم تحميل ${subscriptions.size} اشتراكاً من حسابك."
                    subscriptions.forEach { item ->
                        val snippet = item.optJSONObject("snippet") ?: return@forEach
                        val title = snippet.optString("title", "قناة YouTube")
                        val channelId = snippet.optJSONObject("resourceId")?.optString("channelId").orEmpty()
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(12), dp(12), dp(12), dp(12))
                            background = rounded(panel, 12f)
                        }
                        row.addView(label(title, 15f, white, true).apply {
                            setOnClickListener { openChannel(channelId, title) }
                        })
                        row.addView(label("إلغاء الاشتراك", 12f, 0xFFFF7777.toInt()).apply {
                            setPadding(0, dp(8), 0, 0)
                            setOnClickListener { unsubscribe(item.optString("id")) }
                        })
                        if (channelId.isNotBlank() && channelId != "null") {
                            row.addView(label(channelId, 11f, muted).apply {
                                setPadding(0, dp(4), 0, 0)
                            })
                        }
                        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                            bottomMargin = dp(8)
                        })
                    }
                }
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != youtubeAuthorizationRequestCode) return
        if (resultCode != RESULT_OK || data == null) {
            subscriptionsStatus?.text = "لم تمنح إذن قراءة اشتراكات YouTube."
            return
        }
        try {
            val result = authorizationClient.getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (token.isNullOrBlank()) {
                subscriptionsStatus?.text = "لم يصل رمز الوصول من Google. حاول مرة أخرى."
            } else {
                youtubeAccessToken = token
                loadYoutubeSubscriptions(token)
                if (currentTab == "الرئيسية") showHome()
            }
        } catch (_: Exception) {
            subscriptionsStatus?.text = "تعذر إكمال تفويض YouTube. حاول مرة أخرى."
        }
    }


    // Local library: these entries stay on this device and are not written to YouTube.
    private fun libraryPrefs() = getSharedPreferences("ypremium_library", MODE_PRIVATE)

    private fun videoJson(video: VideoItem) = JSONObject().apply {
        put("id", video.id); put("title", video.title); put("channel", video.channel)
        put("views", video.views); put("age", video.age); put("thumbnail", video.thumbnail)
        put("channelId", video.channelId)
    }

    private fun parseVideo(obj: JSONObject): VideoItem? {
        val id = obj.optString("id")
        if (id.isBlank()) return null
        return VideoItem(id, obj.optString("title"), obj.optString("channel"),
            obj.optString("views"), obj.optString("age"), obj.optString("thumbnail"), obj.optString("channelId"))
    }

    private fun readVideoList(key: String): MutableList<VideoItem> {
        val arr = try { org.json.JSONArray(libraryPrefs().getString(key, "[]")) } catch (_: Exception) { org.json.JSONArray() }
        val result = mutableListOf<VideoItem>()
        for (i in 0 until arr.length()) parseVideo(arr.optJSONObject(i) ?: continue)?.let { result.add(it) }
        return result
    }

    private fun writeVideoList(key: String, videos: List<VideoItem>) {
        val arr = org.json.JSONArray()
        videos.forEach { arr.put(videoJson(it)) }
        libraryPrefs().edit().putString(key, arr.toString()).apply()
    }

    private fun rememberVideo(video: VideoItem) {
        val list = readVideoList("history")
        list.removeAll { it.id == video.id }
        list.add(0, video)
        writeVideoList("history", list.take(100))
    }

    private fun rememberSearch(query: String) {
        val list = libraryPrefs().getString("search_history", "").orEmpty().split("\\n")
            .filter { it.isNotBlank() && !it.equals(query, true) }.toMutableList()
        list.add(0, query)
        libraryPrefs().edit().putString("search_history", list.take(20).joinToString("\\n")).apply()
    }

    private fun isInWatchLater(id: String) = readVideoList("watch_later").any { it.id == id }

    private fun toggleWatchLater(video: VideoItem): Boolean {
        val list = readVideoList("watch_later")
        val exists = list.any { it.id == video.id }
        if (exists) list.removeAll { it.id == video.id } else list.add(0, video)
        writeVideoList("watch_later", list)
        return !exists
    }

    private fun showLibraryPage() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(18), dp(16), dp(24))
        }
        page.addView(label("مكتبتك", 24f, white, true))
        page.addView(label("محفوظة محلياً على هذا الجهاز", 12f, muted).apply {
            setPadding(0, dp(4), 0, dp(15))
        })
        fun addSection(title: String, key: String) {
            page.addView(label(title, 17f, white, true).apply {
                setPadding(0, dp(14), 0, dp(8))
            })
            val videos = readVideoList(key)
            if (videos.isEmpty()) {
                page.addView(label("لا توجد فيديوهات بعد", 13f, muted))
            } else videos.forEach { video ->
                page.addView(label("▶  ${video.title}\n${video.channel}", 14f, white).apply {
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    background = rounded(panel, 12f)
                    setOnClickListener { openVideo(video) }
                }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
            }
        }
        addSection("المشاهدة لاحقاً", "watch_later")
        addSection("سجل المشاهدة", "history")
        page.addView(label("قوائم YouTube", 17f, white, true).apply { setPadding(0, dp(18), 0, dp(8)) })
        val youtubePlaylists = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(youtubePlaylists)
        loadMyPlaylists(youtubePlaylists)
        page.addView(label("مسح سجل المشاهدة", 13f, 0xFFFF7777.toInt(), true).apply {
            setPadding(0, dp(18), 0, dp(10))
            setOnClickListener {
                libraryPrefs().edit().remove("history").apply()
                showLibraryPage()
            }
        })

        page.addView(label("مسح المشاهدة لاحقاً", 13f, 0xFFFF7777.toInt(), true).apply {
            setPadding(0, dp(8), 0, dp(10))
            setOnClickListener { libraryPrefs().edit().remove("watch_later").apply(); showLibraryPage() }
        })
        page.addView(label("عمليات البحث الأخيرة", 17f, white, true).apply {
            setPadding(0, dp(18), 0, dp(8))
        })
        val searches = libraryPrefs().getString("search_history", "").orEmpty().split("\\n").filter { it.isNotBlank() }
        if (searches.isEmpty()) page.addView(label("لا يوجد سجل بحث.", 13f, muted))
        else searches.forEach { term ->
            page.addView(label("⌕  $term", 13f, muted).apply {
                setPadding(dp(8), dp(7), dp(8), dp(7))
                setOnClickListener { searchBox.setText(term); searchVideos(term) }
            })
        }
        page.addView(label("مسح سجل البحث", 13f, 0xFFFF7777.toInt(), true).apply {
            setPadding(0, dp(12), 0, dp(8))
            setOnClickListener { libraryPrefs().edit().remove("search_history").apply(); showLibraryPage() }
        })
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
    }

    private fun showSettingsPage() {
        val prefs = getSharedPreferences("ypremium_settings", MODE_PRIVATE)
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(22), dp(20), dp(28)) }
        page.addView(label("الإعدادات", 25f, white, true))
        fun section(title: String) { page.addView(label(title, 18f, white, true).apply { setPadding(0, dp(22), 0, dp(8)) }) }
        fun item(title: String, detail: String = "", action: () -> Unit) {
            page.addView(LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(13), dp(4), dp(13)); addView(label(title, 16f, white, true)); if (detail.isNotBlank()) addView(label(detail, 12f, muted).apply { setPadding(0, dp(4), 0, 0) }); setOnClickListener { action() } })
        }
        fun toggle(title: String, key: String, default: Boolean) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(12), 0, dp(12)) }
            row.addView(label(title, 15f, white), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(android.widget.Switch(this).apply { isChecked = prefs.getBoolean(key, default); setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() } })
            page.addView(row)
        }
        section("إعدادات الفيديو والصوت المفضلة")
        item("الجودة", "اختر الجودة من إعدادات مشغل YouTube أثناء تشغيل الفيديو.") { showNotice("الجودة", "الجودة المتاحة يحددها الفيديو ومشغل YouTube.") }
        toggle("التشغيل التلقائي", "autoplay", true)
        toggle("الترجمة التلقائية", "captions", false)
        toggle("توفير البيانات", "data_saver", false)
        item("تكبير وتصغير الفيديو", "قرّب أو أبعد إصبعيك فوق الفيديو للتكبير حتى 2.5×.") { showNotice("تكبير الفيديو", "استخدم إصبعين على الفيديو للتكبير والتصغير.") }
        section("الحساب وإمكانية الوصول")
        item("تبديل الحساب أو إدارته") { showAccountPage() }
        item("اللغة") { AlertDialog.Builder(this).setTitle("اللغة").setItems(arrayOf("لغة الجهاز", "العربية", "English", "Türkçe")) { _, i -> prefs.edit().putString("app_language", arrayOf("system", "ar", "en", "tr")[i]).apply(); showNotice("اللغة", "تم حفظ اختيار اللغة؛ تطبيقه الكامل يحتاج دعم ترجمة الواجهة.") }.show() }
        toggle("تقليل الحركة", "reduce_motion", false)
        section("الخصوصية والبيانات")
        item("بياناتك في YouTube") { openExternal("https://myaccount.google.com/yourdata/youtube") }
        item("سجل المشاهدة") { openExternal("https://www.youtube.com/feed/history") }
        item("إدارة نشاط YouTube") { openExternal("https://myactivity.google.com/product/youtube") }
        section("اختبارات تقنية")
        item("اختبار محرك البث التجريبي", "استخراج رابط بث عام وتجربته بمشغل Media3 دون تغيير المشغل الحالي.") {
            startActivity(Intent(this, com.ypremium.app.experiment.YoutubeExtractorTestActivity::class.java))
        }
        section("الخدمات والاشتراكات")
        item("YouTube Premium") { openExternal("https://www.youtube.com/premium") }
        item("الاشتراكات والمشتريات") { openExternal("https://www.youtube.com/paid_memberships") }
        item("الفوترة والدفعات") { openExternal("https://payments.google.com/") }
        item("الإشعارات") { openExternal("https://www.youtube.com/account_notifications") }
        item("مركز العائلة") { openExternal("https://families.google.com/") }
        item("المشاهدة على التلفزيون") { openExternal("https://www.youtube.com/tv") }
        item("المحادثات المباشرة", "خيارات الدردشة تظهر داخل البثوث التي تدعمها.") { showNotice("المحادثات المباشرة", "افتح بثاً مباشراً يدعم الدردشة لعرض خياراتها.") }
        section("المساعدة والسياسات")
        item("مساعدة YouTube") { openExternal("https://support.google.com/youtube/") }
        item("إرسال ملاحظات") { openExternal("https://www.youtube.com/send_feedback") }
        item("بنود خدمة YouTube") { openExternal("https://www.youtube.com/t/terms") }
        item("لمحة عن التطبيق") { showNotice("Y Premium", "تطبيق مستقل يستخدم مشغل YouTube وواجهات YouTube API الرسمية. بعض وظائف الحساب تتطلب صلاحيات Google الرسمية.") }
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
    }

    private fun openExternal(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
        catch (_: Exception) { showNotice("تعذر فتح الصفحة", "تحقق من وجود متصفح واتصال الإنترنت.") }
    }

    private fun showAccountPage() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(20))
        }
        val prefs = getSharedPreferences("ypremium_account", MODE_PRIVATE)
        val email = prefs.getString("email", null)
        val name = prefs.getString("name", null)
        page.addView(label("حساب Y Premium", 23f, white, true))
        page.addView(label(
            if (email.isNullOrBlank()) "سجّل الدخول بحساب Google للوصول إلى ميزات الحساب." else "تم تسجيل الدخول\\n${name.orEmpty()}\\n$email",
            14f, muted
        ).apply { setPadding(0, dp(14), 0, dp(18)) })
        val actionText = if (email.isNullOrBlank()) "المتابعة باستخدام Google" else "تسجيل الخروج"
        page.addView(label(actionText, 15f, if (email.isNullOrBlank()) Color.BLACK else white, true).apply {
            gravity = Gravity.CENTER
            background = rounded(if (email.isNullOrBlank()) white else chip, 24f)
            setPadding(dp(18), dp(13), dp(18), dp(13))
            setOnClickListener {
                if (email.isNullOrBlank()) startGoogleSignIn()
                else {
                    prefs.edit().clear().apply()
                    youtubeAccessToken = null
                    showAccountPage()
                }
            }
        }, LinearLayout.LayoutParams(-1, dp(50)))
        page.addView(label("المكتبة", 16f, white, true).apply {
            setPadding(0, dp(24), 0, dp(10))
            setOnClickListener { selectTab("المكتبة") }
        })
        page.addView(label("الإعدادات", 16f, white, true).apply {
            setPadding(0, dp(18), 0, dp(10))
            setOnClickListener { showSettingsPage() }
        })
        page.addView(label("سجل المشاهدة والمشاهدة لاحقاً محفوظان محلياً على الجهاز. إدارة بيانات YouTube تحتاج صلاحياتها الرسمية.", 12f, muted).apply {
            setPadding(0, dp(18), 0, 0)
        })
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        if (currentVideo != null && !playerExpanded) miniBar.visibility = View.VISIBLE
    }

    private fun startGoogleSignIn() {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        try {
            credentialManager.getCredentialAsync(
                this, request, CancellationSignal(), mainExecutor,
                object : CredentialManagerCallback<GetCredentialResponse, GetCredentialException> {
                    override fun onResult(result: GetCredentialResponse) {
                        val credential = result.credential
                        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                            try {
                                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                                getSharedPreferences("ypremium_account", MODE_PRIVATE).edit()
                                    .putString("name", googleCredential.displayName.orEmpty())
                                    .putString("email", googleCredential.id)
                                    .apply()
                                showAccountPage()
                            } catch (_: GoogleIdTokenParsingException) {
                                showNotice("تعذر تسجيل الدخول", "لم نتمكن من قراءة بيانات اعتماد Google. حاول مرة أخرى.")
                            }
                        } else {
                            showNotice("تعذر تسجيل الدخول", "نوع بيانات الاعتماد المستلمة غير مدعوم.")
                        }
                    }
                    override fun onError(e: GetCredentialException) {
                        showNotice("تعذر تسجيل الدخول", "لم يكتمل تسجيل الدخول بحساب Google. تحقق من إعداد OAuth واتصال الإنترنت ثم حاول مجدداً.")
                    }
                }
            )
        } catch (_: Exception) {
            showNotice("تعذر تسجيل الدخول", "تعذر بدء تسجيل الدخول. تحقق من إعداد OAuth ثم حاول مجدداً.")
        }
    }

    private fun showNotice(title: String, message: String) {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(20))
        }
        page.addView(label(title, 22f, white, true))
        page.addView(label(message, 14f, muted).apply {
            setPadding(0, dp(12), 0, dp(12))
        })
        contentArea.removeAllViews()
        contentArea.addView(wrapScroll(page))
        if (currentVideo != null && !playerExpanded) miniBar.visibility = View.VISIBLE
    }

    override fun onBackPressed() {
        if (customPlayerView != null) {
            hideCustomPlayerView()
        } else if (isSearchMode) {
            exitSearchMode()
            showHome()
        } else if (playerExpanded && currentVideo != null) {
            minimizePlayer()
        } else if (currentTab != "الرئيسية") {
            selectTab("الرئيسية")
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        // Background playback experiment: do not pause WebView media when Activity loses foreground.
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        playerWeb?.onResume()
    }

    override fun onDestroy() {
        customPlayerView?.let { (it.parent as? ViewGroup)?.removeView(it) }
        customPlayerView = null
        playerWeb?.stopLoading()
        playerWeb?.destroy()
        executor.shutdownNow()
        super.onDestroy()
    }
}
