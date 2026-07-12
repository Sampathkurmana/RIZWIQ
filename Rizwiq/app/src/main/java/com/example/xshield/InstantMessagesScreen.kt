package com.example.xshield

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// Data class representing messaging application metadata
data class MessageAppCategory(
    val name: String,
    val packageIds: Set<String>,
    val icon: ImageVector,
    val tint: Color
)

fun isChildName(name: String): Boolean {
    val lower = name.trim().lowercase()
    return lower == "me" || lower == "you" || lower == "me (child)" || lower == "child" || lower.startsWith("me (child)")
}

fun getConversationKey(msg: InstantMessage): String {
    val title = msg.title.trim()
    val sender = msg.sender.trim()
    return when {
        title.isNotEmpty() && !isChildName(title) -> title
        sender.isNotEmpty() && !isChildName(sender) -> sender
        else -> "Discussion"
    }
}

fun isMessageFromChild(msg: InstantMessage): Boolean {
    val senderLower = msg.sender.lowercase().trim()
    val textLower = msg.text.lowercase().trim()
    return senderLower == "me" || 
           senderLower == "you" || 
           senderLower == "me (child)" || 
           senderLower == "child" ||
           senderLower.startsWith("me (child)") ||
           textLower.startsWith("you:") || 
           textLower.startsWith("me:")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstantMessagesScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allMessages = XshieldRepository.instantMessagesList
    var isRefreshing by remember { mutableStateOf(false) }

    // Screen navigation state: 0 = Categories, 1 = Conversations, 2 = Message Timeline
    var activeView by remember { mutableStateOf(0) }
    var selectedApp by remember { mutableStateOf<MessageAppCategory?>(null) }
    var selectedContact by remember { mutableStateOf<String?>(null) }
    
    // Filtering and Analytics state
    var selectedTab by remember { mutableStateOf(0) } // 0 = Messages, 1 = Analytics
    var searchQuery by remember { mutableStateOf("") }
    var dateFilterQuery by remember { mutableStateOf("") } // Format: YYYY-MM-DD
    var showFilterDialog by remember { mutableStateOf(false) }

    // List of Categories prioritized and updated as requested
    val appCategories = remember {
        listOf(
            MessageAppCategory("WhatsApp", setOf("com.whatsapp", "com.whatsapp.w4b"), Icons.Default.Forum, Color(0xFF25D366)),
            MessageAppCategory("Gmail & Mails", setOf("com.google.android.gm", "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail"), Icons.Default.Email, Color(0xFFD9534F)),
            MessageAppCategory("Instagram", setOf("com.instagram.android"), Icons.Default.CameraAlt, Color(0xFFE1306C)),
            MessageAppCategory("Snapchat", setOf("com.snapchat.android"), Icons.Default.Portrait, Color(0xFFFFCC00)),
            MessageAppCategory("LinkedIn", setOf("com.linkedin.android"), Icons.Default.Group, Color(0xFF0077B5)),
            MessageAppCategory("Telegram", setOf("org.telegram.messenger", "org.telegram.plus", "org.telegram.messenger.web"), Icons.Default.Send, Color(0xFF229ED9)),
            MessageAppCategory("Facebook Messenger", setOf("com.facebook.orca", "com.facebook.mlite"), Icons.Default.ChatBubble, Color(0xFF0099FF)),
            MessageAppCategory("Signal", setOf("org.thoughtcrime.securesms"), Icons.Default.Lock, Color(0xFF2C6BED)),
            MessageAppCategory("Browser Notification", setOf("com.android.chrome", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.microsoft.emmx"), Icons.Default.Language, Color(0xFF00A8B5)),
            MessageAppCategory("SMS & Messages", setOf("com.android.phone", "com.samsung.android.messaging", "com.google.android.apps.messaging"), Icons.Default.Message, Color(0xFF607D8B)),
            MessageAppCategory("Discord", setOf("com.discord"), Icons.Default.Group, Color(0xFF5865F2)),
            MessageAppCategory("Other Notification Logs", emptySet(), Icons.Default.MailOutline, Color(0xFF78909C))
        )
    }

    // Helper: matches message to a category
    fun getMessageCategory(msg: InstantMessage): MessageAppCategory {
        val pkg = msg.packageName.lowercase()
        val appName = msg.appName.lowercase()
        return appCategories.firstOrNull { cat ->
            cat.packageIds.any { id -> pkg.contains(id) }
        } ?: if (pkg.contains("mail") || pkg.contains("email") || appName.contains("mail") || appName.contains("email")) {
            appCategories.find { it.name == "Gmail & Mails" } ?: appCategories.last()
        } else if (pkg.contains("browser") || pkg.contains("chrome") || pkg.contains("firefox") || pkg.contains("opera") || pkg.contains("sbrowser")) {
            appCategories.find { it.name == "Browser Notifications" } ?: appCategories.last()
        } else {
            appCategories.last()
        }
    }

    // Helper: relative time format
    fun formatRelativeTime(ts: Long): String {
        if (ts <= 0L) return "Never"
        val diff = System.currentTimeMillis() - ts
        return when {
            diff < 60_000L -> "just now"
            diff < 3_600_000L -> "${diff / 60_000L}m ago"
            diff < 86_400_000L -> "${diff / 3_600_000L}h ago"
            else -> SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(ts))
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            XshieldRepository.forceSync()
            scope.launch {
                delay(2000)
                isRefreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BackgroundGrey)
        ) {
            // Header Path / Navigation Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSlate)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeView > 0) {
                    IconButton(
                        onClick = {
                            activeView -= 1
                            if (activeView == 0) selectedApp = null
                            if (activeView == 1) selectedContact = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Spacer(Modifier.width(8.dp))
                }

                Column(modifier = Modifier.weight(1f)) {
                    val title = when (activeView) {
                        0 -> "Instant Messages"
                        1 -> selectedApp?.name ?: "Conversations"
                        else -> selectedContact ?: "Timeline"
                    }
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    val subtitle = when (activeView) {
                        0 -> "Messaging activity statistics and alerts"
                        1 -> "Select contact to view thread timeline"
                        else -> "Synchronized conversation viewport"
                    }
                    Text(subtitle, color = LightText, fontSize = 11.sp)
                }

                if (activeView == 2) {
                    IconButton(onClick = {
                        // Simulate export flow
                        android.widget.Toast.makeText(context, "Exporting chat thread to PDF...", android.widget.Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.Share, contentDescription = "Export Chat", tint = AccentTeal)
                    }
                }
            }

            // Tabs / Filters when at root view
            if (activeView == 0) {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = DarkSlate,
                    contentColor = AccentTeal,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = AccentTeal
                        )
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Applications", fontWeight = FontWeight.Bold, color = if (selectedTab == 0) AccentTeal else Color.White) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Analytics", fontWeight = FontWeight.Bold, color = if (selectedTab == 1) AccentTeal else Color.White) }
                    )
                }
            }

            // Main View Area
            when (activeView) {
                0 -> {
                    if (selectedTab == 0) {
                        // Category list
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(appCategories) { category ->
                                // Filter messages belonging to this app
                                val appMsgs = allMessages.filter { msg ->
                                    val mappedCat = getMessageCategory(msg)
                                    mappedCat.name == category.name
                                }
                                val totalCaptured = appMsgs.size
                                val lastActivity = appMsgs.maxOfOrNull { it.timestamp } ?: 0L
                                
                                // Mock unread count based on updates since last opened timestamp
                                val lastOpened = XshieldRepository.lastOpenedInstantMsgTime.value
                                val unreadCount = appMsgs.count { it.timestamp > lastOpened }

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedApp = category
                                            activeView = 1
                                        },
                                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, BorderColor)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .background(category.tint.copy(alpha = 0.12f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(category.icon, contentDescription = category.name, tint = category.tint, modifier = Modifier.size(24.dp))
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(category.name, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 15.sp)
                                            Text(
                                                text = if (totalCaptured > 0) "Last event: ${formatRelativeTime(lastActivity)}" else "No events captured",
                                                color = LightText,
                                                fontSize = 12.sp
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            if (unreadCount > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .background(RedAlert, CircleShape)
                                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(unreadCount.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Text(
                                                "$totalCaptured msgs",
                                                color = AccentTeal,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LightText)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Analytics UI Tab
                        AnalyticsDashboard(allMessages, appCategories)
                    }
                }

                1 -> {
                    // Conversations / Contacts List inside the selected app category
                    val appMsgs = allMessages.filter { msg ->
                        getMessageCategory(msg).name == (selectedApp?.name ?: "")
                    }
                    
                    // Group messages by conversation key (contact name)
                    val groupedContacts = appMsgs.groupBy { getConversationKey(it) }
                        .mapValues { entry ->
                            val contactMsgs = entry.value
                            val lastMsg = contactMsgs.maxByOrNull { it.timestamp }
                            val totalCount = contactMsgs.size
                            lastMsg to totalCount
                        }.entries.sortedByDescending { it.value.first?.timestamp ?: 0L }

                    if (groupedContacts.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.HourglassEmpty, contentDescription = null, tint = LightText, modifier = Modifier.size(48.dp))
                                Text("No conversations found in this application", color = LightText, fontSize = 14.sp)
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(groupedContacts) { entry ->
                                val contactName = entry.key
                                val lastMsg = entry.value.first
                                val totalMsgs = entry.value.second

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedContact = contactName
                                            activeView = 2
                                        },
                                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, BorderColor)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .background((selectedApp?.tint ?: AccentTeal).copy(alpha = 0.12f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = contactName.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                                fontWeight = FontWeight.Bold,
                                                color = selectedApp?.tint ?: AccentTeal,
                                                fontSize = 16.sp
                                            )
                                        }

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(contactName, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                                Text(
                                                    text = formatRelativeTime(lastMsg?.timestamp ?: 0L),
                                                    color = LightText,
                                                    fontSize = 10.sp
                                                )
                                            }
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = lastMsg?.text ?: "",
                                                color = LightText,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .background((selectedApp?.tint ?: AccentTeal).copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "$totalMsgs msg${if (totalMsgs > 1) "s" else ""}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = selectedApp?.tint ?: AccentTeal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Conversation Timeline Screen
                    val threadMessages = allMessages.filter { msg ->
                        getMessageCategory(msg).name == (selectedApp?.name ?: "") &&
                        getConversationKey(msg) == (selectedContact ?: "")
                    }.filter { msg ->
                        // Apply instant message query filter
                        val matchesSearch = if (searchQuery.isBlank()) true else {
                            msg.text.contains(searchQuery, ignoreCase = true)
                        }
                        val matchesDate = if (dateFilterQuery.isBlank()) true else {
                            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            val msgDate = sdf.format(Date(msg.timestamp))
                            msgDate == dateFilterQuery
                        }
                        matchesSearch && matchesDate
                    }.sortedBy { it.timestamp }

                    Column(modifier = Modifier.fillMaxSize()) {
                        // Search & Date Filter Header for Timeline
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(WhiteSurface)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search messages...", fontSize = 12.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp), tint = LightText) },
                                shape = RoundedCornerShape(8.dp),
                                singleLine = true,
                                modifier = Modifier.weight(1f).height(44.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentTeal,
                                    unfocusedBorderColor = BorderColor
                                )
                            )

                            IconButton(
                                onClick = { showFilterDialog = true },
                                modifier = Modifier
                                    .size(44.dp)
                                    .border(1.dp, BorderColor, RoundedCornerShape(8.dp))
                                    .background(if (dateFilterQuery.isNotBlank()) AccentTeal.copy(alpha = 0.15f) else Color.Transparent)
                            ) {
                                Icon(Icons.Default.FilterList, contentDescription = "Date Filter", tint = if (dateFilterQuery.isNotBlank()) AccentTeal else DarkText)
                            }
                        }

                        if (threadMessages.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().weight(1f), contentAlignment = Alignment.Center) {
                                Text("No messages matching your filters in this thread", color = LightText)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .weight(1f)
                                    .padding(horizontal = 16.dp),
                                contentPadding = PaddingValues(vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(threadMessages) { msg ->
                                    val isChildSender = isMessageFromChild(msg)
                                    
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = if (isChildSender) Alignment.End else Alignment.Start
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = if (isChildSender) "Me (Child)" else msg.sender.ifBlank { msg.title },
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = DarkText
                                            )
                                            Text(
                                                text = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(msg.timestamp)),
                                                color = LightText,
                                                fontSize = 9.sp
                                            )
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(
                                                topStart = 8.dp,
                                                topEnd = 8.dp,
                                                bottomStart = if (isChildSender) 8.dp else 0.dp,
                                                bottomEnd = if (isChildSender) 0.dp else 8.dp
                                            ),
                                            color = if (isChildSender) Color(0xFFE0F7FA) else WhiteSurface,
                                            border = BorderStroke(1.dp, BorderColor),
                                            modifier = Modifier.widthIn(max = 280.dp)
                                        ) {
                                            SelectionContainer {
                                                Text(
                                                    text = msg.text,
                                                    fontSize = 13.sp,
                                                    color = DarkText,
                                                    modifier = Modifier.padding(10.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Date Filter Dialog
    if (showFilterDialog) {
        var tempDate by remember { mutableStateOf(dateFilterQuery) }
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            title = { Text("Filter by Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter date in format YYYY-MM-DD:", fontSize = 12.sp, color = LightText)
                    OutlinedTextField(
                        value = tempDate,
                        onValueChange = { tempDate = it },
                        placeholder = { Text("e.g. 2026-06-13") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    dateFilterQuery = tempDate
                    showFilterDialog = false
                }) {
                    Text("Apply Filter")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    dateFilterQuery = ""
                    tempDate = ""
                    showFilterDialog = false
                }) {
                    Text("Clear Filter")
                }
            }
        )
    }
}

// Composable displaying the Analytics dashboard representation
@Composable
private fun AnalyticsDashboard(messages: List<InstantMessage>, categories: List<MessageAppCategory>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Distribution Analytics Widget
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = WhiteSurface),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Most Active Applications", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                
                categories.forEach { cat ->
                    val count = messages.count { msg ->
                        msg.packageName in cat.packageIds || (cat.packageIds.isEmpty() && categories.none { msg.packageName in it.packageIds })
                    }
                    if (count > 0) {
                        val percentage = if (messages.isNotEmpty()) count.toFloat() / messages.size.toFloat() else 0f
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(modifier = Modifier.size(8.dp).background(cat.tint, CircleShape))
                                    Text(cat.name, fontSize = 12.sp, color = DarkText)
                                }
                                Text("$count messages (${(percentage * 100).toInt()}%)", fontSize = 11.sp, color = LightText)
                            }
                            LinearProgressIndicator(
                                progress = { percentage },
                                color = cat.tint,
                                trackColor = BorderColor,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }

        // Active Contacts Analytics Widget
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = WhiteSurface),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Top Active Contacts", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))

                val contactsGroup = messages.groupBy { it.sender.ifBlank { it.title } }
                    .mapValues { it.value.size }
                    .entries.sortedByDescending { it.value }.take(5)

                if (contactsGroup.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(100.dp), contentAlignment = Alignment.Center) {
                        Text("No messaging activity observed", color = LightText, fontSize = 12.sp)
                    }
                } else {
                    contactsGroup.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .background(AccentTeal.copy(alpha = 0.12f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = entry.key.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentTeal
                                    )
                                }
                                Text(entry.key, fontSize = 13.sp, color = DarkText, fontWeight = FontWeight.Medium)
                            }
                            Text("${entry.value} messages", fontSize = 12.sp, color = LightText, fontWeight = FontWeight.Bold)
                        }
                        HorizontalDivider(color = BorderColor)
                    }
                }
            }
        }

        // Activity Hourly Volume
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = WhiteSurface),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Messaging Daily Pattern", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                
                // Group by hour
                val hourBuckets = IntArray(24) { 0 }
                messages.forEach { msg ->
                    val cal = Calendar.getInstance().apply { timeInMillis = msg.timestamp }
                    val hour = cal.get(Calendar.HOUR_OF_DAY)
                    if (hour in 0..23) hourBuckets[hour]++
                }

                val maxCount = hourBuckets.maxOrNull() ?: 1
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    val intervals = listOf("12 AM", "6 AM", "12 PM", "6 PM")
                    hourBuckets.forEachIndexed { h, count ->
                        val barHeightRatio = count.toFloat() / maxCount.toFloat()
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight(barHeightRatio.coerceAtLeast(0.05f))
                                    .width(6.dp)
                                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                    .background(if (count > 0) PlayWaveColor else BorderColor)
                            )
                        }
                    }
                }
                
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("12 AM", fontSize = 9.sp, color = LightText)
                    Text("6 AM", fontSize = 9.sp, color = LightText)
                    Text("12 PM", fontSize = 9.sp, color = LightText)
                    Text("6 PM", fontSize = 9.sp, color = LightText)
                    Text("11 PM", fontSize = 9.sp, color = LightText)
                }
            }
        }
    }
}
