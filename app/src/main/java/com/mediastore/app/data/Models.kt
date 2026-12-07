package com.mediastore.app.data

import android.net.Uri

data class MediaItem(
    val uri: Uri,
    val name: String,
    val isVideo: Boolean,
    val modified: Long = 0L,
)

/** A single photo or video found inside an Instagram post. */
data class RemoteMedia(
    val url: String,
    val thumbnailUrl: String,
    val isVideo: Boolean,
)

data class InstaPost(
    val shortcode: String,
    val owner: String?,
    val caption: String?,
    val media: List<RemoteMedia>,
)
