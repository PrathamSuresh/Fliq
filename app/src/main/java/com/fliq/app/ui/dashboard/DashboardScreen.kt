package com.fliq.app.ui.dashboard

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fliq.app.ui.components.FliqButton
import com.fliq.app.ui.components.Glyph
import com.fliq.app.ui.components.GlyphButton
import com.fliq.app.ui.components.Hairline
import com.fliq.app.ui.components.PlainButton
import com.fliq.app.ui.components.RowFrame
import com.fliq.app.ui.components.Spool
import com.fliq.app.ui.components.SwitchRow
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardState,
    weekOf: (Int) -> StateFlow<List<DayStat>>,
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    detectionEnabled: Boolean,
    counterEnabled: Boolean,
    onDetectionChange: (Boolean) -> Unit,
    onCounterChange: (Boolean) -> Unit,
    dailyLimit: Int,
    onEditLimit: () -> Unit,
    onOpenSettings: () -> Unit
) {
    // Day picked in the weekly chart (null = today), and how many weeks back it is
    var pickedDay by rememberSaveable { mutableStateOf<String?>(null) }
    var pickedBack by rememberSaveable { mutableIntStateOf(0) }
    val pickedWeek by weekOf(pickedBack).collectAsState()
    val picked = pickedWeek.firstOrNull { !it.isToday && it.date.toString() == pickedDay }
    val pager = rememberPagerState { state.weeksAvailable }

    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()

    val setup: @Composable () -> Unit = {
        SetupSection(
            overlayAllowed, accessibilityOn, onAllowOverlay, onOpenAccessibility,
            detectionEnabled, counterEnabled, onDetectionChange, onCounterChange,
            dailyLimit, onEditLimit
        )
    }
    val setupUnfinished = !accessibilityOn || !overlayAllowed

    Box(Modifier.fillMaxSize().background(Fliq.colors.page), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .safeDrawingPadding()
                .padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fliq", style = FliqType.wordmark, modifier = Modifier.weight(1f))
                GlyphButton(Glyph.SETTINGS, "Open settings", onOpenSettings)
            }

            DayOnSpool(state, picked, pickedWeek, dailyLimit, onBackToToday = {
                pickedDay = null
                pickedBack = 0
                scope.launch { pager.animateScrollToPage(0) }
            })

            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp)) {
                // Until the phone permissions are given, that's the most useful thing on the page
                if (setupUnfinished) {
                    Spacer(Modifier.height(36.dp))
                    setup()
                }

                Spacer(Modifier.height(44.dp))
                WeekSection(state, weekOf, pager, picked, dailyLimit, onPick = { day, back ->
                    pickedDay = if (day.isToday) null else day.date.toString()
                    pickedBack = back
                    scope.launch { scroll.animateScrollTo(0, tween(500)) }   // bring the spool into view
                })

                if (!setupUnfinished) {
                    Spacer(Modifier.height(44.dp))
                    setup()
                }
            }
        }
    }
}

/** The spool and the two lines of text that read it out. */
@Composable
private fun DayOnSpool(
    state: DashboardState,
    picked: DayStat?,
    pickedWeek: List<DayStat>,
    dailyLimit: Int,
    onBackToToday: () -> Unit
) {
    val c = Fliq.colors
    val day = picked ?: state.week.lastOrNull()
    val reels = day?.reels ?: 0
    val ads = day?.ads ?: 0
    val noun = if (reels == 1) "Reel" else "Reels"

    Spool(
        dayKey = day?.date ?: "loading",
        count = reels,
        ads = day?.adMarks.orEmpty(),
        // The limit applies to today; earlier days may have had a different one
        limit = dailyLimit,
        // Without a limit, a full spool is the busiest day of the week
        target = if (dailyLimit > 0) dailyLimit else maxOf(60, (if (picked == null) state.week else pickedWeek).maxOfOrNull { it.reels } ?: 0),
        caption = if (picked == null) "$noun today" else "$noun on ${shortDay(picked.date)}",
        modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp)
    )

    Column(
        Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (picked != null) {
            Text(
                picked.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
                style = FliqType.lead, textAlign = TextAlign.Center
            )
        } else if (dailyLimit > 0) {
            val left = dailyLimit - reels
            Text(
                text = when {
                    left > 0 -> "$left left of your daily limit of $dailyLimit"
                    left == 0 -> "Daily limit of $dailyLimit reached"
                    else -> "${-left} over your daily limit of $dailyLimit"
                },
                style = FliqType.lead,
                color = if (left > 0) c.ink else c.over,
                textAlign = TextAlign.Center
            )
        }

        // Doubles as the key for the yellow rings
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${reels - ads} regular", style = FliqType.body, color = c.inkMuted)
            Spacer(Modifier.width(14.dp))
            Box(Modifier.size(width = 14.dp, height = 4.dp).background(c.ad, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(6.dp))
            Text(if (ads == 1) "1 ad" else "$ads ads", style = FliqType.body, color = c.inkMuted)
        }

        if (picked != null) PlainButton("Back to today", onBackToToday)
    }
}

private fun shortDay(date: LocalDate) =
    date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** The 7-day chart. Swipe it, or use the arrows, to go back through earlier weeks. */
