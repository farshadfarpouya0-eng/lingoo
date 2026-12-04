package com.lingorain.app

import android.app.Activity
import android.content.Context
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import android.net.Uri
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
        root.removeAllViews()
        root.setBackgroundColor(paper)
        if (screen != "welcome" && screen != "auth") root.addView(header())
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(if (screen == "welcome") 22 else 18), dp(22), dp(28))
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
            "payment_web" -> paymentWeb(body)
        }
        if (busy) {
            val progress = label("Connecting securely to Lingorain…", 12f, muted, true)
            progress.gravity = Gravity.CENTER
            progress.setPadding(0, dp(10), 0, dp(10))
            root.addView(progress)
        }
        if (user != null && screen in listOf("dashboard", "classes", "schedule", "learn", "profile", "wallet")) root.addView(bottomBar())
    }

    private fun header(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(12)); setBackgroundColor(Color.WHITE)
        }
        val logo = try {
            ImageView(this).apply {
                assets.open("lingorain-logo.webp").use { setImageBitmap(BitmapFactory.decodeStream(it)) }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        } catch (_: Exception) { null }
        if (logo != null) bar.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        brand.addView(label("Lingorain", 19f, forest, true))
        brand.addView(label("YOUR ENGLISH JOURNEY", 8f, muted, true).apply { letterSpacing = .14f })
        bar.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        bar.addView(label("EN", 10f, teal, true).apply {
            setPadding(dp(12), dp(8), dp(12), dp(8)); background = rounded(soft, 30)
        })
        return bar
    }

    private fun welcome(b: LinearLayout) {
        val heroImage = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = rounded(soft, 22)
            contentDescription = "Lingorain learning"
        }
        b.addView(heroImage, LinearLayout.LayoutParams(-1, dp(176)))
        io.execute {
            try {
                val connection = (URL("https://lingorain.vercel.app/images/teacher-onboarding.webp").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000; readTimeout = 15000
                }
                val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                connection.disconnect()
                if (bitmap != null) runOnUiThread { if (!isFinishing) heroImage.setImageBitmap(bitmap) }
            } catch (_: Exception) { }
        }
        gap(b, 14)
        val hero = card(forest, false).apply { setPadding(dp(24), dp(28), dp(24), dp(26)) }
        hero.addView(label("LEARN ENGLISH, YOUR WAY", 10f, gold, true).apply { letterSpacing = .16f })
        gap(hero, 18)
        hero.addView(label("A more personal\nway to learn.", 32f, Color.WHITE, true))
        gap(hero, 12)
        hero.addView(label("Find your level, meet your teacher and build a learning routine that fits your life.", 14f, Color.rgb(218, 232, 224)))
        gap(hero, 22)
        hero.addView(label("PERSONALIZED  ·  FLEXIBLE  ·  CONNECTED", 9f, gold, true).apply { letterSpacing = .08f })
        b.addView(hero)
        gap(b, 26)
        b.addView(label("Welcome to Lingorain", 24f, forest, true))
        gap(b, 7)
        b.addView(label("Your next step is only a tap away.", 14f, muted))
        gap(b, 22)
        primary(b, "Create your account") { authMode = "register"; screen = "auth"; render() }
        gap(b, 11)
        secondary(b, "I already have an account") { authMode = "login"; screen = "auth"; render() }
        gap(b, 20)
        b.addView(label("Secure access to your real Lingorain account", 11f, muted).apply { gravity = Gravity.CENTER })
    }

    private fun auth(b: LinearLayout) {
        backLink(b, "Back") { screen = "welcome"; render() }
        gap(b, 18)
        b.addView(label(if (authMode == "register") "Create your account" else "Welcome back", 28f, forest, true))
        gap(b, 7)
        b.addView(label(if (authMode == "register") "Join Lingorain and start your English journey." else "Sign in to continue learning.", 14f, muted))
        gap(b, 24)
        val name = if (authMode == "register") input(b, "Full name", "Your name") else null
        val email = input(b, "Email address", "name@example.com", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = input(b, "Password", if (authMode == "register") "At least 12 characters" else "Your password", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
        gap(b, 8)
        error(b)
        primary(b, if (authMode == "register") "Create account" else "Sign in") {
            val payload = JSONObject().put("email", email.text.toString().trim()).put("password", password.text.toString())
            if (authMode == "register") payload.put("name", name?.text.toString().trim()).put("nativeLang", "en").put("timeZone", TimeZone.getDefault().id)
            api("POST", if (authMode == "register") "auth/register" else "auth/login", payload) { data, status ->
                if (status in 200..299) {
                    if (data?.optBoolean("verificationRequired") == true) {
                        errorText = "Account created. Please verify your email, then sign in."
                        screen = "auth"; authMode = "login"; render()
                    } else {
                        user = data?.optJSONObject("user")
                        if (user != null) { screen = "path"; render() } else render()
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
        heroRow.addView(label(initials(t.optString("name")), 20f, forest, true).apply {
            gravity = Gravity.CENTER; background = rounded(soft, 20)
        }, LinearLayout.LayoutParams(dp(68), dp(68)))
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

    private fun loadDashboard() {
        api("GET", "dashboard", null) { data, status ->
            if (status == 200 && data != null) { dashboardData = data; user = data.optJSONObject("user") ?: user; screen = "dashboard"; render() }
            else { screen = "dashboard"; render() }
        }
    }

    private fun dashboardScreen(b: LinearLayout) {
        val data = dashboardData
        val account = data?.optJSONObject("user") ?: user
        if (account?.optString("role") == "teacher") {
            teacherDashboardScreen(b, data, account)
            return
        }
        b.addView(label("STUDENT SPACE", 10f, teal, true).apply { letterSpacing = .15f })
        gap(b, 8)
        b.addView(label("Hello, ${account?.optString("name")?.substringBefore(" ") ?: "there"}.", 27f, forest, true))
        gap(b, 6)
        b.addView(label("Your learning journey, all in one place.", 13f, muted))
        gap(b, 18)
        val wallet = card(forest, false)
        wallet.addView(label("AVAILABLE BALANCE", 9f, gold, true).apply { letterSpacing = .13f })
        gap(wallet, 7)
        wallet.addView(label(money(account?.optInt("balance") ?: 0), 29f, Color.WHITE, true))
        gap(wallet, 14)
        secondary(wallet, "Manage wallet") { screen = "wallet"; render() }
        b.addView(wallet)
        gap(b, 20)
        b.addView(label("Your next lessons", 20f, forest, true))
        val lessonRows = data?.optJSONArray("lessons") ?: JSONArray()
        val upcoming = (0 until lessonRows.length()).mapNotNull { lessonRows.optJSONObject(it) }
            .filter { it.optString("status") == "pending" || it.optString("status") == "confirmed" }
            .sortedBy { it.optString("startAt") }
        if (upcoming.isEmpty()) {
            gap(b, 10)
            b.addView(card(Color.WHITE).apply {
                addView(label("No upcoming lessons yet", 16f, forest, true))
                gap(this, 6)
                addView(label("Choose a teacher and reserve a time that works for you.", 12f, muted))
                gap(this, 13)
                primary(this, "Find a teacher") { loadTeachers() }
            })
        } else {
            upcoming.take(4).forEach { lesson ->
                gap(b, 9)
                b.addView(card(Color.WHITE).apply {
                    addView(label(lesson.optString("teacherName"), 16f, forest, true))
                    addView(label(formatSlot(lesson.optString("startAt")) + "  ·  ${lesson.optInt("duration")} min", 12f, muted))
                    addView(pill(lesson.optString("status").uppercase(Locale.US)))
                })
            }
        }
        gap(b, 20)
        b.addView(label("Quick actions", 19f, forest, true))
        gap(b, 10)
        primary(b, "Browse teachers") { loadTeachers() }
        gap(b, 9)
        secondary(b, "Lesson packages") { loadPackages() }
        gap(b, 9)
        secondary(b, "Take or review placement test") { screen = "path"; render() }
    }

    private fun teacherDashboardScreen(b: LinearLayout, data: JSONObject?, account: JSONObject) {
        val profile = data?.optJSONObject("teacher")
        val stats = data?.optJSONObject("summary") ?: JSONObject()
        val rows = data?.optJSONArray("lessons") ?: JSONArray()
        b.addView(label("TEACHER WORKSPACE", 10f, teal, true).apply { letterSpacing = .16f })
        gap(b, 8)
        b.addView(label("Welcome back, ${account.optString("name").substringBefore(" ").ifBlank { "Teacher" }}", 26f, forest, true))
        gap(b, 6)
        b.addView(label("Your teaching activity, classes and earnings at a glance.", 13f, muted))
        gap(b, 16)
        if (profile?.optBoolean("active") == false) {
            b.addView(card(Color.rgb(255, 247, 230)).apply {
                addView(label("PROFILE UNDER REVIEW", 10f, Color.rgb(145, 94, 24), true))
                gap(this, 6)
                addView(label("Your teacher profile is waiting for admin approval. Complete your profile and submit the required documents.", 12f, ink))
                gap(this, 10)
                secondary(this, "Open teacher profile") { screen = "profile"; render() }
            })
            gap(b, 14)
        }
        val statsCard = card(forest, false)
        statsCard.addView(label("TEACHER OVERVIEW", 10f, gold, true))
        gap(statsCard, 12)
        listOf(
            "Upcoming classes" to stats.optInt("upcomingLessons").toString(),
            "Completed lessons" to stats.optInt("completedLessons").toString(),
            "Students taught" to stats.optInt("students").toString(),
            "Wallet balance" to money(account.optInt("balance"))
        ).chunked(2).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { item ->
                val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(5), dp(7), dp(5), dp(7)) }
                cell.addView(label(item.second, 21f, Color.WHITE, true))
                cell.addView(label(item.first, 10f, Color.rgb(218, 232, 224)))
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
            }
            statsCard.addView(row)
        }
        b.addView(statsCard)
        gap(b, 18)
        b.addView(label("Teacher tools", 19f, forest, true))
        gap(b, 10)
        listOf("My classes" to "classes", "Teaching schedule" to "schedule", "My profile & verification" to "profile", "Wallet & earnings" to "wallet", "LingoRoom practice" to "learn").chunked(2).forEach { group ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            group.forEach { item ->
                val tile = label(item.first, 12f, forest, true).apply {
                    background = rounded(Color.WHITE, 16, line)
                    setPadding(dp(12), dp(17), dp(12), dp(17))
                    setOnClickListener {
                        screen = item.second
                        if (screen == "wallet") loadDashboard() else render()
                    }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            }
            if (group.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            b.addView(row)
        }
        gap(b, 18)
        b.addView(label("Upcoming classes", 19f, forest, true))
        val upcoming = (0 until rows.length()).mapNotNull { rows.optJSONObject(it) }
            .filter { it.optString("status") in listOf("pending", "confirmed") }
            .sortedBy { it.optString("startAt") }
        if (upcoming.isEmpty()) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No upcoming classes", 14f, forest, true)); gap(this, 5); addView(label("New student bookings will appear here.", 12f, muted)) })
        } else upcoming.take(5).forEach { lesson ->
            gap(b, 8)
            b.addView(card(Color.WHITE).apply {
                addView(label(lesson.optString("studentName"), 15f, forest, true))
                gap(this, 4)
                addView(label("${formatSlot(lesson.optString("startAt"))} · ${lesson.optInt("duration")} min", 11f, muted))
                gap(this, 7)
                addView(pill(lesson.optString("status").uppercase(Locale.US)))
                if (lesson.optString("topic").isNotBlank()) addView(label(lesson.optString("topic"), 11f, muted))
            })
        }
        gap(b, 12)
        secondary(b, "Refresh teacher dashboard") { loadDashboard() }
    }

    private fun teacherScheduleScreen(b: LinearLayout) {
        val slots = dashboardData?.optJSONArray("weeklySlots") ?: JSONArray()
        val blocked = dashboardData?.optJSONArray("blockedSlots") ?: JSONArray()
        b.addView(label("Teaching schedule", 25f, forest, true))
        gap(b, 7)
        b.addView(label("Your saved weekly availability from the Lingorain database.", 13f, muted))
        gap(b, 14)
        b.addView(label("WEEKLY AVAILABILITY", 10f, teal, true))
        if (slots.length() == 0) {
            gap(b, 8)
            b.addView(card(Color.WHITE).apply { addView(label("No weekly availability has been set yet.", 13f, muted)) })
        } else for (i in 0 until slots.length()) {
            val slot = slots.optJSONObject(i) ?: continue
            gap(b, 6)
            b.addView(card(Color.WHITE).apply {
                addView(label("Day ${slot.optInt("weekday") + 1}", 14f, forest, true))
                addView(label("${slot.optInt("startMinute") / 60}:${(slot.optInt("startMinute") % 60).toString().padStart(2, '0')} – ${slot.optInt("endMinute") / 60}:${(slot.optInt("endMinute") % 60).toString().padStart(2, '0')}", 12f, muted))
            })
        }
        gap(b, 16)
        b.addView(label("BLOCKED TIMES", 10f, teal, true))
        if (blocked.length() == 0) { gap(b, 8); b.addView(card(Color.WHITE).apply { addView(label("No blocked time slots.", 13f, muted)) }) }
        else for (i in 0 until blocked.length()) {
            val item = blocked.optJSONObject(i) ?: continue
            gap(b, 6)
            b.addView(card(Color.WHITE).apply { addView(label(item.optString("reason").ifBlank { "Unavailable" }, 13f, forest, true)); addView(label(formatSlot(item.optString("startAt")), 11f, muted)) })
        }
        gap(b, 14)
        secondary(b, "Refresh schedule") { loadDashboard() }
    }

    private fun classesScreen(b: LinearLayout) {
        val rows = dashboardData?.optJSONArray("lessons") ?: JSONArray()
        b.addView(label(if (user?.optString("role") == "teacher") "My students & classes" else "My classes", 25f, forest, true))
        gap(b, 8)
        b.addView(label(if (user?.optString("role") == "teacher") "Your student bookings and lesson history." else "Your confirmed bookings and lesson history from Lingorain.", 13f, muted))
        if (rows.length() == 0) { gap(b, 14); b.addView(card(Color.WHITE).apply { addView(label("No lessons to show yet.", 14f, muted)) }); return }
        for (i in 0 until rows.length()) {
            val item = rows.optJSONObject(i) ?: continue
            gap(b, 10)
            b.addView(card(Color.WHITE).apply {
                addView(label(if (user?.optString("role") == "teacher") item.optString("studentName") else item.optString("teacherName"), 16f, forest, true))
                addView(label(formatSlot(item.optString("startAt")), 12f, muted))
                addView(label("${item.optInt("duration")} minutes  ·  ${item.optString("status")}", 11f, teal, true))
                if (item.optString("topic").isNotBlank()) addView(label(item.optString("topic"), 12f, muted))
            })
        }
    }

    private fun learnScreen(b: LinearLayout) {
        val data = dashboardData
        val assessmentRow = data?.optJSONObject("assessment")
        val owned = data?.optJSONArray("packages") ?: JSONArray()
        b.addView(label("Learn", 25f, forest, true))
        gap(b, 8)
        b.addView(label("Your learning progress and lesson credits.", 13f, muted))
        gap(b, 16)
        val levelCard = card(forest, false)
        levelCard.addView(label("CURRENT ENGLISH LEVEL", 9f, gold, true).apply { letterSpacing = .13f })
        gap(levelCard, 7)
        levelCard.addView(label(if (assessmentRow?.optString("status") == "completed") assessmentRow.optString("level", "—") else "Not assessed yet", 30f, Color.WHITE, true))
        levelCard.addView(label(if (assessmentRow?.optString("status") == "completed") "Your placement result is saved to your account." else "Take the placement test or choose a teacher directly.", 12f, Color.rgb(220, 233, 225)))
        b.addView(levelCard)
        gap(b, 18)
        b.addView(label("Purchased lesson packages", 19f, forest, true))
        if (owned.length() == 0) {
            gap(b, 9)
            b.addView(card(Color.WHITE).apply { addView(label("You don't have any lesson packages yet.", 13f, muted)) })
        } else {
            for (i in 0 until owned.length()) {
                val pack = owned.optJSONObject(i) ?: continue
                gap(b, 8)
                b.addView(card(Color.WHITE).apply {
                    addView(label(pack.optString("teacherName"), 15f, forest, true))
                    addView(label("${pack.optInt("remainingLessons")} of ${pack.optInt("totalLessons")} lessons remaining", 12f, teal, true))
                    addView(label("${pack.optInt("duration")} minute lessons", 11f, muted))
                })
            }
        }
        gap(b, 18)
        primary(b, "Explore lesson packages") { loadPackages() }
        gap(b, 9)
        secondary(b, "Find a teacher") { loadTeachers() }
        gap(b, 9)
        secondary(b, "Placement test options") { screen = "path"; render() }
    }

    private fun profileScreen(b: LinearLayout) {
        if (user?.optString("role") == "teacher") {
            teacherProfileScreen(b)
            return
        }
        val account = user
        if (!profileLoaded) {
            profileLevel = account?.optString("level", "A1")?.ifBlank { "A1" } ?: "A1"
            profileLang = account?.optString("nativeLang", "en")?.ifBlank { "en" } ?: "en"
            profileLoaded = true
        }
        b.addView(label("My profile", 25f, forest, true))
        gap(b, 8)
        b.addView(label("Manage your Lingorain account details.", 13f, muted))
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
        b.addView(label("Time zone: ${TimeZone.getDefault().id}", 11f, muted))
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
        b.addView(label("Teacher profile", 25f, forest, true))
        gap(b, 7)
        b.addView(label("Keep your public teaching profile complete and up to date.", 13f, muted))
        gap(b, 16)
        val name = input(b, "Full name", "Your name").apply { setText(user?.optString("name") ?: "") }
        val headline = input(b, "Teaching headline", "e.g. Certified English teacher")
            .apply { setText(profile?.optString("headline") ?: "") }
        val bio = input(b, "Teaching biography", "Introduce your teaching style and experience")
            .apply { setText(profile?.optString("bio") ?: "") }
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
        gap(b, 12)
        secondary(b, "Refresh teacher data") { loadDashboard() }
    }

    private fun walletScreen(b: LinearLayout) {
        backLink(b, "Back to dashboard") { screen = "dashboard"; loadDashboard() }
        gap(b, 14)
        b.addView(label("Your wallet", 25f, forest, true))
        gap(b, 8)
        val balance = user?.optInt("balance") ?: dashboardData?.optJSONObject("user")?.optInt("balance") ?: 0
        b.addView(card(forest, false).apply {
            addView(label("AVAILABLE BALANCE", 10f, gold, true))
            gap(this, 7)
            addView(label(money(balance), 30f, Color.WHITE, true))
        })
        gap(b, 20)
        b.addView(label("Top up your wallet", 19f, forest, true))
        gap(b, 7)
        b.addView(label("Choose an amount. The app uses the same payment configuration as your Lingorain account.", 12f, muted))
        gap(b, 14)
        listOf(2000, 5000, 10000, 20000).forEach { amount ->
            secondary(b, money(amount)) {
                api("POST", "wallet/topup", JSONObject().put("amount", amount)) { data, status ->
                    if (status in 200..299 && data != null) {
                        val checkout = data.optString("checkoutUrl")
                        if (checkout.isNotBlank()) { pendingCheckoutUrl = checkout; screen = "payment_web"; render() }
                        else { user?.put("balance", data.optInt("balance")); loadDashboard() }
                    } else { errorText = when (data?.optString("error")) {
                        "payments_unavailable" -> "Online payments are not configured for this account."
                        else -> "Wallet top-up could not be started."
                    }; render() }
                }
            }
            gap(b, 8)
        }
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
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(8), dp(7), dp(8), dp(8)); setBackgroundColor(Color.WHITE)
        }
        listOf("Home" to "⌂", "Learn" to "▤", "Classes" to "◷", "Profile" to "◉").forEach { (tab, glyph) ->
            val active = (screen == "dashboard" && tab == "Home") || (screen == tab.lowercase(Locale.US))
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                background = rounded(if (active) soft else Color.WHITE, 16)
                setPadding(dp(6), dp(8), dp(6), dp(7))
                setOnClickListener {
                    screen = when (tab) { "Home" -> "dashboard"; "Learn" -> "learn"; "Classes" -> "classes"; else -> "profile" }
                    if (screen == "dashboard") loadDashboard() else render()
                }
            }
            item.addView(label(glyph, 20f, if (active) teal else muted, true).apply { gravity = Gravity.CENTER })
            item.addView(label(tab, 10f, if (active) forest else muted, active).apply { gravity = Gravity.CENTER })
            bar.addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        return bar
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
            "packages", "wallet", "classes", "learn", "profile" -> screen = "dashboard"
            "payment_web" -> screen = "wallet"
            else -> screen = "welcome"
        }
        render()
    }
}
