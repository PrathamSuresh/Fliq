package com.fliq.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun DashboardScreen(
    state: DashboardState,
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    detectionEnabled: Boolean,
    counterEnabled: Boolean,
    onDetectionChange: (Boolean) -> Unit,
    onCounterChange: (Boolean) -> Unit,
    dailyLimit: Int,
    onLimitChange: (Int) -> Unit,
    onOpenMenu: () -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Header(onOpenMenu)
            TodayCard(state, dailyLimit)
            WeekCard(state)
            SetupCard(
                overlayAllowed = overlayAllowed,
                accessibilityOn = accessibilityOn,
                onAllowOverlay = onAllowOverlay,
                onOpenAccessibility = onOpenAccessibility,
                detectionEnabled = detectionEnabled,
                counterEnabled = counterEnabled,
                onDetectionChange = onDetectionChange,
                onCounterChange = onCounterChange,
                dailyLimit = dailyLimit,
                onLimitChange = onLimitChange
            )
        }
    }
}

@Composable
private fun Header(onOpenMenu: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MenuButton(onClick = onOpenMenu)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "FLIQ",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Understand your scrolling.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Three-line menu button that opens the settings panel. */
@Composable
private fun MenuButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "Open settings" }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .width(22.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(1.dp))
                        .background(MaterialTheme.colorScheme.onBackground)
                )
            }
        }
    }
}

@Composable
private fun TodayCard(state: DashboardState, dailyLimit: Int) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = "Today",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = state.todayReels.toString(),
                fontSize = 64.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = if (state.todayReels == 1) "Reel watched" else "Reels watched",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${state.todayAds} ads  |  ${state.todayReels - state.todayAds} regular",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Daily average this week: ${state.dailyAverage}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            if (dailyLimit > 0) {
                val left = dailyLimit - state.todayReels
                Text(
                    text = when {
                        left > 0 -> "$left left of your daily limit of $dailyLimit"
                        left == 0 -> "Daily limit of $dailyLimit reached"
                        else -> "${-left} over your daily limit of $dailyLimit"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (left > 0) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

@Composable
private fun WeekCard(state: DashboardState) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "Last 7 days", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${state.weekTotal} Reels",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (state.week.isEmpty() || state.weekTotal == 0) {
                Text(
                    text = "No Reels counted yet this week.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                WeekChart(state.week)
            }
        }
    }
}

/** Simple bar chart: one bar per day, today in full colour, the rest faded. */
@Composable
private fun WeekChart(week: List<DayStat>) {
    val maxReels = week.maxOf { it.reels }.coerceAtLeast(1)
    val chartHeight = 140.dp

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        week.forEach { day ->
            val barColor = if (day.isToday) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = day.reels.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (day.isToday) FontWeight.Bold else FontWeight.Normal
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight * (day.reels.toFloat() / maxReels).coerceAtLeast(0.02f))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(barColor)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (day.isToday) "Today"
                    else day.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SetupCard(
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit,
    detectionEnabled: Boolean,
    counterEnabled: Boolean,
    onDetectionChange: (Boolean) -> Unit,
    onCounterChange: (Boolean) -> Unit,
    dailyLimit: Int,
    onLimitChange: (Int) -> Unit
) {
    var showLimitDialog by remember { mutableStateOf(false) }
    if (showLimitDialog) {
        LimitDialog(
            current = dailyLimit,
            onSave = { onLimitChange(it); showLimitDialog = false },
            onDismiss = { showLimitDialog = false }
        )
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(text = "Setup", style = MaterialTheme.typography.titleMedium)

            SetupRow(
                title = "Reel detection",
                description = when {
                    !accessibilityOn -> "Accessibility permission so FLIQ can see when you watch Reels."
                    detectionEnabled -> "Counting the Reels you watch on Instagram."
                    else -> "Paused. Reels are not being counted."
                },
                permissionGiven = accessibilityOn,
                isOn = detectionEnabled,
                buttonLabel = "Turn on",
                onGrantPermission = onOpenAccessibility,
                onToggle = onDetectionChange
            )

            SetupRow(
                title = "Floating counter",
                description = when {
                    !overlayAllowed -> "Shows your Reel count on top of Instagram while it is open."
                    !counterEnabled -> "Hidden. Reels are still counted and shown here."
                    !detectionEnabled -> "Hidden while Reel detection is paused."
                    else -> "Shows your Reel count on top of Instagram while it is open."
                },
                permissionGiven = overlayAllowed,
                isOn = counterEnabled,
                buttonLabel = "Allow",
                onGrantPermission = onAllowOverlay,
                onToggle = onCounterChange
            )

            LimitRow(limit = dailyLimit, onClick = { showLimitDialog = true })
        }
    }
}

/**
 * One setup item. Before the phone permission is given it shows a button that opens
 * Settings; after that it shows a switch to turn the feature on and off inside FLIQ.
 */
@Composable
private fun SetupRow(
    title: String,
    description: String,
    permissionGiven: Boolean,
    isOn: Boolean,
    buttonLabel: String,
    onGrantPermission: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val dotColor = when {
        !permissionGiven -> MaterialTheme.colorScheme.error
        isOn -> Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        if (permissionGiven) {
            Switch(checked = isOn, onCheckedChange = onToggle)
        } else {
            Button(onClick = onGrantPermission) { Text(buttonLabel) }
        }
    }
}

/** Daily limit: shows the current limit and opens the dialog to change it. */
@Composable
private fun LimitRow(limit: Int, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Lines the text up with the rows above (dot + gap)
        Spacer(modifier = Modifier.width(22.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = "Daily limit", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(
                text = if (limit > 0) "$limit Reels a day. The counter turns red when you reach it."
                       else "No limit set.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        FilledTonalButton(onClick = onClick) { Text(if (limit > 0) "Change" else "Set") }
    }
}

@Composable
private fun LimitDialog(current: Int, onSave: (Int) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(if (current > 0) current.toString() else "") }
    val value = text.toIntOrNull()
    val valid = value != null && value in 1..9999

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily Reel limit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "When you reach this many Reels in a day, the floating counter turns red " +
                        "and FLIQ reminds you each time you open Instagram.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { new -> text = new.filter(Char::isDigit).take(4) },
                    label = { Text("Reels per day") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { value?.let(onSave) }, enabled = valid) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (current > 0) {
                    TextButton(onClick = { onSave(0) }) { Text("Remove limit") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
