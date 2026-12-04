package com.lingorain.app

import android.app.Activity
import android.content.Context
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.CookieManager
import android.content.pm.PackageManager
import android.Manifest
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import java.security.KeyStore

class MainActivity : Activity() {
    private val apiBase = "https://lingorain.vercel.app"
    private val forest = Color.rgb(20, 62, 55) // #143E37 — website primary
    private val teal = Color.rgb(34, 106, 88) // #226A58 — website secondary
    private val paper = Color.rgb(247, 249, 246) // #F7F9F6 — website background
    private val soft = Color.rgb(237, 244, 239) // #EDF4EF — website soft surface
    private val gold = Color.rgb(232, 205, 156) // #E8CD9C — website warm accent
    private val ink = Color.rgb(20, 62, 55) // website text
    private val muted = Color.rgb(112, 128, 121) // #708079 — website muted text
    private val line = Color.rgb(227, 233, 228) // #E3E9E4 — website borders
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private var screen = "welcome"
    private var authMode = "register"
    private var busy = false
    private var errorText = ""
    private var user: JSONObject? = null
    private var teachers = JSONArray()
    private var teacher: JSONObject? = null
    private var teacherData: JSONObject? = null
    private var selectedTeacherId = 0
    private var selectedSlot = ""
    private var selectedDuration = 50
    private var selectedTrial = false
    private var selectedPackageId = 0
    private var selectedGroupLessonId = 0
    private var questions = JSONArray()
    private var answers = JSONArray()
    private var questionIndex = 0
    private var goal = ""
    private var audience = "adults"
    private var assessment: JSONObject? = null
    private var packagesData: JSONObject? = null
    private var dashboardData: JSONObject? = null
    private var packageDuration = 50
    private var packageCount = 10
    private var loginEmail = ""
    private var profileLevel = "A1"
    private var profileLang = "en"
    private var profileLoaded = false
    private var pendingCheckoutUrl = ""
    private var roleChoice = "student"
    private var walletData: JSONObject? = null
    private var messagesData: JSONObject? = null
    private var selectedMessageContactId = 0
    private var payoutMethod = "Bank"
    private val scheduleRanges = mutableListOf<Triple<Int, Int, Int>>()
    private val selectedScheduleDays = mutableSetOf<Int>()
    private var scheduleEditorInitialized = false
    private val avatarIo = Executors.newFixedThreadPool(2)
    private val avatarCache = object : android.util.LruCache<String, android.graphics.Bitmap>(4 * 1024 * 1024) {}
    private var teacherDocumentType = "identity"
    private var pendingUploadPurpose = ""
    private var pendingUploadKind = ""
    private var classroomLessonId = 0
    private var classroomWebView: WebView? = null
    private var pendingRoomPermission: PermissionRequest? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 30) {
            // Android 15 enforces edge-to-edge for targetSdk 35. Keep the
            // Activity content full-screen and apply system-bar insets only
            // to our own root container (never to the decor view).
            window.setDecorFitsSystemWindows(false)
            window.statusBarColor = paper
            window.navigationBarColor = paper
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else {
            window.statusBarColor = paper
            window.navigationBarColor = paper
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(root, android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        ))
        if (Build.VERSION.SDK_INT >= 30) window.decorView.requestApplyInsets()
        render()
        api("GET", "me", null) { data, status ->
            user = data?.optJSONObject("user")
            if (user != null) { screen = "dashboard"; loadDashboard() } else render()
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 4401 && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) uploadPrivateFile(uri, pendingUploadPurpose, pendingUploadKind)
        }
    }

    private fun choosePrivateUpload(purpose: String, kind: String = "") {
        pendingUploadPurpose = purpose
        pendingUploadKind = kind
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = when (purpose) {
                "avatar" -> "image/*"
                "video" -> "video/*"
                else -> "*/*"
            }
            if (purpose == "document") {
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp"))
            } else if (purpose == "video") {
                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("video/mp4", "video/webm"))
            }
        }
        try { startActivityForResult(intent, 4401) }
        catch (_: Exception) { errorText = "No file picker is available on this device."; render() }
    }

    private fun directJson(url: String, payload: JSONObject): Pair<JSONObject, Int> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            sessionToken()?.let { setRequestProperty("Cookie", "sid=$it") }
        }
        connection.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val status = connection.responseCode
        val input = if (status in 200..399) connection.inputStream else connection.errorStream
        val text = input?.bufferedReader()?.use { it.readText() }.orEmpty()
        connection.disconnect()
        return (if (text.isNotBlank()) JSONObject(text) else JSONObject()) to status
    }

    private fun uploadPrivateFile(uri: Uri, purpose: String, kind: String) {
        if (busy) return
        busy = true
        errorText = ""
        render()
        io.execute {
            var failure = "The file could not be uploaded."
            try {
                var fileName = "upload"
                var declaredSize = -1L
                contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIndex >= 0) fileName = cursor.getString(nameIndex) ?: fileName
                        if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) declaredSize = cursor.getLong(sizeIndex)
                    }
                }
                if (declaredSize < 1) contentResolver.openFileDescriptor(uri, "r")?.use { declaredSize = it.statSize }
                if (declaredSize < 1 || declaredSize > 25L * 1024 * 1024) throw IllegalArgumentException("Choose a file smaller than 25 MB.")
                if (purpose == "avatar" && declaredSize > 5L * 1024 * 1024) throw IllegalArgumentException("Profile pictures must be smaller than 5 MB.")
                val mime = contentResolver.getType(uri) ?: when {
                    fileName.endsWith(".pdf", true) -> "application/pdf"
                    fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true) -> "image/jpeg"
                    fileName.endsWith(".png", true) -> "image/png"
                    fileName.endsWith(".webp", true) -> "image/webp"
                    fileName.endsWith(".mp4", true) -> "video/mp4"
                    fileName.endsWith(".webm", true) -> "video/webm"
                    else -> throw IllegalArgumentException("Unsupported file type.")
                }
                val preparation = JSONObject()
                    .put("purpose", purpose)
                    .put("fileName", fileName)
                    .put("mimeType", mime)
                    .put("size", declaredSize)
                if (purpose == "video") preparation.put("videoKind", kind)
                val (ticket, ticketStatus) = directJson("$apiBase/api/private-files/upload/prepare", preparation)
                if (ticketStatus !in 200..299) throw IllegalStateException(ticket.optString("error").ifBlank { "Upload permission could not be prepared." })
                val signedUrl = ticket.optString("signedUrl")
                val reference = ticket.optString("reference")
                val contentType = ticket.optString("contentType", mime)
                if (signedUrl.isBlank() || reference.isBlank()) throw IllegalStateException("The secure upload ticket is incomplete.")
                val upload = (URL(signedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    connectTimeout = 20000
                    readTimeout = 60000
                    doOutput = true
                    setFixedLengthStreamingMode(declaredSize)
                    setRequestProperty("Content-Type", contentType)
                    setRequestProperty("x-upsert", "false")
                }
                contentResolver.openInputStream(uri)?.use { source ->
                    upload.outputStream.use { target -> source.copyTo(target, 64 * 1024) }
                } ?: throw IllegalStateException("The selected file could not be read.")
                val uploadStatus = upload.responseCode
                upload.disconnect()
                if (uploadStatus !in 200..299) throw IllegalStateException("Private storage rejected the file upload.")
                val endpoint = when (purpose) {
                    "avatar" -> "profile/avatar"
                    "document" -> "profile/document"
                    "video" -> "profile/video"
                    else -> throw IllegalArgumentException("Unsupported upload purpose.")
                }
                val payload = JSONObject().put("fileRef", reference)
                if (purpose == "document") payload.put("documentType", kind)
                if (purpose == "video") payload.put("kind", kind)
                val (saved, saveStatus) = directJson("$apiBase/api/mobile/$endpoint", payload)
                if (saveStatus !in 200..299) throw IllegalStateException(saved.optString("error").ifBlank { "The uploaded file could not be attached to your profile." })
                runOnUiThread {
                    busy = false
                    Toast.makeText(this, "File uploaded and saved securely.", Toast.LENGTH_LONG).show()
                    loadDashboard("profile")
                }
            } catch (error: Exception) {
                failure = error.message?.takeIf { it.isNotBlank() } ?: failure
                runOnUiThread { busy = false; errorText = failure; render() }
            }
        }
    }

    private fun api(method: String, path: String, payload: JSONObject? = null, done: (JSONObject?, Int) -> Unit) {
        if (busy) return
        busy = true
        errorText = ""
        render()
        io.execute {
            var code = 0
            var result: JSONObject? = null
            try {
                val connection = (URL("$apiBase/api/mobile/$path").openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    sessionToken()?.let { setRequestProperty("Cookie", "sid=$it") }
                    if (payload != null) {
                        doOutput = true
                        outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    }
                }
                code = connection.responseCode
                val cookie = connection.getHeaderField("Set-Cookie")
                if (!cookie.isNullOrBlank()) {
                    val token = Regex("(?:^|;\\s*)sid=([^;]+)").find(cookie)?.groupValues?.getOrNull(1)
                    if (!token.isNullOrBlank()) saveSession(token)
                }
                val stream = if (code in 200..399) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                result = if (text.isNotBlank()) JSONObject(text) else JSONObject()
                connection.disconnect()
            } catch (_: Exception) {
                result = JSONObject().put("error", "network")
                code = 0
            }
            runOnUiThread {
                busy = false
                if (code == 0) errorText = "Connection problem. Please check your internet and try again."
                done(result, code)
                if (code == 0) render()
            }
        }
    }

    private fun sessionToken(): String? {
        val encoded = getSharedPreferences("secure_session", Context.MODE_PRIVATE).getString("sid", null) ?: return null
        return try {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            val iv = raw.copyOfRange(0, 12)
            val cipherText = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        } catch (_: Exception) { null }
    }

    private fun saveSession(token: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
            val packed = cipher.iv + encrypted
            getSharedPreferences("secure_session", Context.MODE_PRIVATE).edit()
                .putString("sid", Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
        } catch (_: Exception) { }
    }

    private fun clearSession() { getSharedPreferences("secure_session", Context.MODE_PRIVATE).edit().remove("sid").apply() }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "lingorain_mobile_session"
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun render() {
        if (screen == "classroom") { renderClassroom(); return }
        classroomWebView = null
        root.removeAllViews()
        root.setBackgroundColor(paper)
        if (screen != "welcome" && screen != "auth") root.addView(header())
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(if (screen == "welcome") 14 else 18), dp(20), dp(30))
        }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        when (screen) {
            "welcome" -> welcome(body)
            "auth" -> auth(body)
            "path" -> pathChoice(body)
            "test_setup" -> testSetup(body)
            "test_question" -> testQuestion(body)
            "results" -> results(body)
            "teachers" -> teachersScreen(body)
            "teacher" -> teacherScreen(body)
            "packages" -> packagesScreen(body)
            "dashboard" -> dashboardScreen(body)
            "schedule" -> teacherScheduleScreen(body)
            "classes" -> classesScreen(body)
            "learn" -> learnScreen(body)
            "profile" -> profileScreen(body)
            "wallet" -> walletScreen(body)
            "messages" -> messagesScreen(body)
            "payment_web" -> paymentWeb(body)
        }
        if (busy) {
            val progress = label("Syncing securely with Lingorain…", 11f, muted, true)
            progress.gravity = Gravity.CENTER
            progress.setPadding(0, dp(9), 0, dp(9))
            root.addView(progress)
        }
        if (user != null && screen in listOf("dashboard", "classes", "schedule", "learn", "profile", "wallet", "messages")) root.addView(bottomBar())
        scroll.alpha = 0f
        scroll.translationY = dp(7).toFloat()
        scroll.post { scroll.animate().alpha(1f).translationY(0f).setDuration(190).start() }
    }

    private fun renderClassroom() {
        root.removeAllViews()
        root.setBackgroundColor(Color.rgb(8, 29, 34))
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(forest)
        }
        top.addView(label("‹", 29f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = rounded(Color.argb(35, 255, 255, 255), 13)
            setPadding(dp(13), 0, dp(13), 0)
            setOnClickListener { closeClassroom() }
        }, LinearLayout.LayoutParams(dp(44), dp(42)))
        val title = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        title.addView(label("LINGORAIN LIVE", 9f, gold, true).apply { letterSpacing = .16f })
        title.addView(label("Lesson #" + classroomLessonId, 15f, Color.WHITE, true))
        top.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("SECURE", 8f, Color.WHITE, true).apply {
            background = rounded(Color.argb(38, 255, 255, 255), 20)
            setPadding(dp(11), dp(8), dp(11), dp(8))
        })
        root.addView(top, LinearLayout.LayoutParams(-1, -2))
        val web = WebView(this)
        classroomWebView = web
        web.setBackgroundColor(Color.rgb(8, 29, 34))
        web.overScrollMode = View.OVER_SCROLL_NEVER
        web.isVerticalScrollBarEnabled = false
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = true
        web.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        val cookies = CookieManager.getInstance()
        cookies.setAcceptCookie(true)
        cookies.setAcceptThirdPartyCookies(web, true)
        sessionToken()?.let { cookies.setCookie(apiBase, "sid=" + it + "; Path=/; Secure; SameSite=Lax"); cookies.flush() }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                val target = request.url
                if (target.host == Uri.parse(apiBase).host || !request.isForMainFrame) return false
                if (target.scheme == "https") runCatching { startActivity(Intent(Intent.ACTION_VIEW, target)) }
                return true
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val resources = request.resources.filter {
                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    }.toTypedArray()
                    if (resources.isEmpty()) { request.deny(); return@runOnUiThread }
                    val required = mutableListOf<String>()
                    if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in resources &&
                        checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) required.add(Manifest.permission.CAMERA)
                    if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in resources &&
                        checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) required.add(Manifest.permission.RECORD_AUDIO)
                    if (required.isEmpty()) request.grant(resources) else {
                        pendingRoomPermission = request
                        requestPermissions(required.toTypedArray(), 4410)
                    }
                }
            }
            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (pendingRoomPermission == request) pendingRoomPermission = null
            }
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        web.loadUrl(apiBase + "/classroom/" + classroomLessonId + "?join=1")
    }

    private fun openClassroom(lessonId: Int) {
        classroomLessonId = lessonId
        screen = "classroom"
        render()
    }

    private fun closeClassroom() {
        pendingRoomPermission?.deny()
        pendingRoomPermission = null
        classroomWebView?.apply {
            stopLoading()
            loadUrl("about:blank")
            clearHistory()
            removeAllViews()
            destroy()
        }
        classroomWebView = null
        screen = "classes"
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 4410) {
            val request = pendingRoomPermission
            pendingRoomPermission = null
            if (request != null) {
                if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                    val resources = request.resources.filter {
                        it == PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                    }.toTypedArray()
                    request.grant(resources)
                } else request.deny()
            }
        }
    }

    private fun header(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setBackgroundColor(Color.WHITE)
        }
        val logo = try {
            ImageView(this).apply {
                assets.open("lingorain-logo.webp").use { setImageBitmap(BitmapFactory.decodeStream(it)) }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        } catch (_: Exception) { null }
        if (logo != null) bar.addView(logo, LinearLayout.LayoutParams(dp(38), dp(38)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        brand.addView(label("Lingorain", 17f, forest, true))
        brand.addView(label(if (user?.optString("role") == "teacher") "TEACHER STUDIO" else "YOUR LEARNING SPACE", 8f, muted, true).apply { letterSpacing = .12f })
        bar.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val profileAvatar = avatarView(user?.optString("name") ?: "LR", user?.optString("avatar").orEmpty(), 40).apply {
            setOnClickListener { screen = "profile"; render() }
        }
        bar.addView(profileAvatar, LinearLayout.LayoutParams(dp(40), dp(40)))
        return bar
    }

    private fun welcome(b: LinearLayout) {
        val brand = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(2), dp(4), dp(2), dp(14)) }
        try {
            val mark = ImageView(this).apply {
                assets.open("lingorain-logo.webp").use { setImageBitmap(BitmapFactory.decodeStream(it)) }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            brand.addView(mark, LinearLayout.LayoutParams(dp(46), dp(46)))
        } catch (_: Exception) { }
        val brandText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        brandText.addView(label("Lingorain", 21f, forest, true))
        brandText.addView(label("LEARN · CONNECT · GROW", 8f, muted, true).apply { letterSpacing = .16f })
        brand.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        brand.addView(label("ENGLISH, REIMAGINED", 8f, teal, true).apply {
            background = rounded(soft, 30); setPadding(dp(11), dp(8), dp(11), dp(8)); letterSpacing = .08f
        })
        b.addView(brand)

        // Local gradient is immediate; the official Lingorain learning photo fades in from a background task.
        val hero = FrameLayout(this).apply { background = gradient(forest, Color.rgb(38, 116, 91), 30); clipToOutline = true; elevation = dp(3).toFloat() }
        val heroPhoto = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = .78f
            tag = apiBase + "/images/hero-online-640.webp"
        }
        hero.addView(heroPhoto, FrameLayout.LayoutParams(-1, -1))
        loadHeroPhoto(heroPhoto, heroPhoto.tag as String)
        val shade = View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.argb(230, 20, 62, 55), Color.argb(125, 20, 62, 55), Color.argb(45, 20, 62, 55))
            ).apply { cornerRadius = dp(30).toFloat() }
        }
        hero.addView(shade, FrameLayout.LayoutParams(-1, -1))
        hero.addView(View(this).apply { background = circle(Color.argb(34, 222, 243, 224)) },
            FrameLayout.LayoutParams(dp(220), dp(220), Gravity.TOP or Gravity.END).apply { rightMargin = -dp(76); topMargin = -dp(72) })
        hero.addView(View(this).apply { background = circle(Color.argb(24, 246, 209, 157)) },
            FrameLayout.LayoutParams(dp(150), dp(150), Gravity.BOTTOM or Gravity.END).apply { rightMargin = -dp(36); bottomMargin = dp(62) })
        hero.addView(View(this).apply { background = circle(Color.argb(22, 255, 255, 255)) },
            FrameLayout.LayoutParams(dp(78), dp(78), Gravity.CENTER_VERTICAL or Gravity.END).apply { rightMargin = dp(42); topMargin = dp(8) })

        val copy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(24), dp(25), dp(24), dp(22)) }
        copy.addView(label("A BETTER WAY TO LEARN", 9f, gold, true).apply { letterSpacing = .2f })
        gap(copy, 16)
        copy.addView(label("Speak with\nconfidence.", 34f, Color.WHITE, true).apply { setLineSpacing(dp(2).toFloat(), 1f) })
        gap(copy, 11)
        copy.addView(label("Real teachers. Personal lessons.\nA learning plan made around you.", 13f, Color.rgb(224, 239, 230)).apply { setLineSpacing(dp(4).toFloat(), 1.05f) })
        gap(copy, 17)
        val feature = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(Color.argb(42, 255, 255, 255), 30); setPadding(dp(11), dp(8), dp(12), dp(8)) }
        feature.addView(label("●", 9f, gold, true))
        feature.addView(label("  LIVE 1:1 LESSONS  ·  VERIFIED TEACHERS", 8f, Color.WHITE, true).apply { letterSpacing = .05f })
        copy.addView(feature, LinearLayout.LayoutParams(-2, -2))
        hero.addView(copy, FrameLayout.LayoutParams(-1, -1))

        val sessionCard = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(Color.WHITE, 18); elevation = dp(8).toFloat(); setPadding(dp(13), dp(11), dp(16), dp(11)) }
        val avatarStack = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf("A" to teal, "L" to Color.rgb(201, 145, 105), "M" to Color.rgb(108, 132, 119)).forEachIndexed { index, pair ->
            avatarStack.addView(label(pair.first, 10f, Color.WHITE, true).apply { gravity = Gravity.CENTER; background = circle(pair.second) },
                LinearLayout.LayoutParams(dp(28), dp(28)).apply { if (index > 0) leftMargin = -dp(7) })
        }
        sessionCard.addView(avatarStack)
        val sessionText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        sessionText.addView(label("YOUR NEXT SESSION", 8f, teal, true).apply { letterSpacing = .1f })
        sessionText.addView(label("A teacher who gets you", 11f, forest, true))
        sessionCard.addView(sessionText)
        hero.addView(sessionCard, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { rightMargin = dp(15); bottomMargin = dp(14) })
        b.addView(hero, LinearLayout.LayoutParams(-1, dp(365)))

        gap(b, 23)
        b.addView(label("Your goals. Your pace. Your teacher.", 20f, forest, true))
        gap(b, 7)
        b.addView(label("Everything you need to make real progress, in one focused learning app.", 13f, muted).apply { setLineSpacing(dp(3).toFloat(), 1.05f) })
        gap(b, 17)
        val benefits = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Personal plan", "Flexible times", "Real progress").forEach { text ->
            benefits.addView(label(text, 9f, teal, true).apply { background = rounded(Color.WHITE, 30, line); setPadding(dp(9), dp(8), dp(9), dp(8)) },
                LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(4), 0) })
        }
        b.addView(benefits)
        gap(b, 23)
        primary(b, "Create your account") { authMode = "register"; screen = "auth"; render() }
        gap(b, 10)
        secondary(b, "I already have an account") { authMode = "login"; screen = "auth"; render() }
        gap(b, 15)
        b.addView(label("Securely connected to your Lingorain account", 10f, muted).apply { gravity = Gravity.CENTER })
    }

    private fun auth(b: LinearLayout) {
        backLink(b, "Back") { screen = "welcome"; render() }
        gap(b, 18)
        b.addView(label(if (authMode == "register") "Create your account" else "Welcome back", 28f, forest, true))
        gap(b, 7)
        b.addView(label(if (authMode == "register") "Join Lingorain and start your English journey." else "Sign in to continue learning.", 14f, muted))
        gap(b, 18)
        if (authMode == "register") {
            b.addView(label("I WANT TO JOIN AS", 9f, teal, true).apply { letterSpacing = .13f })
            gap(b, 8)
            choiceRow(b, listOf("Student" to "student", "Teacher" to "teacher"), roleChoice) { roleChoice = it; render() }
            gap(b, 16)
        }
        val name = if (authMode == "register") input(b, "Full name", "Your name") else null
        val email = input(b, "Email address", "name@example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = input(b, "Password", if (authMode == "register") "At least 12 characters" else "Your password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        gap(b, 8)
        error(b)
        primary(b, if (authMode == "register") "Create account" else "Sign in") {
            val payload = JSONObject().put("email", email.text.toString().trim()).put("password", password.text.toString())
            if (authMode == "register") payload.put("name", name?.text.toString().trim()).put("nativeLang", "en").put("timeZone", TimeZone.getDefault().id).put("role", roleChoice)
            api("POST", if (authMode == "register") "auth/register" else "auth/login", payload) { data, status ->
                if (status in 200..299) {
                    if (data?.optBoolean("verificationRequired") == true) {
                        errorText = "Account created. Please verify your email, then sign in."
                        screen = "auth"; authMode = "login"; render()
                    } else {
                        user = data?.optJSONObject("user")
                        if (user != null) {
                            if (user?.optString("role") == "teacher" || authMode == "login") loadDashboard()
                            else { screen = "path"; render() }
                        } else render()
                    }
                } else {
                    errorText = authError(data?.optString("error") ?: "network")
                    render()
                }
            }
        }
        gap(b, 16)
        secondary(b, if (authMode == "register") "I already have an account" else "Create a new account") {
            authMode = if (authMode == "register") "login" else "register"; render()
        }
        if (authMode == "register") {
            gap(b, 12)
            b.addView(label("Use at least 12 characters for your password.", 11f, muted))
        }
    }

    private fun pathChoice(b: LinearLayout) {
        backLink(b, "Sign out") { logout() }
        gap(b, 16)
        b.addView(label("How would you like to begin?", 26f, forest, true))
        gap(b, 8)
        b.addView(label("Choose the path that feels right. You can also skip the test and browse all available teachers.", 14f, muted))
        gap(b, 22)
        val test = card(Color.WHITE)
        test.addView(pill("PERSONALIZED START"))
        gap(test, 13)
        test.addView(label("Find your English level", 20f, forest, true))
        gap(test, 7)
        test.addView(label("Take the official Lingorain placement test and see teacher matches based on your result.", 13f, muted))
        gap(test, 16)
        primary(test, "Start placement test") { screen = "test_setup"; render() }
        b.addView(test)
        gap(b, 14)
        val browse = card(Color.WHITE)
        browse.addView(label("Choose a teacher directly", 20f, forest, true))
        gap(browse, 7)
        browse.addView(label("No test required. Browse real teacher profiles, check availability and book a lesson.", 13f, muted))
        gap(browse, 16)
        secondary(browse, "Browse teachers") { loadTeachers() }
        b.addView(browse)
    }

    private fun testSetup(b: LinearLayout) {
        backLink(b, "Back") { screen = "path"; render() }
        gap(b, 14)
        b.addView(label("Before we begin", 26f, forest, true))
        gap(b, 8)
        b.addView(label("Tell us a little about your learning goals.", 14f, muted))
        gap(b, 20)
        b.addView(label("WHO IS LEARNING?", 10f, muted, true).apply { letterSpacing = .12f })
        gap(b, 9)
        choiceRow(b, listOf("Adults" to "adults", "Kids" to "kids"), audience) { audience = it; render() }
        gap(b, 20)
        b.addView(label("YOUR LEARNING GOAL", 10f, muted, true).apply { letterSpacing = .12f })
        gap(b, 9)
        val goals = listOf("Any goal", "Conversation", "IELTS", "TOEFL", "TOEIC", "Business", "Travel", "Kids")
        goals.chunked(2).forEach { row ->
            val lineRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.forEach { item ->
                val value = if (item == "Any goal") "" else item
                val v = label(item, 12f, if (goal == value) Color.WHITE else forest, true).apply {
                    gravity = Gravity.CENTER; background = rounded(if (goal == value) forest else Color.WHITE, 12, if (goal == value) forest else line)
                    setPadding(dp(10), dp(12), dp(10), dp(12))
                    setOnClickListener { goal = value; render() }
                }
                lineRow.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            b.addView(lineRow)
        }
        gap(b, 22)
        primary(b, "Continue to the test") {
            api("GET", "assessment/questions?goal=" + java.net.URLEncoder.encode(goal, "UTF-8"), null) { data, status ->
                if (status == 200 && data != null) {
                    questions = data.optJSONArray("questions") ?: JSONArray()
                    answers = JSONArray()
                    for (i in 0 until questions.length()) answers.put(-1)
                    questionIndex = 0; screen = "test_question"; render()
                } else { errorText = "Could not load the placement test."; render() }
            }
        }
    }

    private fun testQuestion(b: LinearLayout) {
        backLink(b, "Exit test") { screen = "test_setup"; render() }
        if (questions.length() == 0) { b.addView(label("No questions are available.", 14f, muted)); return }
        val q = questions.optJSONObject(questionIndex) ?: JSONObject()
        val total = questions.length()
        val selected = answers.optInt(questionIndex, -1)
        gap(b, 10)
        b.addView(label("QUESTION ${questionIndex + 1} OF $total", 10f, teal, true).apply { letterSpacing = .13f })
        gap(b, 10)
        val progress = LinearLayout(this).apply { background = rounded(line, 20) }
        val fill = View(this).apply { background = rounded(teal, 20) }
        progress.addView(fill, LinearLayout.LayoutParams(0, dp(6), (questionIndex + 1).toFloat()))
        b.addView(progress, LinearLayout.LayoutParams(-1, dp(6)))
        gap(b, 22)
        b.addView(label(q.optString("band"), 11f, muted, true))
        gap(b, 8)
        b.addView(label(q.optString("prompt"), 22f, forest, true))
        gap(b, 20)
        val options = q.optJSONArray("options") ?: JSONArray()
        for (i in 0 until options.length()) {
            val isSelected = selected == i
            val option = label("${"ABCD"[i]}     ${options.optString(i)}", 14f, if (isSelected) forest else ink, isSelected).apply {
                background = rounded(if (isSelected) soft else Color.WHITE, 15, if (isSelected) teal else line)
                setPadding(dp(16), dp(17), dp(16), dp(17))
                setOnClickListener { answers.put(questionIndex, i); render() }
            }
            b.addView(option, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(7), 0, dp(7)) })
        }
        gap(b, 20)
        error(b)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        secondary(actions, "Back") { questionIndex = (questionIndex - 1).coerceAtLeast(0); render() }
        val nextText = if (questionIndex == total - 1) "Submit test" else "Next question"
        primary(actions, nextText) {
            if (answers.optInt(questionIndex, -1) < 0) { errorText = "Choose an answer to continue."; render() }
            else if (questionIndex < total - 1) { questionIndex++; render() }
            else submitAssessment()
        }
        b.addView(actions)
    }

    private fun submitAssessment() {
        val payload = JSONObject().put("goal", goal).put("audience", audience).put("answers", answers)
        api("POST", "assessment", payload) { data, status ->
            if (status in 200..299 && data != null) {
                assessment = data.optJSONObject("assessment")
                teachers = data.optJSONArray("teachers") ?: JSONArray()
                screen = "results"; render()
            } else { errorText = authError(data?.optString("error") ?: "network"); render() }
        }
    }

    private fun results(b: LinearLayout) {
        backLink(b, "Back to dashboard") { screen = "dashboard"; loadDashboard() }
        gap(b, 14)
        val result = assessment
        val hero = card(forest, false)
        hero.addView(label("YOUR PLACEMENT RESULT", 10f, gold, true).apply { letterSpacing = .14f })
        gap(hero, 10)
        hero.addView(label(result?.optString("level") ?: user?.optString("level", "—") ?: "—", 48f, Color.WHITE, true))
        hero.addView(label("Your level is now saved to your Lingorain account.", 13f, Color.rgb(220, 233, 225)))
        if (result != null) hero.addView(label("Score: ${result.optInt("score")} / ${if (goal.isBlank()) 15 else 20}", 12f, gold, true))
        b.addView(hero)
        gap(b, 22)
        b.addView(label("Your recommended teachers", 22f, forest, true))
        gap(b, 7)
        b.addView(label("Choose a teacher to continue to their timetable and booking options.", 13f, muted))
        gap(b, 14)
        renderTeacherCards(b, teachers, true)
    }

    private fun loadTeachers() {
        api("GET", "teachers", null) { data, status ->
            if (status == 200 && data != null) { teachers = data.optJSONArray("teachers") ?: JSONArray(); screen = "teachers"; render() }
            else { errorText = "Teacher directory could not be loaded."; render() }
        }
    }

    private fun teachersScreen(b: LinearLayout) {
        backLink(b, "Back") { screen = if (user == null) "welcome" else "path"; render() }
        gap(b, 14)
        b.addView(label("Meet your teachers", 26f, forest, true))
        gap(b, 7)
        b.addView(label("Explore approved teacher profiles, teaching styles, ratings and real availability.", 14f, muted))
        gap(b, 16)
        renderTeacherCards(b, teachers, false)
    }

    private fun renderTeacherCards(b: LinearLayout, list: JSONArray, matched: Boolean) {
        if (list.length() == 0) {
            b.addView(card(Color.WHITE).apply { addView(label("No available teachers were found right now.", 14f, muted)) })
            return
        }
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val id = item.optInt("id")
            val c = card(Color.WHITE)
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val avatar = label(initials(item.optString("name")), 17f, forest, true).apply {
                gravity = Gravity.CENTER; background = rounded(soft, 16)
            }
            top.addView(avatar, LinearLayout.LayoutParams(dp(54), dp(54)))
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
            details.addView(label(item.optString("name"), 16f, forest, true))
            details.addView(label(item.optString("headline"), 11f, muted).apply { maxLines = 2 })
            top.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(label("★ ${item.optDouble("rating", 0.0).let { String.format(Locale.US, "%.1f", it) }}", 12f, Color.rgb(166, 125, 45), true))
            c.addView(top)
            gap(c, 12)
            c.addView(label("${item.optString("accent")} · ${item.optString("country")}", 11f, muted))
            gap(c, 5)
            c.addView(label(item.optString("speaks"), 11f, teal, true))
            if (matched && item.optJSONArray("matchReasons") != null) {
                gap(c, 8)
                c.addView(pill("MATCHED TO YOUR LEVEL"))
            }
            gap(c, 14)
            primary(c, "View profile & availability") {
                if (matched) {
                    val assessmentId = assessment?.optInt("id") ?: 0
                    api("POST", "assessment/choose-teacher", JSONObject().put("assessmentId", assessmentId).put("teacherId", id)) { data, status ->
                        if (status in 200..299) loadTeacher(id) else { errorText = "Could not confirm this teacher. Please refresh your results."; render() }
                    }
                } else loadTeacher(id)
            }
            b.addView(c)
            gap(b, 12)
        }
    }

    private fun loadTeacher(id: Int) {
        selectedTeacherId = id
        selectedSlot = ""
        selectedPackageId = 0
        api("GET", "teachers/$id", null) { data, status ->
            if (status == 200 && data != null) {
                teacherData = data
                teacher = data.optJSONObject("teacher")
                screen = "teacher"; render()
            } else { errorText = "This teacher profile is currently unavailable."; render() }
        }
    }

    private fun teacherScreen(b: LinearLayout) {
        backLink(b, "All teachers") { screen = "teachers"; render() }
        val t = teacher ?: return
        gap(b, 14)
        val profile = card(Color.WHITE)
        val heroRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heroRow.addView(avatarView(t.optString("name"), t.optString("avatar"), 68), LinearLayout.LayoutParams(dp(68), dp(68)))
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), 0, 0, 0) }
        info.addView(label(t.optString("name"), 20f, forest, true))
        info.addView(label(t.optString("headline"), 12f, muted))
        info.addView(label("★ ${String.format(Locale.US, "%.1f", t.optDouble("rating", 0.0))}  ·  ${t.optInt("reviewsCount")} reviews", 11f, teal, true))
        heroRow.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
        profile.addView(heroRow)
        gap(profile, 15)
        val tags = t.optString("tags").split(",").map { it.trim() }.filter { it.isNotBlank() }
        val levels = t.optString("levels").split(",").map { it.trim() }.filter { it.isNotBlank() }
        val facts = listOf(
            "Country" to t.optString("country"),
            "Accent" to t.optString("accent"),
            "Languages" to t.optString("speaks"),
            "Teaching levels" to levels.joinToString(", "),
            "Lessons taught" to t.optInt("lessonsCount").toString(),
        ).filter { it.second.isNotBlank() && it.second != "0" }
        if (t.optBoolean("certified")) {
            gap(profile, 10)
            profile.addView(pill(if (t.optBoolean("credentialVerified")) "VERIFIED CERTIFIED TEACHER" else "CERTIFIED TEACHER"))
        }
        if (t.optString("bio").isNotBlank()) {
            gap(profile, 15)
            profile.addView(label("ABOUT THE TEACHER", 10f, teal, true))
            gap(profile, 6)
            profile.addView(label(t.optString("bio"), 13f, muted))
        }
        if (facts.isNotEmpty()) {
            gap(profile, 16)
            profile.addView(label("TEACHER DETAILS", 10f, teal, true))
            gap(profile, 8)
            facts.forEach { (title, value) ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
                row.addView(label(title, 12f, muted, true), LinearLayout.LayoutParams(dp(112), -2))
                row.addView(label(value, 12f, ink))
                profile.addView(row)
                gap(profile, 7)
            }
        }
        if (tags.isNotEmpty()) {
            gap(profile, 10)
            profile.addView(label("SPECIALTIES", 10f, teal, true))
            gap(profile, 7)
            val tagColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            tags.chunked(2).forEach { group ->
                val tagRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                group.forEach { tag ->
                    tagRow.addView(label(tag, 11f, forest, true).apply {
                        background = rounded(soft, 20)
                        setPadding(dp(10), dp(7), dp(10), dp(7))
                    }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(0, 0, dp(6), dp(6)) })
                }
                tagColumn.addView(tagRow)
            }
            profile.addView(tagColumn)
        }
        val introUrl = t.optString("introVideoUrl")
        val sampleUrl = t.optString("sampleVideoUrl")
        if (introUrl.isNotBlank() || sampleUrl.isNotBlank()) {
            gap(profile, 12)
            profile.addView(label("TEACHER VIDEOS", 10f, teal, true))
            gap(profile, 7)
            if (introUrl.isNotBlank()) secondary(profile, "Watch introduction video") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(introUrl))) }
            }
            if (sampleUrl.isNotBlank()) secondary(profile, "Watch sample teaching") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sampleUrl))) }
            }
        }
        b.addView(profile)
        val reviewRows = teacherData?.optJSONArray("reviews") ?: JSONArray()
        gap(b, 18)
        b.addView(label("Student reviews", 20f, forest, true))
        gap(b, 8)
        if (reviewRows.length() == 0) {
            b.addView(card(Color.WHITE).apply { addView(label("No written reviews yet.", 13f, muted)) })
        } else {
            for (i in 0 until minOf(reviewRows.length(), 10)) {
                val review = reviewRows.optJSONObject(i) ?: continue
                b.addView(card(Color.WHITE).apply {
                    addView(label(review.optString("name", "Student"), 13f, forest, true))
                    gap(this, 4)
                    addView(label("★".repeat(review.optInt("rating").coerceIn(0, 5)), 12f, gold, true))
                    if (review.optString("comment").isNotBlank()) {
                        gap(this, 6)
                        addView(label(review.optString("comment"), 12f, muted))
                    }
                })
                gap(b, 8)
            }
        }
        gap(b, 20)
        b.addView(label("Book a lesson", 22f, forest, true))
        gap(b, 7)
        b.addView(label("Select lesson length, then choose one of the teacher's live available times.", 13f, muted))
        gap(b, 15)
        choiceRow(b, listOf("25 minutes" to "25", "50 minutes" to "50"), selectedDuration.toString()) {
            selectedDuration = it.toInt(); selectedSlot = ""; selectedTrial = false; selectedPackageId = 0; selectedGroupLessonId = 0; render()
        }
        gap(b, 14)
        val slots = teacherData?.optJSONArray(if (selectedDuration == 25) "slots25" else "slots50") ?: JSONArray()
        b.addView(label("AVAILABLE TIMES", 10f, muted, true).apply { letterSpacing = .14f })
        gap(b, 8)
        if (slots.length() == 0) {
            b.addView(card(Color.WHITE).apply { addView(label("No available times are currently listed. Please check again later.", 13f, muted)) })
        } else {
            for (i in 0 until minOf(slots.length(), 24)) {
                val iso = slots.optString(i)
                val selected = iso == selectedSlot
                val slotView = label(formatSlot(iso), 13f, if (selected) Color.WHITE else forest, true).apply {
                    gravity = Gravity.CENTER
                    background = rounded(if (selected) forest else Color.WHITE, 13, if (selected) forest else line)
                    setPadding(dp(12), dp(14), dp(12), dp(14))
                    setOnClickListener { selectedSlot = iso; selectedGroupLessonId = 0; selectedTrial = false; render() }
                }
                b.addView(slotView, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(5), 0, dp(5)) })
            }
        }
        gap(b, 16)
        val groupSlots = teacherData?.optJSONArray("groupSlots") ?: JSONArray()
        if (groupSlots.length() > 0) {
            b.addView(label("SEMI-PRIVATE GROUP SESSIONS", 10f, muted, true).apply { letterSpacing = .14f })
            gap(b, 8)
            for (i in 0 until groupSlots.length()) {
                val group = groupSlots.optJSONObject(i) ?: continue
                val groupId = group.optInt("id")
                val iso = group.optString("iso")
                val duration = group.optInt("duration")
                val places = "${group.optInt("participantCount")} / ${group.optInt("capacity")} places filled"
                val active = selectedGroupLessonId == groupId
                val option = label("${formatSlot(iso)}\n$duration minutes  ·  $places", 12f, if (active) Color.WHITE else forest, true).apply {
                    background = rounded(if (active) forest else Color.WHITE, 13, if (active) forest else line)
                    setPadding(dp(14), dp(13), dp(14), dp(13))
                    setOnClickListener {
                        selectedSlot = iso; selectedDuration = duration; selectedGroupLessonId = groupId
                        selectedTrial = false; selectedPackageId = 0; render()
                    }
                }
                b.addView(option, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(5), 0, dp(5)) })
            }
        }
        gap(b, 14)
        val credits = teacherData?.optJSONArray("credits") ?: JSONArray()
        if (credits.length() > 0 && selectedGroupLessonId == 0) {
            b.addView(label("USE AN EXISTING LESSON CREDIT", 10f, muted, true))
            gap(b, 7)
            for (i in 0 until credits.length()) {
                val credit = credits.optJSONObject(i) ?: continue
                val id = credit.optInt("id")
                val text = "${credit.optInt("remainingLessons")} lessons · ${credit.optInt("duration")} min · package #$id"
                secondary(b, if (selectedPackageId == id) "✓  $text" else text) {
                    selectedPackageId = if (selectedPackageId == id) 0 else id; render()
                }
            }
            gap(b, 12)
        }
        val trialEligible = teacherData?.optBoolean("trialEligible") == true && selectedDuration == 25 && selectedGroupLessonId == 0
        if (trialEligible) {
            secondary(b, if (selectedTrial) "✓  Trial lesson (special first-lesson price)" else "Add a trial lesson option") {
                selectedTrial = !selectedTrial; render()
            }
            gap(b, 10)
        }
        error(b)
        primary(b, "Confirm lesson booking") {
            if (selectedSlot.isBlank()) { errorText = "Choose an available time first."; render(); return@primary }
            val payload = JSONObject()
                .put("teacherId", selectedTeacherId).put("startAt", selectedSlot)
                .put("duration", selectedDuration).put("trial", selectedTrial)
                .put("classType", if (selectedGroupLessonId > 0) "semi_private" else "private")
                .put("groupLessonId", selectedGroupLessonId).put("packageId", if (selectedTrial || selectedGroupLessonId > 0) 0 else selectedPackageId)
            api("POST", "booking", payload) { data, status ->
                if (status in 200..299) { Toast.makeText(this, "Lesson booking created.", Toast.LENGTH_LONG).show(); screen = "dashboard"; loadDashboard() }
                else {
                    errorText = when (data?.optString("error")) {
                        "balance" -> "Your wallet balance is not enough. Open Wallet to top up."
                        "placement_required" -> "Please choose one of your recommended teachers first."
                        "slot" -> "This time is no longer available. Please choose another time."
                        "credit" -> "This lesson credit is not valid for this teacher or duration."
                        "trial" -> "A trial lesson is not available for this teacher."
                        else -> "Booking could not be completed. Please try again."
                    }
                    if (data?.optString("error") == "balance") screen = "wallet"
                    render()
                }
            }
        }
        gap(b, 12)
        secondary(b, "Explore lesson packages") { loadPackages() }
    }

    private fun loadPackages() {
        api("GET", "packages", null) { data, status ->
            if (status == 200 && data != null) { packagesData = data; screen = "packages"; render() }
            else { errorText = "Packages could not be loaded."; render() }
        }
    }

    private fun packagesScreen(b: LinearLayout) {
        backLink(b, "Back to dashboard") { screen = "dashboard"; loadDashboard() }
        val data = packagesData ?: return
        gap(b, 14)
        b.addView(label("Lesson packages", 26f, forest, true))
        gap(b, 7)
        b.addView(label("Choose a lesson plan with the teacher selected in your placement results.", 13f, muted))
        gap(b, 15)
        b.addView(card(forest, false).apply {
            addView(label("AVAILABLE WALLET BALANCE", 9f, gold, true))
            gap(this, 6)
            addView(label(money(data.optInt("balance")), 28f, Color.WHITE, true))
        })
        val tutor = data.optJSONObject("assignedTeacher")
        if (tutor == null) {
            gap(b, 15)
            b.addView(card(Color.WHITE).apply { addView(label("Choose a teacher first", 18f, forest, true)); gap(this, 7); addView(label("Your account is on the direct-selection path. Browse teachers and book a lesson without taking a placement test.", 13f, muted)) })
            gap(b, 12)
            primary(b, "Browse teachers") { loadTeachers() }
            return
        }
        gap(b, 18)
        b.addView(label("Your teacher", 11f, muted, true))
        b.addView(label(tutor.optString("name"), 18f, forest, true))
        gap(b, 18)
        b.addView(label("LESSON LENGTH", 10f, muted, true))
        gap(b, 8)
        choiceRow(b, listOf("25 min" to "25", "50 min" to "50"), packageDuration.toString()) { packageDuration = it.toInt(); render() }
        gap(b, 16)
        b.addView(label("NUMBER OF LESSONS", 10f, muted, true))
        gap(b, 8)
        val plans = data.optJSONObject("plans")?.optJSONArray(packageDuration.toString()) ?: JSONArray()
        for (i in 0 until plans.length()) {
            val plan = plans.optJSONObject(i) ?: continue
            val count = plan.optInt("count")
            val discount = plan.optInt("discount")
            val chosen = count == packageCount
            val item = label("$count lessons     ${if (discount > 0) "$discount% saving" else "Standard price"}", 13f, if (chosen) Color.WHITE else forest, true).apply {
                background = rounded(if (chosen) forest else Color.WHITE, 13, if (chosen) forest else line)
                setPadding(dp(14), dp(15), dp(14), dp(15))
                setOnClickListener { packageCount = count; render() }
            }
            b.addView(item, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, dp(4), 0, dp(4)) })
        }
        val price50 = data.optJSONObject("pricing")?.optInt("student50") ?: 0
        val price25 = data.optJSONObject("pricing")?.optInt("student25") ?: 0
        val unit = if (packageDuration == 50) price50 else if (price25 > 0) price25 else (price50 * .55).toInt()
        val discount = plans.let { arr -> (0 until arr.length()).map { arr.optJSONObject(it) }.firstOrNull { it?.optInt("count") == packageCount }?.optInt("discount") ?: 0 }
        val total = ((unit * (100 - discount) / 100.0).toInt()) * packageCount
        gap(b, 14)
        b.addView(card(Color.WHITE).apply {
            addView(label("PACKAGE TOTAL", 10f, muted, true))
            gap(this, 7)
            addView(label(money(total), 28f, forest, true))
            addView(label("Includes $packageCount × $packageDuration minute lessons", 12f, muted))
        })
        gap(b, 14)
        error(b)
        primary(b, "Purchase package") {
            val payload = JSONObject().put("teacherId", tutor.optInt("id")).put("duration", packageDuration)
                .put("count", packageCount).put("expectedTotal", total).put("purchaseKey", UUID.randomUUID().toString())
            api("POST", "packages/purchase", payload) { response, status ->
                if (status in 200..299) { Toast.makeText(this, "Package purchased successfully.", Toast.LENGTH_LONG).show(); loadDashboard() }
                else { errorText = if (response?.optString("error") == "balance") "Insufficient wallet balance. Please top up first." else "Package purchase could not be completed."; if (response?.optString("error") == "balance") screen = "wallet"; render() }
            }
        }
        gap(b, 10)
        secondary(b, "My purchased packages") {
            val owned = data.optJSONArray("owned") ?: JSONArray()
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            for (i in 0 until owned.length()) {
                val p = owned.optJSONObject(i) ?: continue
                list.addView(label("${p.optString("teacherName")} · ${p.optInt("remainingLessons")} / ${p.optInt("totalLessons")} lessons", 12f, ink))
            }
            b.addView(card(Color.WHITE).apply { addView(list) })
        }
    }

    private fun loadDashboard(targetScreen: String = "dashboard") {
        api("GET", "dashboard", null) { data, status ->
            if (status == 200 && data != null) {
                dashboardData = data
                user = data.optJSONObject("user") ?: user
                screen = targetScreen
                errorText = ""
                render()
            } else {
                errorText = "Your dashboard could not be loaded."
                screen = targetScreen
                render()
            }
        }
    }

    private fun dashboardScreen(b: LinearLayout) {
        val data = dashboardData
        val account = data?.optJSONObject("user") ?: user
        if (account?.optString("role") == "teacher") { teacherDashboardScreen(b, data, account); return }
        val firstName = account?.optString("name")?.substringBefore(" ")?.ifBlank { "there" } ?: "there"
        b.addView(label("YOUR LEARNING SPACE", 9f, teal, true).apply { letterSpacing = .18f })
        gap(b, 7)
        b.addView(label("Hello, $firstName", 28f, forest, true))
        gap(b, 4)
        b.addView(label("Ready to make today count?", 13f, muted))
        gap(b, 17)

        val hero = FrameLayout(this).apply { background = gradient(forest, Color.rgb(36, 104, 83), 24); clipToOutline = true }
        hero.addView(View(this).apply { background = circle(Color.argb(30, 230, 206, 164)) },
            FrameLayout.LayoutParams(dp(155), dp(155), Gravity.TOP or Gravity.END).apply { rightMargin = -dp(40); topMargin = -dp(55) })
        val heroCopy = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(18)) }
        heroCopy.addView(label("YOUR ENGLISH JOURNEY", 8f, gold, true).apply { letterSpacing = .16f })
        gap(heroCopy, 7)
        val placement = data?.optJSONObject("assessment")
        val currentLevel = if (placement?.optString("status") == "completed") placement.optString("level", "A1") else account?.optString("level", "A1").orEmpty()
        heroCopy.addView(label(currentLevel.ifBlank { "A1" }, 35f, Color.WHITE, true))
        heroCopy.addView(label(if (placement?.optString("status") == "completed") "Your level is saved. Keep building your fluency." else "Find your level and get a learning path that fits.", 11f, Color.rgb(225, 238, 230)))
        gap(heroCopy, 11)
        heroCopy.addView(label(if (placement?.optString("status") == "completed") "VIEW YOUR PROGRESS  →" else "START PLACEMENT TEST  →", 9f, forest, true).apply {
            background = rounded(gold, 30); setPadding(dp(13), dp(10), dp(13), dp(10))
            setOnClickListener { if (placement?.optString("status") == "completed") { screen = "learn"; render() } else { screen = "path"; render() } }
        }, LinearLayout.LayoutParams(-2, -2))
        hero.addView(heroCopy, FrameLayout.LayoutParams(-1, -1))
        b.addView(hero, LinearLayout.LayoutParams(-1, -2))

        gap(b, 18)
        sectionHeading(b, "Your learning at a glance", "A quick view of your account")
        val lessonRows = data?.optJSONArray("lessons") ?: JSONArray()
        val completed = (0 until lessonRows.length()).count { lessonRows.optJSONObject(it)?.optString("status") == "completed" }
        val owned = data?.optJSONArray("packages") ?: JSONArray()
        val credits = (0 until owned.length()).sumOf { owned.optJSONObject(it)?.optInt("remainingLessons") ?: 0 }
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        stats.addView(statTile(completed.toString(), "Lessons done", teal), LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        stats.addView(statTile(credits.toString(), "Credits left", Color.rgb(173, 132, 61)), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        stats.addView(statTile(money(account?.optInt("balance") ?: 0), "Wallet", forest), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(stats)

        gap(b, 21)
        sectionHeading(b, "Your next lesson", "Upcoming bookings and class details")
        val upcoming = (0 until lessonRows.length()).mapNotNull { lessonRows.optJSONObject(it) }
            .filter { it.optString("status") == "pending" || it.optString("status") == "confirmed" }
            .sortedBy { it.optString("startAt") }
        if (upcoming.isEmpty()) {
            gap(b, 9)
            val empty = card(Color.WHITE)
            empty.addView(label("Your next chapter starts here.", 16f, forest, true))
            gap(empty, 5)
            empty.addView(label("Find a teacher, explore their availability and book your first lesson.", 12f, muted))
            gap(empty, 13)
            primary(empty, "Explore teachers") { loadTeachers() }
            b.addView(empty)
        } else {
            val next = upcoming.first()
            val nextCard = card(Color.WHITE)
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(label(initials(next.optString("teacherName")), 15f, forest, true).apply { gravity = Gravity.CENTER; background = rounded(soft, 17) }, LinearLayout.LayoutParams(dp(48), dp(48)))
            val teacherInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(11), 0, 0, 0) }
            teacherInfo.addView(label(next.optString("teacherName", "Your teacher"), 15f, forest, true))
            teacherInfo.addView(label("${next.optInt("duration")} minute lesson · ${next.optString("status").uppercase(Locale.US)}", 10f, muted))
            top.addView(teacherInfo, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(pill("UP NEXT"))
            nextCard.addView(top)
            gap(nextCard, 14)
            nextCard.addView(label(formatSlot(next.optString("startAt")), 14f, teal, true))
            if (next.optString("topic").isNotBlank()) { gap(nextCard, 5); nextCard.addView(label(next.optString("topic"), 11f, muted)) }
            gap(nextCard, 12)
            secondary(nextCard, "View all classes") { screen = "classes"; render() }
            b.addView(nextCard)
            if (upcoming.size > 1) { gap(b, 8); b.addView(label("+ ${upcoming.size - 1} more upcoming lessons", 10f, muted)) }
        }

        gap(b, 21)
        sectionHeading(b, "Explore Lingorain", "The tools to keep moving forward")
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionTile("Find a teacher", "Browse profiles & times", "◎", teal) { loadTeachers() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        actions.addView(actionTile("Lesson packages", "Save with lesson bundles", "▦", Color.rgb(173, 132, 61)) { loadPackages() }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(actions)
        gap(b, 9)
        val actions2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions2.addView(actionTile("My learning", "Level & course credits", "↗", forest) { screen = "learn"; render() }, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        actions2.addView(actionTile("Wallet", "Balance & payments", "$", teal) { loadWallet() }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(actions2)
        gap(b, 9)
        secondary(b, "Open inbox") { loadMessages() }
    }

    private fun teacherDashboardScreen(b: LinearLayout, data: JSONObject?, account: JSONObject) {
        val profile = data?.optJSONObject("teacher")
        val stats = data?.optJSONObject("summary") ?: JSONObject()
        val rows = data?.optJSONArray("lessons") ?: JSONArray()
        val firstName = account.optString("name").substringBefore(" ").ifBlank { "Teacher" }
        b.addView(label("TEACHER STUDIO", 9f, teal, true).apply { letterSpacing = .18f })
        gap(b, 7)
        b.addView(label("Good to see you, $firstName", 25f, forest, true))
        gap(b, 4)
        b.addView(label("Your teaching workspace, organised around your day.", 12f, muted))
        gap(b, 16)

        val spotlight = FrameLayout(this).apply { background = gradient(Color.rgb(17, 58, 52), Color.rgb(38, 112, 88), 24); clipToOutline = true }
        spotlight.addView(View(this).apply { background = circle(Color.argb(30, 230, 206, 164)) },
            FrameLayout.LayoutParams(dp(180), dp(180), Gravity.TOP or Gravity.END).apply { rightMargin = -dp(55); topMargin = -dp(62) })
        val spotlightContent = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(18)) }
        spotlightContent.addView(label("YOUR TEACHING OVERVIEW", 8f, gold, true).apply { letterSpacing = .14f })
        gap(spotlightContent, 8)
        spotlightContent.addView(label("${stats.optInt("upcomingLessons")} upcoming classes", 23f, Color.WHITE, true))
        spotlightContent.addView(label("${stats.optInt("completedLessons")} completed · ${stats.optInt("students")} students taught", 11f, Color.rgb(223, 238, 229)))
        gap(spotlightContent, 13)
        spotlightContent.addView(label("OPEN MY CLASSES  →", 9f, forest, true).apply {
            background = rounded(gold, 30); setPadding(dp(13), dp(10), dp(13), dp(10))
            setOnClickListener { screen = "classes"; render() }
        }, LinearLayout.LayoutParams(-2, -2))
        spotlight.addView(spotlightContent, FrameLayout.LayoutParams(-1, -1))
        b.addView(spotlight)

        if (profile?.optBoolean("active") == false) {
            gap(b, 13)
            b.addView(card(Color.rgb(255, 248, 235)).apply {
                addView(label("PROFILE REVIEW", 9f, Color.rgb(145, 94, 24), true).apply { letterSpacing = .12f })
                gap(this, 5)
                addView(label("Your public teacher profile is waiting for approval.", 13f, forest, true))
                gap(this, 5)
                addView(label("Complete your details and submit the required documents to help the team review your profile.", 11f, muted))
                gap(this, 10)
                secondary(this, "Complete my profile") { screen = "profile"; render() }
            })
        }

        gap(b, 18)
        sectionHeading(b, "Your performance", "A live snapshot from your account")
        val statsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        statsRow.addView(statTile(stats.optInt("upcomingLessons").toString(), "Upcoming", teal), LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        statsRow.addView(statTile(stats.optInt("completedLessons").toString(), "Completed", Color.rgb(173, 132, 61)), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        statsRow.addView(statTile(stats.optInt("students").toString(), "Students", forest), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(statsRow)
        gap(b, 10)
        val walletStrip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(Color.WHITE, 16, line); setPadding(dp(15), dp(13), dp(15), dp(13)) }
        walletStrip.addView(label("Available earnings", 11f, muted), LinearLayout.LayoutParams(0, -2, 1f))
        walletStrip.addView(label(money(account.optInt("balance")), 16f, forest, true))
        walletStrip.setOnClickListener { loadWallet() }
        b.addView(walletStrip)

        gap(b, 21)
        sectionHeading(b, "Workspace", "Everything you need to run your lessons")
        val tools = listOf(
            Triple("My classes", "Students, bookings & history", "▣") to "classes",
            Triple("Teaching schedule", "Weekly hours & blocked dates", "◷") to "schedule",
            Triple("Teacher profile", "Public details & verification", "◉") to "profile",
            Triple("Wallet & earnings", "Payouts and transactions", "$") to "wallet",
            Triple("LingoRoom practice", "Prepare your classroom", "◫") to "learn",
            Triple("Messages", "Talk to your students", "✉") to "messages"
        )
        tools.chunked(2).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { (item, destination) ->
                row.addView(actionTile(item.first, item.second, item.third, teal) {
                    screen = destination
                    when (destination) {
                        "wallet" -> loadWallet()
                        "messages" -> loadMessages()
                        else -> render()
                    }
                }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            if (group.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            b.addView(row)
        }

        gap(b, 19)
        sectionHeading(b, "Upcoming classes", "Your next student sessions")
        val upcoming = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            .filter { it.optString("status") in listOf("pending", "confirmed") }
            .sortedBy { it.optString("startAt") }
        if (upcoming.isEmpty()) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply {
                addView(label("Your schedule is clear.", 15f, forest, true))
                gap(this, 4)
                addView(label("New student bookings will appear here as soon as they are made.", 11f, muted))
            })
        } else upcoming.take(4).forEach { lesson ->
            gap(b, 8)
            val lessonCard = card(Color.WHITE)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(label(initials(lesson.optString("studentName")), 14f, forest, true).apply { gravity = Gravity.CENTER; background = rounded(soft, 15) }, LinearLayout.LayoutParams(dp(44), dp(44)))
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            info.addView(label(lesson.optString("studentName", "Student"), 14f, forest, true))
            info.addView(label(formatSlot(lesson.optString("startAt")), 10f, muted))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(pill("${lesson.optInt("duration")} MIN"))
            lessonCard.addView(row)
            if (lesson.optString("topic").isNotBlank()) { gap(lessonCard, 8); lessonCard.addView(label(lesson.optString("topic"), 11f, muted)) }
            b.addView(lessonCard)
        }
        gap(b, 13)
        secondary(b, "Refresh dashboard") { loadDashboard() }
    }

    private fun removeTeacherVideo(kind: String) {
        api("POST", "profile/video", JSONObject().put("kind", kind).put("remove", true)) { _, status ->
            if (status in 200..299) {
                Toast.makeText(this, "Video removed.", Toast.LENGTH_SHORT).show()
                loadDashboard("profile")
            } else { errorText = "Video could not be removed."; render() }
        }
    }

    private fun teacherScheduleScreen(b: LinearLayout) {
        val slots = dashboardData?.optJSONArray("weeklySlots") ?: JSONArray()
        val blocked = dashboardData?.optJSONArray("blockedSlots") ?: JSONArray()
        val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        if (!scheduleEditorInitialized) {
            scheduleRanges.clear()
            selectedScheduleDays.clear()
            for (i in 0 until slots.length()) {
                val row = slots.optJSONObject(i) ?: continue
                val day = row.optInt("weekday").coerceIn(0, 6)
                scheduleRanges.add(Triple(day, row.optInt("startMinute"), row.optInt("endMinute")))
                selectedScheduleDays.add(day)
            }
            scheduleEditorInitialized = true
        }
        b.addView(label("My schedule", 26f, forest, true))
        gap(b, 5)
        b.addView(label("Manage your weekly teaching hours and unavailable dates.", 12f, muted))
        gap(b, 17)
        val summary = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        summary.addView(statTile(slots.length().toString(), "Weekly windows", teal), LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        summary.addView(statTile(blocked.length().toString(), "Blocked times", Color.rgb(173, 132, 61)), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(summary)
        gap(b, 21)
        sectionHeading(b, "Weekly availability", "Select the days and add time windows")
        gap(b, 10)
        val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        days.forEachIndexed { index, day ->
            val selected = selectedScheduleDays.contains(index)
            dayRow.addView(label(day, 9f, if (selected) Color.WHITE else forest, true).apply {
                gravity = Gravity.CENTER
                background = rounded(if (selected) forest else Color.WHITE, 10, if (selected) forest else line)
                setPadding(dp(6), dp(12), dp(6), dp(12))
                setOnClickListener {
                    if (selectedScheduleDays.contains(index)) selectedScheduleDays.remove(index) else selectedScheduleDays.add(index)
                    render()
                }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        b.addView(dayRow)
        gap(b, 12)
        val startInput = input(b, "Start time (24h)", "09:00")
        val endInput = input(b, "End time (24h)", "18:00")
        secondary(b, "Add time window to selected days") {
            fun parseMinutes(value: String): Int? {
                val parts = value.trim().split(":")
                if (parts.size != 2) return null
                val h = parts[0].toIntOrNull() ?: return null
                val m = parts[1].toIntOrNull() ?: return null
                if (h !in 0..23 || m !in listOf(0, 30)) return null
                return h * 60 + m
            }
            val start = parseMinutes(startInput.text.toString())
            val end = if (endInput.text.toString().trim() == "24:00") 1440 else parseMinutes(endInput.text.toString())
            if (selectedScheduleDays.isEmpty() || start == null || end == null || end <= start) {
                errorText = "Choose at least one day and a valid half-hour time range."
                render()
            } else {
                selectedScheduleDays.forEach { day ->
                    val range = Triple(day, start, end)
                    if (!scheduleRanges.contains(range)) scheduleRanges.add(range)
                }
                render()
            }
        }
        gap(b, 14)
        sectionHeading(b, "Your saved windows", "Remove an item with the delete control")
        val ordered = scheduleRanges.distinct().sortedWith(compareBy<Triple<Int, Int, Int>> { it.first }.thenBy { it.second })
        if (ordered.isEmpty()) {
            gap(b, 7)
            b.addView(card(Color.WHITE).apply { addView(label("No teaching hours selected.", 12f, muted)) })
        } else ordered.forEach { range ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(Color.WHITE, 13, line)
                setPadding(dp(12), dp(10), dp(9), dp(10))
            }
            row.addView(label(days[range.first], 11f, forest, true), LinearLayout.LayoutParams(dp(48), -2))
            row.addView(label(String.format(Locale.US, "%02d:%02d – %02d:%02d", range.second / 60, range.second % 60, range.third / 60, range.third % 60), 11f, teal, true), LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label("×", 20f, Color.rgb(170, 72, 64), true).apply {
                setPadding(dp(10), dp(2), dp(10), dp(2))
                setOnClickListener { scheduleRanges.remove(range); render() }
            })
            gap(b, 6)
            b.addView(row)
        }
        gap(b, 10)
        error(b)
        primary(b, "Save weekly schedule") {
            saveWeeklySchedule(scheduleRanges.distinct().sortedWith(compareBy<Triple<Int, Int, Int>> { it.first }.thenBy { it.second }))
        }
        gap(b, 23)
        sectionHeading(b, "Unavailable dates", "Block up to 24 hours at a time")
        val defaultDate = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val date = input(b, "Date (YYYY-MM-DD)", defaultDate)
        val blockStart = input(b, "From (HH:mm)", "09:00")
        val blockEnd = input(b, "Until (HH:mm)", "10:00")
        val reason = input(b, "Reason (optional)", "Personal time")
        secondary(b, "Add unavailable time") {
            try {
                val parser = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                parser.isLenient = false
                val startDate = parser.parse(date.text.toString().trim() + " " + blockStart.text.toString().trim())
                val endDate = parser.parse(date.text.toString().trim() + " " + blockEnd.text.toString().trim())
                if (startDate == null || endDate == null || endDate.time <= startDate.time) throw IllegalArgumentException()
                createBlockedTime(startDate.toInstant().toString(), endDate.toInstant().toString(), reason.text.toString().trim())
            } catch (_: Exception) {
                errorText = "Enter a valid future date and time range."
                render()
            }
        }
        gap(b, 20)
        sectionHeading(b, "Blocked dates", "Unavailable times saved to your account")
        if (blocked.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No blocked time slots.", 12f, muted)) })
        } else for (i in 0 until blocked.length()) {
            val item = blocked.optJSONObject(i) ?: continue
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(Color.WHITE, 14, line)
                setPadding(dp(12), dp(12), dp(10), dp(12))
            }
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            details.addView(label(item.optString("reason").ifBlank { "Unavailable" }, 12f, forest, true))
            details.addView(label(formatSlot(item.optString("startAt")) + " – " + formatSlot(item.optString("endAt")), 9f, muted))
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(label("Remove", 9f, Color.rgb(170, 72, 64), true).apply { setOnClickListener { unblockTime(item.optInt("id")) } })
            gap(b, 7)
            b.addView(row)
        }
        gap(b, 14)
        secondary(b, "Refresh schedule") { scheduleEditorInitialized = false; loadDashboard("schedule") }
    }

    private fun classesScreen(b: LinearLayout) {
        val rows = dashboardData?.optJSONArray("lessons") ?: JSONArray()
        val teacherMode = user?.optString("role") == "teacher"
        b.addView(label(if (teacherMode) "My students & classes" else "My classes", 26f, forest, true))
        gap(b, 5)
        b.addView(label(if (teacherMode) "Manage your teaching sessions and student bookings." else "Your bookings, teachers and learning history.", 12f, muted))
        gap(b, 17)
        val upcoming = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.filter { it.optString("status") in listOf("pending", "confirmed") }.sortedBy { it.optString("startAt") }
        val completed = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.filter { it.optString("status") == "completed" }.sortedByDescending { it.optString("startAt") }
        val cancelled = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }.filter { it.optString("status") == "cancelled" }.sortedByDescending { it.optString("startAt") }
        val counts = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        counts.addView(statTile(upcoming.size.toString(), "Upcoming", teal), LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        counts.addView(statTile(completed.size.toString(), "Completed", forest), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        counts.addView(statTile(cancelled.size.toString(), "Cancelled", Color.rgb(173, 132, 61)), LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        b.addView(counts)
        gap(b, 21)
        sectionHeading(b, "Upcoming sessions", "Confirmed and waiting for approval")
        if (upcoming.isEmpty()) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply {
                addView(label("Nothing scheduled yet.", 15f, forest, true))
                gap(this, 4)
                addView(label(if (teacherMode) "New student bookings will show up here." else "Explore teachers and choose a time that works for you.", 11f, muted))
                if (!teacherMode) { gap(this, 11); primary(this, "Find a teacher") { loadTeachers() } }
            })
        } else upcoming.forEach { item ->
            gap(b, 8)
            val lessonCard = card(Color.WHITE)
            val who = if (teacherMode) item.optString("studentName") else item.optString("teacherName")
            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(label(initials(who), 14f, forest, true).apply { gravity = Gravity.CENTER; background = rounded(soft, 15) }, LinearLayout.LayoutParams(dp(42), dp(42)))
            val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            text.addView(label(who.ifBlank { if (teacherMode) "Student" else "Teacher" }, 14f, forest, true))
            text.addView(label(formatSlot(item.optString("startAt")), 10f, muted))
            top.addView(text, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(pill(item.optInt("duration").toString() + " MIN"))
            lessonCard.addView(top)
            gap(lessonCard, 10)
            lessonCard.addView(label(item.optString("status").uppercase(Locale.US) + "  ·  " + item.optString("classType").replace("_", " "), 9f, teal, true))
            if (item.optString("topic").isNotBlank()) { gap(lessonCard, 5); lessonCard.addView(label(item.optString("topic"), 11f, muted)) }
            val lessonId = item.optInt("id")
            gap(lessonCard, 10)
            if (teacherMode && item.optString("status") == "pending") {
                primary(lessonCard, "Confirm lesson") { updateLesson(lessonId, "confirm") }
                gap(lessonCard, 6)
                secondary(lessonCard, "Cancel lesson") { updateLesson(lessonId, "cancel") }
            } else if (teacherMode && item.optString("status") == "confirmed") {
                secondary(lessonCard, "Complete lesson") { updateLesson(lessonId, "complete") }
                gap(lessonCard, 6)
                secondary(lessonCard, "Cancel lesson") { updateLesson(lessonId, "cancel") }
            } else if (!teacherMode) {
                secondary(lessonCard, "Cancel booking") { updateLesson(lessonId, "cancel") }
            }
            if (item.optString("status") == "confirmed") {
                gap(lessonCard, 6)
                secondary(lessonCard, "Open classroom") {
                    openClassroom(lessonId)
                }
            }
            b.addView(lessonCard)
        }
        if (completed.isNotEmpty()) {
            gap(b, 20)
            sectionHeading(b, "Completed lessons", "Your recent learning history")
            completed.take(8).forEach { item ->
                gap(b, 7)
                b.addView(card(Color.WHITE).apply {
                    addView(label(if (teacherMode) item.optString("studentName") else item.optString("teacherName"), 13f, forest, true))
                    addView(label(formatSlot(item.optString("startAt")) + "  ·  " + item.optInt("duration") + " min", 10f, muted))
                    addView(pill("COMPLETED"))
                })
            }
        }
        gap(b, 14)
        secondary(b, "Refresh classes") { loadDashboard("classes") }
    }

    private fun learnScreen(b: LinearLayout) {
        val teacherMode = user?.optString("role") == "teacher"
        if (teacherMode) {
            b.addView(label("LingoRoom", 26f, forest, true))
            gap(b, 5)
            b.addView(label("Prepare your online classroom before a lesson.", 12f, muted))
            gap(b, 17)
            val demo = card(forest, false)
            demo.addView(label("CLASSROOM CHECK", 9f, gold, true).apply { letterSpacing = .15f })
            gap(demo, 9)
            demo.addView(label("Ready for your next lesson?", 21f, Color.WHITE, true))
            gap(demo, 6)
            demo.addView(label("Check your teaching setup and review the classroom tools before students arrive.", 12f, Color.rgb(220, 235, 226)))
            gap(demo, 14)
            secondary(demo, "Open LingoRoom practice") {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("$apiBase/dashboard?tab=test"))) }
            }
            b.addView(demo)
            gap(b, 18)
            sectionHeading(b, "Teaching essentials", "Stay prepared for every session")
            listOf("Check your camera and microphone before class.", "Keep lesson notes and materials ready.", "Review your upcoming student bookings.").forEachIndexed { index, text ->
                gap(b, 7)
                b.addView(card(Color.WHITE).apply {
                    addView(label("0${index + 1}", 10f, teal, true))
                    gap(this, 5)
                    addView(label(text, 12f, forest))
                })
            }
            gap(b, 12)
            secondary(b, "View my classes") { screen = "classes"; render() }
            return
        }
        val data = dashboardData
        val assessmentRow = data?.optJSONObject("assessment")
        val owned = data?.optJSONArray("packages") ?: JSONArray()
        b.addView(label("My learning", 26f, forest, true))
        gap(b, 5)
        b.addView(label("Track your level, lesson credits and progress.", 12f, muted))
        gap(b, 16)
        val levelCard = card(forest, false)
        levelCard.addView(label("CURRENT ENGLISH LEVEL", 9f, gold, true).apply { letterSpacing = .14f })
        gap(levelCard, 7)
        levelCard.addView(label(if (assessmentRow?.optString("status") == "completed") assessmentRow.optString("level", "—") else "Not assessed yet", 34f, Color.WHITE, true))
        levelCard.addView(label(if (assessmentRow?.optString("status") == "completed") "Your placement result is saved to your account." else "Take the placement test or choose a teacher directly.", 11f, Color.rgb(220, 233, 225)))
        gap(levelCard, 12)
        secondary(levelCard, "Review placement result") { if (assessmentRow?.optString("status") == "completed") { screen = "results"; assessment = assessmentRow; render() } else { screen = "path"; render() } }
        b.addView(levelCard)
        gap(b, 20)
        sectionHeading(b, "Your lesson packages", "Use your remaining credits when booking")
        if (owned.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No lesson packages yet.", 14f, forest, true)); gap(this, 4); addView(label("Choose your teacher and explore available lesson plans.", 11f, muted)) })
        } else for (i in 0 until owned.length()) {
            val pack = owned.optJSONObject(i) ?: continue
            gap(b, 8)
            val p = card(Color.WHITE)
            p.addView(label(pack.optString("teacherName"), 14f, forest, true))
            gap(p, 4)
            p.addView(label("${pack.optInt("remainingLessons")} of ${pack.optInt("totalLessons")} lessons remaining · ${pack.optInt("duration")} min", 11f, teal, true))
            b.addView(p)
        }
        gap(b, 17)
        primary(b, "Explore lesson packages") { loadPackages() }
        gap(b, 9)
        secondary(b, "Find a teacher") { loadTeachers() }
        gap(b, 9)
        secondary(b, "Placement test") { screen = "path"; render() }
    }

    private fun profileScreen(b: LinearLayout) {
        if (user?.optString("role") == "teacher") { teacherProfileScreen(b); return }
        val account = user
        if (!profileLoaded) {
            profileLevel = account?.optString("level", "A1")?.ifBlank { "A1" } ?: "A1"
            profileLang = account?.optString("nativeLang", "en")?.ifBlank { "en" } ?: "en"
            profileLoaded = true
        }
        b.addView(label("My profile", 25f, forest, true))
        gap(b, 7)
        b.addView(label("Your account, learning preferences and profile photo.", 13f, muted))
        gap(b, 16)
        b.addView(avatarView(account?.optString("name") ?: "Student", account?.optString("avatar").orEmpty(), 76))
        gap(b, 10)
        secondary(b, "Change profile photo") { choosePrivateUpload("avatar") }
        gap(b, 16)
        val name = input(b, "Full name", "Your name")
        name.setText(account?.optString("name") ?: "")
        b.addView(label("YOUR ENGLISH LEVEL", 10f, muted, true))
        gap(b, 8)
        choiceRow(b, listOf("A1" to "A1", "A2" to "A2", "B1" to "B1", "B2" to "B2", "C1" to "C1", "C2" to "C2"), profileLevel) { profileLevel = it; render() }
        gap(b, 16)
        b.addView(label("NATIVE LANGUAGE", 10f, muted, true))
        gap(b, 8)
        choiceRow(b, listOf("English" to "en", "日本語" to "ja", "中文" to "zh"), profileLang) { profileLang = it; render() }
        gap(b, 16)
        b.addView(label("Time zone: " + TimeZone.getDefault().id, 11f, muted))
        gap(b, 14)
        error(b)
        primary(b, "Save changes") {
            api("POST", "profile/update", JSONObject().put("name", name.text.toString().trim())
                .put("level", profileLevel).put("nativeLang", profileLang).put("timeZone", TimeZone.getDefault().id)) { data, status ->
                if (status in 200..299 && data != null) {
                    user = data.optJSONObject("user") ?: user
                    Toast.makeText(this, "Profile updated.", Toast.LENGTH_SHORT).show()
                    render()
                } else { errorText = if (data?.optString("error") == "name") "Please enter your full name." else "Profile could not be updated."; render() }
            }
        }
        gap(b, 12)
        secondary(b, "Sign out") { logout() }
    }

    private fun teacherProfileScreen(b: LinearLayout) {
        val profile = dashboardData?.optJSONObject("teacher")
        val documents = dashboardData?.optJSONArray("teacherDocs") ?: JSONArray()
        b.addView(label("Teacher profile", 25f, forest, true))
        gap(b, 7)
        b.addView(label("Your public identity, teaching details and verification media.", 13f, muted))
        gap(b, 16)
        b.addView(avatarView(user?.optString("name") ?: "Teacher", user?.optString("avatar").orEmpty(), 76))
        gap(b, 8)
        secondary(b, "Change profile photo") { choosePrivateUpload("avatar") }
        gap(b, 14)
        val name = input(b, "Full name", "Your name").apply { setText(user?.optString("name") ?: "") }
        val headline = input(b, "Teaching headline", "e.g. Certified English teacher").apply { setText(profile?.optString("headline") ?: "") }
        val bio = input(b, "Teaching biography", "Introduce your teaching style and experience").apply { setText(profile?.optString("bio") ?: "") }
        val country = input(b, "Country", "Country").apply { setText(profile?.optString("country") ?: "") }
        val accent = input(b, "Accent", "e.g. American English").apply { setText(profile?.optString("accent") ?: "") }
        val speaks = input(b, "Languages", "e.g. English, Persian").apply { setText(profile?.optString("speaks") ?: "") }
        val tags = input(b, "Specialties", "Separate topics with commas").apply { setText(profile?.optString("tags") ?: "") }
        val levels = input(b, "Teaching levels", "e.g. A1, A2, B1, B2").apply { setText(profile?.optString("levels") ?: "") }
        val price = input(b, "Lesson price (50 minutes)", "Enter price", InputType.TYPE_CLASS_NUMBER)
            .apply { setText(profile?.optInt("price", 0)?.takeIf { it > 0 }?.toString() ?: "") }
        gap(b, 12)
        b.addView(label("PROFILE STATUS", 10f, teal, true))
        gap(b, 6)
        b.addView(pill(if (profile?.optBoolean("active") == true) "PUBLIC PROFILE ACTIVE" else "WAITING FOR ADMIN APPROVAL"))
        gap(b, 14)
        error(b)
        primary(b, "Save teacher profile") {
            val payload = JSONObject()
                .put("name", name.text.toString().trim())
                .put("headline", headline.text.toString().trim())
                .put("bio", bio.text.toString().trim())
                .put("country", country.text.toString().trim())
                .put("accent", accent.text.toString().trim())
                .put("speaks", speaks.text.toString().trim())
                .put("tags", tags.text.toString().trim())
                .put("levels", levels.text.toString().trim())
                .put("price", price.text.toString().trim().toIntOrNull() ?: 0)
                .put("timeZone", TimeZone.getDefault().id)
            api("POST", "profile/update", payload) { response, status ->
                if (status in 200..299) {
                    user = response?.optJSONObject("user") ?: user
                    response?.optJSONObject("teacher")?.let { dashboardData?.put("teacher", it) }
                    Toast.makeText(this, "Teacher profile saved.", Toast.LENGTH_SHORT).show()
                    render()
                } else { errorText = "Teacher profile could not be saved."; render() }
            }
        }

        gap(b, 21)
        sectionHeading(b, "Identity and credentials", "Upload private documents for admin verification")
        gap(b, 9)
        choiceRow(b, listOf("Identity" to "identity", "University" to "university", "Teaching" to "teaching", "Other" to "other"), teacherDocumentType) {
            teacherDocumentType = it
            render()
        }
        gap(b, 9)
        secondary(b, "Choose document to upload") { choosePrivateUpload("document", teacherDocumentType) }
        if (documents.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No documents uploaded yet.", 11f, muted)) })
        } else for (i in 0 until documents.length()) {
            val doc = documents.optJSONObject(i) ?: continue
            gap(b, 7)
            b.addView(card(Color.WHITE).apply {
                addView(label(doc.optString("documentType").replaceFirstChar { it.uppercase() }, 12f, forest, true))
                addView(label(if (doc.optBoolean("optionalCredential")) "Optional credential" else "Required identity check", 9f, muted))
                addView(pill(doc.optString("status").uppercase(Locale.US)))
            })
        }

        gap(b, 21)
        sectionHeading(b, "Introduction and sample videos", "Add MP4 or WebM videos to your public teacher profile")
        val introUrl = profile?.optString("introVideoUrl").orEmpty()
        val sampleUrl = profile?.optString("sampleVideoUrl").orEmpty()
        gap(b, 8)
        b.addView(card(Color.WHITE).apply {
            addView(label("Introduction video", 13f, forest, true))
            addView(label(if (introUrl.isBlank()) "No introduction video saved." else "Video is saved on your profile.", 10f, muted))
            gap(this, 7)
            secondary(this, if (introUrl.isBlank()) "Upload introduction video" else "Replace introduction video") { choosePrivateUpload("video", "intro") }
            if (introUrl.isNotBlank()) { gap(this, 5); secondary(this, "Remove introduction video") { removeTeacherVideo("intro") } }
        })
        gap(b, 8)
        b.addView(card(Color.WHITE).apply {
            addView(label("Sample lesson video", 13f, forest, true))
            addView(label(if (sampleUrl.isBlank()) "No sample lesson video saved." else "Video is saved on your profile.", 10f, muted))
            gap(this, 7)
            secondary(this, if (sampleUrl.isBlank()) "Upload sample video" else "Replace sample video") { choosePrivateUpload("video", "sample") }
            if (sampleUrl.isNotBlank()) { gap(this, 5); secondary(this, "Remove sample video") { removeTeacherVideo("sample") } }
        })
        gap(b, 14)
        secondary(b, "Refresh teacher data") { loadDashboard("profile") }
    }

    private fun walletScreen(b: LinearLayout) {
        val data = walletData
        val account = data?.optJSONObject("user") ?: user
        val teacherMode = account?.optString("role") == "teacher"
        val balance = account?.optInt("balance") ?: 0
        b.addView(label(if (teacherMode) "Earnings & wallet" else "My wallet", 26f, forest, true))
        gap(b, 5)
        b.addView(label(if (teacherMode) "Your teaching income, payouts and transaction history." else "Your balance, payments and transaction history.", 12f, muted))
        gap(b, 17)
        val balanceCard = card(forest, false)
        balanceCard.addView(label(if (teacherMode) "AVAILABLE EARNINGS" else "AVAILABLE BALANCE", 9f, gold, true).apply { letterSpacing = .14f })
        gap(balanceCard, 8)
        balanceCard.addView(label(money(balance), 32f, Color.WHITE, true))
        if (teacherMode) {
            gap(balanceCard, 7)
            balanceCard.addView(label("Total earned: " + money(data?.optInt("earned") ?: 0), 11f, Color.rgb(223, 238, 229)))
        }
        b.addView(balanceCard)
        gap(b, 20)
        if (teacherMode) {
            sectionHeading(b, "Request a payout", "Withdraw earnings to your selected payment account")
            gap(b, 10)
            val amount = input(b, "Amount (USD)", "e.g. 25.00", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
            b.addView(label("PAYOUT METHOD", 9f, teal, true))
            gap(b, 7)
            choiceRow(b, listOf("Bank" to "Bank", "PayPal" to "PayPal", "Wise" to "Wise"), payoutMethod) { payoutMethod = it; render() }
            gap(b, 7)
            choiceRow(b, listOf("Alipay" to "Alipay", "PayPay" to "PayPay"), payoutMethod) { payoutMethod = it; render() }
            val accountInput = input(b, "Payout account", "Enter account or leave blank to use saved details")
            b.addView(label("Minimum payout is US$20. Payout details are encrypted before storage.", 10f, muted))
            gap(b, 12)
            error(b)
            primary(b, "Request payout") {
                val dollars = amount.text.toString().trim().toDoubleOrNull()
                val cents = if (dollars != null) kotlin.math.round(dollars * 100).toInt() else 0
                if (cents < 2000) {
                    errorText = "Enter an amount of at least US$20."
                    render()
                } else {
                    val payload = JSONObject().put("amount", cents).put("method", payoutMethod).put("account", accountInput.text.toString().trim())
                    api("POST", "wallet/payout", payload) { response, status ->
                        if (status in 200..299) {
                            Toast.makeText(this, "Payout request submitted.", Toast.LENGTH_LONG).show()
                            loadWallet()
                        } else {
                            errorText = when (response?.optString("error")) {
                                "balance" -> "Your available balance is not enough."
                                "payout_config" -> "Payout encryption is not configured. Contact support."
                                else -> "Payout request could not be submitted."
                            }
                            render()
                        }
                    }
                }
            }
            val payoutRows = data?.optJSONArray("payouts") ?: JSONArray()
            gap(b, 20)
            sectionHeading(b, "Payout history", "Recent withdrawal requests")
            if (payoutRows.length() == 0) {
                gap(b, 8)
                b.addView(card(Color.WHITE).apply { addView(label("No payout requests yet.", 12f, muted)) })
            } else for (i in 0 until payoutRows.length()) {
                val item = payoutRows.optJSONObject(i) ?: continue
                gap(b, 7)
                b.addView(card(Color.WHITE).apply {
                    addView(label(money(item.optInt("amount")) + " · " + item.optString("method"), 13f, forest, true))
                    addView(label(item.optString("status").uppercase(Locale.US), 9f, teal, true))
                    addView(label(item.optString("createdAt"), 9f, muted))
                })
            }
        } else {
            sectionHeading(b, "Add funds", "Choose an amount to continue to secure checkout")
            gap(b, 10)
            listOf(2000, 5000, 10000, 20000).forEach { amount ->
                secondary(b, "Add " + money(amount)) {
                    api("POST", "wallet/topup", JSONObject().put("amount", amount)) { response, status ->
                        if (status in 200..299 && response != null) {
                            val checkout = response.optString("checkoutUrl")
                            if (checkout.isNotBlank()) { pendingCheckoutUrl = checkout; screen = "payment_web"; render() }
                            else { user?.put("balance", response.optInt("balance")); loadWallet() }
                        } else {
                            errorText = when (response?.optString("error")) {
                                "payments_unavailable" -> "Online payments are not configured for this account."
                                else -> "Wallet top-up could not be started."
                            }
                            render()
                        }
                    }
                }
                gap(b, 7)
            }
        }
        val txRows = data?.optJSONArray("transactions") ?: JSONArray()
        gap(b, 21)
        sectionHeading(b, "Transaction history", "Your latest wallet activity")
        if (txRows.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No transactions yet.", 12f, muted)) })
        } else for (i in 0 until txRows.length()) {
            val item = txRows.optJSONObject(i) ?: continue
            val amount = item.optInt("amount")
            gap(b, 7)
            b.addView(card(Color.WHITE).apply {
                addView(label(item.optString("note").ifBlank { item.optString("type") }, 12f, forest, true))
                gap(this, 4)
                val prefix = if (amount > 0) "+" else ""
                addView(label(prefix + money(amount), 13f, if (amount >= 0) teal else ink, true))
                addView(label(item.optString("createdAt"), 9f, muted))
            })
        }
        gap(b, 12)
        secondary(b, "Refresh wallet") { loadWallet() }
        gap(b, 7)
        error(b)
    }

    private fun paymentWeb(b: LinearLayout) {
        b.addView(label("Secure payment", 20f, forest, true))
        gap(b, 8)
        b.addView(label("Complete your payment securely. Your wallet will update after the provider confirms it.", 12f, muted))
        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    if (url.startsWith(apiBase) && url.contains("ok=paid")) {
                        screen = "dashboard"; loadDashboard(); return true
                    }
                    if (url.startsWith(apiBase)) return false
                    view.loadUrl(url)
                    return true
                }
            }
            loadUrl(pendingCheckoutUrl)
        }
        b.addView(web, LinearLayout.LayoutParams(-1, dp(480)))
    }

    private fun bottomBar(): View {
        val teacherMode = user?.optString("role") == "teacher"
        val items = if (teacherMode) listOf(
            Triple("Home", "⌂", "dashboard"), Triple("Classes", "▣", "classes"),
            Triple("Schedule", "◷", "schedule"), Triple("Inbox", "✉", "messages"),
            Triple("Wallet", "$", "wallet"), Triple("Profile", "◉", "profile")
        ) else listOf(
            Triple("Home", "⌂", "dashboard"), Triple("Discover", "◎", "teachers"),
            Triple("Classes", "▣", "classes"), Triple("Inbox", "✉", "messages"),
            Triple("Wallet", "$", "wallet"), Triple("Profile", "◉", "profile")
        )
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(7), dp(7), dp(7), dp(8)); setBackgroundColor(Color.WHITE); elevation = dp(14).toFloat()
        }
        items.forEach { (title, glyph, destination) ->
            val active = screen == destination || (destination == "teachers" && screen == "teacher")
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = rounded(if (active) soft else Color.WHITE, 15)
                setPadding(dp(5), dp(8), dp(5), dp(7))
                setOnClickListener {
                    when (destination) {
                        "dashboard" -> loadDashboard()
                        "teachers" -> loadTeachers()
                        "wallet" -> loadWallet()
                        "messages" -> loadMessages()
                        else -> { screen = destination; render() }
                    }
                }
            }
            item.addView(label(glyph, 18f, if (active) teal else muted, true).apply { gravity = Gravity.CENTER })
            item.addView(label(title, 9f, if (active) forest else muted, active).apply { gravity = Gravity.CENTER })
            bar.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), 0, dp(2), 0) })
        }
        return bar
    }

    private fun loadMessages(contactId: Int = 0) {
        api("GET", "messages?with=$contactId", null) { data, status ->
            if (status == 200 && data != null) {
                messagesData = data
                selectedMessageContactId = data.optInt("selectedId")
                screen = "messages"
                render()
            } else {
                errorText = "Your inbox could not be loaded."
                screen = "messages"
                render()
            }
        }
    }

    private fun messagesScreen(b: LinearLayout) {
        val data = messagesData
        val contacts = data?.optJSONArray("contacts") ?: JSONArray()
        val rows = data?.optJSONArray("messages") ?: JSONArray()
        b.addView(label("Your inbox", 26f, forest, true))
        gap(b, 5)
        b.addView(label("Messages with your students and teachers.", 12f, muted))
        gap(b, 15)
        if (contacts.length() == 0) {
            b.addView(card(Color.WHITE).apply {
                addView(label("Your conversations will appear here.", 15f, forest, true))
                gap(this, 5)
                addView(label("Once you have a lesson booking, you can message your learning partner here.", 11f, muted))
            })
            return
        }
        for (i in 0 until contacts.length()) {
            val contact = contacts.optJSONObject(i) ?: continue
            val id = contact.optInt("id")
            val selected = id == selectedMessageContactId
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(if (selected) soft else Color.WHITE, 14, if (selected) teal else line)
                setPadding(dp(13), dp(12), dp(13), dp(12))
                setOnClickListener { loadMessages(id) }
            }
            item.addView(label(initials(contact.optString("name")), 12f, forest, true).apply {
                gravity = Gravity.CENTER
                background = rounded(Color.WHITE, 30)
            }, LinearLayout.LayoutParams(dp(38), dp(38)))
            val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            detail.addView(label(contact.optString("name"), 13f, forest, true))
            detail.addView(label(contact.optString("role").replaceFirstChar { it.uppercase() }, 9f, muted))
            item.addView(detail, LinearLayout.LayoutParams(0, -2, 1f))
            item.addView(label(if (selected) "OPEN" else "VIEW", 8f, teal, true))
            b.addView(item)
            gap(b, 6)
        }
        val active = (0 until contacts.length()).mapNotNull { contacts.optJSONObject(it) }
            .firstOrNull { it.optInt("id") == selectedMessageContactId }
        if (active != null) {
            gap(b, 7)
            sectionHeading(b, active.optString("name"), "Conversation")
        }
        if (rows.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("Start the conversation.", 13f, muted)) })
        } else {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val mine = row.optInt("fromId") == (user?.optInt("id") ?: -1)
                val bubble = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(if (mine) soft else Color.WHITE, 16, if (mine) null else line)
                    setPadding(dp(13), dp(11), dp(13), dp(10))
                }
                bubble.addView(label(row.optString("body"), 12f, forest))
                gap(bubble, 4)
                bubble.addView(label(row.optString("createdAt"), 8f, muted))
                val align = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = if (mine) Gravity.END else Gravity.START
                }
                align.addView(bubble, LinearLayout.LayoutParams((resources.displayMetrics.widthPixels * .72f).toInt(), -2))
                b.addView(align)
                gap(b, 7)
            }
        }
        gap(b, 12)
        val compose = input(b, "Write a message", "Type your message…")
        primary(b, "Send message") {
            val message = compose.text.toString().trim()
            if (message.isBlank() || selectedMessageContactId < 1) {
                errorText = "Write a message first."
                render()
            } else {
                api("POST", "messages", JSONObject().put("to", selectedMessageContactId).put("body", message)) { _, status ->
                    if (status in 200..299) loadMessages(selectedMessageContactId)
                    else { errorText = "Message could not be sent."; render() }
                }
            }
        }
        gap(b, 10)
        error(b)
    }

    private fun loadWallet() {
        api("GET", "wallet", null) { data, status ->
            if (status == 200 && data != null) {
                walletData = data
                user = data.optJSONObject("user") ?: user
                screen = "wallet"
                render()
            } else {
                errorText = "Wallet information could not be loaded."
                screen = "wallet"
                render()
            }
        }
    }

    private fun updateLesson(lessonId: Int, action: String) {
        api("POST", "lessons/update", JSONObject().put("id", lessonId).put("action", action)) { data, status ->
            if (status in 200..299) {
                Toast.makeText(this, "Lesson updated.", Toast.LENGTH_SHORT).show()
                api("GET", "dashboard", null) { refreshed, refreshStatus ->
                    if (refreshStatus == 200 && refreshed != null) {
                        dashboardData = refreshed
                        user = refreshed.optJSONObject("user") ?: user
                    }
                    screen = "classes"
                    render()
                }
            } else {
                errorText = if (data?.optString("error") == "not_allowed") "This action is not available for this lesson at the moment." else "Lesson could not be updated."
                render()
            }
        }
    }

    private fun saveWeeklySchedule(ranges: List<Triple<Int, Int, Int>>) {
        val array = JSONArray()
        ranges.forEach { (day, start, end) ->
            array.put(JSONObject().put("weekday", day).put("startMinute", start).put("endMinute", end))
        }
        api("POST", "schedule/weekly", JSONObject().put("slots", array).put("timeZone", TimeZone.getDefault().id)) { _, status ->
            if (status in 200..299) {
                scheduleEditorInitialized = false
                Toast.makeText(this, "Weekly availability saved.", Toast.LENGTH_SHORT).show()
                loadDashboard("schedule")
            } else {
                errorText = "Weekly schedule could not be saved."
                render()
            }
        }
    }

    private fun createBlockedTime(startAt: String, endAt: String, reason: String) {
        api("POST", "schedule/block", JSONObject().put("startAt", startAt).put("endAt", endAt).put("reason", reason)) { data, status ->
            if (status in 200..299) {
                Toast.makeText(this, "Unavailable time added.", Toast.LENGTH_SHORT).show()
                loadDashboard("schedule")
            } else {
                errorText = if (data?.optString("error") == "clash") "This time overlaps an existing lesson." else "Unavailable time could not be saved."
                render()
            }
        }
    }

    private fun unblockTime(id: Int) {
        api("POST", "schedule/unblock", JSONObject().put("id", id)) { _, status ->
            if (status in 200..299) {
                Toast.makeText(this, "Unavailable time removed.", Toast.LENGTH_SHORT).show()
                loadDashboard()
                screen = "schedule"
            } else {
                errorText = "Unavailable time could not be removed."
                render()
            }
        }
    }

    private fun logout() {
        api("POST", "auth/logout", JSONObject()) { _, _ ->
            clearSession(); user = null; dashboardData = null; profileLoaded = false; screen = "welcome"; render()
        }
    }

    private fun input(parent: LinearLayout, title: String, hintText: String, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
        parent.addView(label(title, 11f, forest, true))
        gap(parent, 7)
        val field = EditText(this).apply {
            hint = hintText; textSize = 14f; setTextColor(ink); setHintTextColor(muted)
            inputType = type; setSingleLine(true); setPadding(dp(15), dp(12), dp(15), dp(12))
            background = rounded(Color.WHITE, 14, line)
        }
        parent.addView(field, LinearLayout.LayoutParams(-1, dp(52)))
        gap(parent, 15)
        return field
    }

    private fun choiceRow(parent: LinearLayout, options: List<Pair<String, String>>, current: String, onChoose: (String) -> Unit) {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEach { (labelText, value) ->
            val selected = value == current
            val v = label(labelText, 12f, if (selected) Color.WHITE else forest, true).apply {
                gravity = Gravity.CENTER; background = rounded(if (selected) forest else Color.WHITE, 13, if (selected) forest else line)
                setPadding(dp(8), dp(13), dp(8), dp(13)); setOnClickListener { onChoose(value) }
            }
            row.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        parent.addView(row)
    }

    private fun primary(parent: LinearLayout, text: String, click: () -> Unit): TextView {
        val button = label(text, 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; background = rounded(forest, 15)
            setPadding(dp(17), dp(16), dp(17), dp(16)); elevation = dp(2).toFloat()
            setOnClickListener { if (!busy) click() }
        }
        parent.addView(button, LinearLayout.LayoutParams(-1, -2))
        return button
    }

    private fun secondary(parent: LinearLayout, text: String, click: () -> Unit): TextView {
        val button = label(text, 13f, forest, true).apply {
            gravity = Gravity.CENTER; background = rounded(Color.WHITE, 15, line)
            setPadding(dp(16), dp(15), dp(16), dp(15))
            setOnClickListener { if (!busy) click() }
        }
        parent.addView(button, LinearLayout.LayoutParams(-1, -2))
        return button
    }

    private fun card(color: Int, stroke: Boolean = true) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        background = rounded(color, 21, if (stroke) line else null)
    }

    private fun backLink(parent: LinearLayout, text: String, click: () -> Unit) {
        parent.addView(label("‹   $text", 13f, teal, true).apply {
            setPadding(0, dp(4), 0, dp(8)); setOnClickListener { click() }
        })
    }

    private fun pill(text: String) = label(text, 9f, teal, true).apply {
        setPadding(dp(10), dp(7), dp(10), dp(7)); background = rounded(soft, 30)
    }

    private fun error(parent: LinearLayout) {
        if (errorText.isNotBlank()) {
            parent.addView(label(errorText, 12f, Color.rgb(165, 61, 52)).apply {
                background = rounded(Color.rgb(255, 241, 238), 12)
                setPadding(dp(12), dp(11), dp(12), dp(11))
            })
            gap(parent, 10)
        }
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        includeFontPadding = false; setLineSpacing(dp(3).toFloat(), 1.08f)
    }

    private fun loadHeroPhoto(target: ImageView, url: String) {
        val key = "hero:" + url
        val cached = avatarCache.get(key)
        if (cached != null) {
            target.setImageBitmap(cached)
            return
        }
        avatarIo.execute {
            val bitmap = try {
                val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3500
                    readTimeout = 5000
                    instanceFollowRedirects = true
                    useCaches = true
                }
                val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                decoded
            } catch (_: Exception) { null }
            if (bitmap != null) {
                avatarCache.put(key, bitmap)
                runOnUiThread {
                    if (target.tag == url) {
                        target.alpha = 0f
                        target.setImageBitmap(bitmap)
                        target.animate().alpha(.78f).setDuration(320).start()
                    }
                }
            }
        }
    }

    private fun avatarView(name: String, rawUrl: String, sizeDp: Int): View {
        val frame = FrameLayout(this)
        val fallback = label(initials(name), 18f, forest, true).apply {
            gravity = Gravity.CENTER
            background = circle(soft)
        }
        frame.addView(fallback, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp)))
        val url = when {
            rawUrl.startsWith("http://") || rawUrl.startsWith("https://") -> rawUrl
            rawUrl.startsWith("/") -> apiBase + rawUrl
            else -> ""
        }
        if (url.isNotBlank()) {
            frame.tag = url
            val cached = avatarCache.get(url)
            if (cached != null) {
                val image = ImageView(this).apply {
                    setImageBitmap(cached)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = circle(soft)
                    clipToOutline = true
                }
                frame.removeAllViews()
                frame.addView(image, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp)))
            } else {
                avatarIo.execute {
                    val bitmap = try {
                        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 5000
                            readTimeout = 7000
                            instanceFollowRedirects = true
                        }
                        val value = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                        connection.disconnect()
                        value
                    } catch (_: Exception) { null }
                    if (bitmap != null) {
                        avatarCache.put(url, bitmap)
                        runOnUiThread {
                            if (frame.tag == url) {
                                val image = ImageView(this).apply {
                                    setImageBitmap(bitmap)
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    background = circle(soft)
                                    clipToOutline = true
                                }
                                frame.removeAllViews()
                                frame.addView(image, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp)))
                            }
                        }
                    }
                }
            }
        }
        return frame
    }

    private fun gradient(startColor: Int, endColor: Int, radius: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(startColor, endColor)).apply { cornerRadius = dp(radius).toFloat() }

    private fun circle(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun sectionHeading(parent: LinearLayout, title: String, subtitle: String) {
        parent.addView(label(title, 17f, forest, true))
        parent.addView(label(subtitle, 10f, muted))
    }

    private fun statTile(value: String, caption: String, accent: Int): View {
        val tile = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(Color.WHITE, 16, line); setPadding(dp(11), dp(13), dp(8), dp(12)) }
        tile.addView(label(value, 16f, accent, true).apply { maxLines = 1 })
        gap(tile, 5)
        tile.addView(label(caption, 9f, muted, true).apply { maxLines = 1 })
        return tile
    }

    private fun actionTile(title: String, subtitle: String, glyph: String, accent: Int, click: () -> Unit): View {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = rounded(Color.WHITE, 17, line)
            setPadding(dp(14), dp(14), dp(12), dp(14)); isClickable = true; isFocusable = true
            setOnClickListener { click() }
        }
        tile.addView(label(glyph, 20f, accent, true).apply { gravity = Gravity.CENTER; background = rounded(soft, 13); setPadding(dp(8), dp(7), dp(8), dp(7)) }, LinearLayout.LayoutParams(dp(39), dp(39)))
        gap(tile, 12)
        tile.addView(label(title, 12f, forest, true).apply { maxLines = 1 })
        gap(tile, 3)
        tile.addView(label(subtitle, 9f, muted).apply { maxLines = 2 })
        return tile
    }

        private fun gap(parent: LinearLayout, value: Int) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(value))) }
    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun initials(name: String): String = name.trim().split(Regex("\\s+")).take(2).mapNotNull { it.firstOrNull()?.toString() }.joinToString("").uppercase(Locale.US).ifBlank { "LR" }
    private fun money(cents: Int): String = String.format(Locale.US, "US$%.2f", cents / 100.0)
    private fun formatSlot(value: String): String = try {
        val source = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSX", Locale.US)
        source.timeZone = TimeZone.getTimeZone("UTC")
        val parsed = source.parse(value) ?: SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssX", Locale.US).parse(value)
        SimpleDateFormat("EEE, d MMM  ·  HH:mm", Locale.US).apply { timeZone = TimeZone.getDefault() }.format(parsed ?: Date())
    } catch (_: Exception) { value }

    private fun authError(code: String): String = when (code) {
        "invalid" -> "Email or password is incorrect."
        "exists" -> "An account with this email already exists."
        "fill" -> "Check your details. Passwords must be at least 12 characters."
        "verify" -> "Please verify your email before signing in."
        "rate" -> "Too many attempts. Please wait and try again."
        "suspended" -> "This account is currently restricted. Contact support."
        "network" -> "Connection problem. Please try again."
        else -> "Something went wrong. Please try again."
    }

    override fun onBackPressed() {
        when (screen) {
            "auth" -> screen = "welcome"
            "path" -> screen = "dashboard"
            "test_setup" -> screen = "path"
            "test_question" -> screen = "test_setup"
            "results", "teachers" -> screen = "path"
            "teacher" -> screen = "teachers"
            "packages", "wallet", "messages", "schedule", "classes", "learn", "profile" -> screen = "dashboard"
            "payment_web" -> screen = "wallet"
            "classroom" -> { closeClassroom(); return }
            else -> screen = "welcome"
        }
        render()
    }
}
