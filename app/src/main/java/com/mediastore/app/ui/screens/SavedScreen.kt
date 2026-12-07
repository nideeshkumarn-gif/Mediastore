package com.mediastore.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mediastore.app.MainViewModel
import com.mediastore.app.MediaFilter
import com.mediastore.app.data.MediaItem
import com.mediastore.app.ui.EmptyState
import com.mediastore.app.ui.FilterRow
import com.mediastore.app.ui.GradientHeader
import com.mediastore.app.ui.GridPadding
import com.mediastore.app.ui.MediaTile
import com.mediastore.app.ui.theme.BrandGradient

@Composable
fun SavedScreen(vm: MainViewModel, onOpen: (MediaItem) -> Unit) {
    val items = MainViewModel.filtered(vm.saved, vm.savedFilter)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(110.dp),
        contentPadding = GridPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            GradientHeader(
                title = "Saved",
                subtitle = "In your gallery under Pictures/Mediastore and Movies/Mediastore",
                brush = BrandGradient,
            )
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            FilterRow(
                selected = vm.savedFilter,
                counts = mapOf(
                    MediaFilter.ALL to vm.saved.size,
                    MediaFilter.PHOTOS to vm.saved.count { !it.isVideo },
                    MediaFilter.VIDEOS to vm.saved.count { it.isVideo },
                ),
                onSelect = { vm.savedFilter = it },
            )
        }
        if (items.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    icon = Icons.Rounded.Collections,
                    title = "Nothing saved yet",
                    body = "Statuses and Instagram posts you save will show up here.",
                )
            }
        }
        items(items, key = { it.uri.toString() }) { item ->
            MediaTile(model = item.uri, isVideo = item.isVideo, onClick = { onOpen(item) })
        }
    }
}
