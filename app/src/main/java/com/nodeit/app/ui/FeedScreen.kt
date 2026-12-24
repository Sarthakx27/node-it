package com.nodeit.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.history.Delivery
import com.nodeit.app.history.SavedNote
import com.nodeit.app.history.calendarDays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private val MonthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")
private val DayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy")
private val ClockFormat = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val TimeFormat = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

@Composable
fun FeedScreen(
    feed: FeedViewModel,
    partnerName: String,
    hasUnfinishedDrawing: Boolean,
    onDrawBack: (SavedNote) -> Unit,
) {
    val view = feed.view
    var month by remember { mutableStateOf(YearMonth.now()) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val openNoteId = feed.openNoteId
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { feed.refresh() }
    LaunchedEffect(feed.message) {
        val message = feed.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        feed.message = null
    }

    val notes = feed.notes ?: return
    val shown = when (view) {
        FeedView.ALL -> notes
        FeedView.FAVOURITES -> notes.filter { it.favourite }
        FeedView.CALENDAR -> notes.filter { if (day == null) YearMonth.from(it.day) == month else it.day == day }
    }

    Box(Modifier.fillMaxSize()) {
        Column {
            Text("Feed", Modifier.padding(start = 20.dp, top = 12.dp), style = MaterialTheme.typography.headlineLarge)
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FeedView.entries.forEach {
                    FilterChip(selected = view == it, onClick = { feed.view = it }, label = { Text(it.label) })
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(3),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // The thread has to run through the feed without gaps.
                verticalArrangement = Arrangement.spacedBy(if (view == FeedView.CALENDAR) 8.dp else 0.dp),
            ) {
                if (view == FeedView.CALENDAR) {
                    fullWidth("calendar") {
                        MonthCalendar(
                            month, day, notes,
                            onMonth = {
                                month = it
                                day = null
                            },
                            onDay = { day = if (day == it) null else it },
                        )
                    }
                    items(shown, key = { it.id }) { NoteTile(it) { feed.openNoteId = it.id } }
                } else {
                    itemsIndexed(shown, key = { _, note -> note.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, note ->
                        FeedNote(note, previous = shown.getOrNull(index - 1), next = shown.getOrNull(index + 1)) { feed.openNoteId = note.id }
                    }
                }
                if (shown.isEmpty()) fullWidth("empty") { EmptyMessage(view) }
            }
        }
        if (openNoteId != null) {
            NoteViewer(
                shown, openNoteId, partnerName, hasUnfinishedDrawing,
                onDrawBack = onDrawBack,
                onOpened = feed::markOpened,
                onFavourite = feed::toggleFavourite,
                onDelete = feed::delete,
                onClose = { feed.openNoteId = null },
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun EmptyMessage(view: FeedView) {
    val text = when (view) {
        FeedView.ALL -> "Your notes will show up here."
        FeedView.FAVOURITES -> "Tap the heart on a note to keep it here."
        FeedView.CALENDAR -> "No notes for these days."
    }
    Text(
        text,
        Modifier.fillMaxWidth().padding(vertical = 48.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** Your notes sit on the right and your partner's on the left, joined by the thread. */
@Composable
private fun FeedNote(note: SavedNote, previous: SavedNote?, next: SavedNote?, onOpen: () -> Unit) {
    val newDay = previous?.day != note.day
    Column {
        if (newDay) DayLabel(note.day, first = previous == null)
        Row(
            Modifier.fillMaxWidth().feedThread(note.fromPartner, if (newDay) null else previous?.fromPartner, next?.takeIf { it.day == note.day }?.fromPartner),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!note.fromPartner) NodeLabel(note)
            Box(Modifier.weight(1f - GUTTER).padding(vertical = 14.dp)) {
                NoteCard(note, note.picture, RoundedCornerShape(24.dp), onOpen)
            }
            if (note.fromPartner) NodeLabel(note)
        }
    }
}

@Composable
private fun DayLabel(day: LocalDate, first: Boolean) {
    val today = LocalDate.now()
    val text = when (day) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DayFormat)
    }
    Text(text, Modifier.padding(start = 4.dp, top = if (first) 0.dp else 20.dp), style = MaterialTheme.typography.titleLarge)
}

/** Sits just below the dot that [feedThread] draws. */
@Composable
private fun RowScope.NodeLabel(note: SavedNote) {
    Column(
        Modifier.weight(GUTTER).padding(top = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lines = listOfNotNull(note.createdAt.atZone(ZoneId.systemDefault()).format(ClockFormat), note.deliveryText())
        lines.forEach {
            Text(
                it,
                Modifier.background(MaterialTheme.colorScheme.background).padding(horizontal = 4.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun NoteTile(note: SavedNote, onOpen: () -> Unit) = NoteCard(note, note.thumbnail, RoundedCornerShape(12.dp), onOpen)

@Composable
private fun NoteCard(note: SavedNote, image: File, shape: Shape, onOpen: () -> Unit) {
    Box(Modifier.aspectRatio(1f).clip(shape).clickable(onClick = onOpen)) {
        NoteImage(image, "Note from ${note.formattedTime()}")
        if (note.isNew) {
            Text(
                "New",
                Modifier.align(Alignment.TopStart).padding(8.dp).background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                color = MaterialTheme.colorScheme.onSecondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (note.favourite) {
            Icon(
                painterResource(R.drawable.ic_heart), "Favourite",
                Modifier.align(Alignment.BottomEnd).padding(6.dp).background(MaterialTheme.colorScheme.background, RoundedCornerShape(50)).padding(4.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun NoteImage(file: File, description: String?) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surface)) {
        image?.let { Image(it, description, Modifier.fillMaxSize()) }
    }
}

@Composable
private fun MonthCalendar(
    month: YearMonth,
    selectedDay: LocalDate?,
    notes: List<SavedNote>,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val firstDayOfWeek = WeekFields.of(locale).firstDayOfWeek
    // Notes are newest first, so each day shows its latest note.
    val latestByDay = notes.groupBy { it.day }.mapValues { it.value.first() }
    val textColor = MaterialTheme.colorScheme.onBackground

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(month.format(MonthFormat), Modifier.weight(1f), color = textColor, style = MaterialTheme.typography.titleMedium)
            IconButton({ onMonth(month.minusMonths(1)) }) { Icon(painterResource(R.drawable.ic_previous), "Previous month", tint = textColor) }
            IconButton({ onMonth(month.plusMonths(1)) }, enabled = month < YearMonth.now()) {
                Icon(painterResource(R.drawable.ic_next), "Next month")
            }
        }
        Row {
            for (offset in 0L..6L) {
                Text(
                    firstDayOfWeek.plus(offset).getDisplayName(TextStyle.SHORT, locale),
                    Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
        calendarDays(month, firstDayOfWeek).chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (index in 0..6) {
                    val day = week.getOrNull(index)
                    Box(Modifier.weight(1f).aspectRatio(1f)) {
                        if (day != null) DayCell(day, latestByDay[day], day == selectedDay) { onDay(day) }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(day: LocalDate, note: SavedNote?, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).clickable(enabled = note != null, onClick = onClick)) {
        if (note != null) NoteImage(note.thumbnail, null)
        val label = when {
            selected -> Modifier.background(colors.primary, RoundedCornerShape(bottomEnd = 8.dp))
            note != null -> Modifier.background(colors.background, RoundedCornerShape(bottomEnd = 8.dp))
            else -> Modifier
        }
        Text(
            "${day.dayOfMonth}",
            label.padding(horizontal = 5.dp, vertical = 2.dp),
            color = if (selected) colors.onPrimary else colors.onBackground,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun NoteViewer(
    notes: List<SavedNote>,
    firstNoteId: String,
    partnerName: String,
    hasUnfinishedDrawing: Boolean,
    onDrawBack: (SavedNote) -> Unit,
    onOpened: (SavedNote) -> Unit,
    onFavourite: (SavedNote) -> Unit,
    onDelete: (SavedNote) -> Unit,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    if (notes.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val pager = rememberPagerState(initialPage = notes.indexOfFirst { it.id == firstNoteId }.coerceAtLeast(0)) { notes.size }
    val note = notes[pager.currentPage.coerceAtMost(notes.lastIndex)]
    var confirmingDelete by remember { mutableStateOf(false) }
    var confirmingDrawBack by remember { mutableStateOf(false) }
    LaunchedEffect(note.id) { if (note.isNew) onOpened(note) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(enabled = false) {}) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ViewerIcon(R.drawable.ic_close, "Close", onClick = onClose)
            Column(Modifier.weight(1f)) {
                Text(if (note.fromPartner) "From $partnerName" else "From you", style = MaterialTheme.typography.titleMedium)
                Text(
                    listOfNotNull(note.formattedTime(), note.deliveryText()).joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (note.favourite) {
                ViewerIcon(R.drawable.ic_heart, "Remove from favourites", MaterialTheme.colorScheme.primary) { onFavourite(note) }
            } else {
                ViewerIcon(R.drawable.ic_heart_outline, "Add to favourites") { onFavourite(note) }
            }
            ViewerIcon(R.drawable.ic_clear, "Delete note") { confirmingDelete = true }
        }
        HorizontalPager(pager, Modifier.weight(1f), key = { notes.getOrNull(it)?.id ?: it }) { page ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                notes.getOrNull(page)?.let { NoteImage(it.picture, "Note from ${it.formattedTime()}") }
            }
        }
        if (note.fromPartner) {
            Button(
                { if (hasUnfinishedDrawing) confirmingDrawBack = true else onDrawBack(note) },
                Modifier.align(Alignment.CenterHorizontally).padding(16.dp),
            ) { Text("Draw back") }
        }
    }

    if (confirmingDrawBack) {
        AlertDialog(
            onDismissRequest = { confirmingDrawBack = false },
            title = { Text("Replace your unfinished drawing?") },
            text = { Text("You have a drawing you haven't sent yet. Drawing back will replace it.") },
            confirmButton = { TextButton({ onDrawBack(note) }) { Text("Replace") } },
            dismissButton = { TextButton({ confirmingDrawBack = false }) { Text("Keep it") } },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("It will be removed from this phone and can't be brought back.") },
            confirmButton = {
                TextButton({
                    confirmingDelete = false
                    onDelete(note)
                }) { Text("Delete") }
            },
            dismissButton = { TextButton({ confirmingDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun ViewerIcon(icon: Int, label: String, tint: Color = MaterialTheme.colorScheme.onBackground, onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(icon), label, tint = tint) }
}

private fun SavedNote.deliveryText() = when {
    fromPartner || delivery == Delivery.LOCAL -> null
    delivery == Delivery.WAITING -> "Waiting to send"
    delivery == Delivery.SENT -> "Sent"
    delivery == Delivery.ON_WIDGET -> "On widget"
    else -> "Opened"
}

private fun SavedNote.formattedTime() = createdAt.atZone(ZoneId.systemDefault()).format(TimeFormat)
