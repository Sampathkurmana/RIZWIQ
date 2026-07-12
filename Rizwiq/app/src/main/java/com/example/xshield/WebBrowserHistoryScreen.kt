package com.example.xshield

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("All"), SITES("Sites"), SEARCHES("Searches"), TODAY("Today")
}

/** Returns true when the record is a search-results entry (e.g. "Google Search: '…'"). */
private fun BrowserHistoryRecord.isSearch(): Boolean = title.contains("Search:")

/** Bare domain extracted from the URL, for compact display & grouping by site. */
private fun BrowserHistoryRecord.domain(): String = try {
    val host = Uri.parse(url).host ?: url
    host.removePrefix("www.")
} catch (e: Exception) {
    url
}

/** "Today" / "Yesterday" / "12 Jun 2026" bucket label for a timestamp. */
private fun dayLabel(timestamp: Long): String {
    if (timestamp <= 0L) return "Unknown date"
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameYear = now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    val dayDiff = run {
        val a = now.clone() as Calendar
        val b = then.clone() as Calendar
        listOf(a, b).forEach {
            it.set(Calendar.HOUR_OF_DAY, 0); it.set(Calendar.MINUTE, 0)
            it.set(Calendar.SECOND, 0); it.set(Calendar.MILLISECOND, 0)
        }
        ((a.timeInMillis - b.timeInMillis) / 86_400_000L)
    }
    return when (dayDiff) {
        0L -> "Today"
        1L -> "Yesterday"
        else -> SimpleDateFormat(if (sameYear) "EEE, dd MMM" else "dd MMM yyyy", Locale.getDefault())
            .format(Date(timestamp))
    }
}

