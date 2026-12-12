package com.ebdtour.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

class MainActivity : Activity() {

    companion object {
        private const val HOME_URL = "https://codexsqd123.vercel.app/"
        private const val HOME_HOST = "codexsqd123.vercel.app"
        private const val RETRY_URL = "ebdapp://retry"
        private const val SPLASH_MS = 2000L
        private const val STORAGE_REQ = 1001

        private val FILE_EXT = Regex(
            "\\.(apk|zip|rar|7z|pdf|docx?|xlsx?|pptx?|csv|txt|jpe?g|png|gif|webp|mp3|mp4|m4a|aac|3gp|wav|ipa)$",
            RegexOption.IGNORE_CASE
        )
    }

    private lateinit var web: WebView
    private lateinit var splash: View
    private val handler = Handler(Looper.getMainLooper())
    private var pageError = false
    private var pendingDownloadUrl: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        web = findViewById(R.id.web)
        splash = findViewById(R.id.splash)

        web.setBackgroundColor(0xFF0B0B0F.toInt())

        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            setSupportZoom(false)
            builtInZoomControls = false
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            cacheMode = WebSettings.LOAD_DEFAULT
            allowFileAccess = false
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            } else {
                WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            }
        }

        CookieManager.getInstance().setAcceptCookie(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)
        }

        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                return handleUrl(request.url.toString())
            }

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                return handleUrl(url)
            }

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (url.startsWith("http")) pageError = false
            }

            override fun onReceivedError(
                view: WebView,
                request: WebResourceRequest,
                error: WebResourceError
            ) {
                if (request.isForMainFrame) showOffline()
            }

            @Deprecated("Deprecated in Java")
            override fun onReceivedError(
                view: WebView,
                errorCode: Int,
                description: String,
                failingUrl: String
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) showOffline()
            }
        }

        web.setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                toast("এই ডাউনলোডটি সাপোর্ট করে না")
                return@DownloadListener
            }
            startDownload(url, userAgent, contentDisposition, mimeType)
        })

        web.loadUrl(HOME_URL)

        handler.postDelayed({
            splash.visibility = View.GONE
            web.visibility = View.VISIBLE
        }, SPLASH_MS)
    }

    /** Returns true when the URL was handled outside the WebView. */
    private fun handleUrl(url: String): Boolean {
        if (url.startsWith(RETRY_URL)) {
            retry()
            return true
        }
        val uri = Uri.parse(url)
        val scheme = uri.scheme?.lowercase() ?: ""

        if (scheme == "http" || scheme == "https") {
            val host = uri.host?.lowercase() ?: ""
            if (host == HOME_HOST || host.endsWith(".$HOME_HOST")) {
                pageError = false
                return false
            }
            if (FILE_EXT.containsMatchIn(uri.path ?: "")) {
                startDownload(url, web.settings.userAgentString, null, null)
                return true
            }
            openExternal(uri)
            return true
        }

        // tel:, mailto:, whatsapp:, fb://, viber:, upi:, bkash: and any other app scheme.
        openExternal(uri)
        return true
    }

    private fun openExternal(uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW, uri)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("এই লিংকটি খোলা যাচ্ছে না")
        }
    }

    private fun showOffline() {
        pageError = true
        web.loadUrl("file:///android_asset/offline.html")
    }

    private fun retry() {
        if (!isOnline()) {
            showOffline()
            toast("ইন্টারনেট নেই")
            return
        }
        pageError = false
        web.loadUrl(HOME_URL)
    }

    private fun isOnline(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }
        @Suppress("DEPRECATION")
        val info = cm.activeNetworkInfo ?: return false
        @Suppress("DEPRECATION")
        return info.isConnected
    }

    private fun startDownload(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            pendingDownloadUrl = url
            requestPermissions(
                arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
                STORAGE_REQ
            )
            return
        }
        enqueueDownload(url, userAgent, contentDisposition, mimeType)
    }

    private fun enqueueDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        try {
            var fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            if (fileName.isBlank() || !fileName.contains('.')) {
                fileName = "EBD-Tour-Download"
            }
            val request = DownloadManager.Request(Uri.parse(url))
            request.setMimeType(mimeType)
            request.addRequestHeader("User-Agent", userAgent ?: web.settings.userAgentString)
            request.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url) ?: "")
            request.setTitle(fileName)
            request.setDescription("ডাউনলোড হচ্ছে")
            request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
            toast("ডাউনলোড শুরু হয়েছে")
        } catch (e: Exception) {
            toast("ডাউনলোড শুরু করা যায়নি")
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == STORAGE_REQ) {
            val url = pendingDownloadUrl
            pendingDownloadUrl = null
            if (url != null && grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED
            ) {
                enqueueDownload(url, web.settings.userAgentString, null, null)
            } else if (url != null) {
                toast("ডাউনলোডের জন্য স্টোরেজ অনুমতি দরকার")
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pageError) {
            // On the offline page, back closes the app.
            super.onBackPressed()
            return
        }
        if (web.canGoBack()) {
            web.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        web.destroy()
        super.onDestroy()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
