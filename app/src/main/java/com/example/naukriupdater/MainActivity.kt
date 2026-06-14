package com.example.naukriupdater

import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.CheckBox
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var webView: WebView
    private lateinit var statusText: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var openWebViewBtn: Button
    private lateinit var scheduleSwitch: SwitchCompat
    private lateinit var scheduleStatusText: TextView
    private val mainHandler = Handler(Looper.getMainLooper())
    private var scriptInjected = false   // prevents re-injection on subsequent page events
    private var navigatedToProfile = false  // prevents redirect loop

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = getSharedPreferences("naukri_prefs", MODE_PRIVATE)

        val consentCheckbox: CheckBox = findViewById(R.id.consentCheckbox)
        openWebViewBtn = findViewById(R.id.openWebViewBtn)
        val openAccessibilitySettingsBtn: Button = findViewById(R.id.openAccessibilitySettingsBtn)
        webView = findViewById(R.id.webView)
        statusText = findViewById(R.id.statusText)
        progressBar = findViewById(R.id.progressBar)

        scheduleSwitch = findViewById(R.id.scheduleSwitch)
        scheduleStatusText = findViewById(R.id.scheduleStatusText)

        consentCheckbox.isChecked = prefs.getBoolean("consent_given", false)
        consentCheckbox.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("consent_given", isChecked).apply()
        }

        val scheduleEnabled = prefs.getBoolean("schedule_enabled", false)
        scheduleSwitch.isChecked = scheduleEnabled
        updateScheduleStatus(scheduleEnabled)
        scheduleSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked && !ScheduleHelper.canScheduleExact(this)) {
                // Save intent so onResume auto-schedules after permission is granted
                prefs.edit().putBoolean("schedule_enabled", true).apply()
                scheduleSwitch.isChecked = false
                Toast.makeText(this,
                    "Please grant 'Alarms & reminders' permission so the 8 AM update can fire on time.",
                    Toast.LENGTH_LONG).show()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    startActivity(Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:$packageName")
                    ))
                }
                return@setOnCheckedChangeListener
            }
            prefs.edit().putBoolean("schedule_enabled", isChecked).apply()
            if (isChecked) {
                ScheduleHelper.scheduleDailyAt8AM(this)
            } else {
                ScheduleHelper.cancel(this)
            }
            updateScheduleStatus(isChecked)
        }

        webView.settings.javaScriptEnabled = true
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.domStorageEnabled = true
        webView.settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        webView.settings.safeBrowsingEnabled = true
        // Desktop user agent prevents Naukri from showing "open in app" mobile redirect
        webView.settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                when {
                    url.contains("/mnjuser/profile") && !scriptInjected -> {
                        scriptInjected = true
                        setStatus("Profile page loaded. Injecting script...")
                        mainHandler.postDelayed({ injectScript(view) }, 2000)
                    }
                    url.contains("naukri.com") && !url.contains("/mnjuser/profile")
                            && !url.contains("login") && !url.contains("auth")
                            && !navigatedToProfile -> {
                        navigatedToProfile = true
                        setStatus("Navigating to profile page...")
                        mainHandler.postDelayed({
                            view.loadUrl("https://www.naukri.com/mnjuser/profile")
                        }, 1000)
                    }
                    url.contains("login") || url.contains("auth") -> {
                        setStatus("Please log in to Naukri, then tap the button again.")
                        showProgress(false)
                    }
                    !url.contains("naukri.com") && url != "about:blank" -> {
                        view.stopLoading()
                        view.loadUrl("about:blank")
                        setStatus("Blocked: only naukri.com is allowed.")
                    }
                }
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                // Reject any invalid SSL certificate — do not call handler.proceed()
                handler.cancel()
                setStatus("Error: SSL certificate is invalid. Aborting.")
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url
                val scheme = url.scheme ?: return true
                // Block intent://, naukri://, and any non-https scheme — these open the native app
                if (scheme != "https") {
                    setStatus("Blocked app redirect (scheme: $scheme)")
                    return true
                }
                val host = url.host ?: return true
                if (!host.endsWith("naukri.com")) {
                    setStatus("Blocked navigation to: $host")
                    return true
                }
                return false
            }
        }

        openWebViewBtn.setOnClickListener {
            if (!prefs.getBoolean("consent_given", false)) {
                setStatus("Please check the consent box first.")
                return@setOnClickListener
            }
            scriptInjected = false
            navigatedToProfile = false
            setStatus("Loading Naukri profile page...")
            showProgress(true)
            openWebViewBtn.isEnabled = false
            webView.loadUrl("https://www.naukri.com/mnjuser/profile")
        }

        openAccessibilitySettingsBtn.setOnClickListener {
            startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-check after user returns from the exact-alarm Settings page
        val enabled = prefs.getBoolean("schedule_enabled", false)
        if (enabled && ScheduleHelper.canScheduleExact(this)) {
            ScheduleHelper.scheduleDailyAt8AM(this)
            scheduleSwitch.isChecked = true
            updateScheduleStatus(true)
        }
    }

    private fun injectScript(view: WebView) {
        if (!prefs.getBoolean("consent_given", false)) return
        try {
            val js = assets.open("content.js").bufferedReader().use { it.readText() }
            view.evaluateJavascript("(function(){$js})()", null)
        } catch (_: Exception) {
            setStatus("Error: Could not load automation script.")
            showProgress(false)
        }
    }

    private fun updateScheduleStatus(enabled: Boolean) {
        if (enabled) {
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 8)
                set(Calendar.MINUTE, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_MONTH, 1)
            }
            val label = if (cal.get(Calendar.DAY_OF_MONTH) == Calendar.getInstance().get(Calendar.DAY_OF_MONTH))
                "Today" else "Tomorrow"
            scheduleStatusText.text = "Next update: $label at 8:00 AM"
        } else {
            scheduleStatusText.text = "Schedule: off"
        }
    }

    private fun setStatus(message: String) {
        mainHandler.post { statusText.text = "Status: $message" }
    }

    private fun showProgress(show: Boolean) {
        mainHandler.post {
            progressBar.visibility = if (show) View.VISIBLE else View.GONE
            if (!show) openWebViewBtn.isEnabled = true
        }
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun onStatus(status: String, message: String) {
            val currentUrl = webView.url ?: ""
            if (!currentUrl.contains("naukri.com")) return  // ignore calls from non-naukri pages
            val display = when (status) {
                "STARTED" -> "Searching for Edit button..."
                "STEP_1"  -> "Edit clicked. Waiting for form..."
                "STEP_2"  -> "Name field found."
                "STEP_3"  -> "Name field updated."
                "STEP_4"  -> "Save button found, waiting..."
                "DONE"    -> { showProgress(false); "Profile updated successfully!" }
                "ERROR"   -> { showProgress(false); "Error: $message" }
                "WARNING" -> "Warning: $message"
                else      -> message
            }
            setStatus(display)
        }
    }
}
