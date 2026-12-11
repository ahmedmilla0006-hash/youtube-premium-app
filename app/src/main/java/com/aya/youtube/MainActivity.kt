package com.aya.youtube

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 48, 28, 24)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val title = TextView(this).apply {
            text = "يوتيوب"
            textSize = 28f
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "ابحث عن الفيديو وافتحه في تطبيق YouTube الرسمي"
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 24)
        }
        val query = EditText(this).apply {
            hint = "اكتب ما تريد البحث عنه"
            textSize = 17f
            setSingleLine(true)
        }
        val search = Button(this).apply {
            text = "بحث في YouTube"
            setOnClickListener {
                val term = query.text.toString().trim()
                if (term.isNotEmpty()) {
                    openYouTube("https://www.youtube.com/results?search_query=" +
                        Uri.encode(term))
                }
            }
        }
        val open = Button(this).apply {
            text = "فتح تطبيق YouTube"
            setOnClickListener {
                val launch = packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                if (launch != null) startActivity(launch)
                else openYouTube("https://www.youtube.com")
            }
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(query, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        layout.addView(search)
        layout.addView(open)
        setContentView(layout)
    }

    private fun openYouTube(url: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