private fun isToday(timestamp: Long): Boolean = dayLabel(timestamp) == "Today"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WebBrowserHistoryScreen() {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val clipboard = LocalClipboardManager.current

    val rawHistory = XshieldRepository.browserHistoryList
    val webBlocked = XshieldRepository.webBlockedList
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }
    var showTopSites by remember { mutableStateOf(false) }

    // Most-visited domains (excludes search-result entries), for the Top Sites panel.
    val topSites = remember(rawHistory.size) {
        rawHistory.filter { !it.isSearch() }
            .groupingBy { it.domain() }
            .eachCount()
            .entries.sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }
    }

    // ── Aggregate stats (cheap, recomputed only when the list size changes) ──
    val stats = remember(rawHistory.size) {
        val total = rawHistory.size
        val searches = rawHistory.count { it.isSearch() }
        val uniqueSites = rawHistory.filter { !it.isSearch() }.map { it.domain() }.distinct().size
        val today = rawHistory.count { isToday(it.timestamp) }
        listOf(
            StatSpec("Visits", total.toString(), Icons.Default.Public, AccentTeal),
            StatSpec("Sites", uniqueSites.toString(), Icons.Default.Language, PrimaryBlue),
            StatSpec("Searches", searches.toString(), Icons.Default.Search, Color(0xFF1A73E8)),
            StatSpec("Today", today.toString(), Icons.Default.Today, PlayWaveColor)
        )
    }

    // ── Filter + search pipeline ──
    val filteredHistory = remember(searchQuery, activeFilter, rawHistory.size) {
        rawHistory.filter { rec ->
            val matchesQuery = searchQuery.isBlank() ||
                rec.url.contains(searchQuery, ignoreCase = true) ||
                rec.title.contains(searchQuery, ignoreCase = true)
            val matchesFilter = when (activeFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.SITES -> !rec.isSearch()
                HistoryFilter.SEARCHES -> rec.isSearch()
                HistoryFilter.TODAY -> isToday(rec.timestamp)
            }
            matchesQuery && matchesFilter
        }
    }

    // ── Group into day buckets, preserving the newest-first ordering ──
    val grouped = remember(filteredHistory) {
        filteredHistory.groupBy { dayLabel(it.timestamp) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundGrey)
    ) {
        // ───────────── Header card ─────────────
        Card(
            shape = RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Web & Search History", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                        Text("Everything the child browsed & searched", fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f))
                    }
                    if (rawHistory.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.background(Color.White.copy(alpha = 0.1f), CircleShape)
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear all", tint = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Stat pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    stats.forEach { spec ->
                        StatPill(spec, modifier = Modifier.weight(1f))
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Search field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search site, link or query…", color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.6f)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Color.White.copy(alpha = 0.6f))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentTeal,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                        focusedContainerColor = Color.White.copy(alpha = 0.06f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = AccentTeal
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                )
            }
        }

        // ───────────── Filter chips ─────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryFilter.values().forEach { filter ->
                val count = when (filter) {
                    HistoryFilter.ALL -> rawHistory.size
                    HistoryFilter.SITES -> rawHistory.count { !it.isSearch() }
                    HistoryFilter.SEARCHES -> rawHistory.count { it.isSearch() }
                    HistoryFilter.TODAY -> rawHistory.count { isToday(it.timestamp) }
                }
                FilterChipPill(
                    label = filter.label,
                    count = count,
                    selected = activeFilter == filter,
                    onClick = { activeFilter = filter }
                )
            }
        }

        // ───────────── History list ─────────────
        if (filteredHistory.isEmpty()) {
            EmptyState(searchQuery = searchQuery, filter = activeFilter, modifier = Modifier.weight(1f))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp, top = 4.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (topSites.isNotEmpty()) {
                    item(key = "top_sites") {
                        TopSitesPanel(
                            topSites = topSites,
                            expanded = showTopSites,
                            onToggle = { showTopSites = !showTopSites },
                            isBlocked = { domain -> XshieldRepository.isDomainBlocked(domain) },
                            onToggleBlock = { domain ->
                                if (XshieldRepository.isDomainBlocked(domain)) XshieldRepository.removeBlockedDomain(domain)
                                else XshieldRepository.addBlockedDomain(domain)
                            },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
                grouped.forEach { (day, records) ->
                    stickyHeader(key = "header_$day") {
                        DaySectionHeader(day = day, count = records.size)
                    }
                    items(records, key = { it.id }) { record ->
                        val isBlocked = remember(record.url, webBlocked.size) {
                            XshieldRepository.isDomainBlocked(record.url)
                        }
                        HistoryRow(
                            record = record,
                            isBlocked = isBlocked,
                            onOpen = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(record.url)))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Can't open this link", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCopy = {
                                clipboard.setText(AnnotatedString(record.url))
                                Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                            },
                            onToggleBlock = {
                                val domain = XshieldRepository.normalizeDomain(record.url)
                                if (isBlocked) {
                                    XshieldRepository.removeBlockedDomain(domain)
                                    Toast.makeText(context, "Unblocked $domain", Toast.LENGTH_SHORT).show()
                                } else {
                                    XshieldRepository.addBlockedDomain(domain)
                                    Toast.makeText(context, "Blocked $domain on child device", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onDelete = { XshieldRepository.deleteBrowserHistoryRecord(record.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    // ───────────── Clear-all confirm dialog ─────────────
    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = RedAlert) },
            title = { Text("Clear all history?") },
            text = { Text("This permanently removes all ${rawHistory.size} browsing records for this device from the cloud. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    XshieldRepository.clearBrowserHistory()
                    showClearDialog = false
                }) { Text("Clear all", color = RedAlert, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel", color = LightText) }
            },
            containerColor = WhiteSurface
        )
    }
}

private data class StatSpec(val label: String, val value: String, val icon: ImageVector, val color: Color)

@Composable
private fun StatPill(spec: StatSpec, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(spec.icon, contentDescription = null, tint = spec.color, modifier = Modifier.size(16.dp))
        Text(spec.value, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text(spec.label, color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp)
    }
}

@Composable
private fun FilterChipPill(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) AccentTeal else WhiteSurface
    val fg = if (selected) Color.White else DarkText
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .then(if (selected) Modifier else Modifier.border(1.dp, BorderColor, RoundedCornerShape(20.dp)))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(if (selected) Color.White.copy(alpha = 0.25f) else BackgroundGrey)
                .padding(horizontal = 6.dp, vertical = 1.dp)
        ) {
            Text("$count", color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DaySectionHeader(day: String, count: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(BackgroundGrey)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                "$day  •  $count",
                color = LightText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun HistoryRow(
    record: BrowserHistoryRecord,
    isBlocked: Boolean,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onToggleBlock: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSearch = record.isSearch()
    var menuOpen by remember { mutableStateOf(false) }
    val timeStr = remember(record.timestamp) {
        if (record.timestamp > 0) SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(record.timestamp))
        else record.date
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clickable { onOpen() }.padding(12.dp)
        ) {
            // Leading avatar — first letter of domain, tinted by type
            val accent = if (isSearch) Color(0xFF1A73E8) else AccentTeal
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.12f))
            ) {
                if (isSearch) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                } else {
                    Text(
                        record.domain().firstOrNull()?.uppercase() ?: "?",
                        color = accent, fontWeight = FontWeight.Bold, fontSize = 18.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title.ifBlank { record.domain() },
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, color = DarkText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = record.url,
                    fontSize = 12.sp, color = if (isSearch) accent else LightText,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = LightText, modifier = Modifier.size(11.dp))
                    Text(timeStr, fontSize = 11.sp, color = LightText)
                    if (isBlocked) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(LightRedBg)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = RedAlert, modifier = Modifier.size(9.dp))
                            Text("Blocked", fontSize = 9.sp, color = RedAlert, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Overflow menu
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Actions", tint = LightText)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Open link") },
                        leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                        onClick = { menuOpen = false; onOpen() }
                    )
                    DropdownMenuItem(
                        text = { Text("Copy link") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onCopy() }
                    )
                    DropdownMenuItem(
                        text = { Text(if (isBlocked) "Unblock site" else "Block site") },
                        leadingIcon = {
                            Icon(
                                if (isBlocked) Icons.Default.CheckCircle else Icons.Default.Block,
                                contentDescription = null,
                                tint = if (isBlocked) PlayWaveColor else RedAlert
                            )
                        },
                        onClick = { menuOpen = false; onToggleBlock() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = RedAlert) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RedAlert) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@Composable
private fun TopSitesPanel(
    topSites: List<Pair<String, Int>>,
    expanded: Boolean,
    onToggle: () -> Unit,
    isBlocked: (String) -> Boolean,
    onToggleBlock: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val maxVisits = (topSites.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { onToggle() }.padding(14.dp)
            ) {
                Icon(Icons.Default.Leaderboard, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Top Sites", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = DarkText, modifier = Modifier.weight(1f))
                Text("${topSites.size}", fontSize = 12.sp, color = LightText, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null, tint = LightText
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp, bottom = 12.dp)) {
                    topSites.forEach { (domain, count) ->
                        val blocked = isBlocked(domain)
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(domain, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (blocked) RedAlert else DarkText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Text("$count visits", fontSize = 10.sp, color = LightText)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { count.toFloat() / maxVisits.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = if (blocked) RedAlert else AccentTeal,
                                    trackColor = BorderColor
                                )
                            }
                            IconButton(onClick = { onToggleBlock(domain) }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    if (blocked) Icons.Default.CheckCircle else Icons.Default.Block,
                                    contentDescription = if (blocked) "Unblock" else "Block",
                                    tint = if (blocked) PlayWaveColor else RedAlert,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(searchQuery: String, filter: HistoryFilter, modifier: Modifier = Modifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.fillMaxWidth()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Icon(
                imageVector = if (searchQuery.isNotEmpty()) Icons.Default.SearchOff else Icons.Default.TravelExplore,
                contentDescription = null,
                tint = LightText.copy(alpha = 0.5f),
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = when {
                    searchQuery.isNotEmpty() -> "No matching results"
                    filter != HistoryFilter.ALL -> "Nothing under \"${filter.label}\""
                    else -> "No browsing history yet"
                },
                fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (searchQuery.isNotEmpty() || filter != HistoryFilter.ALL)
                    "Try a different keyword or filter."
                else
                    "Enable XShield's Accessibility Service on the child phone to start capturing visited sites and searches.",
                color = LightText, fontSize = 13.sp, textAlign = TextAlign.Center
            )
        }
    }
}
