package com.mediastore.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.io.InputStream
import java.math.BigInteger
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Finds the photo/video files behind an Instagram post or reel link.
 *
 * Instagram has no public download API and blocks plain HTTP clients, so the lookup runs
 * inside a hidden WebView (a real Chrome engine) on instagram.com and calls the same
 * endpoints Instagram's own website uses:
 *  1. /api/v1/media/{id}/info/ (works when the user has logged in inside the app)
 *  2. /api/graphql logged-out post query
 *  3. data embedded in the post page / embed page
 * Any of these can change without notice.
 */
class InstagramFetcher(private val context: Context) {

    class InstaException(message: String, val details: String? = null) : Exception(message)

    private val userAgent: String by lazy { browserUserAgent(context) }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(link: String): InstaPost {
        val code = extractShortcode(link)
            ?: throw InstaException("That doesn't look like an Instagram post or reel link.")
        val mediaId = shortcodeToId(code)

        val result = withContext(Dispatchers.Main) {
            withTimeoutOrNull(35_000) { runInWebView(code, mediaId) }
        } ?: throw InstaException("Instagram took too long to answer. Check your connection and try again.")

        val post = withContext(Dispatchers.Default) {
            parseApi(code, result.api) ?: parseGraphQl(code, result.graphql)
                ?: parseHtml(code, result.html) ?: parseEmbed(code, result.embed)
        }
        if (post != null) return post
        val details = "logged in: ${isLoggedIn()} · page: ${result.page.take(80)}\n" +
            "api: ${snippet(result.api)}\ngql: ${snippet(result.graphql)}\n" +
            "html: ${result.html.length} chars · embed: ${result.embed.length} chars"
        throw InstaException(
            if (isLoggedIn()) "Couldn't find media in that post. It may be private, deleted, or a story."
            else "Instagram didn't share this post with a logged-out app. Tap \"Log in\" above " +
                "(one time) and try again. Private accounts need you to follow them.",
            details,
        )
    }

    /** Opens a download stream for a CDN url found by [fetch]. */
    fun open(url: String): InputStream {
        val request = Request.Builder().url(url)
            .header("User-Agent", userAgent)
            .header("Referer", "https://www.instagram.com/")
            .build()
        val response = client.newCall(request).execute()
        if (!response.isSuccessful) {
            response.close()
            throw IOException("Download failed (HTTP ${response.code})")
        }
        return response.body!!.byteStream()
    }

    // ---------------------------------------------------------------- WebView lookup

    private class Raw(val api: String, val graphql: String, val html: String, val embed: String, val page: String)

    private fun snippet(t: String) = if (t.isBlank()) "(empty)" else t.replace(Regex("\\s+"), " ").take(140)

    @SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
    private suspend fun runInWebView(code: String, mediaId: String): Raw =
        suspendCancellableCoroutine { cont ->
            val web = WebView(context)
            val main = Handler(Looper.getMainLooper())
            var started = false

            fun finish(raw: Raw) {
                main.post {
                    if (cont.isActive) cont.resume(raw)
                    web.stopLoading()
                    web.destroy()
                }
            }

            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
            web.settings.userAgentString = userAgent
            hideAppIdentity(web)
            web.settings.blockNetworkImage = true
            web.settings.mediaPlaybackRequiresUserGesture = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true)

            web.addJavascriptInterface(object {
                @JavascriptInterface
                fun done(api: String?, graphql: String?, html: String?, embed: String?, page: String?) =
                    finish(Raw(api.orEmpty(), graphql.orEmpty(), html.orEmpty(), embed.orEmpty(), page.orEmpty()))
            }, "MediastoreBridge")

            val runScript = Runnable {
                if (started) return@Runnable
                started = true
                web.evaluateJavascript(lookupScript(code, mediaId), null)
            }

            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean =
                    !request.url.scheme.orEmpty().startsWith("http")

