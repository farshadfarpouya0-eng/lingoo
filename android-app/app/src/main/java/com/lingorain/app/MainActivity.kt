package com.lingorain.app

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val forest = Color.rgb(20, 62, 55)
    private val teal = Color.rgb(34, 106, 88)
    private val paper = Color.rgb(247, 249, 246)
    private val warm = Color.rgb(255, 247, 238)
    private val peach = Color.rgb(243, 198, 162)
    private val muted = Color.rgb(112, 128, 121)
    private val line = Color.rgb(227, 233, 228)
    private lateinit var root: LinearLayout
    private var screen = "welcome"
    private var signedIn = false
    private var selectedTeacher = "Teacher profile"
    private var selectedSlot = "Monday · 16:30"
    private var selectedPackage = "8 lessons"
    private var activeTab = "Home"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = paper
        window.navigationBarColor = paper
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(paper)
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                view.setPadding(0, bars.top, 0, bars.bottom)
                insets
            }
        }
        setContentView(root)
        root.requestApplyInsets()
        render()
    }

    private fun render() {
        root.removeAllViews()
        root.setBackgroundColor(paper)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(13), dp(22), dp(13))
            setBackgroundColor(Color.WHITE)
        }
        val logo = try {
            ImageView(this).apply {
                setImageDrawable(android.graphics.drawable.Drawable.createFromStream(assets.open("lingorain-logo.webp"), null))
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
        } catch (_: Exception) { null }
        if (logo != null) header.addView(logo, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brand = column()
        brand.addView(label("Lingorain", 19f, forest, true))
        brand.addView(label("YOUR ENGLISH JOURNEY", 9f, muted, true))
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        if (screen != "welcome" && screen != "auth") {
            header.addView(label("EN", 11f, teal, true).apply { setPadding(dp(12), dp(8), dp(12), dp(8)); background = rounded(Color.rgb(237,244,239), 30) })
        }
        root.addView(header)
        val scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        val body = column().apply { setPadding(dp(22), dp(22), dp(22), dp(28)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        when (screen) {
            "welcome" -> welcome(body)
            "auth" -> auth(body)
            "path" -> pathChoice(body)
            "test" -> placementTest(body)
            "result" -> result(body)
            "teachers" -> teachers(body)
            "teacher" -> teacherDetail(body)
            "timetable" -> timetable(body)
            "package" -> packages(body)
            "payment" -> payment(body)
            "confirmation" -> confirmation(body)
            "dashboard" -> dashboard(body)
            "learn" -> simpleSection(body, "Learn", "Your learning space", listOf("Placement test", "Courses and learning goals", "Books and learning materials", "Assignments and practice"))
            "classes" -> simpleSection(body, "My Classes", "Your lessons in one place", listOf("Upcoming classes", "Class history", "Join online classroom", "Reschedule or cancel a booking"))
            "profile" -> simpleSection(body, "My Profile", "Manage your Lingorain account", listOf("Personal information", "Learning preferences", "My packages and payments", "Help and support", "Sign out"))
            else -> welcome(body)
        }
        if (signedIn && screen in listOf("dashboard", "learn", "classes", "profile")) renderBottomBar()
    }

    private fun welcome(b: LinearLayout) {
        spacer(b, 14)
        val hero = card(warm).apply { setPadding(dp(22), dp(24), dp(22), dp(24)) }
        hero.addView(label("LEARN ENGLISH YOUR WAY", 10f, teal, true))
        gap(hero, 12)
        hero.addView(label("A better way\nto learn English.", 30f, forest, true))
        gap(hero, 10)
        hero.addView(label("Choose your path, find the right teacher and build a timetable that works for you.", 14f, muted, false))
        gap(hero, 18)
        hero.addView(pill("PERSONALIZED · FLEXIBLE · SIMPLE"))
        b.addView(hero)
        gap(b, 24)
        b.addView(label("Welcome to Lingorain", 23f, forest, true))
        gap(b, 6)
        b.addView(label("Start learning in just a few simple steps.", 14f, muted))
        gap(b, 22)
        b.addView(action("Create an account", forest) { screen = "auth"; render() })
        gap(b, 10)
        b.addView(outlineAction("I already have an account") { screen = "auth"; render() })
        gap(b, 22)
        b.addView(label("Your journey. Your pace.", 12f, muted, true).apply { gravity = Gravity.CENTER })
    }

    private fun auth(b: LinearLayout) {
        backLink(b, "Back") { screen = "welcome"; render() }
        gap(b, 18)
        b.addView(label("Let's get started", 27f, forest, true))
        gap(b, 7)
        b.addView(label("Sign in or create your Lingorain account.", 14f, muted))
        gap(b, 24)
        field(b, "Email address", "name@example.com")
        field(b, "Password", "Enter your password", true)
        gap(b, 6)
        b.addView(action("Continue", forest) { signedIn = true; screen = "path"; render() })
        gap(b, 12)
        b.addView(label("By continuing, you agree to Lingorain's terms and privacy policy.", 11f, muted))
        gap(b, 20)
        b.addView(outlineAction("Continue with existing account") { signedIn = true; screen = "dashboard"; activeTab = "Home"; render() })
        b.addView(label("Prototype preview: account authentication will connect to your existing Lingorain account system.", 11f, muted).apply { setPadding(0, dp(18), 0, 0) })
    }

    private fun pathChoice(b: LinearLayout) {
        backLink(b, "Sign out") { signedIn = false; screen = "welcome"; render() }
        gap(b, 18)
        b.addView(label("How would you like to start?", 26f, forest, true))
        gap(b, 8)
        b.addView(label("Choose the learning path that suits you. You can explore teachers without taking a test.", 14f, muted))
        gap(b, 22)
        val test = card(Color.WHITE)
        test.addView(pill("RECOMMENDED"))
        gap(test, 12)
        test.addView(label("Find your level first", 20f, forest, true))
        gap(test, 7)
        test.addView(label("Take a short placement test and see teachers suited to your English level.", 13f, muted))
        gap(test, 16)
        test.addView(action("Take placement test", forest) { screen = "test"; render() })
        b.addView(test)
        gap(b, 14)
        val browse = card(Color.WHITE)
        browse.addView(label("Browse teachers directly", 20f, forest, true))
        gap(browse, 7)
        browse.addView(label("Skip the test. Explore the teacher list and choose who you want to learn with.", 13f, muted))
        gap(browse, 16)
        browse.addView(outlineAction("Explore teachers") { screen = "teachers"; render() })
        b.addView(browse)
    }

    private fun placementTest(b: LinearLayout) {
        backLink(b, "Back to options") { screen = "path"; render() }
        gap(b, 16)
        b.addView(pill("PLACEMENT TEST · PREVIEW"))
        gap(b, 12)
        b.addView(label("Let's find your level", 26f, forest, true))
        gap(b, 8)
        b.addView(label("A sample question to demonstrate the app flow.", 13f, muted))
        gap(b, 20)
        b.addView(label("Question 1 of 20", 12f, teal, true))
        gap(b, 8)
        val progress = View(this).apply { background = rounded(line, 20) }
        b.addView(progress, LinearLayout.LayoutParams(-1, dp(7)))
        val fill = View(this).apply { background = rounded(teal, 20) }
        b.addView(fill, LinearLayout.LayoutParams(dp(18), dp(7)))
        gap(b, 24)
        b.addView(label("Choose the correct sentence:", 18f, forest, true))
        gap(b, 14)
        listOf("She goes to work every day.", "She go to work every day.", "She going to work every day.").forEachIndexed { i, option ->
            gap(b, 9)
            b.addView(outlineAction(option) { Toast.makeText(this, "Answer selected", Toast.LENGTH_SHORT).show() })
        }
        gap(b, 22)
        b.addView(action("Finish demo test", forest) { screen = "result"; render() })
        b.addView(label("The complete placement assessment and scoring will use the existing website test flow.", 11f, muted).apply { setPadding(0, dp(16), 0, 0) })
    }

    private fun result(b: LinearLayout) {
        backLink(b, "Back") { screen = "path"; render() }
        gap(b, 20)
        val panel = card(Color.WHITE)
        panel.gravity = Gravity.CENTER
        panel.addView(pill("DEMO RESULT"))
        gap(panel, 14)
        panel.addView(label("Your level", 14f, muted, true).apply { gravity = Gravity.CENTER })
        panel.addView(label("B1", 48f, forest, true).apply { gravity = Gravity.CENTER })
        panel.addView(label("Intermediate", 17f, teal, true).apply { gravity = Gravity.CENTER })
        gap(panel, 10)
        panel.addView(label("This is a sample screen. Real results will come from the current Lingorain assessment.", 12f, muted).apply { gravity = Gravity.CENTER })
        b.addView(panel)
        gap(b, 20)
        b.addView(action("See recommended teachers", forest) { screen = "teachers"; render() })
    }

    private fun teachers(b: LinearLayout) {
        backLink(b, "Back") { screen = if (signedIn) "path" else "welcome"; render() }
        gap(b, 16)
        b.addView(label("Meet your teachers", 26f, forest, true))
        gap(b, 7)
        b.addView(label("Explore teacher profiles and choose the person you would like to learn with.", 13f, muted))
        gap(b, 16)
        val search = EditText(this).apply {
            hint = "Search teachers"
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = rounded(Color.WHITE, 14, line)
        }
        b.addView(search, LinearLayout.LayoutParams(-1, dp(50)))
        gap(b, 14)
        repeat(3) { i ->
            val teacherName = listOf("Teacher profile 01", "Teacher profile 02", "Teacher profile 03")[i]
            val item = card(Color.WHITE)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val avatar = label(listOf("01", "02", "03")[i], 16f, forest, true).apply {
                gravity = Gravity.CENTER
                background = rounded(Color.rgb(232, 241, 235), 18)
            }
            row.addView(avatar, LinearLayout.LayoutParams(dp(52), dp(52)))
            val info = column().apply { setPadding(dp(12), 0, 0, 0) }
            info.addView(label(teacherName, 16f, forest, true))
            info.addView(label("Teacher profile · View bio and availability", 11f, muted))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            item.addView(row)
            gap(item, 12)
            item.addView(label("Specialties, introduction video, reviews and available hours will be loaded from the existing teacher profiles.", 12f, muted))
            gap(item, 14)
            item.addView(action("View profile", forest) { selectedTeacher = teacherName; screen = "teacher"; render() })
            b.addView(item)
            gap(b, 12)
        }
        b.addView(label("Teacher cards are sample placeholders in this visual prototype; no sample teachers are presented as real records.", 11f, muted))
    }

    private fun teacherDetail(b: LinearLayout) {
        backLink(b, "All teachers") { screen = "teachers"; render() }
        gap(b, 18)
        val profile = card(Color.WHITE)
        profile.gravity = Gravity.CENTER
        val avatar = label("LR", 25f, forest, true).apply { gravity = Gravity.CENTER; background = rounded(Color.rgb(232,241,235), 50) }
        profile.addView(avatar, LinearLayout.LayoutParams(dp(76), dp(76)))
        gap(profile, 12)
        profile.addView(label(selectedTeacher, 21f, forest, true).apply { gravity = Gravity.CENTER })
        profile.addView(label("Teacher profile · Introduction · Reviews", 12f, muted).apply { gravity = Gravity.CENTER })
        gap(profile, 14)
        profile.addView(label("View the teacher's bio, teaching style, specialties and student feedback. Actual profile content will be connected to the current website data.", 13f, muted))
        b.addView(profile)
        gap(b, 18)
        b.addView(label("Ready to book a lesson?", 19f, forest, true))
        gap(b, 10)
        b.addView(action("View timetable", forest) { screen = "timetable"; render() })
    }

    private fun timetable(b: LinearLayout) {
        backLink(b, "Teacher profile") { screen = "teacher"; render() }
        gap(b, 16)
        b.addView(label("Choose a time", 26f, forest, true))
        gap(b, 7)
        b.addView(label("Select an available time from the teacher's timetable.", 13f, muted))
        gap(b, 18)
        b.addView(label("THIS WEEK", 10f, teal, true))
        listOf("Monday · 16:30", "Tuesday · 18:00", "Wednesday · 17:00", "Thursday · 19:30").forEach { slot ->
            gap(b, 9)
            b.addView(outlineAction(if (selectedSlot == slot) "✓  $slot" else slot) { selectedSlot = slot; render() })
        }
        gap(b, 20)
        b.addView(action("Continue to packages", forest) { screen = "package"; render() })
        b.addView(label("Availability and booking rules will be read from the existing timetable and booking system.", 11f, muted).apply { setPadding(0, dp(14), 0, 0) })
    }

    private fun packages(b: LinearLayout) {
        backLink(b, "Change time") { screen = "timetable"; render() }
        gap(b, 16)
        b.addView(label("Choose your package", 26f, forest, true))
        gap(b, 7)
        b.addView(label("Pick the lesson plan that works best for you.", 13f, muted))
        listOf("4 lessons", "8 lessons", "12 lessons").forEachIndexed { i, pack ->
            gap(b, 12)
            val p = card(Color.WHITE)
            p.addView(label(pack, 18f, forest, true))
            p.addView(label(listOf("A flexible start", "Build a steady routine", "Make faster progress")[i], 12f, muted))
            gap(p, 12)
            p.addView(outlineAction(if (selectedPackage == pack) "Selected ✓" else "Choose package") { selectedPackage = pack; render() })
            b.addView(p)
        }
        gap(b, 18)
        b.addView(action("Continue to checkout", forest) { screen = "payment"; render() })
        b.addView(label("Prices, package availability and lesson counts will come from the current store and booking rules.", 11f, muted).apply { setPadding(0, dp(14), 0, 0) })
    }

    private fun payment(b: LinearLayout) {
        backLink(b, "Back to packages") { screen = "package"; render() }
        gap(b, 16)
        b.addView(label("Review your booking", 26f, forest, true))
        gap(b, 14)
        val summary = card(Color.WHITE)
        summary.addView(summaryLine("Teacher", selectedTeacher))
        summary.addView(summaryLine("Time", selectedSlot))
        summary.addView(summaryLine("Package", selectedPackage))
        b.addView(summary)
        gap(b, 20)
        b.addView(label("Payment method", 18f, forest, true))
        gap(b, 10)
        b.addView(outlineAction("Online payment gateway") { Toast.makeText(this, "Payment integration will use the existing website gateway.", Toast.LENGTH_LONG).show() })
        gap(b, 10)
        b.addView(outlineAction("Other available payment methods") { Toast.makeText(this, "Existing payment options will appear here.", Toast.LENGTH_LONG).show() })
        gap(b, 18)
        b.addView(action("Confirm demo booking", forest) { screen = "confirmation"; render() })
        b.addView(label("No real payment or booking is submitted in this prototype.", 11f, muted).apply { setPadding(0, dp(14), 0, 0) })
    }

    private fun confirmation(b: LinearLayout) {
        gap(b, 28)
        val done = card(Color.WHITE)
        done.gravity = Gravity.CENTER
        done.addView(label("✓", 42f, teal, true).apply { gravity = Gravity.CENTER })
        done.addView(label("You're almost there!", 24f, forest, true).apply { gravity = Gravity.CENTER })
        gap(done, 8)
        done.addView(label("Your booking summary is ready. In the live app, confirmation and payment status will be synchronized with your Lingorain account.", 13f, muted).apply { gravity = Gravity.CENTER })
        gap(done, 16)
        done.addView(summaryLine("Teacher", selectedTeacher))
        done.addView(summaryLine("Time", selectedSlot))
        done.addView(summaryLine("Package", selectedPackage))
        b.addView(done)
        gap(b, 20)
        b.addView(action("Go to student dashboard", forest) { signedIn = true; screen = "dashboard"; activeTab = "Home"; render() })
    }

    private fun dashboard(b: LinearLayout) {
        b.addView(label("STUDENT SPACE", 10f, teal, true))
        gap(b, 7)
        b.addView(label("Your learning,\nat a glance.", 28f, forest, true))
        gap(b, 16)
        val next = card(forest)
        next.addView(label("YOUR NEXT CLASS", 10f, Color.rgb(197, 220, 207), true))
        gap(next, 9)
        next.addView(label("No upcoming classes yet", 19f, Color.WHITE, true))
        next.addView(label("Your confirmed lessons and join link will appear here.", 12f, Color.rgb(218, 231, 222)))
        gap(next, 15)
        next.addView(action("Book a class", peach) { screen = "teachers"; render() }.apply { setTextColor(forest) })
        b.addView(next)
        gap(b, 20)
        b.addView(label("Quick access", 19f, forest, true))
        gap(b, 12)
        listOf(
            "Timetable" to "View your weekly schedule",
            "My classes" to "Upcoming and previous lessons",
            "Books & lessons" to "Your learning resources",
            "Assignments" to "Practice and homework",
            "My progress" to "Track your learning journey"
        ).forEach { (title, subtitle) ->
            gap(b, 9)
            b.addView(outlineAction("$title   ·   $subtitle") {
                when (title) {
                    "Timetable", "My classes" -> { activeTab = "Classes"; screen = "classes" }
                    "Books & lessons", "Assignments", "My progress" -> { activeTab = "Learn"; screen = "learn" }
                }
                render()
            })
        }
    }

    private fun simpleSection(b: LinearLayout, title: String, subtitle: String, rows: List<String>) {
        b.addView(label(title, 27f, forest, true))
        gap(b, 7)
        b.addView(label(subtitle, 14f, muted))
        gap(b, 20)
        rows.forEach { row ->
            gap(b, 10)
            b.addView(outlineAction(row) {
                if (row == "Sign out") { signedIn = false; screen = "welcome" }
                else Toast.makeText(this, "This section will connect to your existing Lingorain account data.", Toast.LENGTH_SHORT).show()
                render()
            })
        }
    }

    private fun renderBottomBar() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(7), dp(8), dp(7))
            setBackgroundColor(Color.WHITE)
        }
        listOf("Home", "Learn", "Classes", "Profile").forEach { tab ->
            val active = activeTab == tab
            val item = TextView(this).apply {
                text = tab
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(if (active) forest else muted)
                typeface = Typeface.create("sans-serif", if (active) Typeface.BOLD else Typeface.NORMAL)
                background = rounded(if (active) Color.rgb(232,241,235) else Color.WHITE, 15)
                setPadding(dp(4), dp(13), dp(4), dp(13))
                setOnClickListener {
                    activeTab = tab
                    screen = when (tab) { "Home" -> "dashboard"; "Learn" -> "learn"; "Classes" -> "classes"; else -> "profile" }
                    render()
                }
            }
            bar.addView(item, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
        root.addView(bar)
    }

    private fun field(parent: LinearLayout, title: String, hint: String, password: Boolean = false) {
        parent.addView(label(title, 12f, forest, true))
        gap(parent, 7)
        val input = EditText(this).apply {
            this.hint = hint
            textSize = 14f
            setSingleLine(true)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            background = rounded(Color.WHITE, 13, line)
            if (password) inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        parent.addView(input, LinearLayout.LayoutParams(-1, dp(52)))
        gap(parent, 15)
    }

    private fun summaryLine(key: String, value: String): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        row.addView(label(key, 12f, muted), LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(label(value, 13f, forest, true))
        return row
    }

    private fun backLink(parent: LinearLayout, text: String, click: () -> Unit) {
        parent.addView(TextView(this).apply {
            this.text = "‹  $text"
            textSize = 13f
            setTextColor(teal)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(5), 0, dp(8))
            setOnClickListener { click() }
        })
    }

    private fun pill(text: String): TextView = label(text, 9f, teal, true).apply {
        setPadding(dp(11), dp(7), dp(11), dp(7))
        background = rounded(Color.rgb(232, 241, 235), 30)
    }

    private fun action(text: String, color: Int, click: () -> Unit): Button = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(color, 14)
        minHeight = dp(52)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setOnClickListener { click() }
    }

    private fun outlineAction(text: String, click: () -> Unit): Button = Button(this).apply {
        this.text = text
        textSize = 13f
        isAllCaps = false
        setTextColor(forest)
        background = rounded(Color.WHITE, 14, line)
        minHeight = dp(50)
        setPadding(dp(14), dp(8), dp(14), dp(8))
        setOnClickListener { click() }
    }

    private fun card(color: Int): LinearLayout = column().apply {
        setPadding(dp(17), dp(17), dp(17), dp(17))
        background = rounded(color, 20, line)
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        includeFontPadding = false
        setLineSpacing(dp(3).toFloat(), 1f)
    }
    private fun gap(parent: LinearLayout, value: Int) { parent.addView(View(this), LinearLayout.LayoutParams(1, dp(value))) }
    private fun spacer(parent: LinearLayout, value: Int) = gap(parent, value)
    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onBackPressed() {
        screen = when (screen) {
            "auth" -> "welcome"
            "path" -> "welcome"
            "test", "teachers" -> "path"
            "result" -> "test"
            "teacher" -> "teachers"
            "timetable" -> "teacher"
            "package" -> "timetable"
            "payment" -> "package"
            "confirmation" -> "dashboard"
            "learn", "classes", "profile" -> "dashboard"
            "dashboard" -> "welcome"
            else -> "welcome"
        }
        render()
    }
}
