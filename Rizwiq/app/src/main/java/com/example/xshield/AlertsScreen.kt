package com.example.xshield

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*

@Composable
fun AlertsScreen() {
    val alerts = XshieldRepository.alertsList

    // Mark everything read when the screen is opened (clears the menu badge).
    LaunchedEffect(Unit) { XshieldRepository.markAllAlertsRead() }

    Column(modifier = Modifier.fillMaxSize().background(BackgroundGrey)) {
        // Header + actions
        Row(
            modifier = Modifier.fillMaxWidth().background(DarkSlate).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Alerts", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${alerts.size} events", color = AccentTeal, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { XshieldRepository.markAllAlertsRead() },
                    border = BorderStroke(1.dp, AccentTeal.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentTeal),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) { Text("Mark read", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { XshieldRepository.clearAlerts() },
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                ) { Text("Clear", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (alerts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(Icons.Default.NotificationsNone, contentDescription = null, tint = LightText, modifier = Modifier.size(48.dp))
                    Text("No alerts yet", color = LightText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "New apps, SIM changes, low battery and offline events will appear here.",
                        color = LightText, fontSize = 11.sp
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(alerts, key = { it.id }) { alert -> AlertRow(alert) }
            }
        }
    }
}

@Composable
private fun AlertRow(alert: DeviceAlert) {
    val color = when (alert.severity) {
        "critical" -> RedAlert
        "warning" -> Color(0xFFF0AD4E)
        else -> AccentTeal
    }
    val icon: ImageVector = when (alert.severity) {
        "critical" -> Icons.Default.Error
        "warning" -> Icons.Default.Warning
        else -> Icons.Default.Info
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (!alert.read) color.copy(alpha = 0.4f) else BorderColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp)) }
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(alert.title, color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    if (!alert.read) Box(modifier = Modifier.size(7.dp).background(color, CircleShape))
                }
                Text(alert.detail, color = LightText, fontSize = 11.sp)
                Text(relativeTime(alert.timestamp), color = color, fontSize = 10.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun relativeTime(ts: Long): String {
    if (ts <= 0L) return "—"
    return try {
        android.text.format.DateUtils.getRelativeTimeSpanString(
            ts, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
        ).toString()
    } catch (e: Exception) { "—" }
}
