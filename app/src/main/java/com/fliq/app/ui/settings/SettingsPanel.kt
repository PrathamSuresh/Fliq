package com.fliq.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.ui.components.FliqButton
import com.fliq.app.ui.components.Glyph
import com.fliq.app.ui.components.GlyphButton
import com.fliq.app.ui.components.GlyphIcon
import com.fliq.app.ui.components.Hairline
import com.fliq.app.ui.components.RowFrame
import com.fliq.app.ui.components.SwitchRow
import com.fliq.app.ui.components.Winding
import com.fliq.app.ui.components.drawFilm
import com.fliq.app.ui.components.drawHub
import com.fliq.app.ui.components.pressable
import com.fliq.app.ui.theme.DarkColors
import com.fliq.app.ui.theme.Fliq
import com.fliq.app.ui.theme.FliqType
import com.fliq.app.ui.theme.LightColors

/** Contents of the settings sheet: the list, and the About pages that slide in over it. */
@Composable
fun SettingsPanel(
    settings: AppSettings,
    notificationsAllowed: Boolean,
    onAllowNotifications: () -> Unit,
    onClose: () -> Unit,
    startPage: InfoPage? = null
) {
    var openPage by remember { mutableStateOf(startPage) }
    var lastPage by remember { mutableStateOf(startPage ?: InfoPage.PRIVACY) }   // kept while sliding out
    val pushed by animateFloatAsState(
        if (openPage != null) 1f else 0f, spring(dampingRatio = 1f, stiffness = 350f), label = "page"
    )

    Box(Modifier.fillMaxSize().clipToBounds()) {
        // The list drifts left at a third of the speed, so the page reads as sitting on top
        Box(Modifier.graphicsLayer { translationX = -size.width * 0.3f * pushed; alpha = 1f - 0.6f * pushed }) {
            SettingsList(
                settings, notificationsAllowed, onAllowNotifications, onClose,
                onOpenPage = { lastPage = it; openPage = it }
            )
        }
        if (pushed > 0.001f) {
            Box(
                Modifier
                    .graphicsLayer { translationX = size.width * (1f - pushed) }
                    .background(Fliq.colors.sheet)
            ) { InfoScreen(lastPage, onBack = { openPage = null }) }
        }
    }
    // Back closes the page first, then the sheet
    BackHandler(enabled = openPage != null) { openPage = null }
}

@Composable
private fun SettingsList(
    settings: AppSettings,
    notificationsAllowed: Boolean,
    onAllowNotifications: () -> Unit,
    onClose: () -> Unit,
    onOpenPage: (InfoPage) -> Unit
) {
    // Turning a notification on also asks Android for permission if needed
    fun withPermission(update: (Boolean) -> Unit): (Boolean) -> Unit = { on ->
        update(on)
        if (on && !notificationsAllowed) onAllowNotifications()
    }

    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Settings", style = FliqType.title, modifier = Modifier.weight(1f))
            // Lines the cross up with the edge of the text
            GlyphButton(Glyph.CLOSE, "Close settings", onClose, Modifier.graphicsLayer { translationX = 12.dp.toPx() })
        }

        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            ThemeChoice("Dark mode", dark = true, selected = settings.darkMode, Modifier.weight(1f)) {
                settings.updateDarkMode(true)
            }
            ThemeChoice("Light mode", dark = false, selected = !settings.darkMode, Modifier.weight(1f)) {
                settings.updateDarkMode(false)
            }
        }

        SectionTitle("Notifications")
        if (!notificationsAllowed && (settings.dailySummary || settings.limitAlerts)) {
            RowFrame(
                title = "Notifications are blocked",
                description = "Allow them so FLIQ can send these.",
                titleColor = Fliq.colors.over
            ) { FliqButton("Allow", onAllowNotifications) }
            Hairline()
        }
        SwitchRow(
            title = "All notifications",
            description = "Never miss anything important",
            on = settings.allNotifications,
            onChange = withPermission(settings::updateAllNotifications)
        )
        Hairline()
        SwitchRow(
            title = "Daily summary",
            description = "Your Reel count at 10 PM every day",
            on = settings.dailySummary,
            onChange = withPermission(settings::updateDailySummary)
        )
        Hairline()
        SwitchRow(
            title = "Limit alerts",
            description = "Each time you open Instagram over your daily limit",
            on = settings.limitAlerts,
            onChange = withPermission(settings::updateLimitAlerts)
        )

        SectionTitle("About")
        InfoPage.entries.forEachIndexed { i, page ->
            if (i > 0) Hairline()
            RowFrame(
                title = page.title,
                description = null,
                modifier = Modifier.pressable { onOpenPage(page) }
            ) { GlyphIcon(Glyph.FORWARD, Fliq.colors.inkMuted, Modifier.offset(x = 7.dp)) }
        }

        Text(
            "App version $version",
            style = FliqType.note,
            color = Fliq.colors.inkMuted,
            modifier = Modifier.padding(top = 28.dp)
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = FliqType.lead, modifier = Modifier.padding(top = 36.dp, bottom = 4.dp))
}

/** The same spool under two different lights. */
@Composable
private fun ThemeChoice(
    label: String,
    dark: Boolean,
    selected: Boolean,
    modifier: Modifier,
    onSelect: () -> Unit
) {
    val c = Fliq.colors
    val room = if (dark) DarkColors.page else LightColors.page
    val frame = RoundedCornerShape(22.dp)
    val sample = remember { List(34) { it in setOf(9, 21, 22) } }

    Column(
        modifier.selectable(
            selected = selected,
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.RadioButton,
            onClick = onSelect
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .border(2.dp, if (selected) c.ink else c.sheet, RoundedCornerShape(26.dp))
                .padding(5.dp)
                .aspectRatio(1.18f)
                .clip(frame)
                .background(room)
                .border(1.dp, c.line, frame)
                .padding(16.dp)
                .drawBehind {
                    val winding = Winding(34, 44)
                    drawFilm(sample, 34f, winding, limit = 0)
                    drawHub(34f, winding, spin = 0f)
                }
        )
        Text(
            label,
            style = FliqType.row,
            color = if (selected) c.ink else c.inkMuted,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
