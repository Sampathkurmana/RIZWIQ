package com.example.xshield

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.xshield.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PicturesScreen() {
    val picturesList = XshieldRepository.picturesList

    var selectedPictureForView by remember { mutableStateOf<PictureData?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    val downloadStatus by XshieldRepository.fileDownloadStatus
    val downloadName by XshieldRepository.fileDownloadName
    val downloadError by XshieldRepository.fileDownloadError
    val downloadTotalChunks by XshieldRepository.fileDownloadTotalChunks
    val downloadUploadedChunks by XshieldRepository.fileDownloadUploadedChunks

    // Auto-trigger Hostinger download when file is ready
    LaunchedEffect(downloadStatus) {
        val activePath = XshieldRepository.fileDownloadPath.value
        if (downloadStatus == "ready" && activePath.isNotEmpty() && picturesList.any { it.path == activePath }) {
            val fileName = activePath.substringAfterLast("/")
            val mime = when (activePath.substringAfterLast(".", "").lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val hostingerId = if (XshieldRepository.fileDownloadHostingerId.value != null) {
                XshieldRepository.fileDownloadHostingerId.value
            } else {
                picturesList.firstOrNull { it.path == activePath }?.hostingerFileId
            }

            if (hostingerId != null) {
                XshieldRepository.downloadFileFromHostinger(
                    context = context,
                    fileId = hostingerId,
                    fileName = fileName,
                    mimeType = mime,
                    onStart = { },
                    onProgress = { },
                    onComplete = { success ->
                        XshieldRepository.fileDownloadStatus.value = ""
                        XshieldRepository.fileDownloadPath.value = ""
                        XshieldRepository.fileDownloadName.value = ""
                    }
                )
            } else {
                XshieldRepository.assembleChunkedFile(
                    onProgress = { _, _ -> },
                    onComplete = { bytes, _, _ ->
                        saveBytesToDownloads(context, bytes, mime, fileName)
                        XshieldRepository.fileDownloadStatus.value = ""
                        XshieldRepository.fileDownloadPath.value = ""
                        XshieldRepository.fileDownloadName.value = ""
                    },
                    onError = { err ->
                        Toast.makeText(context, "Download failed: $err", Toast.LENGTH_LONG).show()
                        XshieldRepository.fileDownloadStatus.value = ""
                        XshieldRepository.fileDownloadPath.value = ""
                        XshieldRepository.fileDownloadName.value = ""
                    }
                )
            }
        }
    }

    // Filter pictures list
    val filteredPictures = remember(searchQuery, picturesList.size, picturesList.toList()) {
        if (searchQuery.isBlank()) {
            picturesList.toList()
        } else {
            picturesList.filter {
                it.path.contains(searchQuery, ignoreCase = true) ||
                it.date.contains(searchQuery, ignoreCase = true) ||
                it.info.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    // Dynamic stats
    val totalCount = picturesList.size
    val cloudCount = picturesList.count { it.hostingerFileId != null }
    val localCount = totalCount - cloudCount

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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Premium Stats Header Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Gallery Scanner",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = DarkText
                        )
                        Text(
                            text = "Monitor and download media files directly from the child device",
                            fontSize = 11.sp,
                            color = LightText
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StatBadge(label = "Total", count = totalCount, color = PrimaryBlue)
                        StatBadge(label = "Cloud", count = cloudCount, color = AccentTeal)
                        StatBadge(label = "Pending", count = localCount, color = YellowWarning)
                    }
                }
            }

            // Search Bar & Filter Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Search gallery photos...", color = LightText, fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = LightText, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = LightText, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentTeal,
                        unfocusedBorderColor = BorderColor,
                        focusedContainerColor = WhiteSurface,
                        unfocusedContainerColor = WhiteSurface
                    )
                )

                Button(
                    onClick = {
                        XshieldRepository.forceSync()
                        Toast.makeText(context, "Force sync requested...", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Sync", tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sync Now", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Gallery Grid Container Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    if (filteredPictures.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhotoLibrary,
                                    contentDescription = "No images",
                                    tint = LightText.copy(alpha = 0.5f),
                                    modifier = Modifier.size(64.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (searchQuery.isNotEmpty()) "No matching pictures found." else "No gallery pictures synced yet.",
                                    color = DarkText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Pull down to request a new scan from the child device.",
                                    color = LightText,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp)
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 120.dp),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredPictures, key = { it.id }) { pic ->
                                PictureGridCard(
                                    pic = pic,
                                    onView = { selectedPictureForView = pic }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Full Screen Zoom / Detail Elaborate Dialog
    selectedPictureForView?.let { pic ->
        val activePath = XshieldRepository.fileDownloadPath.value
        val hostingerId = if (activePath == pic.path && XshieldRepository.fileDownloadHostingerId.value != null) {
            XshieldRepository.fileDownloadHostingerId.value
        } else {
            pic.hostingerFileId
        }
        var hostingerDownloadProgress by remember { mutableStateOf(-1f) }

        Dialog(onDismissRequest = { selectedPictureForView = null }) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header title bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            val fileName = pic.path.substringAfterLast("/")
                            Text(
                                text = fileName.ifBlank { "Picture Details" },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(220.dp)
                            )
                            Text(
                                text = "Elaborated Telemetry View",
                                fontSize = 11.sp,
                                color = LightText
                            )
                        }
                        IconButton(
                            onClick = { selectedPictureForView = null },
                            modifier = Modifier
                                .background(BackgroundGrey, CircleShape)
                                .size(30.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = LightText, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Large high quality image preview
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BackgroundGrey),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hostingerId != null) {
                            val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                            HostingerImagePreview(
                                fileId = hostingerId,
                                token = token,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawRect(
                                    brush = Brush.linearGradient(
                                        colors = listOf(pic.seedColor, pic.seedColor.copy(alpha = 0.5f))
                                    )
                                )
                                // Render vector mountain shapes for premium mock look
                                val width = size.width
                                val height = size.height
                                
                                drawCircle(
                                    color = Color(0xFFFFEA00).copy(alpha = 0.8f),
                                    radius = 36.dp.toPx(),
                                    center = Offset(width * 0.7f, height * 0.3f)
                                )
                                val path1 = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(0f, height)
                                    lineTo(width * 0.45f, height * 0.45f)
                                    lineTo(width * 0.85f, height)
                                    close()
                                }
                                drawPath(path1, color = Color(0xFF37474F).copy(alpha = 0.75f))
                                val path2 = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(width * 0.25f, height)
                                    lineTo(width * 0.7f, height * 0.5f)
                                    lineTo(width, height)
                                    close()
                                }
                                drawPath(path2, color = Color(0xFF263238))
                            }
                            
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.4f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Preview not uploaded yet.",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "Request sync to fetch preview from child.",
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // Metadata attributes table
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = BackgroundGrey.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DetailItemRow("Capture Date", pic.date)
                            DetailItemRow("Format / Resolution", pic.info)
                            DetailItemRow("Storage Location", pic.address)
                        }
                    }

                    // Upload / download progress bars
                    val isCurrentDownloading = (downloadStatus == "pending" || downloadStatus == "uploading") && activePath == pic.path
                    if (hostingerId != null) {
                        if (hostingerDownloadProgress >= 0f) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Downloading original: ${(hostingerDownloadProgress * 100).toInt()}%", fontSize = 11.sp, color = LightText, fontWeight = FontWeight.Medium)
                                LinearProgressIndicator(
                                    progress = { hostingerDownloadProgress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                    color = AccentTeal,
                                    trackColor = AccentTeal.copy(alpha = 0.15f)
                                )
                            }
                        }
                    } else if (isCurrentDownloading) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("Uploading from child device: $downloadUploadedChunks / $downloadTotalChunks chunks", fontSize = 11.sp, color = LightText, fontWeight = FontWeight.Medium)
                            val progressValue = if (downloadTotalChunks > 0) downloadUploadedChunks.toFloat() / downloadTotalChunks.toFloat() else 0f
                            LinearProgressIndicator(
                                progress = { progressValue },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                color = AccentTeal,
                                trackColor = AccentTeal.copy(alpha = 0.15f)
                                )
                        }
                    }

                    Divider(color = BorderColor)

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (hostingerId != null) {
                            if (hostingerDownloadProgress >= 0f) {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentTeal.copy(alpha = 0.5f),
                                        disabledContainerColor = AccentTeal.copy(alpha = 0.5f)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Saving...", color = Color.White.copy(alpha = 0.8f))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        val fileName = pic.path.substringAfterLast("/")
                                        XshieldRepository.downloadFileFromHostinger(
                                            context = context,
                                            fileId = hostingerId,
                                            fileName = fileName,
                                            mimeType = "image/jpeg",
                                            onStart = { hostingerDownloadProgress = 0f },
                                            onProgress = { p -> hostingerDownloadProgress = p },
                                            onComplete = { hostingerDownloadProgress = -1f }
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Download Original", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        } else {
                            val isAnotherDownloading = (downloadStatus == "pending" || downloadStatus == "uploading") && activePath.isNotEmpty() && activePath != pic.path
                            if (isAnotherDownloading) {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentTeal.copy(alpha = 0.4f),
                                        disabledContainerColor = AccentTeal.copy(alpha = 0.4f)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Sync Busy...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                                }
                            } else if (isCurrentDownloading) {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentTeal.copy(alpha = 0.7f),
                                        disabledContainerColor = AccentTeal.copy(alpha = 0.7f)
                                    ),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Syncing...", color = Color.White, fontSize = 13.sp)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (pic.path.isBlank()) {
                                            Toast.makeText(context, "Cannot download: Path not available.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val fileName = pic.path.substringAfterLast("/")
                                            XshieldRepository.requestFileDownload(pic.path, fileName)
                                            Toast.makeText(context, "Upload request sent to child device.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Request Sync", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }

                        Button(
                            onClick = {
                                picturesList.remove(pic)
                                selectedPictureForView = null
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Log", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PictureGridCard(
    pic: PictureData,
    onView: () -> Unit,
    modifier: Modifier = Modifier
) {
    val seedColor = remember(pic.id) {
        val colors = listOf(
            Color(0xFF00A8B5), // AccentTeal
            Color(0xFF337AB7), // PrimaryBlue
            Color(0xFF8E44AD), // Purple
            Color(0xFF2ECC71), // Green
            Color(0xFFE67E22), // Orange
            Color(0xFFE74C3C)  // Red
        )
        colors[Math.abs(pic.id.hashCode()) % colors.size]
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clickable { onView() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (pic.hostingerFileId != null) {
                val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                HostingerImagePreview(
                    fileId = pic.hostingerFileId,
                    token = token,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                )
                // Cloud Sync Indicator Tag
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .background(AccentTeal.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Icon(Icons.Default.CloudQueue, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                        Text(
                            text = "Cloud",
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                // Vector background placeholder representing photo
                Canvas(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(seedColor, seedColor.copy(alpha = 0.5f))
                        )
                    )
                    
                    val width = size.width
                    val height = size.height
                    
                    drawCircle(
                        color = Color(0xFFFFEA00).copy(alpha = 0.4f),
                        radius = 20.dp.toPx(),
                        center = Offset(width * 0.75f, size.height * 0.25f)
                    )
                }

                // DIM overlay with Cloud Sync status icon
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = "Needs sync",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sync Needed",
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bottom Filename / Info Overlay Bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Column {
                    val name = pic.path.substringAfterLast("/")
                    Text(
                        text = name.ifBlank { "Picture" },
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = pic.date,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 9.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, count: Int, color: Color) {
    Card(
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = label,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = LightText
            )
        }
    }
}

@Composable
fun DetailItemRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = LightText, fontSize = 12.sp)
        Text(
            text = value,
            color = DarkText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(180.dp),
            textAlign = TextAlign.End
        )
    }
}

private fun saveBytesToDownloads(
    context: android.content.Context,
    bytes: ByteArray,
    mimeType: String,
    fileName: String
) {
    if (bytes.isEmpty() || fileName.isBlank()) {
        Toast.makeText(context, "Nothing to save.", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val cv = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "image/jpeg" })
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/XShield")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                ?: throw Exception("MediaStore insert returned null URI")
            resolver.openOutputStream(uri)!!.use { it.write(bytes) }
            val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, doneValues, null, null)
        } else {
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val xshieldDir = java.io.File(downloadsDir, "XShield")
            if (!xshieldDir.exists()) xshieldDir.mkdirs()
            val outFile = java.io.File(xshieldDir, fileName)
            outFile.writeBytes(bytes)
            val scanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
            scanIntent.data = Uri.fromFile(outFile)
            context.sendBroadcast(scanIntent)
        }
        Toast.makeText(context, "✅ Saved to Downloads/XShield/$fileName", Toast.LENGTH_LONG).show()
    } catch (e: Exception) {
        e.printStackTrace()
        Toast.makeText(context, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
