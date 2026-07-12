package com.example.xshield

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.xshield.ui.theme.*
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import android.webkit.SslErrorHandler
import android.net.http.SslError
import androidx.compose.ui.viewinterop.AndroidView
import org.osmdroid.config.Configuration
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import android.widget.Toast
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.input.pointer.pointerInput
import io.getstream.webrtc.android.compose.VideoRenderer
import androidx.compose.runtime.collectAsState
import org.webrtc.RendererCommon

// ==========================================
// 1. LOCATIONS SCREEN (MAP LOGS)
// ==========================================
data class MapLatLng(val lat: Double, val lng: Double, val label: String)

private fun createMarkerIcon(context: android.content.Context, colorHex: String): android.graphics.drawable.Drawable {
    val density = context.resources.displayMetrics.density
    val size = (14 * density).toInt()
    val borderSize = (2 * density).toInt()
    val strokeColor = android.graphics.Color.WHITE
    val fillColor = android.graphics.Color.parseColor(colorHex)
    return android.graphics.drawable.GradientDrawable().apply {
        shape = android.graphics.drawable.GradientDrawable.OVAL
        setColor(fillColor)
        setStroke(borderSize, strokeColor)
        setSize(size, size)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationsScreen() {
    val lat = XshieldRepository.liveLatitude.value
    val lng = XshieldRepository.liveLongitude.value

    val displayLat = if (lat != 0.0) lat else 17.6868
    val displayLng = if (lng != 0.0) lng else 83.2185

    var isMapMaximized by remember { mutableStateOf(false) }
    
    val markedPlaces = remember { mutableStateListOf<MapLatLng>() }

    val mapPoints = remember(displayLat, displayLng, markedPlaces.size) {
        listOf(MapLatLng(displayLat, displayLng, "Live Location")) + markedPlaces
    }

    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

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
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isMapMaximized) Modifier.weight(1f) else Modifier.height(280.dp)
                    ),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
                    AndroidView(
                        factory = { context ->
                            Configuration.getInstance().load(
                                context,
                                context.getSharedPreferences("osm", android.content.Context.MODE_PRIVATE)
                            )
                            Configuration.getInstance().userAgentValue = context.packageName

                            MapView(context).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                                
                                controller.setZoom(15.0)
                                val initialCenter = GeoPoint(displayLat, displayLng)
                                controller.setCenter(initialCenter)
                                
                                mapViewRef = this
                            }
                        },
                        update = { mapView ->
                            mapView.overlays.clear()
                            
                            // Polyline
                            val geoPoints = mapPoints.map { GeoPoint(it.lat, it.lng) }
                            if (geoPoints.size > 1) {
                                val polyline = Polyline().apply {
                                    setPoints(geoPoints)
                                    outlinePaint.color = android.graphics.Color.parseColor("#00E5FF")
                                    outlinePaint.strokeWidth = 6f
                                    outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(15f, 15f), 0f)
                                }
                                mapView.overlays.add(polyline)
                            }
                            
                            // Markers
                            mapPoints.forEachIndexed { idx, pt ->
                                val marker = Marker(mapView).apply {
                                    position = GeoPoint(pt.lat, pt.lng)
                                    title = pt.label
                                    subDescription = String.format(Locale.US, "%.5f, %.5f", pt.lat, pt.lng)
                                    
                                    val colorHex = if (idx == 0) "#FF1744" else "#2979FF"
                                    icon = createMarkerIcon(mapView.context, colorHex)
                                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                }
                                mapView.overlays.add(marker)
                            }
                            
                            val targetCenter = GeoPoint(displayLat, displayLng)
                            mapView.controller.animateTo(targetCenter)
                            
                            mapView.invalidate()
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Overlay Map Control Buttons (Recenter, Zoom In/Out, Maximize/Minimize)
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Recenter Button
                        IconButton(
                            onClick = {
                                mapViewRef?.let { map ->
                                    val targetCenter = GeoPoint(displayLat, displayLng)
                                    map.controller.animateTo(targetCenter)
                                }
                            },
                            modifier = Modifier
                                .background(DarkSlate.copy(alpha = 0.8f), CircleShape)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Recenter",
                                tint = AccentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Zoom In Button
                        IconButton(
                            onClick = {
                                mapViewRef?.let { map ->
                                    map.controller.zoomIn()
                                }
                            },
                            modifier = Modifier
                                .background(DarkSlate.copy(alpha = 0.8f), CircleShape)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = "Zoom In",
                                tint = AccentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Zoom Out Button
                        IconButton(
                            onClick = {
                                mapViewRef?.let { map ->
                                    map.controller.zoomOut()
                                }
                            },
                            modifier = Modifier
                                .background(DarkSlate.copy(alpha = 0.8f), CircleShape)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Remove,
                                contentDescription = "Zoom Out",
                                tint = AccentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Maximize / Minimize Button
                        IconButton(
                            onClick = { isMapMaximized = !isMapMaximized },
                            modifier = Modifier
                                .background(DarkSlate.copy(alpha = 0.8f), CircleShape)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isMapMaximized) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = if (isMapMaximized) "Minimize Map" else "Maximize Map",
                                tint = AccentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Overlay Info Badge
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSlate),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .padding(12.dp)
                            .align(Alignment.BottomStart)
                    ) {
                        Text(
                            text = String.format(Locale.US, "Current: %.4f° N, %.4f° E • Synced Now", displayLat, displayLng),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (!isMapMaximized) {
                // Add Mark Location Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, BorderColor)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "MARK CURRENT LOCATION",
                            color = AccentTeal,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        
                        var newPlaceName by remember { mutableStateOf("") }
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newPlaceName,
                                onValueChange = { newPlaceName = it },
                                placeholder = { Text("Enter place name (e.g. Home, Office)", fontSize = 13.sp) },
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AccentTeal,
                                    unfocusedBorderColor = BorderColor
                                ),
                                shape = RoundedCornerShape(6.dp),
                                singleLine = true
                            )
                            
                            Button(
                                onClick = {
                                    if (newPlaceName.isNotBlank()) {
                                        markedPlaces.add(
                                            MapLatLng(displayLat, displayLng, newPlaceName)
                                        )
                                        newPlaceName = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PlayWaveColor),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text("MARK", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Text("Location Log History", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(mapPoints.size) { index ->
                            val pt = mapPoints[index]
                            val isLive = index == 0
                            
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = if (isLive) RedAlert else AccentTeal,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Column {
                                        Text(
                                            text = String.format(Locale.US, "%.5f° N, %.5f° E", pt.lat, pt.lng),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = DarkText
                                        )
                                        Text(
                                            text = pt.label,
                                            fontSize = 12.sp,
                                            color = if (isLive) RedAlert else LightText,
                                            fontWeight = if (isLive) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                                
                                if (!isLive) {
                                    IconButton(
                                        onClick = {
                                            markedPlaces.remove(pt)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove Mark",
                                            tint = RedAlert.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            if (index < mapPoints.size - 1) {
                                Divider(color = BorderColor, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. APPS SCREEN (BLOCK APP LISTS)
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen() {
    val appsList = XshieldRepository.appsList
    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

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
            Text("Manage Applications", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (appsList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No applications synced yet", color = LightText, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(appsList) { app ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            if (app.isBlocked) RedAlert.copy(alpha = 0.15f) else AccentTeal.copy(alpha = 0.15f),
                                            RoundedCornerShape(8.dp)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (app.isBlocked) Icons.Default.Block else Icons.Default.Android,
                                        contentDescription = null,
                                        tint = if (app.isBlocked) RedAlert else AccentTeal,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = app.name, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 15.sp)
                                    Text(text = "${app.category} • Today's usage: ${app.usageTime}", color = LightText, fontSize = 12.sp)
                                }

                                // Block Switch Control bound directly to repository
                                Switch(
                                    checked = app.isBlocked,
                                    onCheckedChange = { checked ->
                                        XshieldRepository.toggleAppBlock(app.packageName, checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = RedAlert,
                                        uncheckedThumbColor = LightText,
                                        uncheckedTrackColor = BorderColor
                                    )
                                )
                            }
                            Divider(color = BorderColor)
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 3. LIVE REMOTE SCREEN
// ==========================================
@Composable
fun RemoteControlScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isStreaming = XshieldRepository.isStreamingActive.value
    val coroutineScope = rememberCoroutineScope()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        if (isStreaming) {
            XshieldRepository.setStreamState(true, "screen")
        }
    }

    // Stop screen-share + tear down WebRTC when leaving this screen, so a session doesn't linger
    // in the background (battery/data drain, stale state that breaks the next START).
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            XshieldRepository.setStreamState(false, "screen")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black) // Dark cinematic background
    ) {
        if (isStreaming) {
            // WebRTC Screen Share mode (strictly locked to screen control)
            val remoteVideoTrack = com.example.xshield.webrtc.WebRtcReceiveManager.remoteVideoTrack.collectAsState().value
            val eglContext = com.example.xshield.webrtc.WebRtcReceiveManager.eglBaseContext.collectAsState().value
            
            if (remoteVideoTrack != null && eglContext != null) {
                var dragStartTime by remember { mutableStateOf(0L) }
                var dragStartX by remember { mutableStateOf(0f) }
                var dragStartY by remember { mutableStateOf(0f) }

                var videoWidth by remember { mutableStateOf(0) }
                var videoHeight by remember { mutableStateOf(0) }
                var videoRotation by remember { mutableStateOf(0) }

                val rendererEvents = remember {
                    object : RendererCommon.RendererEvents {
                        override fun onFirstFrameRendered() {}
                        override fun onFrameResolutionChanged(width: Int, height: Int, rotation: Int) {
                            videoWidth = width
                            videoHeight = height
                            videoRotation = rotation
                        }
                    }
                }

                VideoRenderer(
                    videoTrack = remoteVideoTrack,
                    eglBaseContext = eglContext,
                    rendererEvents = rendererEvents,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(videoWidth, videoHeight, videoRotation) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: continue
                                    change.consume()
                                    
                                    val viewWidth = size.width
                                    val viewHeight = size.height
                                    
                                    val mapped = mapTouchToVideoFrame(
                                        change.position.x, change.position.y,
                                        viewWidth.toFloat(), viewHeight.toFloat(),
                                        videoWidth, videoHeight, videoRotation
                                    )
                                    val finalX = mapped.first
                                    val finalY = mapped.second
                                    
                                    if (change.pressed && !change.previousPressed) {
                                        // Down
                                        dragStartTime = System.currentTimeMillis()
                                        dragStartX = finalX
                                        dragStartY = finalY
                                    } else if (!change.pressed && change.previousPressed) {
                                        // Up
                                        val dragEndTime = System.currentTimeMillis()
                                        val dragEndX = finalX
                                        val dragEndY = finalY
                                        val duration = dragEndTime - dragStartTime
                                        
                                        val dx = dragEndX - dragStartX
                                        val dy = dragEndY - dragStartY
                                        val distance = Math.sqrt((dx * dx + dy * dy).toDouble())
                                        
                                        if (distance < 0.05 && duration < 300) {
                                            com.example.xshield.webrtc.WebRtcReceiveManager.sendTap(dragStartX, dragStartY)
                                        } else {
                                            com.example.xshield.webrtc.WebRtcReceiveManager.sendSwipe(dragStartX, dragStartY, dragEndX, dragEndY, duration)
                                        }
                                    }
                                }
                            }
                        }
                )
            } else {
                // Stream initialized, waiting for WebRTC connection
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = AccentTeal)
                    Text("Initializing secure WebRTC link...", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Waiting for child device screen feed...", color = LightText, fontSize = 12.sp)
                }
            }
        } else {
            // Stopped state
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VideocamOff,
                    contentDescription = null,
                    tint = LightText,
                    modifier = Modifier.size(56.dp)
                )
                Text("Remote Control Screen Offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text("Press START above to establish connection", color = LightText, fontSize = 13.sp)
            }
        }

        // Overlay Top Menu (no mode buttons, just START/STOP)
        Card(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSlate.copy(alpha = 0.85f)),
            shape = RoundedCornerShape(12.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SettingsRemote,
                        contentDescription = null,
                        tint = AccentTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isStreaming) "Remote Controlling..." else "Remote Control Mode",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                // START / STOP Button
                Button(
                    onClick = {
                        XshieldRepository.setStreamState(!isStreaming, "screen")
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isStreaming) RedAlert else PlayWaveColor
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(
                        imageVector = if (isStreaming) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isStreaming) "Stop" else "Start",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isStreaming) "STOP" else "START",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Overlay Bottom Navigation Pill (Back, Home, Recents)
        if (isStreaming) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 24.dp)
                    .width(260.dp)
                    .height(60.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSlate.copy(alpha = 0.85f)),
                shape = RoundedCornerShape(30.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(1.dp, Color(0x40FFFFFF))
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { com.example.xshield.webrtc.WebRtcReceiveManager.sendSystemAction("back") }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { com.example.xshield.webrtc.WebRtcReceiveManager.sendSystemAction("home") }) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = "Home",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { com.example.xshield.webrtc.WebRtcReceiveManager.sendSystemAction("recents") }) {
                        Icon(
                            imageVector = Icons.Default.Menu,
                            contentDescription = "Recents",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun mapTouchToVideoFrame(
    touchX: Float,
    touchY: Float,
    viewWidth: Float,
    viewHeight: Float,
    videoWidth: Int,
    videoHeight: Int,
    videoRotation: Int
): Pair<Float, Float> {
    if (videoWidth <= 0 || videoHeight <= 0) {
        return Pair(
            (touchX / viewWidth).coerceIn(0f, 1f),
            (touchY / viewHeight).coerceIn(0f, 1f)
        )
    }

    val isRotated = videoRotation == 90 || videoRotation == 270
    val effectiveVideoWidth = if (isRotated) videoHeight else videoWidth
    val effectiveVideoHeight = if (isRotated) videoWidth else videoHeight

    val viewAspectRatio = viewWidth / viewHeight
    val videoAspectRatio = effectiveVideoWidth.toFloat() / effectiveVideoHeight

    var drawWidth = viewWidth
    var drawHeight = viewHeight
    var offsetX = 0f
    var offsetY = 0f

    if (viewAspectRatio > videoAspectRatio) {
        drawWidth = viewHeight * videoAspectRatio
        offsetX = (viewWidth - drawWidth) / 2f
    } else {
        drawHeight = viewWidth / videoAspectRatio
        offsetY = (viewHeight - drawHeight) / 2f
    }

    val finalX = ((touchX - offsetX) / drawWidth).coerceIn(0f, 1f)
    val finalY = ((touchY - offsetY) / drawHeight).coerceIn(0f, 1f)
    return Pair(finalX, finalY)
}

@Composable
fun StreamRenderer(
    activeMode: Int,
    isStreamActive: Boolean,
    bitmap: android.graphics.Bitmap?,
    remoteVideoTrack: org.webrtc.VideoTrack?,
    eglContext: org.webrtc.EglBase.Context?,
    modifier: Modifier = Modifier
) {
    if (isStreamActive) {
        if (activeMode == 0 || activeMode == 1 || activeMode == 2) {
            if (remoteVideoTrack != null && eglContext != null) {
                val rendererEvents = remember {
                    object : RendererCommon.RendererEvents {
                        override fun onFirstFrameRendered() {}
                        override fun onFrameResolutionChanged(width: Int, height: Int, rotation: Int) {}
                    }
                }
                VideoRenderer(
                    videoTrack = remoteVideoTrack,
                    eglBaseContext = eglContext,
                    rendererEvents = rendererEvents,
                    onTextureViewCreated = { it.setMirror(activeMode == 1) },

                    modifier = modifier
                )
            } else if (bitmap != null) {
                // Camera modes stream as base64 image frames (live_stream), not WebRTC.
                // Render those frames here — without this the camera feed never displays and
                // the view is stuck on the "Initializing WebRTC" spinner forever.
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Live camera frame",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = modifier
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = modifier.wrapContentSize(Alignment.Center)
                ) {
                    CircularProgressIndicator(color = AccentTeal)
                    Text("Initializing live link...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Waiting for child device feed...", color = Color.Gray, fontSize = 12.sp)
                }
            }
        }
    } else {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.wrapContentSize(Alignment.Center)
        ) {
            Icon(
                imageVector = Icons.Default.VideocamOff,
                contentDescription = null,
                tint = Color.Gray,
                modifier = Modifier.size(56.dp)
            )
            Text("Live Viewing Stream Offline", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text("Select a mode at the top and press START", color = Color.Gray, fontSize = 12.sp)
        }
    }
}

@Composable
fun LiveViewingScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var activeRemoteMode by remember { mutableStateOf(0) } // 0 = Screen Share, 1 = Front Camera, 2 = Rear Camera
    val isStreaming = XshieldRepository.isStreamingActive.value
    var isMaximized by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // Command response states
    var showVoiceRecordDialog by remember { mutableStateOf(false) }
    var selectedRecordDuration by remember { mutableStateOf(30) }
    var selectedLockDuration by remember { mutableStateOf(30) }
    val hostingerDownloadProgressMap = remember { mutableStateMapOf<Int, Float>() }

    // Stream frame values from Repository
    val streamFrame = XshieldRepository.activeStreamFrame.value
    val streamRotation = XshieldRepository.activeStreamRotation.value
    val streamIsFront = XshieldRepository.activeStreamIsFront.value

    // Decoded rotated/un-mirrored bitmap for camera streams
    val bitmap = remember(streamFrame, streamRotation, streamIsFront) {
        if (!streamFrame.isNullOrEmpty()) {
            try {
                val decoded = android.util.Base64.decode(streamFrame, android.util.Base64.DEFAULT)
                val original = android.graphics.BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
                if (original != null) {
                    val matrix = android.graphics.Matrix()
                    if (streamRotation != 0) {
                        matrix.postRotate(streamRotation.toFloat())
                    }
                    if (streamIsFront) {
                        matrix.postScale(-1f, 1f) // un-mirror front camera horizontally
                    }
                    if (streamRotation != 0 || streamIsFront) {
                        android.graphics.Bitmap.createBitmap(original, 0, 0, original.width, original.height, matrix, true)
                    } else {
                        original
                    }
                } else {
                    null
                }
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }
    }

    val remoteVideoTrack = com.example.xshield.webrtc.WebRtcReceiveManager.remoteVideoTrack.collectAsState().value
    val eglContext = com.example.xshield.webrtc.WebRtcReceiveManager.eglBaseContext.collectAsState().value

    val isLockedStatus = XshieldRepository.commandResults["lock"] ?: ""
    val isLocked = isLockedStatus.contains("Lock enabled") || isLockedStatus.contains("Locked")

    val isAlarmStatus = XshieldRepository.commandResults["alarm"] ?: ""
    val isAlarmPlaying = isAlarmStatus.contains("started") || isAlarmStatus.contains("playing")

    val isVoiceRecordingStatus = XshieldRepository.commandResults["voice_record"] ?: ""
    val isRecordingVoiceActive = isVoiceRecordingStatus.contains("recording")

    // Fullscreen Immersive Dialog
    if (isMaximized) {
        Dialog(
            onDismissRequest = { isMaximized = false },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                dismissOnBackPress = true,
                dismissOnClickOutside = false
            )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                // Immersive Stream Feed
                StreamRenderer(
                    activeMode = activeRemoteMode,
                    isStreamActive = isStreaming,
                    bitmap = bitmap,
                    remoteVideoTrack = remoteVideoTrack,
                    eglContext = eglContext,
                    modifier = Modifier.fillMaxSize()
                )

                // Top Control Bar Overlay
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { isMaximized = false },
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                            .size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FullscreenExit,
                            contentDescription = "Minimize Screen",
                            tint = Color.White
                        )
                    }

                    // Mode Selection Tabs inside overlay
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeToggleButton(
                            selected = activeRemoteMode == 0,
                            icon = Icons.Default.PhoneAndroid,
                            label = "Screen",
                            onClick = {
                                activeRemoteMode = 0
                                if (isStreaming) {
                                    XshieldRepository.setStreamState(true, "screen")
                                }
                            }
                        )
                        ModeToggleButton(
                            selected = activeRemoteMode == 1,
                            icon = Icons.Default.CameraFront,
                            label = "Front",
                            onClick = {
                                activeRemoteMode = 1
                                if (isStreaming) {
                                    XshieldRepository.setStreamState(true, "camera_front")
                                }
                            }
                        )
                        ModeToggleButton(
                            selected = activeRemoteMode == 2,
                            icon = Icons.Default.CameraRear,
                            label = "Rear",
                            onClick = {
                                activeRemoteMode = 2
                                if (isStreaming) {
                                    XshieldRepository.setStreamState(true, "camera_back")
                                }
                            }
                        )
                    }

                    // Quick start/stop button
                    Button(
                        onClick = {
                            val type = when (activeRemoteMode) {
                                0 -> "screen"
                                1 -> "camera_front"
                                2 -> "camera_back"
                                else -> "camera_front"
                            }
                            XshieldRepository.setStreamState(!isStreaming, type)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isStreaming) RedAlert else PlayWaveColor
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isStreaming) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = if (isStreaming) "Stop" else "Start",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isStreaming) "STOP" else "START",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                // HUD Commands Quick-Action Floating Overlay (Bottom-Right)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Device Utilities", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)

                    // 1. Lock FAB
                    IconButton(
                        onClick = {
                            val targetActive = !isLocked
                            XshieldRepository.sendInstantCommand("lock", targetActive, if (targetActive) selectedLockDuration else null)
                            Toast.makeText(context, if (targetActive) "Locking child screen ($selectedLockDuration seconds)..." else "Unlocking child screen...", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .background(if (isLocked) RedAlert else AccentTeal.copy(alpha = 0.7f), CircleShape)
                            .size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "Lock device",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // 2. Alarm FAB
                    IconButton(
                        onClick = {
                            XshieldRepository.sendInstantCommand("alarm", !isAlarmPlaying)
                            Toast.makeText(context, if (!isAlarmPlaying) "Sounding siren alarm..." else "Stopping alarm...", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .background(if (isAlarmPlaying) RedAlert else Color(0xFFFF9800).copy(alpha = 0.7f), CircleShape)
                            .size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (isAlarmPlaying) Icons.Default.VolumeUp else Icons.Default.VolumeMute,
                            contentDescription = "Sound alarm",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // 3. Mic FAB
                    IconButton(
                        onClick = { showVoiceRecordDialog = true },
                        modifier = Modifier
                            .background(if (isRecordingVoiceActive) RedAlert else Color(0xFFE91E63).copy(alpha = 0.7f), CircleShape)
                            .size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Live audio listening",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                
                // HUD Connection Status Overlay (Bottom-Left)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(if (isStreaming) AccentTeal else Color.Red, CircleShape)
                        )
                        Text(
                            text = if (isStreaming) "LINK ACTIVE (${when (activeRemoteMode) {
                                0 -> "Screen"
                                1 -> "Front Camera"
                                2 -> "Rear Camera"
                                else -> ""
                            }})" else "LINK OFFLINE",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundGrey)
    ) {
        // Stream Card Container (Normal view)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .height(290.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Black),
            shape = RoundedCornerShape(0.dp)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                // Stream Renderer
                StreamRenderer(
                    activeMode = activeRemoteMode,
                    isStreamActive = isStreaming,
                    bitmap = bitmap,
                    remoteVideoTrack = remoteVideoTrack,
                    eglContext = eglContext,
                    modifier = Modifier.fillMaxSize()
                )

                // Overlay Controls Layout (floating inside stream card)
                Card(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(8.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSlate.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(10.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Mode Tabs
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModeToggleButton(
                                selected = activeRemoteMode == 0,
                                icon = Icons.Default.PhoneAndroid,
                                label = "Screen",
                                onClick = {
                                    activeRemoteMode = 0
                                    if (isStreaming) {
                                        XshieldRepository.setStreamState(true, "screen")
                                    }
                                }
                            )
                            ModeToggleButton(
                                selected = activeRemoteMode == 1,
                                icon = Icons.Default.CameraFront,
                                label = "Front",
                                onClick = {
                                    activeRemoteMode = 1
                                    if (isStreaming) {
                                        XshieldRepository.setStreamState(true, "camera_front")
                                    }
                                }
                            )
                            ModeToggleButton(
                                selected = activeRemoteMode == 2,
                                icon = Icons.Default.CameraRear,
                                label = "Rear",
                                onClick = {
                                    activeRemoteMode = 2
                                    if (isStreaming) {
                                        XshieldRepository.setStreamState(true, "camera_back")
                                    }
                                }
                            )
                        }

                        // Right: Maximize & START/STOP
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isStreaming) {
                                IconButton(
                                    onClick = {
                                        if (activeRemoteMode == 0) {
                                            XshieldRepository.triggerScreenshot()
                                            Toast.makeText(context, "Requesting silent screenshot...", Toast.LENGTH_SHORT).show()
                                        } else {
                                            val lens = if (activeRemoteMode == 1) "front" else "back"
                                            XshieldRepository.triggerClickPicture(lens)
                                            Toast.makeText(context, "Requesting camera photo snap...", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                        .size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CameraAlt,
                                        contentDescription = "Capture Snap",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { isMaximized = true },
                                modifier = Modifier
                                    .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                    .size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fullscreen,
                                    contentDescription = "Maximize Screen",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Button(
                                onClick = {
                                    val type = when (activeRemoteMode) {
                                        0 -> "screen"
                                        1 -> "camera_front"
                                        2 -> "camera_back"
                                        else -> "camera_front"
                                    }
                                    XshieldRepository.setStreamState(!isStreaming, type)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isStreaming) RedAlert else PlayWaveColor
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isStreaming) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (isStreaming) "Stop" else "Start",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isStreaming) "STOP" else "START",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrollable Area below Stream Card for utilities
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Live Utilities & Actions", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Lock Screen Control
                    val isLockedStatus = XshieldRepository.commandResults["lock"] ?: ""
                    val isLockedActive = isLockedStatus.contains("Lock enabled") || isLockedStatus.contains("Locked")
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(24.dp)
                                )
                                Column {
                                    Text("Lock Child Device Screen", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                    Text(
                                        text = if (isLockedActive) "Status: Active" else "Status: Inactive",
                                        color = LightText,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        Text("Lock & Ambient Audio Record Duration:", color = LightText, fontSize = 12.sp)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(15, 30, 60, 120).forEach { dur ->
                                val isSelected = selectedLockDuration == dur
                                OutlinedButton(
                                    onClick = { selectedLockDuration = dur },
                                    border = BorderStroke(1.dp, if (isSelected) AccentTeal else BorderColor),
                                    shape = RoundedCornerShape(4.dp),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text("${dur}s", color = if (isSelected) AccentTeal else LightText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    XshieldRepository.sendInstantCommand("lock", true, selectedLockDuration)
                                    Toast.makeText(context, "Locking screen and recording surroundings for $selectedLockDuration seconds...", Toast.LENGTH_LONG).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("LOCK SCREEN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            Button(
                                onClick = {
                                    XshieldRepository.sendInstantCommand("lock", false)
                                    Toast.makeText(context, "Unlocking child screen...", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = if (isLockedActive) RedAlert else BorderColor),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("UNLOCK", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Divider(color = BorderColor)

                    // 2. Sound Alarm Siren Control
                    val isAlarmStatus = XshieldRepository.commandResults["alarm"] ?: ""
                    val isAlarmPlaying = isAlarmStatus.contains("started") || isAlarmStatus.contains("playing")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = null,
                                tint = Color(0xFFFF9800),
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text("Play Alarm Siren", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                Text(
                                    text = if (isAlarmPlaying) "Status: Siren playing..." else "Status: Stopped",
                                    color = LightText,
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    XshieldRepository.sendInstantCommand("alarm", true)
                                    Toast.makeText(context, "Siren start command sent!", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAlarmPlaying) PlayWaveColor else AccentTeal
                                ),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("SOUND START", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = {
                                    XshieldRepository.sendInstantCommand("alarm", false)
                                    Toast.makeText(context, "Siren stop command sent!", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (!isAlarmPlaying) BorderColor else RedAlert
                                ),
                                shape = RoundedCornerShape(6.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("SOUND STOP", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Divider(color = BorderColor)

                    // 3. Live Audio Hearing Control
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = null,
                                tint = Color(0xFFE91E63),
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text("Live Audio Hearing", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                Text("Listen to child device surroundings silently", color = LightText, fontSize = 11.sp)
                            }
                        }

                        Button(
                            onClick = { showVoiceRecordDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("LISTEN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Divider(color = BorderColor)

                    // 4. Silent Screenshot Trigger Control
                    val screenshotStatus = XshieldRepository.commandResults["screenshot"] ?: ""
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                                tint = Color(0xFF9C27B0),
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text("Take Silent Screenshot", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                Text(
                                    text = if (screenshotStatus.isBlank()) "Capture silent screen frame" else "Status: $screenshotStatus",
                                    color = LightText,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Button(
                            onClick = {
                                XshieldRepository.triggerScreenshot()
                                Toast.makeText(context, "Silent screenshot command sent!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text("CAPTURE", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Recorded surroundings list
            val voiceRecordings = XshieldRepository.filesList.filter { it.name.startsWith("VoiceRecord_") }
            if (voiceRecordings.isNotEmpty()) {
                Text("Recorded Surrounding Logs", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(12.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        voiceRecordings.forEachIndexed { index, file ->
                            if (index > 0) Divider(color = BorderColor)

                            val hostingerId = file.hostingerFileId
                            val isDownloading = hostingerDownloadProgressMap.containsKey(hostingerId) && (hostingerDownloadProgressMap[hostingerId] ?: -1f) >= 0f
                            val progress = hostingerDownloadProgressMap[hostingerId] ?: -1f

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = file.name, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                        val dateStr = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault()).format(java.util.Date(file.date))
                                        val sizeKb = file.size / 1024.0
                                        val sizeStr = if (sizeKb >= 1024.0) String.format(java.util.Locale.getDefault(), "%.1f MB", sizeKb / 1024.0) else String.format(java.util.Locale.getDefault(), "%.0f KB", sizeKb)
                                        Text(text = "Recorded: $dateStr • $sizeStr", color = LightText, fontSize = 11.sp)
                                    }

                                    if (hostingerId != null) {
                                        IconButton(
                                            onClick = {
                                                if (progress >= 0f) return@IconButton
                                                XshieldRepository.downloadFileFromHostinger(
                                                    context = context,
                                                    fileId = hostingerId,
                                                    fileName = file.name,
                                                    mimeType = file.mime,
                                                    onStart = { hostingerDownloadProgressMap[hostingerId] = 0f },
                                                    onProgress = { p -> hostingerDownloadProgressMap[hostingerId] = p },
                                                    onComplete = { hostingerDownloadProgressMap.remove(hostingerId) }
                                                )
                                            },
                                            enabled = !isDownloading
                                        ) {
                                            if (isDownloading) {
                                                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = AccentTeal, strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Default.Download, contentDescription = "Download Original File", tint = AccentTeal)
                                            }
                                        }
                                    }
                                }

                                if (hostingerId != null) {
                                    val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                                    HostingerAudioPreview(
                                        fileId = hostingerId,
                                        token = token,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVoiceRecordDialog) {
        AlertDialog(
            onDismissRequest = { showVoiceRecordDialog = false },
            confirmButton = {
                Button(
                    onClick = {
                        showVoiceRecordDialog = false
                        XshieldRepository.requestVoiceRecording(selectedRecordDuration)
                        Toast.makeText(context, "Surrounding recording command sent ($selectedRecordDuration seconds)!", Toast.LENGTH_LONG).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentTeal)
                ) {
                    Text("START RECORDING", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showVoiceRecordDialog = false }) {
                    Text("CANCEL", color = LightText)
                }
            },
            title = { Text("Live Audio Recording Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Choose duration to record target device surroundings silently:", color = LightText, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 30, 60, 120).forEach { dur ->
                            val isSelected = selectedRecordDuration == dur
                            OutlinedButton(
                                onClick = { selectedRecordDuration = dur },
                                border = BorderStroke(1.dp, if (isSelected) AccentTeal else BorderColor),
                                shape = RoundedCornerShape(4.dp),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Text("${dur}s", color = if (isSelected) AccentTeal else LightText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun ModeToggleButton(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) AccentTeal.copy(alpha = 0.2f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (selected) AccentTeal else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) AccentTeal else Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (selected) AccentTeal else Color.White.copy(alpha = 0.7f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun PhotoThumbnail(
    photo: XshieldRepository.ScreenshotRecord,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val timeStr = remember(photo.capturedAt) {
        if (photo.capturedAt > 0) {
            java.text.SimpleDateFormat("HH:mm:ss\ndd MMM", java.util.Locale.getDefault())
                .format(java.util.Date(photo.capturedAt))
        } else photo.name.take(12)
    }

    Card(
        modifier = modifier
            .aspectRatio(0.65f)
            .clickable { onClick() }
            .border(1.dp, BorderColor, RoundedCornerShape(8.dp)),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1A2E))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (photo.base64Data != null) {
                val bmp = remember(photo.base64Data) {
                    try {
                        val bytes = android.util.Base64.decode(photo.base64Data, android.util.Base64.DEFAULT)
                        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } catch (e: Exception) { null }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
            } else if (photo.hostingerFileId != null) {
                val imageUrl = "https://skillsupriselab.com/kss/files/${photo.hostingerFileId}/view"
                val token = XshieldRepository.getHostingerTokenForSelectedDevice()
                val imageBitmap = remember(photo.hostingerFileId) {
                    mutableStateOf<android.graphics.Bitmap?>(null)
                }
                LaunchedEffect(photo.hostingerFileId) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            val conn = java.net.URL(imageUrl).openConnection() as java.net.HttpURLConnection
                            conn.setRequestProperty("Authorization", "Bearer $token")
                            conn.connect()
                            val bmp = android.graphics.BitmapFactory.decodeStream(conn.inputStream)
                            conn.disconnect()
                            imageBitmap.value = bmp
                        } catch (e: Exception) { e.printStackTrace() }
                    }
                }
                val bmp = imageBitmap.value
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AccentTeal, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color(0xFF1C2751), Color(0xFF0D1B3E))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Photo,
                        contentDescription = null,
                        tint = AccentTeal,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            // Dark overlay with timestamp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0xCC000000))
                    .padding(4.dp)
            ) {
                Text(
                    text = timeStr,
                    color = Color.White,
                    fontSize = 9.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                    lineHeight = 12.sp
                )
            }
        }
    }
}

@Composable
fun CommandItem(
    icon: ImageVector,
    title: String,
    desc: String,
    statusText: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(AccentTeal.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = AccentTeal)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 15.sp)
            Text(text = desc, color = LightText, fontSize = 12.sp)
            if (!statusText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Output: $statusText",
                    color = if (statusText.lowercase().contains("error")) RedAlert else AccentTeal,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LightText)
    }
}

// ==========================================
// 4. SCHEDULE RESTRICTION SCREEN
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleRestrictionScreen() {
    var bedtimeStart by remember { mutableStateOf(21f) } // 9 PM
    var bedtimeEnd by remember { mutableStateOf(6f) } // 6 AM
    
    var restrictionEnabled by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Bedtime Screen Lock Rules", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)
                Switch(
                    checked = restrictionEnabled,
                    onCheckedChange = { restrictionEnabled = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = AccentTeal)
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Text(
                        text = "Specify bedtime lock hours. Target device screen will block completely during these restricted times.",
                        color = LightText,
                        fontSize = 13.sp
                    )

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Lock Starts", fontWeight = FontWeight.Bold, color = DarkText)
                            val startHour = bedtimeStart.toInt()
                            Text(String.format("%02d:00 PM", if (startHour > 12) startHour - 12 else startHour), color = AccentTeal, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = bedtimeStart,
                            onValueChange = { bedtimeStart = it },
                            valueRange = 18f..23f,
                            enabled = restrictionEnabled,
                            colors = SliderDefaults.colors(activeTrackColor = AccentTeal, thumbColor = AccentTeal)
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Lock Ends", fontWeight = FontWeight.Bold, color = DarkText)
                            val endHour = bedtimeEnd.toInt()
                            Text(String.format("%02d:00 AM", endHour), color = AccentTeal, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = bedtimeEnd,
                            onValueChange = { bedtimeEnd = it },
                            valueRange = 4f..10f,
                            enabled = restrictionEnabled,
                            colors = SliderDefaults.colors(activeTrackColor = AccentTeal, thumbColor = AccentTeal)
                        )
                    }

                    if (restrictionEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LightWarningBg, RoundedCornerShape(6.dp))
                                .border(1.dp, YellowWarning, RoundedCornerShape(6.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "Rule active: Screen will lock from ${bedtimeStart.toInt() - 12}:00 PM to ${bedtimeEnd.toInt()}:00 AM daily.",
                                color = DarkWarning,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

// ==========================================
// 5. STATISTICS SCREEN (CANVAS CHARTS)
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen() {
    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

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
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // ── Real analytics computed from the data already synced from the child ──
            val callsL = XshieldRepository.callsList
            val smsL = XshieldRepository.smsList
            val imL = XshieldRepository.instantMessagesList
            val webL = XshieldRepository.browserHistoryList
            val filesL = XshieldRepository.filesList
            val picsL = XshieldRepository.picturesList
            val appsL = XshieldRepository.appsList
            val contactsL = XshieldRepository.contactsList

            val a = remember(callsL.size, smsL.size, imL.size, webL.size, filesL.size, picsL.size, appsL.size, contactsL.size) {
                computeDeviceAnalytics(
                    callsL.toList(), smsL.toList(), imL.toList(), webL.toList(),
                    filesL.toList(), picsL.toList(), appsL.toList(), contactsL.size
                )
            }

            Text("Activity Analytics", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 18.sp)
            Text(
                "Computed live from the latest data synced from the child device.",
                color = LightText, fontSize = 11.sp
            )

            if (a.totalCalls + a.totalSms + a.totalNotifs + a.totalWeb + a.totalFiles == 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text("No data synced yet", color = DarkText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Pull down to refresh once the child device has synced.", color = LightText, fontSize = 12.sp)
                    }
                }
            }

            // Overview tiles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalyticsStatTile("Calls", a.totalCalls.toString(), AccentTeal, Modifier.weight(1f))
                AnalyticsStatTile("SMS", a.totalSms.toString(), PrimaryBlue, Modifier.weight(1f))
                AnalyticsStatTile("Notifs", a.totalNotifs.toString(), Color(0xFF9C27B0), Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnalyticsStatTile("Web visits", a.totalWeb.toString(), Color(0xFFFF9800), Modifier.weight(1f))
                AnalyticsStatTile("Files", a.totalFiles.toString(), Color(0xFF00838F), Modifier.weight(1f))
                AnalyticsStatTile("Talk-time", analyticsFormatMinutes(a.totalTalkSeconds), RedAlert, Modifier.weight(1f))
            }

            // Late-night activity safety alert
            if (a.lateNightCount > 0) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE)),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RedAlert.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).background(RedAlert.copy(alpha = 0.15f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Text("!", color = RedAlert, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                        Column {
                            Text("Late-night activity", color = RedAlert, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${a.lateNightCount} events between 11 PM and 5 AM (calls, SMS, notifications).",
                                color = Color.DarkGray, fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            AnalyticsBarCard("Top Callers (talk-time)", a.topCallers, AccentTeal) { analyticsFormatMinutes(it) }
            AnalyticsBarCard("Call Types", a.callTypeCounts, PrimaryBlue) { "$it" }
            AnalyticsBarCard("Top SMS Contacts (messages)", a.topSmsContacts, Color(0xFF9C27B0)) { "$it" }
            AnalyticsBarCard("Notifications by App", a.notifsPerApp, Color(0xFFFF9800)) { "$it" }
            AnalyticsBarCard("Top Websites (visits)", a.topDomains, Color(0xFF00838F)) { "$it" }

            // Activity by hour of day
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Activity by Hour of Day", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LightText)
                    Spacer(modifier = Modifier.height(12.dp))
                    HourlyActivityChart(a.hourly)
                }
            }

            AnalyticsBarCard("File Types", a.fileTypes, Color(0xFF607D8B)) { "$it" }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Analytics computation + charts (real data, no mock)
// ─────────────────────────────────────────────────────────────────────────────

private data class AnalyticsItem(val label: String, val value: Long)

private data class DeviceAnalytics(
    val totalCalls: Int,
    val totalSms: Int,
    val totalNotifs: Int,
    val totalWeb: Int,
    val totalFiles: Int,
    val totalPics: Int,
    val totalContacts: Int,
    val totalTalkSeconds: Long,
    val topCallers: List<AnalyticsItem>,
    val callTypeCounts: List<AnalyticsItem>,
    val topSmsContacts: List<AnalyticsItem>,
    val notifsPerApp: List<AnalyticsItem>,
    val topDomains: List<AnalyticsItem>,
    val hourly: IntArray,
    val fileTypes: List<AnalyticsItem>,
    val totalFileBytes: Long,
    val lateNightCount: Int
)

private fun analyticsHourOf(ts: Long): Int {
    if (ts <= 0L) return -1
    return try {
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = ts
        cal.get(java.util.Calendar.HOUR_OF_DAY)
    } catch (e: Exception) { -1 }
}

private fun analyticsHostOf(url: String): String {
    val u = url.trim()
    return try {
        val h = java.net.URI(u).host
        (h ?: u.substringAfter("//").substringBefore("/")).removePrefix("www.").ifBlank { u.take(24) }
    } catch (e: Exception) {
        u.substringAfter("//").substringBefore("/").removePrefix("www.").ifBlank { u.take(24) }
    }
}

private fun analyticsFormatMinutes(seconds: Long): String {
    if (seconds <= 0L) return "0m"
    val m = seconds / 60
    val h = m / 60
    return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
}

private fun computeDeviceAnalytics(
    calls: List<CallData>,
    sms: List<SmsData>,
    ims: List<InstantMessage>,
    web: List<BrowserHistoryRecord>,
    files: List<RemoteFile>,
    pics: List<PictureData>,
    apps: List<AppTarget>,
    contactsCount: Int
): DeviceAnalytics {
    val topCallers = calls
        .groupBy { it.name.ifBlank { it.number }.ifBlank { "Unknown" } }
        .map { (k, v) -> AnalyticsItem(k, v.sumOf { it.duration.toLongOrNull() ?: 0L }) }
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .take(6)

    val totalTalk = calls.sumOf { it.duration.toLongOrNull() ?: 0L }

    val callTypeCounts = listOf("Incoming", "Outgoing", "Missed", "Rejected").map { t ->
        AnalyticsItem(t, calls.count { it.type.equals(t, ignoreCase = true) }.toLong())
    }.filter { it.value > 0 }

    val topSmsContacts = sms
        .groupBy { it.name.ifBlank { it.number }.ifBlank { "Unknown" } }
        .map { (k, v) -> AnalyticsItem(k, v.size.toLong()) }
        .sortedByDescending { it.value }
        .take(6)

    val notifsPerApp = ims
        .groupBy { it.appName.ifBlank { it.packageName } }
        .map { (k, v) -> AnalyticsItem(k, v.size.toLong()) }
        .sortedByDescending { it.value }
        .take(6)

    val topDomains = web
        .groupBy { analyticsHostOf(it.url) }
        .map { (k, v) -> AnalyticsItem(k, v.size.toLong()) }
        .sortedByDescending { it.value }
        .take(6)

    val hourly = IntArray(24)
    fun bump(ts: Long) { val hh = analyticsHourOf(ts); if (hh in 0..23) hourly[hh]++ }
    calls.forEach { bump(it.timestamp) }
    sms.forEach { bump(it.timestamp) }
    ims.forEach { bump(it.timestamp) }

    val lateNight = (0..23).filter { it >= 23 || it < 5 }.sumOf { hourly[it] }

    val fileTypes = files
        .groupBy { it.type }
        .map { (k, v) -> AnalyticsItem(k, v.size.toLong()) }
        .sortedByDescending { it.value }
        .take(8)

    return DeviceAnalytics(
        totalCalls = calls.size,
        totalSms = sms.size,
        totalNotifs = ims.size,
        totalWeb = web.size,
        totalFiles = files.size,
        totalPics = pics.size,
        totalContacts = contactsCount,
        totalTalkSeconds = totalTalk,
        topCallers = topCallers,
        callTypeCounts = callTypeCounts,
        topSmsContacts = topSmsContacts,
        notifsPerApp = notifsPerApp,
        topDomains = topDomains,
        hourly = hourly,
        fileTypes = fileTypes,
        totalFileBytes = files.sumOf { it.size },
        lateNightCount = lateNight
    )
}

@Composable
private fun AnalyticsStatTile(label: String, value: String, color: Color, modifier: Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 14.dp, horizontal = 10.dp)) {
            Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            Text(label, color = LightText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AnalyticsBarCard(
    title: String,
    items: List<AnalyticsItem>,
    color: Color,
    valueFormatter: (Long) -> String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LightText)
            Spacer(modifier = Modifier.height(10.dp))
            if (items.isEmpty()) {
                Text("No data yet", color = LightText, fontSize = 12.sp)
            } else {
                val maxV = (items.maxOfOrNull { it.value } ?: 1L).coerceAtLeast(1L)
                items.forEach { item ->
                    AnalyticsBarRow(item.label, valueFormatter(item.value), item.value.toFloat() / maxV.toFloat(), color)
                }
            }
        }
    }
}

@Composable
private fun AnalyticsBarRow(label: String, valueText: String, fraction: Float, color: Color) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                label, color = DarkText, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            Text(valueText, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(7.dp)
                .background(color.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(fraction.coerceIn(0.03f, 1f)).height(7.dp)
                    .background(color, RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun HourlyActivityChart(hourly: IntArray) {
    val maxV = (hourly.maxOrNull() ?: 1).coerceAtLeast(1)
    Canvas(modifier = Modifier.fillMaxWidth().height(120.dp)) {
        val w = size.width
        val h = size.height
        val n = 24
        val gap = 3.dp.toPx()
        val barW = (w - gap * (n - 1)) / n
        for (i in 0 until n) {
            val frac = hourly[i].toFloat() / maxV.toFloat()
            val barH = (h - 6.dp.toPx()) * frac
            val x = i * (barW + gap)
            val y = h - barH
            val col = if (i >= 23 || i < 5) RedAlert else AccentTeal
            drawRect(color = col, topLeft = Offset(x, y), size = Size(barW, barH))
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("12 AM", color = LightText, fontSize = 9.sp)
        Text("6", color = LightText, fontSize = 9.sp)
        Text("12 PM", color = LightText, fontSize = 9.sp)
        Text("6", color = LightText, fontSize = 9.sp)
        Text("11 PM", color = LightText, fontSize = 9.sp)
    }
}

@Composable
fun LegendItem(color: Color, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .background(color, CircleShape)
        )
        Text(text = text, fontSize = 12.sp, color = DarkText, fontWeight = FontWeight.Bold)
    }
}

// ==========================================
// 6. CONTACTS SCREEN
// ==========================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen() {
    val contacts = XshieldRepository.contactsList
    var isRefreshing by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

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
            Text("Target Address Book", fontWeight = FontWeight.Bold, color = DarkText, fontSize = 16.sp)

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (contacts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("No contacts synced yet", color = LightText, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(contacts) { contact ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(AccentTeal.copy(alpha = 0.1f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val firstChar = if (contact.first.isNotEmpty()) contact.first.first().toString() else "?"
                                    Text(
                                        text = firstChar,
                                        color = AccentTeal,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = contact.first, fontWeight = FontWeight.Bold, color = DarkText, fontSize = 14.sp)
                                    Text(text = contact.second, color = LightText, fontSize = 12.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .background(Color(0xFFE8F5E9), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Synced", color = Color(0xFF2E7D32), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            Divider(color = BorderColor, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
    }
}