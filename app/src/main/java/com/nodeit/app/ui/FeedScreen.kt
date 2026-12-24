package com.nodeit.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.history.Delivery
import com.nodeit.app.history.FeedItem
import com.nodeit.app.history.SavedNote
import com.nodeit.app.history.SavedText
import com.nodeit.app.history.Throwback
import com.nodeit.app.history.calendarDays
import com.nodeit.app.history.streak
import com.nodeit.app.history.throwbacks
import kotlinx.coroutines.launch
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
    people: CoupleViewModel,
    hasUnfinishedDrawing: Boolean,
    onCamera: () -> Unit,
    onDrawBack: (SavedNote) -> Unit,
) {
    val couple = people.couple
    val view = feed.view
    var month by remember { mutableStateOf(YearMonth.now()) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val openNoteId = feed.openNoteId
    var editingDetails by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        feed.refresh()
        people.refresh()
    }
    ShowMessage(feed.message ?: people.message, snackbar) {
        if (feed.message == it) feed.message = null
        if (people.message == it) people.message = null
    }

    val notes = feed.notes ?: return
    val shown = when (view) {
        FeedView.ALL -> notes
        FeedView.FAVOURITES -> notes.filter { it.favourite }
        FeedView.CALENDAR -> notes.filter { if (day == null) YearMonth.from(it.day) == month else it.day == day }
    }

    // Messages only belong to the whole story, not to a selection of notes.
    val items: List<FeedItem> =
        if (view == FeedView.ALL) (shown + feed.texts).sortedByDescending { it.createdAt } else shown
    val old = if (view == FeedView.ALL) throwbacks(notes, LocalDate.now()) else emptyList()
    val hasThrowbacks = old.isNotEmpty()
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Feed", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                if (couple != null) {
                    Avatar(people.myPicture, couple.myName, MaterialTheme.colorScheme.primary, 40.dp)
                    Avatar(people.partnerPicture, couple.partnerName, MaterialTheme.colorScheme.secondary, 40.dp, Modifier.offset(x = (-8).dp))
                }
            }
            LazyVerticalGrid(
                GridCells.Fixed(3),
                Modifier.weight(1f),
                grid,
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // The thread has to run through the feed without gaps.
                verticalArrangement = Arrangement.spacedBy(if (view == FeedView.CALENDAR) 8.dp else 0.dp),
            ) {
                if (view == FeedView.ALL) {
                    if (hasThrowbacks) fullWidth("throwbacks") { Throwbacks(old) { feed.openNoteId = it.id } }
                    if (couple != null) {
                        fullWidth("together") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TogetherCard(couple, people.partnerPicture) { editingDetails = true }
                                StreakCard(streak(feed.shared, couple.id, LocalDate.now()), couple.partnerName)
                            }
                        }
                    }
                }
                fullWidth("views") {
                    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FeedView.entries.forEach {
                            FilterChip(selected = view == it, onClick = { feed.view = it }, label = { Text(it.label) }, shape = CircleShape)
                        }
                    }
                }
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
                    itemsIndexed(items, key = { _, item -> item.id }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { index, item ->
                        FeedRow(item, previous = items.getOrNull(index - 1), next = items.getOrNull(index + 1)) { feed.openNoteId = item.id }
                    }
                }
                if (items.isEmpty()) fullWidth("empty") { EmptyMessage(view) }
            }
            if (couple != null && view == FeedView.ALL) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReplyBar(
                        couple.partnerName,
                        onSend = {
                            feed.sendText(it, couple)
                            // The cards above can fill the screen and hide the new message.
                            scope.launch { grid.animateScrollToItem(if (hasThrowbacks) 2 else 1) }
                        },
                        Modifier.weight(1f),
                    )
                    BarIcon(R.drawable.ic_camera, "Camera", enabled = true, onCamera)
                }
            }
        }
        AnimatedVisibility(openNoteId != null, enter = fadeIn() + slideInVertically { it / 12 }, exit = fadeOut() + slideOutVertically { it / 12 }) {
            // Keeps showing the note while it fades out.
            val noteId = remember { openNoteId.orEmpty() }
            Timeline(
                shown, items, noteId, people, hasUnfinishedDrawing,
                onCamera = onCamera,
                onSendText = { body -> couple?.let { feed.sendText(body, it) } },
                onDrawBack = onDrawBack,
                onOpened = feed::markOpened,
                onFavourite = feed::toggleFavourite,
                onDelete = feed::delete,
                onClose = { feed.openNoteId = null },
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    if (editingDetails && couple != null) {
        TogetherDialog(couple, onSave = people::saveDetails, onClose = { editingDetails = false })
    }
}

@Composable
private fun Throwbacks(throwbacks: List<Throwback>, onOpen: (SavedNote) -> Unit) {
    Column(Modifier.padding(bottom = 12.dp)) {
        Text("Throwbacks", Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(throwbacks, key = { it.note.id }) {
                Surface({ onOpen(it.note) }, Modifier.width(140.dp), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        NoteImage(it.note.picture, "Throwback", Modifier.clip(NoteShape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, NoteShape))
                        Text(it.label, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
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
private fun FeedRow(item: FeedItem, previous: FeedItem?, next: FeedItem?, onOpen: () -> Unit) {
    val newDay = previous?.day != item.day
    Column {
        if (newDay) DayLabel(item.day, first = previous == null)
        Row(
            Modifier.fillMaxWidth().feedThread(item.fromPartner, if (newDay) null else previous?.fromPartner, next?.takeIf { it.day == item.day }?.fromPartner),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!item.fromPartner) Gutter(item)
            when (item) {
                is SavedNote -> Box(Modifier.weight(1f - GUTTER).padding(vertical = 14.dp)) {
                    NoteCard(item, item.picture, NoteShape, onOpen)
                }
                is SavedText -> Box(
                    Modifier.weight(1f - GUTTER).padding(vertical = 6.dp),
                    contentAlignment = if (item.fromPartner) Alignment.CenterEnd else Alignment.CenterStart,
                ) { TextBubble(item, item.clockTime()) }
            }
            if (item.fromPartner) Gutter(item)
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

@Composable
private fun RowScope.Gutter(item: FeedItem) = when (item) {
    is SavedNote -> NodeLabel(item)
    is SavedText -> Spacer(Modifier.weight(GUTTER))
}

/** Sits just below the dot that [feedThread] draws. */
@Composable
private fun RowScope.NodeLabel(note: SavedNote) {
    Column(
        Modifier.weight(GUTTER).padding(top = 84.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val lines = listOfNotNull(note.clockTime(), note.deliveryText())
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
        if (note.video != null) {
            Icon(painterResource(R.drawable.ic_play), "Video", Modifier.align(Alignment.Center).size(48.dp), tint = Color.White.copy(alpha = 0.85f))
        }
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

/** One note large, with all the others and the messages in a list below it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Timeline(
    notes: List<SavedNote>,
    items: List<FeedItem>,
    firstNoteId: String,
    people: CoupleViewModel,
    hasUnfinishedDrawing: Boolean,
    onCamera: () -> Unit,
    onSendText: (String) -> Unit,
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
    val partnerName = people.couple?.partnerName ?: "Your partner"
    // Notes also stay from someone this person has unpaired from.
    fun senderName(item: FeedItem) = if (item.coupleId == people.couple?.id) partnerName else "Earlier partner"
    val first = remember { notes.indexOfFirst { it.id == firstNoteId }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = first) { notes.size }
    val list = rememberLazyListState(items.indexOfFirst { it.id == notes[first].id }.coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val note = notes[pager.currentPage.coerceAtMost(notes.lastIndex)]
    var confirmingDelete by remember { mutableStateOf(false) }
    var confirmingDrawBack by remember { mutableStateOf(false) }
    LaunchedEffect(note.id) { if (note.isNew) onOpened(note) }
    LaunchedEffect(pager.currentPage) {
        val index = items.indexOfFirst { it.id == note.id }
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
        val hidden = row == null || row.offset + row.size > list.layoutInfo.viewportEndOffset
        if (hidden && index >= 0) list.animateScrollToItem(index)
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(enabled = false) {}) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ViewerIcon(R.drawable.ic_close, "Close", onClick = onClose)
            Column(Modifier.weight(1f)) {
                Text(if (note.fromPartner) "From ${senderName(note)}" else "From you", style = MaterialTheme.typography.titleLarge)
                Text(note.formattedTime(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            if (note.favourite) {
                ViewerIcon(R.drawable.ic_heart, "Remove from favourites", MaterialTheme.colorScheme.secondary) { onFavourite(note) }
            } else {
                ViewerIcon(R.drawable.ic_heart_outline, "Add to favourites") { onFavourite(note) }
            }
            ViewerIcon(R.drawable.ic_clear, "Delete note") { confirmingDelete = true }
        }
        HorizontalPager(
            pager,
            // Makes room for the messages while the keyboard is open.
            Modifier.heightIn(max = if (WindowInsets.isImeVisible) 0.dp else Dp.Infinity),
            contentPadding = PaddingValues(horizontal = 12.dp),
            pageSpacing = 12.dp,
            key = { notes.getOrNull(it)?.id ?: it },
        ) { page ->
            notes.getOrNull(page)?.let {
                Surface(Modifier.padding(vertical = 8.dp), shape = NoteShape, shadowElevation = 3.dp) {
                    NotePage(it, inView = page == pager.settledPage, "Note from ${it.formattedTime()}")
                }
            }
        }
        LazyColumn(Modifier.weight(1f), list, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            itemsIndexed(items, key = { _, it -> it.id }) { index, it ->
                TimelineRow(
                    it, senderName(it), people.couple?.myName ?: "You", selected = it.id == note.id,
                    picture = if (!it.fromPartner) people.myPicture else people.partnerPicture.takeIf { _ -> it.coupleId == people.couple?.id },
                    isFirst = index == 0, isLast = index == items.lastIndex,
                ) { scope.launch { pager.animateScrollToPage(notes.indexOf(it)) } }
            }
        }
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (people.couple != null) ReplyBar(partnerName, onSendText, Modifier.weight(1f))
            if (note.fromPartner) {
                Button(
                    { if (hasUnfinishedDrawing) confirmingDrawBack = true else onDrawBack(note) },
                    Modifier.height(56.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                ) { Text("Draw back", style = MaterialTheme.typography.titleMedium) }
            } else {
                BarIcon(R.drawable.ic_camera, "Camera", enabled = true, onCamera)
            }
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
private fun TimelineRow(
    item: FeedItem,
    partnerName: String,
    myName: String,
    selected: Boolean,
    picture: File?,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (item.fromPartner) colors.secondary else colors.primary
    val card by animateColorAsState(if (selected) color.copy(alpha = 0.14f) else colors.surface)
    val thread = colors.outlineVariant
    Row(
        Modifier.fillMaxWidth().drawBehind {
            val x = 18.dp.toPx()
            drawLine(
                thread,
                Offset(x, if (isFirst) size.height / 2 else 0f), Offset(x, if (isLast) size.height / 2 else size.height),
                strokeWidth = 4.dp.toPx(),
            )
        }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(picture, if (item.fromPartner) partnerName else myName, color, 36.dp)
        if (item is SavedText) {
            TextBubble(item, item.formattedTime())
            return@Row
        }
        val note = item as SavedNote
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(card).clickable(onClick = onClick).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NoteImage(note.thumbnail, null, Modifier.size(48.dp).clip(NoteShape))
            Column(Modifier.weight(1f)) {
                Text(if (note.fromPartner) partnerName else "You", color = color, style = MaterialTheme.typography.labelLarge)
                Text(
                    listOfNotNull(note.formattedTime(), note.deliveryText()).joinToString(" · "),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (note.favourite) Icon(painterResource(R.drawable.ic_heart), "Favourite", Modifier.size(18.dp), tint = colors.secondary)
        }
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

private fun FeedItem.clockTime() = createdAt.atZone(ZoneId.systemDefault()).format(ClockFormat)

private fun FeedItem.formattedTime() = createdAt.atZone(ZoneId.systemDefault()).format(TimeFormat)
