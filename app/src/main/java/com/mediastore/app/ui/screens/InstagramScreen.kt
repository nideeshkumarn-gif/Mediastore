@file:OptIn(ExperimentalMaterial3Api::class)

package com.mediastore.app.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediastore.app.InstagramLoginActivity
import com.mediastore.app.MainViewModel
import com.mediastore.app.data.RemoteMedia
import com.mediastore.app.ui.GradientButton
import com.mediastore.app.ui.GradientHeader
import com.mediastore.app.ui.theme.BrandGradient

@Composable
fun InstagramScreen(vm: MainViewModel) {
    val clipboard = LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val post = vm.instaPost

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            GradientHeader(
                title = "Insta Grabber",
                subtitle = "Save photos, videos and reels · v${com.mediastore.app.BuildConfig.VERSION_NAME}",
                brush = BrandGradient,
                trailing = {
                    TextButton(
                        onClick = { if (vm.instaLoggedIn) vm.logOutInsta() else vm.showInstaLogin = true },
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    ) {
                        Icon(if (vm.instaLoggedIn) Icons.Rounded.Logout else Icons.Rounded.Login, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (vm.instaLoggedIn) "Log out" else "Log in")
                    }
                },
            )
        }
        item {
            OutlinedTextField(
                value = vm.instaLink,
                onValueChange = { vm.instaLink = it },
                placeholder = { Text("https://www.instagram.com/reel/…") },
                leadingIcon = { Icon(Icons.Rounded.Link, null) },
                trailingIcon = {
                    if (vm.instaLink.isEmpty()) {
                        IconButton(onClick = {
                            clipboard.getText()?.text?.let { vm.instaLink = it.trim() }
                        }) { Icon(Icons.Rounded.ContentPaste, "Paste") }
                    } else {
                        IconButton(onClick = vm::clearInsta) { Icon(Icons.Rounded.Close, "Clear") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { focus.clearFocus(); vm.fetchInsta() }),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            GradientButton(
                text = "Find media",
                icon = Icons.Rounded.Search,
                brush = BrandGradient,
                onClick = { focus.clearFocus(); vm.fetchInsta() },
                loading = vm.instaLoading,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        vm.instaError?.let { error ->
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(12.dp))
                        Text(error, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                    vm.instaErrorDetails?.let { d ->
                        Text(
                            d,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                        )
                    }
                    if (!vm.instaLoggedIn) {
                        TextButton(
                            onClick = { vm.showInstaLogin = true },
                            modifier = Modifier.align(Alignment.End).padding(end = 8.dp, bottom = 4.dp),
                        ) { Text("Log in to Instagram", color = MaterialTheme.colorScheme.onErrorContainer) }
                    }
                }
            }
        }

        if (post != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(post.owner?.let { "@$it" } ?: "Instagram post", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${post.media.size} item${if (post.media.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (post.media.size > 1) {
                        FilledTonalButton(onClick = vm::downloadAll) {
                            Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("All")
                        }
                    }
                }
                post.caption?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(post.media, key = { it.url }) { media ->
                RemoteMediaCard(
                    media = media,
                    downloading = media.url in vm.downloading,
                    done = media.url in vm.downloaded,
                    onDownload = { vm.download(media) },
                )
            }
        }

        if (post == null && vm.instaError == null) {
            item { HowTo() }
        }
    }

    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        vm.onInstaLoginFinished()
    }
    val context = LocalContext.current
    LaunchedEffect(vm.showInstaLogin) {
        if (vm.showInstaLogin) loginLauncher.launch(Intent(context, InstagramLoginActivity::class.java))
    }
}

@Composable
private fun RemoteMediaCard(media: RemoteMedia, downloading: Boolean, done: Boolean, onDownload: () -> Unit) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Box {
            AsyncImage(
                model = media.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(22.dp)),
            )
            Row(
                Modifier.align(Alignment.TopStart).padding(12.dp)
                    .clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (media.isVideo) Icons.Rounded.Movie else Icons.Rounded.Image, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (media.isVideo) "Video" else "Photo", color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.End) {
            FilledTonalButton(onClick = onDownload, enabled = !downloading && !done) {
                when {
                    downloading -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    done -> Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                    else -> Icon(Icons.Rounded.Download, null, Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (done) "Saved" else if (downloading) "Saving…" else "Download")
            }
        }
    }
}

@Composable
private fun HowTo() {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("How it works", style = MaterialTheme.typography.titleMedium)
            Step("1", "In Instagram, tap Share on a post or reel and choose Copy link. Or share it straight to Mediastore.")
            Step("2", "Paste the link above and tap Find media. If Instagram refuses, tap Log in once.")
            Step("3", "Download one item or the whole carousel. Files go to your gallery.")
            Text(
                "Works with public posts only. Please respect creators and only save content you have the right to use. " +
                    "Instagram can change its site at any time, which may stop downloads from working until the app is updated.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Step(n: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(BrandGradient),
            contentAlignment = Alignment.Center,
        ) { Text(n, color = Color.White, style = MaterialTheme.typography.labelLarge) }
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}
