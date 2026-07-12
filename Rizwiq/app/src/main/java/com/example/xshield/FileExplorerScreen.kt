package com.example.xshield

import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asImageBitmap
import android.media.MediaPlayer
import android.widget.VideoView
import android.widget.MediaController
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

// ─────────────────────────────────────────────────────────────────────────────
// Helpers
// ─────────────────────────────────────────────────────────────────────────────

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1 -> String.format(Locale.getDefault(), "%.2f GB", gb)
        mb >= 1 -> String.format(Locale.getDefault(), "%.1f MB", mb)
        kb >= 1 -> String.format(Locale.getDefault(), "%.0f KB", kb)
        else -> "$bytes B"
    }
}

private fun formatDate(ts: Long): String {
    if (ts <= 0L) return "—"
    val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
    return sdf.format(Date(ts))
}

@Composable
private fun fileTypeIcon(type: String): Pair<ImageVector, Color> = when (type) {
    "Image" -> Icons.Default.Image to Color(0xFF1976D2)
    "Video" -> Icons.Default.VideoFile to Color(0xFF7B1FA2)
    "Audio" -> Icons.Default.AudioFile to Color(0xFFF57C00)
    "PDF" -> Icons.Default.PictureAsPdf to Color(0xFFC62828)
    "Document" -> Icons.Default.Description to Color(0xFF1565C0)
    "Spreadsheet" -> Icons.Default.TableChart to Color(0xFF2E7D32)
    "Presentation" -> Icons.Default.Slideshow to Color(0xFFE65100)
    "Archive" -> Icons.Default.FolderZip to Color(0xFF5D4037)
    "APK" -> Icons.Default.Android to Color(0xFF388E3C)
    "Text" -> Icons.Default.TextSnippet to Color(0xFF546E7A)
    "Code" -> Icons.Default.Code to Color(0xFF00838F)
    else -> Icons.Default.InsertDriveFile to Color(0xFF616161)
}

private val ALL_TYPES = listOf(
    "All", "Image", "Video", "Audio", "PDF", "Document",
    "Spreadsheet", "Archive", "APK", "Text", "Code", "File"
)

