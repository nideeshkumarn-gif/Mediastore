package com.mediastore.app

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mediastore.app.data.InstagramFetcher
import com.mediastore.app.ui.theme.MediastoreTheme

/**
 * Instagram's own login page in a full-screen WebView. The password goes straight to
 * Instagram; the app only keeps the resulting cookies (in the system WebView cookie store),
 * which the hidden lookup WebView then uses.
 */
class InstagramLoginActivity : ComponentActivity() {

    private var progress by mutableIntStateOf(0)
    private var loadError by mutableStateOf<String?>(null)
    private var webView: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.userAgentString = InstagramFetcher.browserUserAgent(context)
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) { this@InstagramLoginActivity.progress = newProgress }
            }
            webViewClient = object : WebViewClient() {
                // Ignore app links like intent:// or instagram:// that would show an error page.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                    !request.url.scheme.orEmpty().startsWith("http")

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    loadError = null
                }

                override fun onPageFinished(view: WebView, url: String) {
                    CookieManager.getInstance().flush()
                    if (InstagramFetcher.isLoggedIn() && !url.contains("/accounts/login")) {
                        setResult(Activity.RESULT_OK)
                        finish()
                    }
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) loadError = "${error.description} (${error.errorCode})"
                }
            }
        }
        webView = web

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })

        setContent {
            MediastoreTheme {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                        .systemBarsPadding().imePadding(),
                ) {
                    Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { finish() }) { Icon(Icons.Rounded.Close, "Close") }
                        Column(Modifier.weight(1f)) {
                            Text("Log in to Instagram", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Your login goes straight to Instagram.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (progress in 1..99) LinearProgressIndicator(
                        progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(),
                    )
                    Box(Modifier.fillMaxSize()) {
                        AndroidView(factory = { web }, modifier = Modifier.fillMaxSize())
                        loadError?.let { err ->
                            Column(
                                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Spacer(Modifier.height(80.dp))
                                Text("Couldn't load Instagram", style = MaterialTheme.typography.titleLarge)
                                Spacer(Modifier.height(8.dp))
                                Text(err, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(16.dp))
                                Button(onClick = { loadError = null; web.reload() }) { Text("Try again") }
                            }
                        }
                    }
                }
            }
        }

        if (savedInstanceState == null) web.loadUrl(LOGIN_URL)
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }

    companion object {
        const val LOGIN_URL = "https://www.instagram.com/accounts/login/"
    }
}
