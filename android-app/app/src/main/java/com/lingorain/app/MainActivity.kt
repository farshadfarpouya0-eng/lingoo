package com.lingorain.app

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var webView: WebView
    private lateinit var bottomBar: LinearLayout

    private val homeUrl = "https://lingorain.vercel.app/"
    private val appHost = "lingorain.vercel.app"
    private val green = Color.rgb(6, 59, 54)
    private val muted = Color.rgb(112, 132, 123)
    private val cream = Color.rgb(255, 253, 247)
    private val tabs = listOf(
        AppTab("⌂", "Home", "/"),
        AppTab("▤", "Learning", "/dashboard"),
        AppTab("▣", "Classes", "/dashboard?tab=lessons"),
        AppTab("●", "Profile", "/dashboard?tab=profile")
    )
    private var selectedTab = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = cream
        window.navigationBarColor = cream
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(cream)
        }

        webView = WebView(this).apply {
            setBackgroundColor(Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(false)
            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                // Keep every web destination inside this WebView. No Chrome/custom-tab handoff.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val scheme = request.url.scheme?.lowercase()
                    return when (scheme) {
                        "http", "https" -> false
                        else -> true
                    }
                }

                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    updateSelectedTab(url)
                    // Convert new-tab links and window.open calls to same-WebView navigation.
                    view.evaluateJavascript(
                        """
                        (function(){
                          if(window.__lingorainInAppLinks) return;
                          window.__lingorainInAppLinks = true;
                          document.addEventListener('click', function(event) {
                            var link = event.target && event.target.closest ? event.target.closest('a') : null;
                            if (link && link.target === '_blank') link.target = '_self';
                          }, true);
                          window.open = function(url) {
                            if (url) window.location.href = url;
                            return null;
                          };
                        })();
                        """.trimIndent(),
                        null
                    )
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean = false
            }
        }

        root.addView(webView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(cream)
            elevation = dp(10).toFloat()
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        root.addView(bottomBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(66)
        ))
        renderBottomBar()
        setContentView(root)

        if (savedInstanceState == null) {
            webView.loadUrl(homeUrl)
        } else {
            val restored = webView.restoreState(savedInstanceState)
            if (restored == null) webView.loadUrl(homeUrl)
        }
    }

    private fun renderBottomBar() {
        bottomBar.removeAllViews()
        tabs.forEachIndexed { index, tab ->
            val active = index == selectedTab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(4), dp(3), dp(4), dp(3))
                setBackgroundResource(android.R.drawable.list_selector_background)
                setOnClickListener { navigateToTab(index) }
            }
            val icon = TextView(this).apply {
                text = tab.icon
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(if (active) green else muted)
                typeface = Typeface.DEFAULT
            }
            val label = TextView(this).apply {
                text = tab.label
                textSize = 10f
                gravity = Gravity.CENTER
                setTextColor(if (active) green else muted)
                setTypeface(Typeface.DEFAULT, if (active) Typeface.BOLD else Typeface.NORMAL)
                maxLines = 1
            }
            item.addView(icon)
            item.addView(label)
            bottomBar.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
    }

    private fun navigateToTab(index: Int) {
        selectedTab = index
        renderBottomBar()
        val path = tabs[index].path
        val destination = if (path == "/") homeUrl else homeUrl.trimEnd('/') + path
        webView.loadUrl(destination)
    }

    private fun updateSelectedTab(url: String) {
        val next = when {
            url.contains("/dashboard") && url.contains("tab=lessons") -> 2
            url.contains("/dashboard") && url.contains("tab=profile") -> 3
            url.contains("/dashboard") || url.contains("/assessment") -> 1
            url.contains("/login") || url.contains("/register") -> 3
            else -> 0
        }
        if (next != selectedTab) {
            selectedTab = next
            runOnUiThread { renderBottomBar() }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::webView.isInitialized) webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack()
        else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private data class AppTab(val icon: String, val label: String, val path: String)
}
