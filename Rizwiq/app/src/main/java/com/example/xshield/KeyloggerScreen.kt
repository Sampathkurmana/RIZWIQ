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

@Composable
fun KeyloggerScreen() {
    val logs = XshieldRepository.keylogsList
    var query by remember { mutableStateOf("") }

    val shown = remember(logs.size, query) {
        if (query.isBlank()) logs.toList()
        else logs.filter { it.text.contains(query, true) || it.app.contains(query, true) }
    }

    Column(modifier = Modifier.fillMaxSize().background(BackgroundGrey)) {
        // Header
        Column(
            modifier = Modifier.fillMaxWidth().background(DarkSlate).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text("Keylogger", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("${logs.size} captured entries", color = AccentTeal, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { XshieldRepository.clearKeylogs() },
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                ) { Text("Clear", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search typed text…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f)) },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = AccentTeal, modifier = Modifier.size(18.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentTeal,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White, cursorColor = AccentTeal
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )
        }

        if (shown.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(32.dp)) {
                    Icon(Icons.Default.Keyboard, null, tint = LightText, modifier = Modifier.size(48.dp))
                    Text("No keystrokes captured yet", color = LightText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Requires the Accessibility service ON. Entries appear when the child sends / leaves a field.", color = LightText, fontSize = 11.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(shown, key = { it.id }) { entry -> KeylogRow(entry) }
            }
        }
    }
}

@Composable
private fun KeylogRow(entry: KeylogEntry) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(34.dp).background(AccentTeal.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Keyboard, null, tint = AccentTeal, modifier = Modifier.size(18.dp)) }
            Column(modifier = Modifier.weight(1f)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(entry.app.ifBlank { entry.packageName }, color = DarkText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(relativeTimeKeylog(entry.timestamp), color = LightText, fontSize = 10.sp)
                }
                Text(entry.text, color = DarkText, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

private fun relativeTimeKeylog(ts: Long): String {
    if (ts <= 0L) return "—"
    return try {
        android.text.format.DateUtils.getRelativeTimeSpanString(
            ts, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS
        ).toString()
    } catch (e: Exception) { "—" }
}
