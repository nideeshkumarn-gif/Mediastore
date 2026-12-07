package com.mediastore.app

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediastore.app.data.InstaPost
import com.mediastore.app.data.InstagramFetcher
import com.mediastore.app.data.MediaItem
import com.mediastore.app.data.MediaSaver
import com.mediastore.app.data.RemoteMedia
import com.mediastore.app.data.StatusRepository
import com.mediastore.app.data.WhatsAppApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MediaFilter(val label: String) { ALL("All"), PHOTOS("Photos"), VIDEOS("Videos") }

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val statusRepo = StatusRepository(app)
    private val saver = MediaSaver(app)
    private val insta = InstagramFetcher(app)

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    // ---- WhatsApp statuses ----
    var whatsApp by mutableStateOf(WhatsAppApp.WHATSAPP)
        private set
    var statusTree by mutableStateOf<Uri?>(statusRepo.savedTree(WhatsAppApp.WHATSAPP))
        private set
    var statuses by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    var statusLoading by mutableStateOf(false)
        private set
    var statusFilter by mutableStateOf(MediaFilter.ALL)

    // ---- Saved gallery ----
    var saved by mutableStateOf<List<MediaItem>>(emptyList())
        private set
    val savedNames: Set<String> get() = saved.mapTo(HashSet()) { it.name }
    var savedFilter by mutableStateOf(MediaFilter.ALL)

    // ---- Instagram ----
    var instaLink by mutableStateOf("")
    var instaLoading by mutableStateOf(false)
        private set
    var instaPost by mutableStateOf<InstaPost?>(null)
        private set
    var instaError by mutableStateOf<String?>(null)
        private set
    var instaErrorDetails by mutableStateOf<String?>(null)
        private set
    var downloading by mutableStateOf<Set<String>>(emptySet())
        private set
    var downloaded by mutableStateOf<Set<String>>(emptySet())
        private set
    var instaLoggedIn by mutableStateOf(InstagramFetcher.isLoggedIn())
        private set
    var showInstaLogin by mutableStateOf(false)

    init {
        refreshStatuses()
        refreshSaved()
    }

    fun selectWhatsApp(app: WhatsAppApp) {
        whatsApp = app
        statusTree = statusRepo.savedTree(app)
        statuses = emptyList()
        refreshStatuses()
    }

    fun pickerStartUri(): Uri = statusRepo.initialPickerUri(whatsApp)

    fun onFolderPicked(uri: Uri?) {
        if (uri == null) return
        runCatching { statusRepo.rememberTree(whatsApp, uri) }
            .onFailure { notify("Couldn't keep access to that folder") }
        statusTree = statusRepo.savedTree(whatsApp) ?: uri
        refreshStatuses()
    }

    fun refreshStatuses() {
        val tree = statusTree ?: return
        viewModelScope.launch {
            statusLoading = true
            runCatching { statusRepo.loadStatuses(tree) }
                .onSuccess { statuses = it }
                .onFailure { notify("Couldn't read statuses. Try granting access again.") }
            statusLoading = false
        }
    }

    fun refreshSaved() {
        viewModelScope.launch { runCatching { saver.listSaved() }.onSuccess { saved = it } }
    }

    fun saveStatus(item: MediaItem) {
        viewModelScope.launch {
            runCatching { saver.saveFromUri(item.uri, item.name, item.isVideo) }
                .onSuccess { notify(if (item.isVideo) "Video saved to gallery" else "Photo saved to gallery"); refreshSaved() }
                .onFailure { notify("Save failed: ${it.message ?: it.javaClass.simpleName}") }
        }
    }

    fun saveAllStatuses() {
        val todo = filtered(statuses, statusFilter).filter { it.name !in savedNames }
        if (todo.isEmpty()) { notify("Everything here is already saved"); return }
        viewModelScope.launch {
            var ok = 0
            todo.forEach { item -> runCatching { saver.saveFromUri(item.uri, item.name, item.isVideo) }.onSuccess { ok++ } }
            notify("Saved $ok of ${todo.size}")
            refreshSaved()
        }
    }

    fun deleteSaved(item: MediaItem) {
        viewModelScope.launch {
            if (saver.delete(item)) { notify("Deleted"); refreshSaved() } else notify("Couldn't delete this file")
        }
    }

    fun onSharedText(text: String) {
        val link = InstagramFetcher.findLink(text) ?: return
        instaLink = link
        fetchInsta()
    }

    fun fetchInsta() {
        val link = instaLink.trim()
        if (link.isEmpty()) { instaError = "Paste an Instagram post or reel link first."; return }
        viewModelScope.launch {
            instaLoading = true
            instaError = null
            instaErrorDetails = null
            instaPost = null
            runCatching { insta.fetch(link) }
                .onSuccess { instaPost = it }
                .onFailure {
                    instaError = it.message ?: "Something went wrong"
                    instaErrorDetails = (it as? InstagramFetcher.InstaException)?.details
                }
            instaLoading = false
        }
    }

    fun clearInsta() {
        instaLink = ""; instaPost = null; instaError = null; instaErrorDetails = null
    }

    fun onInstaLoginFinished() {
        showInstaLogin = false
        instaLoggedIn = InstagramFetcher.isLoggedIn()
        if (instaLoggedIn) {
            notify("Logged in to Instagram")
            if (instaError != null && instaLink.isNotBlank()) fetchInsta()
        }
    }

    fun logOutInsta() {
        InstagramFetcher.logOut()
        instaLoggedIn = false
        notify("Logged out of Instagram")
    }

    fun download(media: RemoteMedia) {
        val post = instaPost ?: return
        if (media.url in downloading) return
        viewModelScope.launch {
            downloading = downloading + media.url
            val index = post.media.indexOf(media) + 1
            val ext = if (media.isVideo) "mp4" else "jpg"
            val name = "insta_${post.shortcode}_$index.$ext"
            runCatching { withContext(Dispatchers.IO) { saver.saveFromStream(insta.open(media.url), name, media.isVideo) } }
                .onSuccess { downloaded = downloaded + media.url; notify("Saved to gallery"); refreshSaved() }
                .onFailure { notify("Download failed: ${it.message ?: it.javaClass.simpleName}") }
            downloading = downloading - media.url
        }
    }

    fun downloadAll() {
        instaPost?.media?.filter { it.url !in downloaded }?.forEach { download(it) }
    }

    private fun notify(text: String) { _messages.trySend(text) }

    companion object {
        fun filtered(items: List<MediaItem>, filter: MediaFilter) = when (filter) {
            MediaFilter.ALL -> items
            MediaFilter.PHOTOS -> items.filter { !it.isVideo }
            MediaFilter.VIDEOS -> items.filter { it.isVideo }
        }
    }
}
