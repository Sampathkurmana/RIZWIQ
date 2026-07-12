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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*

private data class PermRow(val key: String, val label: String, val unlocks: String)

// What each child permission/service unlocks — so you instantly know why a feature is empty.
private val PERMISSION_ROWS = listOf(
    PermRow("accessibility", "Accessibility Service", "Remote control taps/scroll, browser history, silent screenshots, web blocking"),
    PermRow("overlay", "Display over other apps", "Screen-share consent dialog, lock-screen overlay"),
    PermRow("notificationAccess", "Notification Access", "Instant messaging capture (WhatsApp, Instagram, …)"),
    PermRow("deviceAdmin", "Device Admin", "Remote lock"),
    PermRow("batteryUnrestricted", "Battery: Unrestricted", "Keeps monitoring alive in the background"),
    PermRow("location", "Location", "Live location & history"),
    PermRow("sms", "SMS", "SMS monitoring"),
    PermRow("callLog", "Call Log", "Call history"),
    PermRow("contacts", "Contacts", "Contact names"),
    PermRow("camera", "Camera", "Remote / live camera"),
    PermRow("microphone", "Microphone", "Voice & call recording"),
    PermRow("phoneState", "Phone State", "SIM info, call detection"),
    PermRow("storage", "Storage / All Files", "File explorer & photos"),
)

@Composable
fun DeviceHealthScreen() {
    val perms = XshieldRepository.childPermissions
    val updatedAt = XshieldRepository.childPermissionsUpdatedAt.value
    val online = XshieldRepository.deviceOnlineStatus.value

    val granted = PERMISSION_ROWS.count { perms[it.key] == true }
    val hasData = perms.isNotEmpty()

    Column(modifier = Modifier.fillMaxSize().background(BackgroundGrey)) {
        // Header summary
        Column(
            modifier = Modifier.fillMaxWidth().background(DarkSlate).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("Device Health", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (hasData) {
                Text(
                    "$granted of ${PERMISSION_ROWS.size} permissions granted on the child device",
                    color = if (granted == PERMISSION_ROWS.size) Color(0xFF4CAF50) else Color(0xFFF0AD4E),
                    fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                )
                val ago = remember(updatedAt) {
                    if (updatedAt > 0) android.text.format.DateUtils.getRelativeTimeSpanString(
                        updatedAt, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
                    ).toString() else "—"
                }
                Text("Child is $online · reported $ago", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp)
            } else {
                Text("Waiting for the child device to report…", color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }
        }

        if (!hasData) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "No permission data yet. Make sure the child app is installed and online.",
                    color = LightText, fontSize = 13.sp, modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PERMISSION_ROWS) { row -> PermissionRowCard(row, perms[row.key] == true) }
            }
        }
    }
}

@Composable
private fun PermissionRowCard(row: PermRow, granted: Boolean) {
    val color = if (granted) Color(0xFF4CAF50) else RedAlert
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (granted) BorderColor else RedAlert.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(34.dp).background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (granted) Icons.Default.CheckCircle else Icons.Default.Cancel,
                    contentDescription = null, tint = color, modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(row.label, color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(row.unlocks, color = LightText, fontSize = 11.sp)
            }
            Text(if (granted) "ON" else "OFF", color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}
