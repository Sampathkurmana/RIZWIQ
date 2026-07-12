package com.example.xshield

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsScreen(initialViewIsBlockNumber: Boolean = false) {
    var activeTab by remember { mutableStateOf(if (initialViewIsBlockNumber) 2 else 0) }
    var searchQuery by remember { mutableStateOf("") }
    
    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // Bind to shared repository state
    val callsList = XshieldRepository.callsList
    val blockedList = XshieldRepository.blockedList
    val contactsList = XshieldRepository.contactsList

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            isRefreshing = true
            XshieldRepository.forceSync()
            coroutineScope.launch {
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
            // Live Call Banner if active
            val liveCallState = XshieldRepository.activeCallState.value
            val liveCallNumber = XshieldRepository.activeCallNumber.value
            val liveCallName = XshieldRepository.activeCallName.value
            if (liveCallState != "idle" && liveCallState.isNotBlank()) {
                LiveCallBanner(state = liveCallState, number = liveCallNumber, name = liveCallName)
            }

            // Tab bar header with active, modern layout
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DarkSlate),
                shape = RoundedCornerShape(0.dp)
            ) {
                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = DarkSlate,
                    contentColor = AccentTeal,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[activeTab]),
                            color = AccentTeal
                        )
                    }
                ) {
                    val tabHeaders = listOf(
                        Triple("History", Icons.Default.History, 0),
                        Triple("Contacts", Icons.Default.Contacts, 1),
                        Triple("Blocker", Icons.Default.Lock, 2),
                        Triple("Analytics", Icons.Default.BarChart, 3)
                    )
                    tabHeaders.forEach { (title, icon, index) ->
                        val isSelected = activeTab == index
                        Tab(
                            selected = isSelected,
                            onClick = { activeTab = index; searchQuery = "" },
                            text = { 
                                Text(
                                    text = title, 
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12.sp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.6f)
                                ) 
                            },
                            icon = { 
                                Icon(
                                    imageVector = icon, 
                                    contentDescription = title, 
                                    tint = if (isSelected) AccentTeal else Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(18.dp)
                                ) 
                            }
                        )
                    }
                }
            }

            // Content Panel based on selected tab
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .padding(16.dp)
            ) {
                when (activeTab) {
                    0 -> CallHistoryTab(
                        callsList = callsList,
                        blockedList = blockedList,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it }
                    )
                    1 -> ContactsDirectoryTab(
                        contactsList = contactsList,
                        blockedList = blockedList,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it }
                    )
                    2 -> CallBlockerTab(
                        blockedList = blockedList,
                        contactsList = contactsList,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it }
                    )
                    3 -> CallAnalyticsTab(
                        callsList = callsList
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TAB 0: CALL HISTORY VIEW
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CallHistoryTab(
    callsList: List<CallData>,
    blockedList: List<BlockedNumber>,
    searchQuery: String,
    onSearchChange: (String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("All") }
    val filters = listOf("All", "Incoming", "Outgoing", "Missed")
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val filteredCalls = remember(callsList, searchQuery, selectedFilter) {
        callsList.filter { call ->
            val matchQuery = call.name.contains(searchQuery, ignoreCase = true) ||
                             call.number.contains(searchQuery, ignoreCase = true)
            val matchFilter = when (selectedFilter) {
                "Incoming" -> call.type.equals("Incoming", ignoreCase = true)
                "Outgoing" -> call.type.equals("Outgoing", ignoreCase = true)
                "Missed" -> call.type.equals("Missed", ignoreCase = true) || call.type.equals("Rejected", ignoreCase = true)
                else -> true
            }
            matchQuery && matchFilter
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search & Filter header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search logs...", fontSize = 13.sp, color = LightText) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = LightText, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentTeal,
                    unfocusedBorderColor = BorderColor,
                    focusedContainerColor = WhiteSurface,
                    unfocusedContainerColor = WhiteSurface
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )
        }

        // Horizontal filter pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            filters.forEach { filter ->
                val isSelected = selectedFilter == filter
                val chipColor = if (isSelected) AccentTeal else WhiteSurface
                val textColor = if (isSelected) Color.White else DarkText
                val border = if (isSelected) BorderStroke(0.dp, Color.Transparent) else BorderStroke(1.dp, BorderColor)

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(chipColor)
                        .border(border.width, border.brush, RoundedCornerShape(16.dp))
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = filter,
                        color = textColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // List
        if (filteredCalls.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CallEnd, contentDescription = null, tint = LightText, modifier = Modifier.size(40.dp))
                    Text("No call history matches your filters.", color = LightText, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredCalls, key = { it.id }) { call ->
                    var isExpanded by remember { mutableStateOf(false) }
                    val isNumberBlocked = remember(blockedList, call.number) {
                        val norm = XshieldRepository.normalizeNumber(call.number)
                        blockedList.any { XshieldRepository.normalizeNumber(it.number) == norm }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderColor)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left circular badge indicating call type
                                val (bgBadge, tintBadge, iconBadge) = when (call.type) {
                                    "Incoming" -> Triple(Color(0xFFE8F5E9), Color(0xFF2E7D32), Icons.Default.CallReceived)
                                    "Outgoing" -> Triple(Color(0xFFE3F2FD), Color(0xFF1565C0), Icons.Default.CallMade)
                                    else -> Triple(Color(0xFFFFEBEE), Color(0xFFC62828), Icons.Default.CallMissed)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(bgBadge, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconBadge,
                                        contentDescription = call.type,
                                        tint = tintBadge,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                // Middle caller info
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = call.name.ifBlank { call.number },
                                        fontWeight = FontWeight.Bold,
                                        color = DarkText,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (call.name.isNotBlank()) {
                                        Text(
                                            text = call.number,
                                            color = LightText,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, tint = LightText, modifier = Modifier.size(10.dp))
                                        Text(call.date, color = LightText, fontSize = 10.sp)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = PrimaryBlue, modifier = Modifier.size(10.dp))
                                        Text(call.address, color = PrimaryBlue, fontSize = 10.sp)
                                    }
                                }

                                // Right status and quick controls
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val formatDuration = if (call.duration == "0") "Missed" else {
                                        val sec = call.duration.toIntOrNull() ?: 0
                                        String.format("%02d:%02d", sec / 60, sec % 60)
                                    }
                                    Text(
                                        text = formatDuration,
                                        fontWeight = FontWeight.Bold,
                                        color = if (call.duration == "0") RedAlert else DarkText,
                                        fontSize = 12.sp
                                    )

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        // Play Recording if available
                                        if (call.duration != "0") {
                                            IconButton(
                                                onClick = { isExpanded = !isExpanded },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Default.VolumeUp else Icons.Default.PlayArrow,
                                                    contentDescription = "Playback",
                                                    tint = PlayWaveColor,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                        // Copy number
                                        IconButton(
                                            onClick = {
                                                clipboardManager.setText(AnnotatedString(call.number))
                                                Toast.makeText(context, "Number copied!", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = LightText, modifier = Modifier.size(14.dp))
                                        }
                                        // Quick Block
                                        if (!isNumberBlocked) {
                                            IconButton(
                                                onClick = {
                                                    XshieldRepository.addBlockedNumber(call.number, "both")
                                                    Toast.makeText(context, "Number blocked!", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Default.Block, contentDescription = "Block", tint = RedAlert, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        // Delete Log
                                        IconButton(
                                            onClick = {
                                                XshieldRepository.deleteCall(call.id)
                                                Toast.makeText(context, "Log deleted.", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = LightText, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }

                            // Expanded Recording Player
                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                if (call.hostingerFileId != null) {
                                    val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                                    HostingerAudioPreview(
                                        fileId = call.hostingerFileId,
                                        token = token,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                } else {
                                    CallRecordingPlayer(durationSec = call.duration.toIntOrNull() ?: 0)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TAB 1: INTEGRATED CONTACTS DIRECTORY
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun ContactsDirectoryTab(
    contactsList: List<Pair<String, String>>,
    blockedList: List<BlockedNumber>,
    searchQuery: String,
    onSearchChange: (String) -> Unit
) {
    val context = LocalContext.current
    val filteredContacts = remember(contactsList, searchQuery) {
        contactsList.filter {
            it.first.contains(searchQuery, ignoreCase = true) ||
            it.second.contains(searchQuery, ignoreCase = true)
        }.sortedBy { it.first.lowercase() }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search & Count Info
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Search contacts...", fontSize = 13.sp, color = LightText) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(18.dp)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentTeal,
                    unfocusedBorderColor = BorderColor,
                    focusedContainerColor = WhiteSurface,
                    unfocusedContainerColor = WhiteSurface
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                border = BorderStroke(1.dp, BorderColor),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxHeight().padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${filteredContacts.size} items",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentTeal
                    )
                }
            }
        }

        // Contacts list
        if (filteredContacts.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ContactPage, contentDescription = null, tint = LightText, modifier = Modifier.size(40.dp))
                    Text("No contacts synced yet.", color = LightText, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredContacts) { contact ->
                    val name = contact.first
                    val number = contact.second
                    val isBlocked = remember(blockedList, number) {
                        val norm = XshieldRepository.normalizeNumber(number)
                        blockedList.any { XshieldRepository.normalizeNumber(it.number) == norm }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BorderColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Circular initials avatar
                            val initials = name.split(" ").mapNotNull { it.firstOrNull() }.take(2).joinToString("").uppercase()
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        Brush.linearGradient(listOf(AccentTeal, PrimaryBlue)), 
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials.ifBlank { "?" },
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Contact info
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name.ifBlank { "Unknown Contact" },
                                    fontWeight = FontWeight.Bold,
                                    color = DarkText,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = number,
                                    color = LightText,
                                    fontSize = 12.sp
                                )
                            }

                            // Block/Unblock action trigger
                            if (isBlocked) {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = LightRedBg),
                                    border = BorderStroke(0.5.dp, RedAlert.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        val blockedItem = blockedList.firstOrNull { 
                                            XshieldRepository.normalizeNumber(it.number) == XshieldRepository.normalizeNumber(number) 
                                        }
                                        if (blockedItem != null) {
                                            XshieldRepository.removeBlockedNumber(blockedItem)
                                            Toast.makeText(context, "Contact unblocked.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.Block, contentDescription = null, tint = RedAlert, modifier = Modifier.size(10.dp))
                                        Text("Blocked", color = RedAlert, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                Button(
                                    onClick = {
                                        XshieldRepository.addBlockedNumber(number, "both")
                                        Toast.makeText(context, "Blocked $name", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("BLOCK", fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TAB 2: CALL BLOCKER VIEW
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CallBlockerTab(
    blockedList: List<BlockedNumber>,
    contactsList: List<Pair<String, String>>,
    searchQuery: String,
    onSearchChange: (String) -> Unit
) {
    var inputNumber by remember { mutableStateOf("") }
    var selectedBlockType by remember { mutableStateOf("both") }
    var expandedDropdown by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val filteredBlocked = remember(blockedList, searchQuery) {
        blockedList.filter {
            it.number.contains(searchQuery)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Global Switches
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "GLOBAL BLOCK CONTROLS",
                        color = AccentTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Reject All Incoming Calls", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 13.sp)
                            Text("Automatically reject all incoming calls on the target phone", color = LightText, fontSize = 11.sp)
                        }
                        Switch(
                            checked = XshieldRepository.blockAllIncoming.value,
                            onCheckedChange = { XshieldRepository.toggleBlockAllIncoming(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentTeal,
                                uncheckedThumbColor = LightText,
                                uncheckedTrackColor = BorderColor
                            )
                        )
                    }

                    HorizontalDivider(color = BorderColor, thickness = 0.5.dp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Prevent All Outgoing Calls", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 13.sp)
                            Text("Block all outgoing dialing requests on the target phone", color = LightText, fontSize = 11.sp)
                        }
                        Switch(
                            checked = XshieldRepository.blockAllOutgoing.value,
                            onCheckedChange = { XshieldRepository.toggleBlockAllOutgoing(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentTeal,
                                uncheckedThumbColor = LightText,
                                uncheckedTrackColor = BorderColor
                            )
                        )
                    }
                }
            }
        }

        // Add block rule card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ADD CUSTOM BLOCK RULE",
                        color = AccentTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inputNumber,
                            onValueChange = { inputNumber = it },
                            placeholder = { Text("Example: +155566677", fontSize = 12.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentTeal,
                                unfocusedBorderColor = BorderColor
                            ),
                            shape = RoundedCornerShape(6.dp),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                        )

                        // Dropdown block type selector
                        Box(modifier = Modifier.width(110.dp)) {
                            OutlinedButton(
                                onClick = { expandedDropdown = true },
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                                border = BorderStroke(1.dp, BorderColor),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(selectedBlockType, fontSize = 12.sp, color = DarkText)
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = LightText, modifier = Modifier.size(14.dp))
                                }
                            }
                            DropdownMenu(
                                expanded = expandedDropdown,
                                onDismissRequest = { expandedDropdown = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("both", fontSize = 12.sp) },
                                    onClick = { selectedBlockType = "both"; expandedDropdown = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("incoming", fontSize = 12.sp) },
                                    onClick = { selectedBlockType = "incoming"; expandedDropdown = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("outgoing", fontSize = 12.sp) },
                                    onClick = { selectedBlockType = "outgoing"; expandedDropdown = false }
                                )
                            }
                        }

                        // Add button
                        Button(
                            onClick = {
                                if (inputNumber.isNotBlank()) {
                                    XshieldRepository.addBlockedNumber(inputNumber, selectedBlockType)
                                    Toast.makeText(context, "Block rule added.", Toast.LENGTH_SHORT).show()
                                    inputNumber = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.height(42.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Text("ADD", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Block List Header / Search
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ACTIVE BLOCK RULES (${blockedList.size})",
                    color = DarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Filter blocked rules...", fontSize = 13.sp, color = LightText) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(16.dp)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentTeal,
                        unfocusedBorderColor = BorderColor,
                        focusedContainerColor = WhiteSurface,
                        unfocusedContainerColor = WhiteSurface
                    ),
                    shape = RoundedCornerShape(8.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                )
            }
        }

        // Registry list
        if (filteredBlocked.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No block rules active.", color = LightText, fontSize = 13.sp)
                }
            }
        } else {
            items(filteredBlocked, key = { it.id }) { item ->
                var isVisible by remember { mutableStateOf(true) }
                AnimatedVisibility(
                    visible = isVisible,
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, BorderColor)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier.size(32.dp).background(LightRedBg, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, tint = RedAlert, modifier = Modifier.size(14.dp))
                                }
                                Column {
                                    Text(item.number, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 13.sp)
                                    Text("Blocks: ${item.type} | Added: ${item.date}", color = LightText, fontSize = 10.sp)
                                }
                            }

                            Button(
                                onClick = {
                                    isVisible = false
                                    XshieldRepository.removeBlockedNumber(item)
                                    Toast.makeText(context, "Rule removed.", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE8F5E9)),
                                border = BorderStroke(0.5.dp, Color(0xFF2E7D32).copy(alpha = 0.5f)),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text("ALLOW", fontSize = 10.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// TAB 3: ANALYTICS VIEW
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun CallAnalyticsTab(
    callsList: List<CallData>
) {
    val totalCalls = callsList.size
    val totalIncoming = callsList.count { it.type.equals("Incoming", ignoreCase = true) }
    val totalOutgoing = callsList.count { it.type.equals("Outgoing", ignoreCase = true) }
    val totalMissed = callsList.count { it.type.equals("Missed", ignoreCase = true) || it.type.equals("Rejected", ignoreCase = true) }
    
    val totalSec = callsList.sumOf { it.duration.toIntOrNull() ?: 0 }
    val totalMin = totalSec / 60
    val formattedDuration = String.format("%02dm %02ds", totalMin, totalSec % 60)
    
    val avgDuration = if (totalCalls > 0) {
        val avgSec = totalSec / totalCalls
        String.format("%02d:%02d", avgSec / 60, avgSec % 60)
    } else "00:00"

    // Group calls by number/name to find most active calling persons
    val topConversations = remember(callsList) {
        callsList.groupBy { it.number to it.name }
            .map { (key, list) ->
                val (num, name) = key
                val totalTime = list.sumOf { it.duration.toIntOrNull() ?: 0 }
                Triple(name.ifBlank { num }, list.size, totalTime)
            }
            .sortedByDescending { it.third } // sort by talk duration
            .take(5)
    }

    // Weekly distribution counts (Monday = 1, Sunday = 7)
    val weeklyCounts = remember(callsList) {
        val counts = IntArray(7)
        val sdf = SimpleDateFormat("u", Locale.getDefault()) // "1" = Mon, "7" = Sun
        callsList.forEach { call ->
            if (call.timestamp > 0L) {
                try {
                    val dayNum = sdf.format(Date(call.timestamp)).toInt()
                    if (dayNum in 1..7) counts[dayNum - 1]++
                } catch (e: Exception) {}
            }
        }
        counts.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Visual stat cards grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "CALL LOG METRICS",
                    color = DarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsStatCard(
                        title = "Total Calls",
                        value = totalCalls.toString(),
                        icon = Icons.Default.Call,
                        iconColor = AccentTeal,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        title = "Talk Time",
                        value = formattedDuration,
                        icon = Icons.Default.HourglassEmpty,
                        iconColor = PrimaryBlue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnalyticsStatCard(
                        title = "Average Duration",
                        value = avgDuration,
                        icon = Icons.Default.Timeline,
                        iconColor = PlayWaveColor,
                        modifier = Modifier.weight(1f)
                    )
                    AnalyticsStatCard(
                        title = "Missed Logs",
                        value = totalMissed.toString(),
                        icon = Icons.Default.PhoneMissed,
                        iconColor = RedAlert,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Call distribution visual stacked bar
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "CALL RATIO DISTRIBUTION",
                        color = AccentTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    // Draw segmented ratio bar
                    val incomingWeight = if (totalCalls > 0) totalIncoming.toFloat() / totalCalls else 0f
                    val outgoingWeight = if (totalCalls > 0) totalOutgoing.toFloat() / totalCalls else 0f
                    val missedWeight = if (totalCalls > 0) totalMissed.toFloat() / totalCalls else 0f

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(20.dp)
                            .clip(RoundedCornerShape(10.dp))
                    ) {
                        if (incomingWeight > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(incomingWeight.coerceAtLeast(0.01f))
                                    .background(Color(0xFF5CB85C))
                            )
                        }
                        if (outgoingWeight > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(outgoingWeight.coerceAtLeast(0.01f))
                                    .background(Color(0xFF337AB7))
                            )
                        }
                        if (missedWeight > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(missedWeight.coerceAtLeast(0.01f))
                                    .background(Color(0xFFD9534F))
                            )
                        }
                        if (totalCalls == 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(BorderColor)
                            )
                        }
                    }

                    // Legends row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RatioLegend(
                            name = "Incoming",
                            count = totalIncoming,
                            percent = if (totalCalls > 0) (incomingWeight * 100).toInt() else 0,
                            color = Color(0xFF5CB85C)
                        )
                        RatioLegend(
                            name = "Outgoing",
                            count = totalOutgoing,
                            percent = if (totalCalls > 0) (outgoingWeight * 100).toInt() else 0,
                            color = Color(0xFF337AB7)
                        )
                        RatioLegend(
                            name = "Missed",
                            count = totalMissed,
                            percent = if (totalCalls > 0) (missedWeight * 100).toInt() else 0,
                            color = Color(0xFFD9534F)
                        )
                    }
                }
            }
        }

        // Top 5 Conversationalists ranking progress bars
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "TOP TALKING CONTACTS (BY TALK TIME)",
                        color = AccentTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    if (topConversations.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(60.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No talk metrics recorded.", color = LightText, fontSize = 12.sp)
                        }
                    } else {
                        val maxTime = topConversations.first().third.coerceAtLeast(1)
                        topConversations.forEach { (name, callsCount, timeSec) ->
                            val progress = timeSec.toFloat() / maxTime.toFloat()
                            val progressAnim by animateFloatAsState(
                                targetValue = progress,
                                animationSpec = tween(1000)
                            )
                            val talkMin = timeSec / 60

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(name, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 12.sp)
                                    Text(
                                        "${talkMin}m (${callsCount} calls)", 
                                        color = LightText, 
                                        fontSize = 11.sp, 
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { progressAnim },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = AccentTeal,
                                    trackColor = BorderColor
                                )
                            }
                        }
                    }
                }
            }
        }

        // Weekly Volume trend bar chart
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, BorderColor)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = "WEEKLY CALL VOLUME TREND",
                        color = AccentTeal,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )

                    val maxCount = weeklyCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
                    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

                    // Simple Bar Chart inside Compose Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .padding(top = 10.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        weeklyCounts.forEachIndexed { idx, count ->
                            val progress = count.toFloat() / maxCount.toFloat()
                            val progressAnim by animateFloatAsState(
                                targetValue = progress,
                                animationSpec = tween(1000)
                            )
                            val day = days[idx]

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (count > 0) {
                                    Text(
                                        text = count.toString(),
                                        color = AccentTeal,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(bottom = 2.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(16.dp)
                                        .fillMaxHeight(progressAnim.coerceIn(0f, 1f))
                                        .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(AccentTeal, PrimaryBlue)
                                            )
                                        )
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = day,
                                    color = LightText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// COMPACT STATS SUB-COMPONENTS
// ─────────────────────────────────────────────────────────────────────────────
@Composable
fun AnalyticsStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    iconColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        border = BorderStroke(1.dp, BorderColor),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = LightText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(value, color = DarkText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier.size(32.dp).background(iconColor.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun RatioLegend(
    name: String,
    count: Int,
    percent: Int,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Text("$name: $count ($percent%)", color = DarkText, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun CallRecordingPlayer(
    durationSec: Int,
    modifier: Modifier = Modifier
) {
    var isPlaying by remember { mutableStateOf(false) }
    var currentPositionMs by remember { mutableStateOf(0) }
    val durationMs = durationSec * 1000

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            val startTime = System.currentTimeMillis() - currentPositionMs
            while (isPlaying && currentPositionMs < durationMs) {
                currentPositionMs = (System.currentTimeMillis() - startTime).toInt().coerceAtMost(durationMs)
                delay(100)
            }
            if (currentPositionMs >= durationMs) {
                isPlaying = false
                currentPositionMs = 0
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = BackgroundGrey),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconButton(
                onClick = { isPlaying = !isPlaying },
                modifier = Modifier.size(48.dp).background(AccentTeal, CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "Playing Call Recording" else "Call Recording Available",
                    color = DarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                if (durationMs > 0) {
                    val progress = currentPositionMs.toFloat() / durationMs.toFloat()
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        color = AccentTeal,
                        trackColor = BorderColor
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val currSec = currentPositionMs / 1000
                        val totSec = durationMs / 1000
                        Text(
                            text = String.format(Locale.getDefault(), "%02d:%02d", currSec / 60, currSec % 60),
                            color = LightText,
                            fontSize = 10.sp
                        )
                        Text(
                            text = String.format(Locale.getDefault(), "%02d:%02d", totSec / 60, totSec % 60),
                            color = LightText,
                            fontSize = 10.sp
                        )
                    }
                } else {
                    Text("No duration recorded", color = LightText, fontSize = 11.sp)
                }
            }
        }
    }
}

