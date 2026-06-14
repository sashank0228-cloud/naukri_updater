package com.example.naukriupdater

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.app.NotificationCompat

class NaukriUpdateService : Service() {

    private var webView: WebView? = null
    private val handler = Handler(Looper.getMainLooper())
    private var scriptInjected = false
    private var navigatedToProfile = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Updating Naukri profile..."))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.post { startUpdate() }
        return START_NOT_STICKY
    }

    private fun startUpdate() {
        webView = WebView(applicationContext).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.safeBrowsingEnabled = true
            settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            addJavascriptInterface(ServiceBridge(), "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val url = request.url
                    val scheme = url.scheme ?: return true
                    if (scheme != "https") return true  // block intent://, custom schemes
                    val host = url.host ?: return true
                    if (!host.endsWith("naukri.com")) return true  // block non-naukri domains
                    return false
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                    handler.cancel()  // reject invalid SSL — never proceed
                    updateNotification("SSL error — aborting update.")
                    this@NaukriUpdateService.handler.postDelayed({ stopSelf() }, 3000)
                }

                override fun onPageFinished(view: WebView, url: String) {
                    when {
                        url.contains("/mnjuser/profile") && !scriptInjected -> {
                            scriptInjected = true
                            handler.postDelayed({ injectScript(view) }, 2000)
                        }
                        url.contains("naukri.com") && !url.contains("/mnjuser/profile")
                                && !url.contains("login") && !navigatedToProfile -> {
                            navigatedToProfile = true
                            handler.postDelayed({
                                view.loadUrl("https://www.naukri.com/mnjuser/profile")
                            }, 1000)
                        }
                        url.contains("login") || url.contains("auth") -> {
                            updateNotification("Login required — open the app to log in first.")
                            handler.postDelayed({ stopSelf() }, 4000)
                        }
                    }
                }
            }
            loadUrl("https://www.naukri.com/mnjuser/profile")
        }
        // Safety timeout — stop after 2 minutes no matter what
        handler.postDelayed({ stopSelf() }, 120_000)
    }

    private fun injectScript(view: WebView) {
        try {
            val js = assets.open("content.js").bufferedReader().use { it.readText() }
            view.evaluateJavascript("(function(){$js})()", null)
        } catch (e: Exception) {
            updateNotification("Failed to load script.")
            handler.postDelayed({ stopSelf() }, 3000)
        }
    }

    inner class ServiceBridge {
        @JavascriptInterface
        fun onStatus(status: String, message: String) {
            val currentUrl = webView?.url ?: ""
            if (!currentUrl.contains("naukri.com")) return  // ignore calls from non-naukri pages
            when (status) {
                "DONE" -> {
                    updateNotification("Profile updated successfully!")
                    handler.postDelayed({ stopSelf() }, 4000)
                }
                "ERROR" -> {
                    updateNotification("Update failed: $message")
                    handler.postDelayed({ stopSelf() }, 4000)
                }
            }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Naukri Auto Update",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Daily Naukri profile refresh" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Naukri Auto Updater")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_popup_sync)
            .setOngoing(true)
            .build()

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 42
        private const val CHANNEL_ID = "naukri_update_channel"
    }
}