                override fun onPageFinished(view: WebView, url: String) {
                    if (url.contains("instagram.com")) main.postDelayed(runScript, 300)
                }
            }
            // Run anyway if the page never reports finished (e.g. a slow script on Instagram's side).
            main.postDelayed(runScript, 15_000)
            web.loadUrl("https://www.instagram.com/p/$code/")

            cont.invokeOnCancellation { main.post { web.stopLoading(); web.destroy() } }
        }

    private fun lookupScript(code: String, mediaId: String) = """
        (async () => {
          const B = window.MediastoreBridge;
          const html = document.documentElement ? document.documentElement.outerHTML : '';
          const lsd = (html.match(/"LSD",\[\],\{"token":"([^"]+)"/) || html.match(/"lsd":"([^"]+)"/) || [])[1] || '';
          const csrf = (document.cookie.match(/csrftoken=([^;]+)/) || [])[1] || '';
          const base = {
            'X-IG-App-ID': '$IG_APP_ID', 'X-ASBD-ID': '359341', 'X-IG-WWW-Claim': '0',
            'X-Requested-With': 'XMLHttpRequest', 'X-CSRFToken': csrf
          };
          const text = async (p) => { try { const r = await p; return await r.text(); } catch (e) { return ''; } };
          let api = await text(fetch('/api/v1/media/$mediaId/info/', { headers: base, credentials: 'include' }));
          let gql = '';
          if (api.indexOf('"items"') < 0) {
            const body = new URLSearchParams({
              lsd: lsd, fb_api_caller_class: 'RelayModern',
              fb_api_req_friendly_name: 'PolarisLoggedOutDesktopWWWPostRootContentQuery',
              server_timestamps: 'true',
              variables: JSON.stringify({ media_id: '$mediaId' }),
              doc_id: '$LOGGED_OUT_DOC_ID'
            });
            gql = await text(fetch('/api/graphql', {
              method: 'POST', credentials: 'include', body: body,
              headers: Object.assign({}, base, {
                'Content-Type': 'application/x-www-form-urlencoded',
                'X-FB-LSD': lsd, 'X-FB-Friendly-Name': 'PolarisLoggedOutDesktopWWWPostRootContentQuery'
              })
            }));
          }
          let embed = '';
          if (api.indexOf('"items"') < 0 && gql.indexOf('if_not_gated_logged_out":{') < 0 && html.indexOf('if_not_gated_logged_out') < 0) {
            embed = await text(fetch('/p/$code/embed/captioned/', { credentials: 'include' }));
          }
          B.done(api, gql, html, embed, location.href);
        })();
    """.trimIndent()

    // ---------------------------------------------------------------- parsing

    private fun parseApi(code: String, text: String): InstaPost? = runCatching {
        val item = JSONObject(text).optJSONArray("items")?.optJSONObject(0) ?: return null
        productToPost(code, item)
    }.getOrNull()

    private fun parseGraphQl(code: String, text: String): InstaPost? = runCatching {
        val data = JSONObject(text).optJSONObject("data") ?: return null
        val product = data.optJSONObject("xig_polaris_media")?.optJSONObject("if_not_gated_logged_out")
        if (product != null) return productToPost(code, product)
        val legacy = data.optJSONObject("xdt_shortcode_media") ?: data.optJSONObject("shortcode_media")
        legacy?.let { legacyToPost(code, it) }
    }.getOrNull()

    /** Post pages embed the same data as JSON inside script tags. */
    private fun parseHtml(code: String, html: String): InstaPost? {
        for (key in listOf("\"if_not_gated_logged_out\":", "\"xdt_api__v1__media__shortcode__web_info\":", "\"xdt_shortcode_media\":")) {
            var idx = html.indexOf(key)
            while (idx >= 0) {
                val value = runCatching { JSONTokener(html.substring(idx + key.length)).nextValue() }.getOrNull()
                val post = when (value) {
                    is JSONObject -> when {
                        value.has("items") -> value.optJSONArray("items")?.optJSONObject(0)?.let { productToPost(code, it) }
                        value.has("display_url") -> legacyToPost(code, value)
                        else -> productToPost(code, value)
                    }
                    else -> null
                }
                if (post != null) return post
                idx = html.indexOf(key, idx + key.length)
            }
        }
        return null
    }

    private fun parseEmbed(code: String, html: String): InstaPost? {
        if (html.isBlank()) return null
        val clean = html.replace("\\\\/", "/").replace("\\/", "/")
            .replace("\\u0026", "&").replace("\\\"", "\"")
        val media = linkedMapOf<String, RemoteMedia>()
        val display = Regex("\"display_url\"\\s*:\\s*\"([^\"]+)\"").findAll(clean).map { it.groupValues[1] }.toList()
        Regex("\"video_url\"\\s*:\\s*\"([^\"]+)\"").findAll(clean).forEachIndexed { i, m ->
            val url = m.groupValues[1]
            media[url] = RemoteMedia(url, display.getOrElse(i) { url }, true)
        }
        if (media.isEmpty()) display.forEach { media[it] = RemoteMedia(it, it, false) }
        if (media.isEmpty()) {
            Regex("class=\"EmbeddedMediaImage\"[^>]*src=\"([^\"]+)\"").find(html)?.let {
                val url = it.groupValues[1].replace("&amp;", "&")
                media[url] = RemoteMedia(url, url, false)
            }
        }
        if (media.isEmpty()) return null
        val owner = Regex("class=\"UsernameText\"[^>]*>([^<]+)<").find(html)?.groupValues?.get(1)
        return InstaPost(code, owner, null, media.values.toList())
    }

    /** Current "product" shape: video_versions / image_versions2 / carousel_media. */
    private fun productToPost(code: String, p: JSONObject): InstaPost? {
        val media = mutableListOf<RemoteMedia>()
        val carousel = p.optJSONArray("carousel_media")
        if (carousel != null && carousel.length() > 0) {
            for (i in 0 until carousel.length()) carousel.optJSONObject(i)?.let { productMedia(it)?.let(media::add) }
        } else {
            productMedia(p)?.let(media::add)
        }
        if (media.isEmpty()) return null
        val owner = p.optJSONObject("user")?.optString("username")?.ifBlank { null }
            ?: p.optJSONObject("owner")?.optString("username")?.ifBlank { null }
        val caption = p.optJSONObject("caption")?.optString("text")?.ifBlank { null }
        return InstaPost(code, owner, caption, media)
    }

    private fun productMedia(m: JSONObject): RemoteMedia? {
        val image = bestUrl(m.optJSONObject("image_versions2")?.optJSONArray("candidates"))
        val video = bestUrl(m.optJSONArray("video_versions"))
        return when {
            video != null -> RemoteMedia(video, image ?: video, true)
            image != null -> RemoteMedia(image, image, false)
            else -> null
        }
    }

    /** Picks the largest rendition from a list of {url,width,height}. */
    private fun bestUrl(list: JSONArray?): String? {
        if (list == null) return null
        var best: JSONObject? = null
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            if (o.optString("url").isBlank()) continue
            if (best == null || o.optInt("width") > best.optInt("width")) best = o
        }
        return best?.optString("url")
    }

    /** Older GraphQL shape: display_url / video_url / edge_sidecar_to_children. */
    private fun legacyToPost(code: String, node: JSONObject): InstaPost? {
        fun nodeMedia(n: JSONObject): RemoteMedia? {
            val display = n.optString("display_url")
            val video = n.optString("video_url")
            return when {
                n.optBoolean("is_video") && video.isNotBlank() -> RemoteMedia(video, display, true)
                display.isNotBlank() -> RemoteMedia(display, display, false)
                else -> null
            }
        }
        val media = mutableListOf<RemoteMedia>()
        val edges = node.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
        if (edges != null && edges.length() > 0) {
            for (i in 0 until edges.length()) edges.optJSONObject(i)?.optJSONObject("node")?.let { n -> nodeMedia(n)?.let(media::add) }
        } else nodeMedia(node)?.let(media::add)
        if (media.isEmpty()) return null
        val caption = node.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
            ?.optJSONObject(0)?.optJSONObject("node")?.optString("text")
        return InstaPost(code, node.optJSONObject("owner")?.optString("username")?.ifBlank { null }, caption?.ifBlank { null }, media)
    }

    companion object {
        private const val IG_APP_ID = "936619743392459"
        /** Logged-out post query used by instagram.com (same one yt-dlp uses). */
        private const val LOGGED_OUT_DOC_ID = "27130156389949648"
        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

        private val LINK = Regex("instagram\\.com/(?:[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)")

        fun extractShortcode(text: String): String? = LINK.find(text)?.groupValues?.get(1)

        /** Pulls the first Instagram link out of shared text (Instagram shares "text + link"). */
        fun findLink(text: String): String? =
            Regex("https?://(?:www\\.)?instagram\\.com/\\S+").find(text)?.value

        /** Shortcode -> numeric media id (base64 with Instagram's alphabet). */
        fun shortcodeToId(code: String): String {
            val c = if (code.length > 28) code.dropLast(28) else code
            var n = BigInteger.ZERO
            val b = BigInteger.valueOf(64)
            for (ch in c) n = n.multiply(b).add(BigInteger.valueOf(ALPHABET.indexOf(ch).toLong()))
            return n.toString()
        }

        /**
         * The WebView's own user agent minus the "; wv" / "Version/4.0" markers, so Instagram
         * treats it like regular Chrome instead of an embedded browser (which it may refuse).
         */
        fun browserUserAgent(context: Context): String =
            WebSettings.getDefaultUserAgent(context)
                .replace("; wv)", ")")
                .replace(Regex(" Version/\\d+(\\.\\d+)*"), "")

        /**
         * Android WebView adds "X-Requested-With: <app package>" to every request, which lets
         * sites treat it as an embedded browser. Turn that off where the WebView supports it.
         */
        fun hideAppIdentity(web: WebView) {
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                androidx.webkit.WebSettingsCompat.setRequestedWithHeaderOriginAllowList(web.settings, emptySet())
            }
        }

        fun isLoggedIn(): Boolean =
            CookieManager.getInstance().getCookie("https://www.instagram.com")?.contains("sessionid=") == true

        fun logOut() {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }
}
