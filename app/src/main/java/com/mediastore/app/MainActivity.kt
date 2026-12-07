package com.mediastore.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.Coil
import coil.ImageLoader
import coil.decode.VideoFrameDecoder
import com.mediastore.app.data.MediaItem
import com.mediastore.app.ui.screens.InstagramScreen
import com.mediastore.app.ui.screens.PreviewDialog
import com.mediastore.app.ui.screens.SavedScreen
import com.mediastore.app.ui.screens.StatusScreen
import com.mediastore.app.ui.theme.MediastoreTheme

private enum class Tab(val label: String, val icon: ImageVector) {
    STATUS("Status", Icons.Rounded.DonutLarge),
    INSTA("Instagram", Icons.Rounded.AutoAwesome),
    SAVED("Saved", Icons.Rounded.Collections),
}

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()
    private var openInstaTab by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Coil.setImageLoader(
            ImageLoader.Builder(this)
                .components { add(VideoFrameDecoder.Factory()) }
                .crossfade(true)
                .build()
        )
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            MediastoreTheme {
                App(vm, openInstaTab) { openInstaTab = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            vm.onSharedText(text)
            openInstaTab = true
        }
    }
}

@Composable
private fun App(vm: MainViewModel, openInsta: Boolean, onInstaOpened: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(Tab.STATUS.ordinal) }
    var preview by remember { mutableStateOf<Pair<MediaItem, Tab>?>(null) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(openInsta) {
        if (openInsta) { tab = Tab.INSTA.ordinal; onInstaOpened() }
    }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }
    // Pick up new statuses when coming back from WhatsApp.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshStatuses(); vm.refreshSaved() }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t.ordinal,
                            onClick = { tab = t.ordinal },
                            icon = { Icon(t.icon, null) },
                            label = { Text(t.label) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding)) {
                when (Tab.entries[tab]) {
                    Tab.STATUS -> StatusScreen(vm) { preview = it to Tab.STATUS }
                    Tab.INSTA -> InstagramScreen(vm)
                    Tab.SAVED -> SavedScreen(vm) { preview = it to Tab.SAVED }
                }
            }
        }

        preview?.let { (item, from) ->
            PreviewDialog(
                item = item,
                saved = item.name in vm.savedNames,
                onDismiss = { preview = null },
                onSave = if (from == Tab.STATUS) ({ vm.saveStatus(item) }) else null,
                onDelete = if (from == Tab.SAVED) ({ vm.deleteSaved(item); preview = null }) else null,
            )
        }

        // Above both the tabs and the preview, clear of the bottom bar.
        SnackbarHost(
            snackbar,
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 88.dp),
        )
    }
}
