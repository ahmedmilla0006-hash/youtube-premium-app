package com.aya.youtube

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import android.graphics.Color
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val bg = Color.rgb(15,15,15)
    private val panel = Color.rgb( thirty(), thirty(), thirty())
    private val white = Color.WHITE
    private val muted = Color.LTGRAY
    private val executor = Executors.newFixedThreadPool(4)
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var search: EditText
    private lateinit var web: WebView
    private var currentTab = "الرئيسية"

    private fun thirty() =  thirtyValue
    private val thirtyValue = 35

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CookieManager.getInstance().setAcceptCookie(true)
        buildShell()
        loadHome()
    }

    private fun buildShell() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg) }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(16,12,16,8) }
        top.addView(TextView(this).apply { text = "▶  YouTube"; textSize = 23f; setTextColor(white); setTypeface(null, android.graphics.Typeface.BOLD) }, LinearLayout.LayoutParams(0,-2,1f))
        top.addView(TextView(this).apply { text="📺"; textSize=22f; setTextColor(white) })
        root.addView(top)
        val searchRow = LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(12,4,12,10); gravity=Gravity.CENTER_VERTICAL }
        search = EditText(this).apply {
            hint="بحث في YouTube"; setSingleLine(true); textSize=15f; setTextColor(white); setHintTextColor(0xFFAAAAAA.toInt())
            setPadding(16,0,16,0); background=rounded(0xFF272727.toInt(),28)
        }
        searchRow.addView(search,LinearLayout.LayoutParams(0,48,1f))
        searchRow.addView(TextView(this).apply {
            text="⌕"; textSize=28f; gravity=Gravity.CENTER; setTextColor(white); setPadding(14,0,14,0)
            setOnClickListener { searchYouTube(search.text.toString()) }
        })
        root.addView(searchRow)
        status=TextView(this).apply { setTextColor(muted); textSize=12f; setPadding(16,2,16,6) }
        root.addView(status)
        val scroll=ScrollView(this).apply { isFillViewport=true }
        content=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(0,0,0,16) }
        scroll.addView(content)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        val nav=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER; setPadding(2,8,2,8); setBackgroundColor(0xFF181818.toInt()) }
        listOf("الرئيسية","Shorts","الاشتراكات","أنت").forEach { label ->
            nav.addView(TextView(this).apply {
                text=when(label){"الرئيسية"->"⌂\nالرئيسية";"Shorts"->"▶\nShorts";"الاشتراكات"->"▣\nالاشتراكات";else->"◉\nأنت"}
                gravity=Gravity.CENTER; textSize=11f; setTextColor(if(label==currentTab) white else 0xFFAAAAAA.toInt())
                setOnClickListener { selectTab(label) }
            },LinearLayout.LayoutParams(0,54,1f))
        }
        root.addView(nav)
        web=WebView(this).apply {
            settings.javaScriptEnabled=true; settings.domStorageEnabled=true
            settings.mediaPlaybackRequiresUserGesture=true
            settings.userAgentString=settings.userAgentString.replace("; wv","")
            CookieManager.getInstance().setAcceptThirdPartyCookies(this,true)
            webChromeClient=WebChromeClient()
            webViewClient=WebViewClient()
            setBackgroundColor(Color.BLACK)
            visibility=View.GONE
        }
        setContentView(root)
    }

    private fun rounded(color:Int,radius:Float)=android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius=radius }
    private fun selectTab(tab:String) {
        currentTab=tab
        when(tab) {
            "الرئيسية"->loadHome()
            "Shorts"->loadShorts()
            "الاشتراكات"->{ content.removeAllViews(); heading("الاشتراكات"); message("تسجيل الدخول الرسمي غير مفعّل بعد. يمكنك البحث ومشاهدة الفيديوهات المتاحة عبر YouTube.") }
            else->{ content.removeAllViews(); heading("أنت"); message("سجل المشاهدة والمكتبة الشخصية يتطلبان ربط حساب Google بتفويض OAuth الرسمي.") }
        }
    }
    private fun heading(s:String) { content.addView(TextView(this).apply { text=s; textSize=21f; setTextColor(white); setPadding(16,14,16,12); setTypeface(null,1) }) }
    private fun message(s:String) { content.addView(TextView(this).apply { text=s; textSize=14f; setTextColor(muted); setPadding(18,10,18,24) }) }
    private fun chips() {
        val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setPadding(12,4,12,12) }
        listOf("الكل","موسيقى","ألعاب","مباشر","أخبار","رياضة").forEachIndexed { i, c ->
            val b=TextView(this).apply { text=c; textSize=13f; setTextColor(if(i==0) Color.BLACK else white); gravity=Gravity.CENTER; setPadding(16,9,16,9); background=rounded(if(i==0) white else 0xFF272727.toInt(),24f) }
            row.addView(b,LinearLayout.LayoutParams(-2,-2).apply { rightMargin=8 })
            b.setOnClickListener { searchYouTube(c) }
        }
        content.addView(row)
    }
    private fun loadHome() {
        content.removeAllViews(); chips(); heading("فيديوهات مقترحة")
        if(BuildConfig.YOUTUBE_API_KEY.isBlank()) { message("أضف YOUTUBE_API_KEY إلى GitHub Secrets لعرض الفيديوهات والصور المصغّرة."); return }
        status.text="جارٍ تحميل الفيديوهات الشائعة…"
        request("https://www.googleapis.com/youtube/v3/videos?part=snippet,statistics&chart=mostPopular&regionCode=TR&maxResults=20&key=${BuildConfig.YOUTUBE_API_KEY}")
    }
    private fun loadShorts() { content.removeAllViews(); heading("Shorts"); message("مقاطع قصيرة للعرض والاستكشاف"); searchYouTube("shorts") }
    private fun searchYouTube(q:String) {
        if(q.isBlank()) return
        if(BuildConfig.YOUTUBE_API_KEY.isBlank()) { status.text="مفتاح API غير موجود في البناء."; return }
        content.removeAllViews(); heading("نتائج البحث: $q"); status.text="جارٍ البحث…"
        val encoded=URLEncoder.encode(q,"UTF-8")
        request("https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=20&q=$encoded&regionCode=TR&key=${BuildConfig.YOUTUBE_API_KEY}")
    }
    private fun request(endpoint:String) {
        executor.execute {
            try {
                val c=URL(endpoint).openConnection() as HttpURLConnection
                c.connectTimeout=15000; c.readTimeout=15000
                val code=c.responseCode
                val body=(if(code in 200..299)c.inputStream else c.errorStream).bufferedReader().use{it.readText()}
                c.disconnect()
                val json=JSONObject(body); val items=json.optJSONArray("items")
                runOnUiThread {
                    if(items==null || items.length()==0) { status.text="لا توجد نتائج أو انتهت حصة API."; return@runOnUiThread }
                    status.text="تم تحميل ${items.length()} فيديو"
                    for(i in 0 until items.length()) {
                        val item=items.getJSONObject(i); val snippet=item.optJSONObject("snippet") ?: continue
                        val id=item.optJSONObject("id")?.optString("videoId")?.takeIf{it!="null"}
                            ?: item.optString("id").takeIf{it.isNotBlank()}
                        if(id.isNullOrBlank()) continue
                        addVideoCard(id,snippet)
                    }
                }
            } catch(e:Exception) { runOnUiThread { status.text="تعذر الاتصال بـYouTube. تحقق من الإنترنت ومفتاح API." } }
        }
    }
    private fun addVideoCard(id:String,s:JSONObject) {
        val card=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(0,8,0,18) }
        val thumb=ImageView(this).apply { scaleType=ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0xFF272727.toInt()); layoutParams=LinearLayout.LayoutParams(-1,205) }
        card.addView(thumb)
        val title=TextView(this).apply { text=s.optString("title"); textSize=15f; setTextColor(white); setPadding(14,9,14,2); maxLines=2 }
        card.addView(title)
        card.addView(TextView(this).apply { text=s.optString("channelTitle"); textSize=12f; setTextColor(0xFFAAAAAA.toInt()); setPadding(14,2,14,0) })
        card.setOnClickListener { playYouTube(id) }
        content.addView(card)
        val thumbs=s.optJSONObject("thumbnails")
        val imageUrl=thumbs?.optJSONObject("high")?.optString("url")
            ?: thumbs?.optJSONObject("medium")?.optString("url")
            ?: thumbs?.optJSONObject("default")?.optString("url")
        if(!imageUrl.isNullOrBlank()) executor.execute {
            try { val conn=URL(imageUrl).openConnection(); conn.connectTimeout=10000; conn.readTimeout=10000
                val bitmap=BitmapFactory.decodeStream(conn.getInputStream())
                runOnUiThread { if(bitmap!=null) thumb.setImageBitmap(bitmap) }
            } catch(_:Exception) {}
        }
    }
    private fun playYouTube(id:String) {
        content.removeAllViews()
        heading("مشاهدة الفيديو")
        val frame=WebView(this).apply {
            layoutParams=LinearLayout.LayoutParams(-1,230)
            settings.javaScriptEnabled=true; settings.domStorageEnabled=true
            CookieManager.getInstance().setAcceptThirdPartyCookies(this,true)
            webChromeClient=WebChromeClient(); webViewClient=WebViewClient()
        }
        content.addView(frame)
        frame.loadUrl("https://www.youtube.com/embed/$id?playsinline=1")
        content.addView(TextView(this).apply {
            text="إذا لم يعمل التضمين لهذا الفيديو، افتحه في تطبيق YouTube."
            setTextColor(muted); setPadding(16,12,16,8)
        })
        content.addView(Button(this).apply {
            text="فتح في YouTube"; setOnClickListener {
                startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id")))
            }
        },LinearLayout.LayoutParams(-1,-2).apply { setMargins(16,4,16,12) })
    }
    override fun onDestroy() { executor.shutdownNow(); super.onDestroy() }
}
