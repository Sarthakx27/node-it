package com.nodeit.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.drawing.DrawingView

private enum class Tab(val label: String, val icon: Int) {
    DRAW("Draw", R.drawable.ic_pencil),
    FEED("Feed", R.drawable.ic_feed),
    COUPLE("Us", R.drawable.ic_couple),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(editor: EditorViewModel, feed: FeedViewModel, couple: CoupleViewModel, update: UpdateViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.DRAW) }
    LaunchedEffect(feed.openNoteId) { if (feed.openNoteId != null) tab = Tab.FEED }
    LaunchedEffect(feed.requested) {
        if (feed.requested) tab = Tab.FEED
        feed.requested = false
    }
    val askForNotifications = rememberLauncherForActivityResult(RequestPermission()) {}
    val paired = couple.couple != null
    LaunchedEffect(paired) {
        // Android itself stops asking after the second no.
        if (paired && Build.VERSION.SDK_INT >= 33) askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    BackHandler(enabled = tab != Tab.DRAW) { tab = Tab.DRAW }

    // Kept while other tabs are open, because building the page again is slow.
    val context = LocalContext.current
    val page = remember { DrawingView(context, editor::addStroke, editor::movePhoto, editor::moveText, editor::startText) }

    val colors = MaterialTheme.colorScheme
    val drawing = tab == Tab.DRAW
    val background by animateColorAsState(if (drawing) colors.secondaryContainer else colors.background)
    val pattern by animateColorAsState(if (drawing) colors.primary.copy(alpha = 0.22f) else colors.primary.copy(alpha = 0.07f))

    Column(Modifier.fillMaxSize().drawBehind { drawRect(background) }.nodePattern(pattern).safeDrawingPadding()) {
        UpdateBanner(update)
        AnimatedContent(tab, Modifier.weight(1f), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(90)) }) { shown ->
            when (shown) {
                Tab.DRAW -> EditorScreen(editor, page, couple.couple)
                Tab.FEED -> FeedScreen(
                    feed,
                    couple,
                    hasUnfinishedDrawing = editor.canSaveNote,
                    onCamera = {
                        feed.openNoteId = null
                        tab = Tab.DRAW
                        editor.cameraOpen = true
                    },
                    onDrawBack = {
                        editor.drawOn(it.picture)
                        feed.openNoteId = null
                        tab = Tab.DRAW
                    },
                )
                Tab.COUPLE -> CoupleScreen(couple)
            }
        }
        if (!editor.movingPhoto && !WindowInsets.isImeVisible) {
            NavigationBar(
                Modifier.height(64.dp),
                containerColor = Color.Transparent,
                windowInsets = WindowInsets(0, 0, 0, 0),
            ) {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Icon(painterResource(it.icon), null) },
                        label = { Text(it.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = colors.onBackground,
                            indicatorColor = if (drawing) colors.surface else colors.secondaryContainer,
                            unselectedIconColor = if (drawing) colors.onBackground else colors.onSurfaceVariant,
                            unselectedTextColor = if (drawing) colors.onBackground else colors.onSurfaceVariant,
                        ),
                    )
                }
            }
        }
    }

    if (editor.cameraOpen) CameraScreen(editor::usePhoto, editor::useVideo, onClose = { editor.cameraOpen = false })
    editor.typing?.let { (_, text) -> TextEntry(text, editor::finishText, onCancel = { editor.typing = null }) }
}
