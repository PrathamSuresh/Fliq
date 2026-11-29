package com.fliq.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fliq.app.data.settings.AppSettings

/** Contents of the panel that slides in from the right. */
@Composable
fun SettingsPanel(
    settings: AppSettings,
    notificationsAllowed: Boolean,
    onAllowNotifications: () -> Unit,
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
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // Theme
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                SectionLabel("Theme")
                ThemeOption(
                    title = "Dark mode",
                    selected = settings.darkMode,
                    onSelect = { settings.updateDarkMode(true) }
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                ThemeOption(
                    title = "Light mode",
                    selected = !settings.darkMode,
                    onSelect = { settings.updateDarkMode(false) }
                )
            }
        }

        // Notifications (saved only; notifications aren't built yet)
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                SectionLabel("In app notifications")
                if (!notificationsAllowed && (settings.dailySummary || settings.limitAlerts)) {
                    BlockedRow(onAllow = onAllowNotifications)
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                }
                SwitchRow(
                    title = "All notifications",
                    description = "Never miss anything important",
                    checked = settings.allNotifications,
                    onCheckedChange = withPermission(settings::updateAllNotifications)
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                SwitchRow(
                    title = "Daily summary",
                    description = "Your Reel count at 10 PM every day",
                    checked = settings.dailySummary,
                    onCheckedChange = withPermission(settings::updateDailySummary)
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                SwitchRow(
                    title = "Limit alerts",
                    description = "Each time you open Instagram over your daily limit",
                    checked = settings.limitAlerts,
                    onCheckedChange = withPermission(settings::updateLimitAlerts)
                )
            }
        }

        // About
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                SectionLabel("About")
                InfoPage.entries.forEachIndexed { i, page ->
                    if (i > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp))
                    LinkRow(title = page.title, onClick = { onOpenPage(page) })
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "App version $version",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
    )
}

@Composable
private fun ThemeOption(title: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        RadioButton(selected = selected, onClick = null)
    }
}

@Composable
private fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LinkRow(title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Chevron(pointsRight = true, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Shown when notifications are switched on in FLIQ but blocked by Android. */
@Composable
private fun BlockedRow(onAllow: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Notifications are blocked",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.error
            )
            Text(
                text = "Allow them so FLIQ can send these.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Button(onClick = onAllow) { Text("Allow") }
    }
}
