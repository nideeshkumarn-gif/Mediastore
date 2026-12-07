@file:OptIn(ExperimentalMaterial3Api::class)

package com.mediastore.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mediastore.app.MainViewModel
import com.mediastore.app.MediaFilter
import com.mediastore.app.data.MediaItem
import com.mediastore.app.data.WhatsAppApp
import com.mediastore.app.ui.EmptyState
import com.mediastore.app.ui.FilterRow
import com.mediastore.app.ui.GradientButton
import com.mediastore.app.ui.GradientHeader
import com.mediastore.app.ui.GridPadding
import com.mediastore.app.ui.MediaTile
import com.mediastore.app.ui.theme.StatusGradient

@Composable
fun StatusScreen(vm: MainViewModel, onOpen: (MediaItem) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { vm.onFolderPicked(it) }
    val items = MainViewModel.filtered(vm.statuses, vm.statusFilter)
    val savedNames = vm.savedNames

    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        contentPadding = GridPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                GradientHeader(
                    title = "Status Saver",
                    subtitle = "Photos & videos from statuses you've viewed",
                    brush = StatusGradient,
                    trailing = {
                        if (vm.statusTree != null) {
                            IconButton(onClick = vm::refreshStatuses) {
                                Icon(Icons.Rounded.Refresh, "Refresh", tint = Color.White)
                            }
                        }
                    },
                ) {
                    Spacer(Modifier.height(16.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        WhatsAppApp.entries.forEachIndexed { i, app ->
                            SegmentedButton(
                                selected = vm.whatsApp == app,
                                onClick = { vm.selectWhatsApp(app) },
                                shape = SegmentedButtonDefaults.itemShape(i, WhatsAppApp.entries.size),
                                colors = SegmentedButtonDefaults.colors(
                                    activeContainerColor = Color.White,
                                    activeContentColor = Color(0xFF075E54),
                                    inactiveContainerColor = Color.White.copy(alpha = 0.15f),
                                    inactiveContentColor = Color.White,
                                    activeBorderColor = Color.White,
                                    inactiveBorderColor = Color.White.copy(alpha = 0.6f),
                                ),
                            ) { Text(app.label) }
                        }
                    }
                }
                if (vm.statusLoading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp))
            }
        }

        if (vm.statusTree == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Allow access to statuses",
                    body = "Android keeps ${vm.whatsApp.folder} statuses in a protected folder. " +
                        "Tap below, then tap \"Use this folder\" and \"Allow\" on the next screen. You only do this once.",
                ) {
                    GradientButton(
                        text = "Grant access",
                        icon = Icons.Rounded.FolderOpen,
                        brush = StatusGradient,
                        onClick = { picker.launch(vm.pickerStartUri()) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            return@LazyVerticalGrid
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                FilterRow(
                    selected = vm.statusFilter,
                    counts = mapOf(
                        MediaFilter.ALL to vm.statuses.size,
                        MediaFilter.PHOTOS to vm.statuses.count { !it.isVideo },
                        MediaFilter.VIDEOS to vm.statuses.count { it.isVideo },
                    ),
                    onSelect = { vm.statusFilter = it },
                )
                if (items.isNotEmpty()) {
                    TextButton(onClick = vm::saveAllStatuses, modifier = Modifier.padding(start = 8.dp)) {
                        Icon(Icons.Rounded.DownloadForOffline, null)
                        Text("  Save all ${items.size}")
                    }
                }
            }
        }

        if (items.isEmpty() && !vm.statusLoading) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = Icons.Rounded.HourglassEmpty,
                    title = "No statuses yet",
                    body = "Open ${vm.whatsApp.folder}, view some statuses, then come back and refresh. " +
                        "Statuses disappear after 24 hours, so save the ones you like.",
                ) {
                    TextButton(onClick = { picker.launch(vm.pickerStartUri()) }) { Text("Pick the folder again") }
                }
            }
        }

        items(items, key = { it.uri.toString() }) { item ->
            MediaTile(
                model = item.uri,
                isVideo = item.isVideo,
                onClick = { onOpen(item) },
                saved = item.name in savedNames,
                onSave = { vm.saveStatus(item) },
            )
        }
    }
}