// ─────────────────────────────────────────────────────────────────────────────
// Main Screen (Aligned with original flat list & screenshot UI details)
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileExplorerScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // State definitions
    val allFiles = XshieldRepository.filesList
    val explorerError by remember { XshieldRepository.explorerError }
    var searchQuery by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf("All") }
    var selectedFile by remember { mutableStateOf<RemoteFile?>(null) }
    var showDownloadDialog by remember { mutableStateOf(false) }

    val downloadStatus by XshieldRepository.fileDownloadStatus
    val downloadUrl by XshieldRepository.fileDownloadUrl
    val downloadName by XshieldRepository.fileDownloadName
    val downloadError by XshieldRepository.fileDownloadError
    val downloadBase64 by XshieldRepository.fileDownloadBase64
    val downloadMime by XshieldRepository.fileDownloadMime
    val downloadTotalChunks by XshieldRepository.fileDownloadTotalChunks
    val downloadUploadedChunks by XshieldRepository.fileDownloadUploadedChunks

    // Folder navigation state (null = root)
    var currentPath by remember { mutableStateOf<String?>(null) }

    // Flagged security scan list (dangerous or sensitive files)
    val flaggedFiles = remember(allFiles.size) {
        allFiles.filter { file ->
            val nameLower = file.name.lowercase()
            file.type == "APK" || 
            file.name.startsWith(".") ||
            nameLower.contains("pass") || 
            nameLower.contains("key") || 
            nameLower.contains("secret") || 
            nameLower.contains("wallet") || 
            nameLower.contains("private")
        }
    }
    var showFlaggedOnly by remember { mutableStateOf(false) }

    val pathSegments: List<String> = remember(currentPath) {
        currentPath?.split("/") ?: emptyList()
    }

    // Subfolders in currentPath
    val subFolders = remember(allFiles.size, currentPath) {
        val prefix = if (currentPath != null) "$currentPath/" else ""
        allFiles
            .filter { f ->
                val rel = f.relPath
                if (prefix.isEmpty()) {
                    rel.contains("/")
                } else {
                    rel.startsWith(prefix) && rel.length > prefix.length
                }
            }
            .mapNotNull { f ->
                val rel = f.relPath
                val suffix = if (prefix.isEmpty()) rel else rel.removePrefix(prefix)
                val nextSegment = suffix.split("/").firstOrNull { it.isNotBlank() } ?: return@mapNotNull null
                if (suffix.contains("/")) nextSegment else null
            }
            .distinct()
            .sorted()
    }

    // Files directly in currentPath
    val filesInCurrentDir = remember(allFiles.size, currentPath) {
        val prefix = if (currentPath != null) "$currentPath/" else ""
        allFiles.filter { f ->
            val rel = f.relPath
            if (prefix.isEmpty()) {
                !rel.contains("/")
            } else {
                rel.startsWith(prefix) && !rel.removePrefix(prefix).contains("/")
            }
        }
    }

    // Filtered lists (flat view is active when selectedType is not "All" or search is active)
    val isFlatViewActive = selectedType != "All" || searchQuery.isNotBlank() || showFlaggedOnly

    val displayFiles = remember(allFiles.size, searchQuery, selectedType, currentPath, showFlaggedOnly) {
        var list = allFiles.toList()

        if (showFlaggedOnly) {
            list = flaggedFiles
        } else {
            // Apply folder restriction if selectedType is All
            if (selectedType == "All" && searchQuery.isBlank() && currentPath != null) {
                list = filesInCurrentDir
            } else if (currentPath != null) {
                list = list.filter { it.relPath.startsWith("$currentPath/") || it.dir.contains(currentPath!!) }
            }

            // Apply type filter
            if (selectedType != "All") {
                list = list.filter { it.type == selectedType }
            }

            // Apply search query
            if (searchQuery.isNotBlank()) {
                list = list.filter {
                    it.name.contains(searchQuery, ignoreCase = true) ||
                    it.relPath.contains(searchQuery, ignoreCase = true)
                }
            }
        }
        list.sortedByDescending { it.date }
    }

    // Helper navigations
    fun navigateInto(folderName: String) {
        currentPath = if (currentPath == null) folderName else "$currentPath/$folderName"
        searchQuery = ""
        showFlaggedOnly = false
    }

    fun navigateUp() {
        val segments = currentPath?.split("/") ?: return
        currentPath = if (segments.size <= 1) null else segments.dropLast(1).joinToString("/")
        showFlaggedOnly = false
    }

    // DownloadManager Integration States
    val currentDownloadUrl by XshieldRepository.currentDownloadUrl.collectAsState(initial = "")
    var selectedFileForDownload by remember { mutableStateOf<String?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var activeDownloadId by remember { mutableStateOf<Long?>(null) }
    var downloadProgress by remember { mutableStateOf(0f) }

    // Trigger local download when URL is received from Hostinger via child agent
    LaunchedEffect(currentDownloadUrl) {
        if (currentDownloadUrl.isNotBlank() && isDownloading) {
            try {
                XshieldRepository.fetchHostingerTokenForSelectedDevice {
                    val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                    val finalUrl = if (token.isNotEmpty()) {
                        if (currentDownloadUrl.contains("?")) "$currentDownloadUrl&token=$token" else "$currentDownloadUrl?token=$token"
                    } else {
                        currentDownloadUrl
                    }
                    val request = DownloadManager.Request(Uri.parse(finalUrl))
                    request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    
                    val fileName = selectedFileForDownload?.split("/")?.lastOrNull()?.takeIf { it.isNotBlank() } ?: "downloaded_file"
                    
                    val ext = fileName.substringAfterLast('.', "").lowercase()
                    val isImage = ext in listOf("jpg", "jpeg", "png", "gif", "webp")
                    val isVideo = ext in listOf("mp4", "mkv", "avi", "mov", "3gp", "webm")

                    val folderName = when {
                        isImage -> Environment.DIRECTORY_PICTURES
                        isVideo -> Environment.DIRECTORY_MOVIES
                        else -> Environment.DIRECTORY_DOWNLOADS
                    }
                    
                    request.setDestinationInExternalPublicDir(folderName, "XShield/$fileName")
                    
                    if (token.isNotEmpty()) {
                        request.addRequestHeader("Authorization", "Bearer $token")
                        request.addRequestHeader("X-Authorization", "Bearer $token")
                    }
                    
                    val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val id = downloadManager.enqueue(request)
                    activeDownloadId = id
                    
                    Toast.makeText(context, "Download started...", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                isDownloading = false
            }
            XshieldRepository.currentDownloadUrl.value = "" // Reset
        }
    }

    // If the child reports an upload error, stop the waiting spinner and tell the user why.
    LaunchedEffect(downloadError) {
        if (downloadError.isNotBlank() && isDownloading) {
            isDownloading = false
            Toast.makeText(context, "Download failed: $downloadError", Toast.LENGTH_LONG).show()
            XshieldRepository.fileDownloadError.value = ""
        }
    }

    // Poll DownloadManager for progress updates
    LaunchedEffect(activeDownloadId) {
        activeDownloadId?.let { id ->
            val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            var isFinished = false
            while (!isFinished) {
                val query = DownloadManager.Query().setFilterById(id)
                val cursor = downloadManager.query(query)
                if (cursor != null && cursor.moveToFirst()) {
                    val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                    val status = cursor.getInt(statusIdx)
                    
                    val bytesDownloadedIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                    val bytesTotalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                    
                    if (bytesDownloadedIdx >= 0 && bytesTotalIdx >= 0) {
                        val downloaded = cursor.getInt(bytesDownloadedIdx)
                        val total = cursor.getInt(bytesTotalIdx)
                        if (total > 0) {
                            downloadProgress = downloaded.toFloat() / total.toFloat()
                        }
                    }
                    
                    if (status == DownloadManager.STATUS_SUCCESSFUL || status == DownloadManager.STATUS_FAILED) {
                        isFinished = true
                        activeDownloadId = null
                        isDownloading = false
                        downloadProgress = 0f
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            Toast.makeText(context, "Download completed!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Download failed.", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    isFinished = true
                    activeDownloadId = null
                    isDownloading = false
                    downloadProgress = 0f
                }
                cursor?.close()
                if (!isFinished) delay(500)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundGrey)
    ) {
        // ── Header (File Explorer breadcrumbs, filters & compact action controls) ─────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkSlate)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Breadcrumbs path row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (currentPath != null) {
                    IconButton(
                        onClick = { navigateUp() },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }
                Icon(Icons.Default.Storage, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(16.dp))
                Text(
                    "Storage",
                    color = if (currentPath == null) Color.White else Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    fontWeight = if (currentPath == null) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clickable { currentPath = null; selectedType = "All"; showFlaggedOnly = false }
                )
                if (pathSegments.isNotEmpty()) {
                    pathSegments.forEachIndexed { idx, seg ->
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
                        val isLast = idx == pathSegments.lastIndex
                        Text(
                            seg,
                            color = if (isLast) Color.White else Color.White.copy(alpha = 0.55f),
                            fontSize = 12.sp,
                            fontWeight = if (isLast) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable {
                                currentPath = pathSegments.take(idx + 1).joinToString("/")
                                selectedType = "All"
                                showFlaggedOnly = false
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))
                val displayCount = if (isFlatViewActive) displayFiles.size else (filesInCurrentDir.size + subFolders.size)
                Text(
                    text = "$displayCount items",
                    color = AccentTeal,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { 
                    searchQuery = it 
                    if (it.isNotBlank()) showFlaggedOnly = false
                },
                placeholder = { Text("Search files…", fontSize = 13.sp, color = Color.White.copy(alpha = 0.4f)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentTeal, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentTeal,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = AccentTeal
                ),
                shape = RoundedCornerShape(8.dp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            )

            // Horizontal Filters scrollable row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(ALL_TYPES) { type ->
                    val isSelected = selectedType == type && !showFlaggedOnly
                    val chipColor = if (isSelected) AccentTeal else Color.White.copy(alpha = 0.12f)
                    val textColor = if (isSelected) Color(0xFF0D1B2A) else Color.White.copy(alpha = 0.8f)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(chipColor)
                            .clickable { 
                                selectedType = type 
                                showFlaggedOnly = false
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(type, color = textColor, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                    }
                }

                // Add Flagged scanner chip
                item {
                    val isSelected = showFlaggedOnly
                    val chipColor = if (isSelected) RedAlert else Color.White.copy(alpha = 0.12f)
                    val textColor = if (isSelected) Color.White else Color.White.copy(alpha = 0.8f)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(chipColor)
                            .clickable { 
                                showFlaggedOnly = !showFlaggedOnly 
                                if (showFlaggedOnly) selectedType = "All"
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = textColor, modifier = Modifier.size(12.dp))
                            Text("Flagged (${flaggedFiles.size})", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Compact Action pill buttons matching screenshot requirements but styled cleanly in a single line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        XshieldRepository.filesList.clear()
                        XshieldRepository.forceSync()
                        Toast.makeText(context, "Requesting fresh files...", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentTeal),
                    border = BorderStroke(1.dp, AccentTeal.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Fetch", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        XshieldRepository.clearRemoteFilesRegistry()
                        Toast.makeText(context, "Database registry cleared.", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF0AD4E)),
                    border = BorderStroke(1.dp, Color(0xFFF0AD4E).copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear DB", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        XshieldRepository.clearAllFilesRegistry()
                        Toast.makeText(context, "Cleared Firebase registry & local cache.", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RedAlert),
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1.3f).height(36.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear Cache", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // ── Main Content Area ────────────────────────────────────────────────
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Display permission error warning banner if any
            if (!explorerError.isNullOrBlank()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = RedAlert)
                            Text(
                                text = explorerError!!,
                                color = RedAlert,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // At root view with no category filter active, show the Analytics card
            if (currentPath == null && selectedType == "All" && !showFlaggedOnly && searchQuery.isBlank()) {
                // Analytics cards row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        FileStatCard("Total Files", allFiles.size.toString(), Icons.Default.FileCopy, AccentTeal, Modifier.weight(1f))
                        FileStatCard(
                            "Total Size",
                            formatFileSize(allFiles.sumOf { it.size }),
                            Icons.Default.Storage,
                            PrimaryBlue,
                            Modifier.weight(1f)
                        )
                    }
                }

                // Flagged Scanner Alert Widget
                if (flaggedFiles.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = RedAlert)
                                    Column {
                                        Text("Security Scanner Alert", color = RedAlert, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("${flaggedFiles.size} flagged/dangerous files found on child device.", color = Color.DarkGray, fontSize = 11.sp)
                                    }
                                }
                                Button(
                                    onClick = { showFlaggedOnly = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                                    shape = RoundedCornerShape(4.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("View", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // File types count card list
                item {
                    Text("File Types", color = DarkText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                item {
                    val categories = listOf("Image", "File", "Video", "Audio", "Code", "APK", "PDF", "Text", "Archive")
                    Card(
                          modifier = Modifier.fillMaxWidth(),
                          colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                          shape = RoundedCornerShape(12.dp),
                          border = BorderStroke(1.dp, BorderColor)
                      ) {
                          Column(
                              modifier = Modifier.padding(16.dp),
                              verticalArrangement = Arrangement.spacedBy(10.dp)
                          ) {
                              categories.forEach { type ->
                                  val count = allFiles.count { it.type == type }
                                  if (count > 0 || type == "Image" || type == "File") {
                                      val (icon, color) = fileTypeIcon(type)
                                      Row(
                                          modifier = Modifier
                                              .fillMaxWidth()
                                              .clickable { 
                                                  selectedType = type 
                                                  showFlaggedOnly = false
                                              }
                                              .padding(vertical = 4.dp),
                                          horizontalArrangement = Arrangement.SpaceBetween,
                                          verticalAlignment = Alignment.CenterVertically
                                      ) {
                                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                              Box(
                                                  modifier = Modifier.size(32.dp).background(color.copy(alpha = 0.12f), CircleShape),
                                                  contentAlignment = Alignment.Center
                                              ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp)) }
                                              Text(type, color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                          }
                                          Text("$count files", color = LightText, fontSize = 12.sp)
                                      }
                                      HorizontalDivider(color = BorderColor.copy(alpha = 0.5f))
                                  }
                              }
                          }
                      }
                  }
              }

              // Headers for folder tree
              if (!isFlatViewActive) {
                  item {
                      Text(if (currentPath == null) "Folders" else "Sub-folders", color = DarkText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                  }

                  // Subfolders list
                  items(subFolders) { folderName ->
                      val prefix = if (currentPath != null) "$currentPath/$folderName/" else "$folderName/"
                      val folderCount = allFiles.count { it.relPath.startsWith(prefix) }
                      val folderSize = allFiles.filter { it.relPath.startsWith(prefix) }.sumOf { it.size }
                      FolderRow(folderName, folderCount, folderSize) { navigateInto(folderName) }
                  }

                  // Direct files in current dir
                  if (filesInCurrentDir.isNotEmpty()) {
                      item {
                          Text(
                              if (currentPath == null) "Files at Root" else "Files",
                              color = DarkText, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                              modifier = Modifier.padding(top = 4.dp)
                          )
                      }
                      items(filesInCurrentDir, key = { it.docId }) { file ->
                          FileRow(file) {
                              selectedFile = file
                              showDownloadDialog = true
                          }
                      }
                  }

                  if (subFolders.isEmpty() && filesInCurrentDir.isEmpty()) {
                      item {
                          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                  Icon(Icons.Default.FolderOff, contentDescription = null, tint = LightText, modifier = Modifier.size(40.dp))
                                  Text("Empty folder", color = LightText, fontSize = 14.sp)
                              }
                          }
                      }
                  }
              } else {
                  // Flat view active: display files matching search/category filters globally
                  item {
                      val titleText = when {
                          showFlaggedOnly -> "Flagged Suspicious Files"
                          selectedType != "All" -> "All $selectedType Files"
                          else -> "Filtered Files"
                      }
                      Text(titleText, color = DarkText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                  }

                  if (displayFiles.isEmpty()) {
                      item {
                          Box(modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                              Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                  Icon(Icons.Default.SearchOff, contentDescription = null, tint = LightText, modifier = Modifier.size(40.dp))
                                  Text("No matching files found", color = LightText, fontSize = 14.sp)
                              }
                          }
                      }
                  } else {
                      items(displayFiles, key = { it.docId }) { file ->
                          FileRow(file) {
                              selectedFile = file
                              showDownloadDialog = true
                          }
                      }
                  }
              }
          }
      }

    // ── Dialog: Preview / Download original ──────────────────────────────────
    if (showDownloadDialog && selectedFile != null) {
        val file = selectedFile!!
        FileDetailDialog(
            file = file,
            downloadStatus = downloadStatus,
            downloadUrl = downloadUrl,
            downloadName = downloadName,
            downloadError = downloadError,
            downloadBase64 = downloadBase64,
            downloadMime = downloadMime,
            downloadTotalChunks = downloadTotalChunks,
            downloadUploadedChunks = downloadUploadedChunks,
            onDownload = {
                selectedFileForDownload = file.path
                isDownloading = true
                XshieldRepository.requestDownload(file.path)
            },
            onSaveFile = { base64: String, mime: String, name: String ->
                // Legacy chunk handler (not used, but kept for signature)
            },
            onAssembleAndSave = {
                // Legacy chunk handler (not used, but kept for signature)
            },
            onOpenUrl = { url ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            },
            onDismiss = {
                showDownloadDialog = false
                selectedFile = null
                XshieldRepository.fileDownloadStatus.value = ""
                XshieldRepository.fileDownloadUrl.value = ""
                XshieldRepository.fileDownloadError.value = ""
                XshieldRepository.fileDownloadBase64.value = ""
                XshieldRepository.fileDownloadMime.value = ""
            },
            onEnqueueHostinger = { hostingerId, token ->
                selectedFileForDownload = file.path
                isDownloading = true
                enqueueHostingerDownloadWithDownloadManager(
                    context = context,
                    fileId = hostingerId,
                    fileName = file.name,
                    token = token,
                    onEnqueued = { id ->
                        activeDownloadId = id
                    }
                )
            }
        )
    }

    // ── Download Progress Dialog (DownloadManager) ───────────────────────────
    if (isDownloading) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = WhiteSurface,
            shape = RoundedCornerShape(16.dp),
            title = { Text("Download Status", color = DarkText, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (activeDownloadId == null) {
                        CircularProgressIndicator(color = AccentTeal)
                        Text("Child device uploading file to server...", color = DarkText, fontSize = 13.sp)
                    } else {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = AccentTeal,
                            trackColor = BorderColor
                        )
                        Text("Downloading to your phone... ${(downloadProgress * 100).toInt()}%", color = DarkText, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {}
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Subcomponents
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun FolderRow(name: String, count: Int, sizeBytes: Long = 0L, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(40.dp).background(Color(0xFFF0AD4E).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFFF0AD4E), modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(name, color = DarkText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        buildString {
                            append("$count items")
                            if (sizeBytes > 0) append(" · ${formatFileSize(sizeBytes)}")
                        },
                        color = LightText, fontSize = 11.sp
                    )
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = "Open", tint = LightText, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FileRow(file: RemoteFile, onTap: () -> Unit) {
    val (icon, color) = fileTypeIcon(file.type)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onTap),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = file.type, tint = color, modifier = Modifier.size(22.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    color = DarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = file.relPath.ifBlank { file.dir },
                    color = LightText,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(formatFileSize(file.size), color = AccentTeal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("•", color = LightText, fontSize = 10.sp)
                    Text(formatDate(file.date), color = LightText, fontSize = 10.sp)
                }
            }

            Icon(Icons.Default.Download, contentDescription = "Download", tint = AccentTeal, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun FileStatCard(title: String, value: String, icon: ImageVector, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(color.copy(alpha = 0.12f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(
                    text = title,
                    color = LightText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = value,
                    color = DarkText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FileDetailDialog(
    file: RemoteFile,
    downloadStatus: String,
    downloadUrl: String,
    downloadName: String,
    downloadError: String,
    downloadBase64: String,
    downloadMime: String,
    downloadTotalChunks: Int,
    downloadUploadedChunks: Int,
    onDownload: () -> Unit,
    onSaveFile: (base64: String, mime: String, name: String) -> Unit,
    onAssembleAndSave: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
    onEnqueueHostinger: (hostingerId: Int, token: String) -> Unit
) {
    val (icon, color) = fileTypeIcon(file.type)
    val activePath = XshieldRepository.fileDownloadPath.value
    val hostingerId = if (activePath == file.path && XshieldRepository.fileDownloadHostingerId.value != null) {
        XshieldRepository.fileDownloadHostingerId.value
    } else {
        file.hostingerFileId
    }
    var hostingerDownloadProgress by remember { mutableStateOf(-1f) }
    var showMaximizedPreview by remember { mutableStateOf(false) }
    val token = XshieldRepository.getHostingerTokenForSelectedDevice()
    val context = LocalContext.current

    LaunchedEffect(downloadStatus, hostingerId) {
        if (downloadStatus == "ready" && activePath == file.path) {
            if (hostingerId != null) {
                onEnqueueHostinger(hostingerId, token)
                XshieldRepository.fileDownloadStatus.value = ""
            } else {
                onAssembleAndSave()
                XshieldRepository.fileDownloadStatus.value = ""
            }
        }
    }

    if (showMaximizedPreview && hostingerId != null) {
        MaximizedPreviewDialog(
            file = file,
            hostingerId = hostingerId,
            token = token,
            onDismiss = { showMaximizedPreview = false },
            onEnqueueHostinger = onEnqueueHostinger
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WhiteSurface,
        shape = RoundedCornerShape(16.dp),
        title = null,
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Preview Widget container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BackgroundGrey)
                ) {
                    if (hostingerId != null) {
                        when (file.type) {
                            "Image" -> {
                                HostingerImagePreview(fileId = hostingerId, token = token, modifier = Modifier.fillMaxSize())
                            }
                            "Video" -> {
                                HostingerVideoPreview(fileId = hostingerId, token = token, modifier = Modifier.fillMaxSize())
                            }
                            "Audio" -> {
                                Box(modifier = Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.Center) {
                                    HostingerAudioPreview(fileId = hostingerId, token = token, modifier = Modifier.fillMaxWidth())
                                }
                            }
                            else -> {
                                Column(
                                    modifier = Modifier.fillMaxSize().background(color.copy(alpha = 0.08f)).padding(16.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier.size(56.dp).background(color.copy(alpha = 0.15f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(32.dp)) }
                                    Spacer(Modifier.height(8.dp))
                                    Text(file.name, color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${file.type} File Ready", color = LightText, fontSize = 11.sp)
                                }
                            }
                        }

                        IconButton(
                            onClick = { showMaximizedPreview = true },
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape).size(36.dp)
                        ) {
                            Icon(Icons.Default.Fullscreen, contentDescription = "Maximize Preview", tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                    } else {
                        // Offline placeholder
                        Column(
                            modifier = Modifier.fillMaxSize().background(Color.LightGray.copy(alpha = 0.05f)).padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.size(48.dp).background(color.copy(alpha = 0.08f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) { Icon(icon, contentDescription = null, tint = color.copy(alpha = 0.6f), modifier = Modifier.size(26.dp)) }
                            Spacer(Modifier.height(8.dp))
                            Text(file.name, color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("Preview offline. Request upload below.", color = LightText, fontSize = 11.sp)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).background(color.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp)) }
                    Text(file.name, color = DarkText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }

                // Download execution actions
                if (hostingerId != null) {
                    Button(
                        onClick = {
                            onEnqueueHostinger(hostingerId, token)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download Original File", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
                    val activeName = XshieldRepository.fileDownloadName.value
                    val isAnotherFileDownloading = (downloadStatus == "pending" || downloadStatus == "uploading") && activePath.isNotEmpty() && activePath != file.path

                    if (isAnotherFileDownloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentTeal.copy(alpha = 0.5f), disabledContainerColor = AccentTeal.copy(alpha = 0.5f)), shape = RoundedCornerShape(8.dp)) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Request Preview & Upload", color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold)
                            }
                            Text("Another download is already in progress ($activeName). Please wait.", color = RedAlert, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        when (downloadStatus) {
                            "" -> {
                                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentTeal), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Request Preview & Upload", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                Text("The child device will upload this file to Hostinger. Previews and downloads will load securely.", color = LightText, fontSize = 11.sp)
                            }
                            "pending" -> {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AccentTeal, strokeWidth = 2.dp)
                                    Column {
                                        Text("Sending request to device…", color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text("Waiting for child device to start upload.", color = LightText, fontSize = 11.sp)
                                    }
                                }
                            }
                            "uploading" -> {
                                val progress = if (downloadTotalChunks > 0) downloadUploadedChunks.toFloat() / downloadTotalChunks.toFloat() else 0f
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = AccentTeal, strokeWidth = 2.dp)
                                        Text("Uploading to Hostinger…", color = DarkText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = AccentTeal, trackColor = AccentTeal.copy(alpha = 0.15f))
                                    Text("$downloadUploadedChunks / $downloadTotalChunks transferred", color = LightText, fontSize = 11.sp)
                                }
                            }
                            "ready" -> {
                                Button(onClick = {
                                    if (hostingerId != null) {
                                        onEnqueueHostinger(hostingerId, token)
                                    }
                                }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = AccentTeal), shape = RoundedCornerShape(8.dp)) {
                                    Icon(Icons.Default.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Download Original File", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                            "toolarge" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFF0AD4E), modifier = Modifier.size(18.dp))
                                        Text("File too large for free plan", color = Color(0xFFF0AD4E), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(downloadError.ifBlank { "File exceeds free plan limit." }, color = LightText, fontSize = 11.sp)
                                }
                            }
                            "error" -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RedAlert, modifier = Modifier.size(18.dp))
                                        Text("Transfer failed", color = RedAlert, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(downloadError.ifBlank { "Unknown error" }, color = LightText, fontSize = 11.sp)
                                    OutlinedButton(onClick = onDownload, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, AccentTeal), shape = RoundedCornerShape(8.dp)) {
                                        Text("Retry", color = AccentTeal, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = BorderColor)
                FileMetaRow("Type", file.type)
                FileMetaRow("Size", formatFileSize(file.size))
                FileMetaRow("Extension", ".${file.ext}".uppercase())
                FileMetaRow("Modified", formatDate(file.date))
                FileMetaRow("Path", file.relPath.ifBlank { file.path }, multiline = true)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CLOSE", color = LightText, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FileMetaRow(label: String, value: String, multiline: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = if (multiline) Alignment.Top else Alignment.CenterVertically
    ) {
        Text(label, color = LightText, fontSize = 12.sp, modifier = Modifier.width(80.dp))
        Text(
            value,
            color = DarkText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = if (multiline) 3 else 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Maximized Preview Dialogs
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun MaximizedPreviewDialog(
    file: RemoteFile,
    hostingerId: Int,
    token: String,
    onDismiss: () -> Unit,
    onEnqueueHostinger: (hostingerId: Int, token: String) -> Unit
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize().background(DarkSlate), color = DarkSlate) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss, modifier = Modifier.background(Color.White.copy(alpha = 0.1f), CircleShape).size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(file.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Maximized ${file.type} Preview", color = AccentTeal, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    when (file.type) {
                        "Image" -> HostingerImageLargePreview(fileId = hostingerId, token = token)
                        "Video" -> HostingerVideoPreview(fileId = hostingerId, token = token, modifier = Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(12.dp)).background(Color.Black))
                        "Audio" -> MaximizedAudioPlayer(fileId = hostingerId, token = token, fileName = file.name)
                        "PDF", "Document", "Spreadsheet", "Text", "Code" -> MaximizedDocumentPreview(file = file)
                        else -> GenericPlaceholderPreview(file = file)
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.3f)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Button(
                        onClick = {
                            onEnqueueHostinger(hostingerId, token)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(vertical = 12.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Download File", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HostingerImageLargePreview(fileId: Int, token: String) {
    var bitmap by remember(fileId) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(fileId) { mutableStateOf(true) }
    var hasError by remember(fileId) { mutableStateOf(false) }

    LaunchedEffect(fileId, token) {
        isLoading = true
        hasError = false
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            try {
                val url = java.net.URL("https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=original")
                val conn = url.openConnection() as java.net.HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("X-Authorization", "Bearer $token")
                conn.connect()
                if (conn.responseCode == 200) {
                    val stream = conn.inputStream
                    val decoded = BitmapFactory.decodeStream(stream)
                    if (decoded != null) {
                        bitmap = decoded
                    } else {
                        hasError = true
                    }
                } else {
                    hasError = true
                }
                conn.disconnect()
            } catch (e: Exception) {
                e.printStackTrace()
                hasError = true
            } finally {
                isLoading = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isLoading) {
            CircularProgressIndicator(color = AccentTeal)
        } else if (hasError || bitmap == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.BrokenImage, contentDescription = null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(64.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text("Failed to load image", color = Color.White.copy(alpha = 0.5f), fontSize = 14.sp)
            }
        } else {
            Image(bitmap = bitmap!!.asImageBitmap(), contentDescription = "Large Preview", modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
        }
    }
}

@Composable
private fun MaximizedAudioPlayer(fileId: Int, token: String, fileName: String) {
    HostingerAudioPreview(fileId = fileId, token = token, modifier = Modifier.fillMaxWidth().padding(16.dp))
}

@Composable
private fun MaximizedDocumentPreview(file: RemoteFile) {
    val (icon, color) = fileTypeIcon(file.type)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(24.dp)
    ) {
        Box(
            modifier = Modifier.size(72.dp).background(color.copy(alpha = 0.12f), CircleShape),
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(36.dp)) }
        Spacer(Modifier.height(16.dp))
        Text(file.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text("Document Preview Offline. Use Download below to view.", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun GenericPlaceholderPreview(file: RemoteFile) {
    val (icon, color) = fileTypeIcon(file.type)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.padding(24.dp)
    ) {
        Box(modifier = Modifier.size(80.dp).background(color.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(40.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(file.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Text("Type: ${file.type} • Size: ${formatFileSize(file.size)}", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
    }
}

// Helper to start standard DownloadManager downloads from Hostinger
private fun enqueueHostingerDownloadWithDownloadManager(
    context: android.content.Context,
    fileId: Int,
    fileName: String,
    token: String,
    onEnqueued: (Long) -> Unit
) {
    try {
        val finalUrl = "https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=original" + if (token.isNotEmpty()) "&token=$token" else ""
        val request = DownloadManager.Request(Uri.parse(finalUrl))
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isImage = ext in listOf("jpg", "jpeg", "png", "gif", "webp")
        val isVideo = ext in listOf("mp4", "mkv", "avi", "mov", "3gp", "webm")

        val folderName = when {
            isImage -> Environment.DIRECTORY_PICTURES
            isVideo -> Environment.DIRECTORY_MOVIES
            else -> Environment.DIRECTORY_DOWNLOADS
        }
        
        request.setDestinationInExternalPublicDir(folderName, "XShield/$fileName")
        
        if (token.isNotEmpty()) {
            request.addRequestHeader("Authorization", "Bearer $token")
            request.addRequestHeader("X-Authorization", "Bearer $token")
        }
        
        val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val id = downloadManager.enqueue(request)
        onEnqueued(id)
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Failed to start download: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
