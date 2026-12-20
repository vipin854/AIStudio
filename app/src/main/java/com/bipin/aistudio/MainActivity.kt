package com.bipin.aistudio

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

class MainActivity : Activity() {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var appNameInput: EditText
    private lateinit var promptInput: EditText
    private lateinit var geminiKeyInput: EditText
    private lateinit var ghTokenInput: EditText
    private lateinit var ghUserInput: EditText
    private lateinit var settingsBox: LinearLayout
    private lateinit var buildBtn: TextView
    private lateinit var logTxt: TextView
    private lateinit var logScroll: ScrollView
    private var isBuilding = false

    private fun dp(v: Int): Int = Math.round(v * resources.displayMetrics.density)
    private fun card(bg: Int, stroke: Int, rad: Int): GradientDrawable = GradientDrawable().apply {
        setColor(bg)
        cornerRadius = dp(rad).toFloat()
        if (stroke != 0) setStroke(dp(1), stroke)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 21) {
            window.statusBarColor = Color.BLACK
            window.navigationBarColor = Color.BLACK
        }
        if (Build.VERSION.SDK_INT in 23..29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE), 101)
        }
        buildUi()
    }

    private fun buildUi() {
        val prefs = getSharedPreferences("aistudio", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(16), dp(20), dp(16), dp(12))
        }

        // Header
        val hdr = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "✦ AI STUDIO"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
        }
        hdr.addView(title, LinearLayout.LayoutParams(0, -2, 1f))

        val keyBtn = TextView(this).apply {
            text = "⚙ KEYS"
            setTextColor(0xFF00E5FF.toInt())
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            background = card(0xFF0B0B10.toInt(), 0xFF00E5FF.toInt(), 16)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setOnClickListener {
                settingsBox.visibility = if (settingsBox.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        hdr.addView(keyBtn)
        root.addView(hdr)

        // Settings Panel (Keys)
        settingsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = card(0xFF0B0B10.toInt(), 0xFF262C3A.toInt(), 14)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            visibility = if (prefs.getString("gemini_key", "").isNullOrEmpty() || prefs.getString("gh_token", "").isNullOrEmpty()) View.VISIBLE else View.GONE
        }
        geminiKeyInput = makeInput("Gemini API Key (from aistudio.google.com)", prefs.getString("gemini_key", "") ?: "")
        ghTokenInput = makeInput("GitHub Token (repo + workflow scope)", prefs.getString("gh_token", "") ?: "")
        ghUserInput = makeInput("GitHub Username", prefs.getString("gh_user", "vipin854") ?: "vipin854")
        val saveBtn = TextView(this).apply {
            text = "SAVE KEYS"
            setTextColor(Color.BLACK)
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = card(0xFF00FFA5.toInt(), 0, 14)
            setPadding(dp(12), dp(9), dp(12), dp(9))
            setOnClickListener {
                prefs.edit()
                    .putString("gemini_key", geminiKeyInput.text.toString().trim())
                    .putString("gh_token", ghTokenInput.text.toString().trim())
                    .putString("gh_user", ghUserInput.text.toString().trim())
                    .apply()
                settingsBox.visibility = View.GONE
                Toast.makeText(this@MainActivity, "Keys Saved!", Toast.LENGTH_SHORT).show()
            }
        }
        settingsBox.addView(geminiKeyInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        settingsBox.addView(ghTokenInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        settingsBox.addView(ghUserInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        settingsBox.addView(saveBtn)
        root.addView(settingsBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        // App Builder Card
        val cardBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = card(0xFF0B0B10.toInt(), 0xFF1F2430.toInt(), 16)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        appNameInput = makeInput("App Name (e.g. DarkCalc)", "")
        promptInput = makeInput("Describe your app (e.g. Pure AMOLED scientific calculator with history)", "").apply {
            isSingleLine = false
            minLines = 3
            gravity = Gravity.TOP
        }
        buildBtn = TextView(this).apply {
            text = "✦ GENERATE CODE & BUILD APK"
            setTextColor(Color.BLACK)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = card(0xFF00E5FF.toInt(), 0, 22)
            setPadding(dp(16), dp(13), dp(16), dp(13))
            setOnClickListener { startPipeline() }
        }
        cardBox.addView(appNameInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
        cardBox.addView(promptInput, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        cardBox.addView(buildBtn)
        root.addView(cardBox, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        // Live Console
        val lh = TextView(this).apply {
            text = "LIVE AI & GITHUB BUILD CONSOLE"
            setTextColor(0xFF8E8E9A.toInt())
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
        }
        root.addView(lh, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(6) })

        logScroll = ScrollView(this).apply {
            background = card(0xFF0B0B10.toInt(), 0xFF1F2430.toInt(), 14)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        logTxt = TextView(this).apply {
            text = "Ready. Enter App Name + Prompt and tap GENERATE.\nAPK will auto-save to /sdcard/Download/"
            setTextColor(0xFF00FFA5.toInt())
            textSize = 11f
            setTypeface(Typeface.MONOSPACE)
        }
        logScroll.addView(logTxt)
        root.addView(logScroll, LinearLayout.LayoutParams(-1, 0, 1f))

        // Developer Badge
        val dev = TextView(this).apply {
            text = "◈  Crafted by Bipin Kumar"
            setTextColor(0xFF9AA0B4.toInt())
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = card(0xFF0B0B10.toInt(), 0xFF1E293B.toInt(), 20)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        root.addView(dev, LinearLayout.LayoutParams(-2, -2).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(8)
        })

        setContentView(root)
    }

    private fun makeInput(hintTxt: String, defVal: String): EditText = EditText(this).apply {
        hint = hintTxt
        setText(defVal)
        setHintTextColor(0xFF666B7A.toInt())
        setTextColor(Color.WHITE)
        textSize = 13f
        setSingleLine(true)
        background = card(0xFF000000.toInt(), 0xFF262C3A.toInt(), 12)
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun log(msg: String) {
        ui.post {
            logTxt.append("\n> $msg")
            logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    private fun startPipeline() {
        if (isBuilding) return
        val prefs = getSharedPreferences("aistudio", Context.MODE_PRIVATE)
        val gKey = prefs.getString("gemini_key", "")?.trim() ?: ""
        val ghToken = prefs.getString("gh_token", "")?.trim() ?: ""
        val ghUser = prefs.getString("gh_user", "vipin854")?.trim() ?: "vipin854"
        val rawName = appNameInput.text.toString().trim().replace(Regex("[^A-Za-z0-9]"), "")
        val prompt = promptInput.text.toString().trim()

        if (gKey.isEmpty() || ghToken.isEmpty()) {
            settingsBox.visibility = View.VISIBLE
            Toast.makeText(this, "Pehle Gemini Key aur GitHub Token save kar!", Toast.LENGTH_LONG).show()
            return
        }
        if (rawName.isEmpty() || prompt.isEmpty()) {
            Toast.makeText(this, "App Name aur Prompt dono likh!", Toast.LENGTH_SHORT).show()
            return
        }

        isBuilding = true
        buildBtn.text = "BUILDING IN CLOUD..."
        buildBtn.background = card(0xFF33394A.toInt(), 0, 22)
        buildBtn.setTextColor(Color.WHITE)
        logTxt.text = "> Starting AI Studio Pipeline for $rawName..."

        Thread {
            try {
                log("1/4 Asking Gemini AI to write Kotlin Android app...")
                val ktCode = generateCodeWithGemini(gKey, rawName, prompt)
                log("Code generated (${ktCode.length} chars)!")

                val repoName = "AIApp_$rawName"
                val pkgId = "com.bipin.aiapp.${rawName.lowercase()}"
                log("2/4 Preparing GitHub repo: $ghUser/$repoName...")
                createRepoIfNeeded(ghToken, repoName)

                val files = mapOf(
                    "settings.gradle" to "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }\nrootProject.name = \"$rawName\"\ninclude ':app'\n",
                    "build.gradle" to "plugins { id 'com.android.application' version '8.3.2' apply false\n id 'org.jetbrains.kotlin.android' version '1.9.24' apply false }\n",
                    "gradle.properties" to "android.useAndroidX=true\norg.gradle.jvmargs=-Xmx2048m\n",
                    "app/build.gradle" to "plugins { id 'com.android.application'\n id 'org.jetbrains.kotlin.android' }\nandroid { namespace '$pkgId'\n compileSdk 34\n defaultConfig { applicationId '$pkgId'\n minSdk 24\n targetSdk 33\n versionCode 1\n versionName '1.0' }\n compileOptions { sourceCompatibility JavaVersion.VERSION_17\n targetCompatibility JavaVersion.VERSION_17 }\n kotlinOptions { jvmTarget = '17' } }\ndependencies {}\n",
                    "app/src/main/AndroidManifest.xml" to "<?xml version=\"1.0\" encoding=\"utf-8\"?><manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><uses-permission android:name=\"android.permission.INTERNET\"/><application android:label=\"$rawName\" android:usesCleartextTraffic=\"true\" android:theme=\"@android:style/Theme.Material.NoActionBar\"><activity android:name=\".MainActivity\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application></manifest>",
                    "app/src/main/java/${pkgId.replace('.', '/')}/MainActivity.kt" to ktCode,
                    ".github/workflows/build.yml" to "name: Build APK\non: [push, workflow_dispatch]\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4\n      - uses: actions/setup-java@v4\n        with:\n          distribution: 'temurin'\n          java-version: '17'\n      - uses: gradle/actions/setup-gradle@v4\n        with:\n          gradle-version: '8.7'\n      - run: gradle assembleDebug --no-daemon\n      - uses: actions/upload-artifact@v4\n        with:\n          name: app_apk\n          path: app/build/outputs/apk/debug/app-debug.apk\n"
                )

                for ((path, content) in files) {
                    pushFileToGitHub(ghToken, ghUser, repoName, path, content)
                }
                log("3/4 All files pushed! GitHub Actions cloud build started...")
                Thread.sleep(7000)

                var runId = 0L
                var conclusion = ""
                for (attempt in 1..45) {
                    val runsJson = ghGet(ghToken, "https://api.github.com/repos/$ghUser/$repoName/actions/runs?per_page=1")
                    val arr = JSONObject(runsJson).optJSONArray("workflow_runs")
                    if (arr != null && arr.length() > 0) {
                        val run = arr.getJSONObject(0)
                        runId = run.getLong("id")
                        val st = run.optString("status")
                        conclusion = run.optString("conclusion")
                        log("Cloud Build #$attempt: $st ${if (conclusion.isNotEmpty() && conclusion != "null") "($conclusion)" else ""}")
                        if (st == "completed") break
                    }
                    Thread.sleep(6000)
                }

                if (conclusion != "success") {
                    throw RuntimeException("Cloud build failed ($conclusion). Check GitHub Actions tab for $repoName.")
                }

                log("4/4 Build SUCCESS! Downloading APK to Downloads...")
                val artJson = ghGet(ghToken, "https://api.github.com/repos/$ghUser/$repoName/actions/runs/$runId/artifacts")
                val arts = JSONObject(artJson).getJSONArray("artifacts")
                val dlUrl = arts.getJSONObject(0).getString("archive_download_url")
                val outApk = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "${rawName}.apk")
                downloadAndUnzipApk(ghToken, dlUrl, outApk)

                log("✓ DONE! APK SAVED TO:\n${outApk.absolutePath}")
                log("Open My Files -> Downloads -> ${rawName}.apk to Install!")
            } catch (e: Throwable) {
                log("✗ ERROR: ${e.message}")
            } finally {
                ui.post {
                    isBuilding = false
                    buildBtn.text = "✦ GENERATE CODE & BUILD APK"
                    buildBtn.background = card(0xFF00E5FF.toInt(), 0, 22)
                    buildBtn.setTextColor(Color.BLACK)
                }
            }
        }.start()
    }

    private fun generateCodeWithGemini(apiKey: String, appName: String, userPrompt: String): String {
        val pkgId = "com.bipin.aiapp.${appName.lowercase()}"
        val sys = "You are an expert Android Kotlin developer. Write a single complete, compilable MainActivity.kt for package `$pkgId`. Rules: 1) Use ONLY standard Android SDK classes (android.app.Activity, android.widget.*, android.graphics.*, android.os.*, android.view.*). Do NOT use androidx, Material, or external libraries. 2) Build the entire UI programmatically in Kotlin with a pure AMOLED black (#000000) theme, neon cyan (#00E5FF) accents, rounded cards, and a small bottom badge '◈ Crafted by Bipin Kumar'. 3) Return ONLY raw Kotlin code, no markdown fences, no explanations."
        val body = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "$sys\n\nApp Name: $appName\nUser Request: $userPrompt")))))
        }
        val conn = (URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 30000
            readTimeout = 60000
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        val resp = (if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream).bufferedReader().readText()
        if (conn.responseCode !in 200..299) throw RuntimeException("Gemini API ${conn.responseCode}: ${resp.take(120)}")
        val txt = JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
        return txt.replace(Regex("^```[a-zA-Z]*\\n?"), "").replace(Regex("```\\s*$"), "").trim()
    }

    private fun createRepoIfNeeded(token: String, repoName: String) {
        val conn = (URL("https://api.github.com/user/repos").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        val body = JSONObject().put("name", repoName).put("private", false).put("auto_init", false).toString()
        conn.outputStream.use { it.write(body.toByteArray()) }
        conn.responseCode // 201 created or 422 already exists
    }

    private fun pushFileToGitHub(token: String, user: String, repo: String, path: String, content: String) {
        val apiUrl = "https://api.github.com/repos/$user/$repo/contents/$path"
        var sha: String? = null
        try {
            val existing = ghGet(token, apiUrl)
            sha = JSONObject(existing).optString("sha", null)
        } catch (_: Throwable) {}

        val body = JSONObject().apply {
            put("message", "Update $path")
            put("content", Base64.encodeToString(content.toByteArray(), Base64.NO_WRAP))
            if (!sha.isNullOrEmpty()) put("sha", sha)
        }
        val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        if (conn.responseCode !in 200..299) {
            val err = conn.errorStream?.bufferedReader()?.readText() ?: ""
            throw RuntimeException("Push $path failed (${conn.responseCode}): ${err.take(80)}")
        }
    }

    private fun ghGet(token: String, urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        if (conn.responseCode !in 200..299) throw RuntimeException("HTTP ${conn.responseCode}")
        return conn.inputStream.bufferedReader().readText()
    }

    private fun downloadAndUnzipApk(token: String, urlStr: String, outFile: File) {
        val c1 = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        val loc = c1.getHeaderField("Location")
        val stream = if (c1.responseCode in 300..399 && !loc.isNullOrEmpty()) {
            (URL(loc).openConnection() as HttpURLConnection).inputStream
        } else {
            c1.inputStream
        }
        ZipInputStream(BufferedInputStream(stream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name.endsWith(".apk")) {
                    FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                    return
                }
                entry = zis.nextEntry
            }
        }
        throw RuntimeException("APK not found inside artifact zip")
    }
}
