package com.lingorain.app

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Bitmap
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.view.View
import android.view.WindowInsets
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
    private lateinit var webContainer: FrameLayout
    private var navigationSnapshot: ImageView? = null

    private val homeUrl = "https://lingorain.vercel.app/"
    private val green = Color.rgb(6, 59, 54)
    private val muted = Color.rgb(126, 143, 136)
    private val cream = Color.rgb(255, 253, 247)
    private val activeTint = Color.rgb(230, 241, 235)
    private val tabs = listOf(
        AppTab("home", "Home", "/"),
        AppTab("learn", "Learn", "/dashboard"),
        AppTab("classes", "Classes", "/dashboard?tab=lessons"),
        AppTab("profile", "Profile", "/dashboard?tab=profile")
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
            // Android 15 enforces edge-to-edge for target SDK 35. Keep both the
            // status bar and gesture/navigation area outside the app controls.
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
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
                    // Preserve the website's own loading screen and text animations.
                    // Only redirect links that request a separate browser window.
                    view.evaluateJavascript(
                        """
                        (function(){
                          if(!window.__lingorainInAppLinks) {
                            window.__lingorainInAppLinks = true;
                            document.addEventListener('click', function(event) {
                              var link = event.target && event.target.closest ? event.target.closest('a') : null;
                              if (link && link.target === '_blank') link.target = '_self';
                            }, true);
                            window.open = function(url) {
                              if (url) window.location.href = url;
                              return null;
                            };
                          }
                          return Promise.all(Array.from(document.images).map(function(img) {
                            if (img.complete) return Promise.resolve();
                            return new Promise(function(resolve) {
                              img.addEventListener('load', resolve, {once:true});
                              img.addEventListener('error', resolve, {once:true});
                              setTimeout(resolve, 1800);
                            });
                          })).then(function(){ return true; });
                        })();
                        """.trimIndent()
                    ) { result ->
                        if (navigationSnapshot != null) {
                            webContainer.postDelayed({ clearNavigationSnapshot() }, 100)
                        }
                    }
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

        webContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.WHITE)
            addView(webView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        root.addView(webContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))

        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(cream)
            elevation = dp(12).toFloat()
            setPadding(dp(8), dp(7), dp(8), dp(7))
        }
        // A subtle separator makes the navigation read as a deliberate app surface.
        bottomBar.background = GradientDrawable().apply {
            setColor(cream)
            setStroke(dp(1), Color.rgb(239, 237, 229))
        }
        root.addView(bottomBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(84)
        ))
        renderBottomBar()
        setContentView(root)
        root.requestApplyInsets()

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
                setPadding(dp(5), dp(6), dp(5), dp(6))
                background = GradientDrawable().apply {
                    setColor(if (active) activeTint else Color.rgb(250, 249, 244))
                    cornerRadius = dp(18).toFloat()
                    if (!active) setStroke(dp(1), Color.rgb(242, 240, 232))
                }
                contentDescription = tab.label
                setOnClickListener { navigateToTab(index) }
            }
            item.addView(NavIconView(this, tab.icon, if (active) green else muted), LinearLayout.LayoutParams(dp(29), dp(29)))
            val label = TextView(this).apply {
                text = tab.label
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(if (active) green else muted)
                setTypeface(Typeface.DEFAULT, if (active) Typeface.BOLD else Typeface.NORMAL)
                maxLines = 1
                includeFontPadding = false
                setPadding(0, dp(5), 0, 0)
            }
            item.addView(label)
            bottomBar.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                setMargins(dp(4), 0, dp(4), 0)
            })
        }
    }

    private fun navigateToTab(index: Int) {
        if (index == selectedTab && webView.url?.startsWith(homeUrl) == true) return
        showNavigationSnapshot()
        selectedTab = index
        renderBottomBar()
        val path = tabs[index].path
        val destination = if (path == "/") homeUrl else homeUrl.trimEnd('/') + path
        webView.loadUrl(destination)
    }

    // Keep the current screen visible while a tab destination loads. This avoids
    // the green/empty intermediate frame and the visible image pop between pages.
    private fun showNavigationSnapshot() {
        if (webView.width <= 0 || webView.height <= 0) return
        clearNavigationSnapshot()
        val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
        webView.draw(Canvas(bitmap))
        navigationSnapshot = ImageView(this).apply {
            setImageBitmap(bitmap)
            scaleType = ImageView.ScaleType.FIT_XY
            isClickable = true
            contentDescription = ""
        }
        webContainer.addView(navigationSnapshot, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))
    }

    private fun clearNavigationSnapshot() {
        navigationSnapshot?.let { snapshot ->
            webContainer.removeView(snapshot)
            (snapshot.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.recycle()
        }
        navigationSnapshot = null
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

    private inner class NavIconView(
        context: android.content.Context,
        private val kind: String,
        color: Int
    ) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = 1.9f * resources.displayMetrics.density
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val s = minOf(width, height).toFloat()
            val x = (width - s) / 2f
            val y = (height - s) / 2f
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(s / dp(24), s / dp(24))
            val p = Path()
            when (kind) {
                "home" -> {
                    p.moveTo(3f, 10.5f); p.lineTo(12f, 3f); p.lineTo(21f, 10.5f)
                    p.moveTo(5.5f, 9.5f); p.lineTo(5.5f, 20f); p.lineTo(18.5f, 20f); p.lineTo(18.5f, 9.5f)
                    p.moveTo(9.5f, 20f); p.lineTo(9.5f, 14f); p.lineTo(14.5f, 14f); p.lineTo(14.5f, 20f)
                }
                "learn" -> {
                    p.moveTo(3.5f, 5f); p.quadTo(8f, 3f, 12f, 6f); p.quadTo(16f, 3f, 20.5f, 5f)
                    p.lineTo(20.5f, 19f); p.quadTo(16f, 17f, 12f, 20f); p.quadTo(8f, 17f, 3.5f, 19f); p.close()
                    p.moveTo(12f, 6f); p.lineTo(12f, 20f)
                }
                "classes" -> {
                    p.moveTo(4f, 6.5f); p.lineTo(20f, 6.5f); p.lineTo(20f, 20f); p.lineTo(4f, 20f); p.close()
                    p.moveTo(8f, 3.5f); p.lineTo(8f, 8f); p.moveTo(16f, 3.5f); p.lineTo(16f, 8f)
                    p.moveTo(4f, 10.5f); p.lineTo(20f, 10.5f)
                    p.moveTo(8f, 14f); p.lineTo(8.1f, 14f); p.moveTo(12f, 14f); p.lineTo(12.1f, 14f)
                }
                "profile" -> {
                    p.addCircle(12f, 8f, 3.5f, Path.Direction.CW)
                    p.moveTo(4f, 21f); p.cubicTo(4.5f, 16.5f, 8f, 14.5f, 12f, 14.5f)
                    p.cubicTo(16f, 14.5f, 19.5f, 16.5f, 20f, 21f)
                }
            }
            canvas.drawPath(p, paint)
            canvas.restore()
        }
    }
}