@Composable
private fun WeekSection(
    state: DashboardState,
    weekOf: (Int) -> StateFlow<List<DayStat>>,
    pager: PagerState,
    picked: DayStat?,
    dailyLimit: Int,
    onPick: (day: DayStat, back: Int) -> Unit
) {
    val c = Fliq.colors
    val scope = rememberCoroutineScope()
    val back = pager.currentPage                    // 0 = the last 7 days, 1 = the week before...
    val week by weekOf(back).collectAsState()       // the week the heading describes
    val total = week.sumOf { it.reels }
    val hasHistory = state.weeksAvailable > 1

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            if (back == 0 || week.isEmpty()) "Last 7 days" else dateRange(week.first().date, week.last().date),
            style = FliqType.lead, modifier = Modifier.alignByBaseline()
        )
        Text(if (total == 1) "1 Reel" else "$total Reels", style = FliqType.lead, modifier = Modifier.alignByBaseline())
    }
    if (state.weekTotal == 0 && !hasHistory) {
        Text(
            "No Reels counted yet this week. Open Instagram and scroll, and they'll show up here.",
            style = FliqType.body, color = c.inkMuted, modifier = Modifier.padding(top = 4.dp)
        )
        return
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Daily average ${if (back == 0) "this" else "that"} week: ${total / 7}",
            style = FliqType.body, color = c.inkMuted, modifier = Modifier.weight(1f)
        )
        if (hasHistory) {
            GlyphButton(
                Glyph.BACK, "Earlier week", enabled = back < state.weeksAvailable - 1,
                onClick = { scope.launch { pager.animateScrollToPage(back + 1) } }
            )
            GlyphButton(
                Glyph.FORWARD, "Later week", enabled = back > 0,
                onClick = { scope.launch { pager.animateScrollToPage(back - 1) } },
                modifier = Modifier.offset(x = 14.dp)
            )
        }
    }
    Spacer(Modifier.height(if (hasHistory) 8.dp else 22.dp))

    HorizontalPager(
        state = pager,
        reverseLayout = true,       // earlier weeks are to the left, like a calendar
        pageSpacing = 24.dp,
        verticalAlignment = Alignment.Bottom,
        key = { it }
    ) { page ->
        val days by weekOf(page).collectAsState()
        // Same height for every week, so the page below doesn't jump while swiping
        Box(
            Modifier.fillMaxWidth().then(if (hasHistory) Modifier.height(weekStripsHeight()) else Modifier),
            contentAlignment = Alignment.BottomCenter
        ) {
            if (days.isNotEmpty()) {
                WeekStrips(
                    week = days,
                    selected = (picked ?: state.week.lastOrNull())?.date,
                    limit = dailyLimit,
                    onSelect = { onPick(it, page) }
                )
            }
        }
    }
}

/** "18 to 24 December", or "28 Nov to 4 Dec" across two months. */
private fun dateRange(from: LocalDate, to: LocalDate): String {
    val long = DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
    val short = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    return if (from.month == to.month) "${from.dayOfMonth} to ${to.format(long)}"
        else "${from.format(short)} to ${to.format(short)}"
}

/**
 * Detection, counter and limit. Before a phone permission is given its row shows a button
 * that opens Settings; after that, a switch that works inside FLIQ.
 */
@Composable
private fun SetupSection(
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    detectionEnabled: Boolean,
    counterEnabled: Boolean,
    onDetectionChange: (Boolean) -> Unit,
    onCounterChange: (Boolean) -> Unit,
    dailyLimit: Int,
    onEditLimit: () -> Unit
) {
    Text(
        if (accessibilityOn && overlayAllowed) "Setup" else "Finish setting up",
        style = FliqType.lead,
        modifier = Modifier.padding(bottom = 4.dp)
    )

    if (accessibilityOn) {
        SwitchRow(
            title = "Reel detection",
            description = if (detectionEnabled) "Counting the Reels you watch on Instagram."
                else "Paused. Reels are not being counted.",
            on = detectionEnabled,
            onChange = onDetectionChange
        )
    } else {
        RowFrame(
            title = "Reel detection",
            description = "Off. Needs Accessibility permission to see when you watch Reels."
        ) { FliqButton("Turn on", onOpenAccessibility) }
    }
    Hairline()

    if (overlayAllowed) {
        SwitchRow(
            title = "Floating counter",
            description = when {
                !counterEnabled -> "Hidden. Reels are still counted and shown here."
                !detectionEnabled -> "Hidden while Reel detection is paused."
                else -> "Shows your Reel count on top of Instagram while it is open."
            },
            on = counterEnabled,
            onChange = onCounterChange
        )
    } else {
        RowFrame(
            title = "Floating counter",
            description = "Shows your Reel count on top of Instagram while it is open."
        ) { FliqButton("Allow", onAllowOverlay) }
    }
    Hairline()

    RowFrame(
        title = "Daily limit",
        description = if (dailyLimit > 0) "$dailyLimit Reels a day. The counter turns red when you reach it."
            else "No limit set."
    ) { FliqButton(if (dailyLimit > 0) "Change" else "Set", onEditLimit, quiet = true) }
}
