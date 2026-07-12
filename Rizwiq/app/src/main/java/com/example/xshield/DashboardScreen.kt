package com.example.xshield

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.xshield.ui.theme.*
import kotlinx.coroutines.launch
import androidx.compose.animation.core.*

data class ActivityLogItemData(
    val icon: ImageVector,
    val title: String,
    val subtitle: String,
    val time: String,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    selectedDevice: String,
    childDevices: List<String>,
    onDeviceSelected: (String) -> Unit,
    onAddDeviceClick: () -> Unit,
    onDeleteDevicePermanently: (String) -> Unit,
    onRemoveDeviceTemporarily: (String) -> Unit,
    onNavigateTo: (String) -> Unit,
    onServerToggle: (Boolean) -> Unit = {},
    onClearAllData: () -> Unit
) {
    val scrollState = rememberScrollState()
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    var isRefreshing by remember { mutableStateOf(false) }

    // Dynamic stats based on selected device
    val deviceBattery = XshieldRepository.deviceBattery.value
    val deviceNetwork = XshieldRepository.deviceNetwork.value
    val deviceAssembleMode = XshieldRepository.deviceAssembleMode.value
    val deviceBatteryColor = if (deviceBattery.contains("Charging", ignoreCase = true) || 
        (deviceBattery.filter { it.isDigit() }.toIntOrNull() ?: 100) > 30) Color(0xFF5CB85C) else Color(0xFFF0AD4E)

    val statsCalls = XshieldRepository.callsList.size.toString()
    val statsSms = XshieldRepository.smsList.size.toString()
    val statsGps = if (XshieldRepository.liveLatitude.value != 0.0) "Active" else "Standby"
    val statsPictures = XshieldRepository.picturesList.size.toString()

    val logs = remember(XshieldRepository.callsList.size, XshieldRepository.smsList.size, XshieldRepository.picturesList.size, XshieldRepository.instantMessagesList.size) {
        val list = mutableListOf<ActivityLogItemData>()
        XshieldRepository.callsList.forEach { c ->
            list.add(ActivityLogItemData(
                icon = Icons.Default.Call,
                title = "${c.type} Call - ${c.name} (${c.number})",
                subtitle = "Duration: ${c.duration}s",
                time = c.date,
                color = AccentTeal
            ))
        }
        XshieldRepository.smsList.forEach { s ->
            list.add(ActivityLogItemData(
                icon = Icons.Default.Message,
                title = "SMS ${s.type} - ${s.name} (${s.number})",
                subtitle = s.message,
                time = s.date,
                color = PrimaryBlue
            ))
        }
        XshieldRepository.picturesList.forEach { p ->
            list.add(ActivityLogItemData(
                icon = Icons.Default.Photo,
                title = "Photo Added",
                subtitle = p.info,
                time = p.date,
                color = RedAlert
            ))
        }
        XshieldRepository.instantMessagesList.forEach { m ->
            list.add(ActivityLogItemData(
                icon = Icons.Default.Forum,
                title = "${m.appName} message from ${m.sender}",
                subtitle = m.text,
                time = m.dateStr,
                color = Color(0xFF5865F2)
            ))
        }
        list.sortByDescending { it.time }
        if (list.isEmpty()) {
            listOf(
                ActivityLogItemData(Icons.Default.Sync, "No Activity Yet", "Waiting for data sync...", "", LightText)
            )
        } else {
            list.take(5)
        }
    }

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
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val liveCallState = XshieldRepository.activeCallState.value
            val liveCallNumber = XshieldRepository.activeCallNumber.value
            val liveCallName = XshieldRepository.activeCallName.value
            LiveCallBanner(state = liveCallState, number = liveCallNumber, name = liveCallName)

            // Device Summary Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(AccentTeal.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = "Device",
                                tint = AccentTeal,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            val friendlyName = XshieldRepository.deviceNamesMap[selectedDevice] ?: selectedDevice
                            Text(
                                text = friendlyName,
                                color = DarkText,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Target Device Connected • ${XshieldRepository.lastSyncTime.value}",
                                color = LightText,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val fsStatus = XshieldRepository.firestoreDebugStatus.value
                            Text(
                                text = "Firebase Sync: $fsStatus",
                                color = if (fsStatus.contains("Err", ignoreCase = true) || fsStatus.contains("failed", ignoreCase = true) || fsStatus.contains("not granted", ignoreCase = true)) RedAlert else AccentTeal,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val isOnline = XshieldRepository.deviceOnlineStatus.value == "online"
                        val statusText = if (isOnline) "ONLINE" else "OFFLINE"
                        val statusColor = if (isOnline) Color(0xFF5CB85C) else Color(0xFFC62828)
                        val statusBgColor = statusColor.copy(alpha = 0.15f)

                        Box(
                            modifier = Modifier
                                .background(statusBgColor, RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Divider(color = BorderColor)

                    // Telemetry Details Grid
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TelemetryMiniItem(
                            icon = Icons.Default.BatteryChargingFull,
                            label = "Battery",
                            value = deviceBattery,
                            color = deviceBatteryColor
                        )
                        TelemetryMiniItem(
                            icon = Icons.Default.Wifi,
                            label = "Network",
                            value = deviceNetwork,
                            color = PrimaryBlue
                        )
                        TelemetryMiniItem(
                            icon = Icons.Default.LocationOn,
                            label = "GPS",
                            value = statsGps,
                            color = if (statsGps == "Active") RedAlert else LightText
                        )
                    }

                    Divider(color = BorderColor)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = "Assemble Mode",
                                tint = if (deviceAssembleMode) AccentTeal else LightText,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Assemble Mode",
                                    color = DarkText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (deviceAssembleMode) "Active Monitoring On" else "Standby Mode (Energy-Saving)",
                                    color = if (deviceAssembleMode) AccentTeal else LightText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        Switch(
                            checked = deviceAssembleMode,
                            onCheckedChange = { active -> XshieldRepository.setAssembleMode(active) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentTeal,
                                uncheckedThumbColor = Color.Gray,
                                uncheckedTrackColor = BorderColor
                            )
                        )
                    }

                    Divider(color = BorderColor)

                    // Share installer APK action button
                    val context = androidx.compose.ui.platform.LocalContext.current
                    var showShareDialog by remember { mutableStateOf(false) }
                    if (showShareDialog) {
                        ShareAgentDialog(onDismiss = { showShareDialog = false })
                    }
                    OutlinedButton(
                        onClick = { showShareDialog = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentTeal),
                        border = BorderStroke(1.dp, AccentTeal),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share System Health Monitor APK",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SHARE SYSTEM HEALTH MONITOR (APK)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // About Phone & Hardware Details Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(AccentTeal.copy(alpha = 0.1f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "System Info",
                                tint = AccentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = "Detailed Info and Specs",
                            color = DarkText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Divider(color = BorderColor)

                    // 1. Device Identifiers & Battery Overview
                    Text("Device & Battery", color = AccentTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HardwareInfoRow("Model Name", XshieldRepository.deviceModelNum.value)
                        HardwareInfoRow("Brand / Manufacturer", "${XshieldRepository.deviceBrand.value.uppercase()} (${XshieldRepository.deviceManufacturer.value})")
                        HardwareInfoRow("Battery Status", XshieldRepository.deviceBatteryStatus.value)
                        val rate = XshieldRepository.deviceChargingRate.value
                        HardwareInfoRow("Charging Current", if (rate == "N/A" || rate == "0 mA") "N/A" else rate)
                    }

                    Divider(color = BorderColor.copy(alpha = 0.5f))

                    // 2. Hardware Specs
                    Text("Processor & Storage", color = AccentTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HardwareInfoRow("CPU Platform", XshieldRepository.deviceCpu.value)
                        HardwareInfoRow("System RAM", "${XshieldRepository.deviceRamAvailable.value} free / ${XshieldRepository.deviceRamTotal.value} total")
                        HardwareInfoRow("Internal Storage", "${XshieldRepository.deviceStorageAvailable.value} free / ${XshieldRepository.deviceStorageTotal.value} total")
                    }

                    Divider(color = BorderColor.copy(alpha = 0.5f))

                    // 3. Software Details
                    Text("OS & Software Version", color = AccentTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HardwareInfoRow("OS Version", XshieldRepository.deviceOsVersion.value)
                        HardwareInfoRow("Android Version", XshieldRepository.deviceAndroidVersion.value)
                        HardwareInfoRow("Security Update", XshieldRepository.deviceSecurityUpdate.value)
                        HardwareInfoRow("Baseband Version", XshieldRepository.deviceBaseband.value)
                        HardwareInfoRow("Kernel Version", XshieldRepository.deviceKernel.value)
                    }

                    Divider(color = BorderColor.copy(alpha = 0.5f))

                    // 4. SIM & Telephony info
                    Text("SIM & Cellular Status", color = AccentTeal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HardwareInfoRow("SIM Slot 1 Status", XshieldRepository.deviceSim1Operator.value)
                        HardwareInfoRow("SIM Slot 1 Number", XshieldRepository.deviceSim1Number.value)
                        HardwareInfoRow("SIM Slot 1 IMEI", XshieldRepository.deviceSim1Imei.value)
                        HardwareInfoRow("SIM Slot 2 Status", XshieldRepository.deviceSim2Operator.value)
                        HardwareInfoRow("SIM Slot 2 Number", XshieldRepository.deviceSim2Number.value)
                        HardwareInfoRow("SIM Slot 2 IMEI", XshieldRepository.deviceSim2Imei.value)
                    }
                }
            }

            // Linked Target Devices Manager Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Linked Target Devices",
                            color = DarkText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .background(AccentTeal.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${childDevices.size} Linked",
                                color = AccentTeal,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Divider(color = BorderColor)

                    // Device List
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        childDevices.forEach { device ->
                            val isActive = device == selectedDevice
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDeviceSelected(device) },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isActive) AccentTeal.copy(alpha = 0.05f) else Color.Transparent
                                ),
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isActive) AccentTeal else BorderColor
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PhoneAndroid,
                                            contentDescription = null,
                                            tint = if (isActive) AccentTeal else LightText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Column {
                                            val friendlyName = XshieldRepository.deviceNamesMap[device] ?: device
                                            val status = XshieldRepository.deviceStatusesMap[device] ?: "offline"
                                            val isOnline = status == "online"
                                            Text(
                                                text = friendlyName,
                                                color = DarkText,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (isOnline) "Online • Active" else "Offline • Inactive",
                                                color = if (isOnline) AccentTeal else LightText,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val status = XshieldRepository.deviceStatusesMap[device] ?: "offline"
                                        val isOnline = status == "online"
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    if (isOnline) Color(0xFF5CB85C).copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.2f),
                                                    RoundedCornerShape(4.dp)
                                                )
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = if (isOnline) "ACTIVE" else "INACTIVE",
                                                color = if (isOnline) Color(0xFF2E7D32) else LightText,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        // Remove Device button
                                        // Disconnect Temporarily button
                                        IconButton(
                                            onClick = { onRemoveDeviceTemporarily(device) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.HighlightOff,
                                                contentDescription = "Disconnect Temporarily",
                                                tint = Color(0xFFF0AD4E),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(4.dp))

                                        // Delete Permanently button
                                        IconButton(
                                            onClick = { onDeleteDevicePermanently(device) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete Permanently",
                                                tint = RedAlert.copy(alpha = 0.8f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Link Device Button
                    Button(
                        onClick = onAddDeviceClick,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentTeal),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Link New Device",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LINK NEW DEVICE",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Local Network Web Server Card
            val isServerRunning by XshieldRepository.isServerRunning
            val serverPort = 8080
            var showCopiedToast by remember { mutableStateOf(false) }

            // Build real local URL when server is running
            val localIp = remember { LocalWebServer.getLocalIpAddress() }
            val generatedUrl = if (isServerRunning) {
                "http://$localIp:$serverPort/?auth=${XshieldRepository.secureToken}"
            } else ""

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Wifi,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Local Network Remote Access",
                                color = DarkText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = isServerRunning,
                            onCheckedChange = { enabled -> onServerToggle(enabled) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AccentTeal
                            )
                        )
                    }

                    Divider(color = BorderColor)

                    if (isServerRunning) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(Color(0xFF5CB85C), CircleShape)
                                )
                                Text(
                                    text = "LOCAL SERVER RUNNING ON PORT $serverPort",
                                    color = Color(0xFF2E7D32),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "Open the link below on any browser connected to the same Wi-Fi network to access the live monitoring dashboard:",
                                fontSize = 12.sp,
                                color = LightText
                            )

                            // URL Display Box
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(BackgroundGrey, RoundedCornerShape(6.dp))
                                    .border(1.dp, BorderColor, RoundedCornerShape(6.dp))
                                    .padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = generatedUrl,
                                        color = PrimaryBlue,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            if (generatedUrl.isNotBlank()) {
                                                clipboardManager.setText(AnnotatedString(generatedUrl))
                                                showCopiedToast = true
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy Link",
                                            tint = AccentTeal,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (showCopiedToast) {
                                Text(
                                    text = "✓ Link copied! Open it in any browser on the same Wi-Fi.",
                                    color = Color(0xFF2E7D32),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LaunchedEffect(showCopiedToast) {
                                    delay(2500)
                                    showCopiedToast = false
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            // Local Wi-Fi download link helper
                            val localIp = LocalWebServer.getLocalIpAddress()
                            val serverPort = 8080
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF2E7D32).copy(alpha = 0.08f), RoundedCornerShape(6.dp))
                                    .border(1.dp, Color(0xFF2E7D32).copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                    .padding(12.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Wi-Fi Install Guide for Child Device:",
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF2E7D32),
                                        fontSize = 12.sp
                                    )
                                    val ipApkUrl = "http://$localIp:$serverPort/childagent.apk?auth=${XshieldRepository.secureToken}"
                                    Text(
                                        text = "Open this link in the child's browser to download and install the agent directly:\n$ipApkUrl",
                                        fontSize = 11.sp,
                                        color = Color(0xFF2E7D32)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .background(Color.White)
                                        .border(1.dp, BorderColor, RoundedCornerShape(4.dp))
                                        .padding(4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCode2,
                                        contentDescription = "QR",
                                        tint = DarkText,
                                        modifier = Modifier.size(56.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tip: Open on Another Device",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DarkText
                                    )
                                    Text(
                                        text = "Copy the URL and paste it in your PC or tablet browser. Both devices must be on the same Wi-Fi network.",
                                        fontSize = 11.sp,
                                        color = LightText
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Turn on the server switch to start the built-in local web server. It will generate a real link you can open in any browser on the same Wi-Fi network — no internet required.",
                            fontSize = 12.sp,
                            color = LightText
                        )
                    }
                }
            }

            // Hostinger Cloud Storage Status Card
            val storageUsedGb = XshieldRepository.storageUsageGb.value
            val maxStorageGb = 25.0
            val storageProgress = (storageUsedGb / maxStorageGb).coerceIn(0.0, 1.0).toFloat()
            val remainingGb = maxStorageGb - storageUsedGb
            val isWarningActive = storageUsedGb >= 22.0
            
            var showClearAllConfirmation by remember { mutableStateOf(false) }

            if (showClearAllConfirmation) {
                AlertDialog(
                    onDismissRequest = { showClearAllConfirmation = false },
                    title = { Text(text = "Reset Server Storage?") },
                    text = { Text(text = "This will permanently delete all uploaded media files, logs, and devices from the Firebase databases. This action cannot be undone.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showClearAllConfirmation = false
                                onClearAllData()
                            }
                        ) {
                            Text(text = "RESET ALL", color = RedAlert)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showClearAllConfirmation = false }) {
                            Text(text = "CANCEL", color = DarkText)
                        }
                    }
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cloud,
                            contentDescription = "Hostinger Storage",
                            tint = PrimaryBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Hostinger Cloud Storage Status",
                            color = DarkText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Divider(color = BorderColor)

                    // Progress indicator
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Storage Used: ${String.format(java.util.Locale.US, "%.1f", storageUsedGb)} GB / 25.0 GB",
                                fontSize = 12.sp,
                                color = DarkText,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${(storageProgress * 100).toInt()}%",
                                fontSize = 12.sp,
                                color = LightText
                            )
                        }
                        LinearProgressIndicator(
                            progress = { storageProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (isWarningActive) RedAlert else AccentTeal,
                            trackColor = BorderColor
                        )
                    }

                    // Warning banner if storage used is >= 22 GB (<= 3 GB remaining)
                    if (isWarningActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(RedAlert.copy(alpha = 0.1f), RoundedCornerShape(6.dp))
                                .border(1.dp, RedAlert.copy(alpha = 0.3f), RoundedCornerShape(6.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Warning",
                                    tint = RedAlert,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "⚠️ STORAGE WARNING: Server storage is almost full",
                                        fontWeight = FontWeight.Bold,
                                        color = RedAlert,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = "${String.format(java.util.Locale.US, "%.1f", remainingGb)} GB remaining (Limit: 25.0 GB)",
                                        color = RedAlert.copy(alpha = 0.9f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    // Simulators for Warning testing
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Simulate:",
                            fontSize = 11.sp,
                            color = LightText,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        
                        // Set 18 GB button
                        Button(
                            onClick = { XshieldRepository.storageUsageGb.value = 18.0 },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (storageUsedGb == 18.0) AccentTeal else BorderColor,
                                contentColor = if (storageUsedGb == 18.0) Color.White else DarkText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("18.0 GB", fontSize = 10.sp)
                        }

                        // Set 23.5 GB button
                        Button(
                            onClick = { XshieldRepository.storageUsageGb.value = 23.5 },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (storageUsedGb == 23.5) RedAlert else BorderColor,
                                contentColor = if (storageUsedGb == 23.5) Color.White else DarkText
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("23.5 GB", fontSize = 10.sp)
                        }
                    }

                    Divider(color = BorderColor.copy(alpha = 0.5f))

                    // Reset button
                    Button(
                        onClick = { showClearAllConfirmation = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = RedAlert),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Reset",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "RESET SERVER STORAGE (CLEAR ALL)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Monitoring Stats Grid (Quick Navigation)
            Text(
                text = "Monitoring Overview",
                color = DarkText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    title = "Calls Logged",
                    count = statsCalls,
                    subtitle = "Last call: 5m ago",
                    icon = Icons.Default.Call,
                    color = AccentTeal,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("Calls") }
                )
                StatCard(
                    title = "SMS Tracked",
                    count = statsSms,
                    subtitle = "Last SMS: 2m ago",
                    icon = Icons.Default.Message,
                    color = PrimaryBlue,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("SMS") }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    title = "GPS Positions",
                    count = statsGps,
                    subtitle = "Last coordinate: Now",
                    icon = Icons.Default.LocationOn,
                    color = Color(0xFFF0AD4E),
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("Locations") }
                )
                StatCard(
                    title = "Pictures Captured",
                    count = statsPictures,
                    subtitle = "Last photo: 3h ago",
                    icon = Icons.Default.PhotoLibrary,
                    color = RedAlert,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("Pictures") }
                )
            }

            val statsFiles = XshieldRepository.filesList.size.toString()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatCard(
                    title = "File Explorer",
                    count = if (statsFiles == "0") "—" else statsFiles,
                    subtitle = "Browse device storage",
                    icon = Icons.Default.FolderOpen,
                    color = Color(0xFF00838F),
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("File Explorer") }
                )
                StatCard(
                    title = "Apps Installed",
                    count = XshieldRepository.appsList.size.toString(),
                    subtitle = "View & block apps",
                    icon = Icons.Default.Apps,
                    color = Color(0xFF6A1B9A),
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateTo("Apps") }
                )
            }

            // Recent Logs Feed Stream
            Text(
                text = "Recent Target Activity Log",
                color = DarkText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = WhiteSurface),
                shape = RoundedCornerShape(12.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    logs.forEachIndexed { index, item ->
                        ActivityLogItem(
                            icon = item.icon,
                            title = item.title,
                            subtitle = item.subtitle,
                            time = item.time,
                            color = item.color
                        )
                        if (index < logs.size - 1) {
                            Divider(color = BorderColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TelemetryMiniItem(
    icon: ImageVector,
    label: String,
    value: String,
    color: Color
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(90.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = LightText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = DarkText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatCard(
    title: String,
    count: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clickable(onClick = onClick)
            .border(1.dp, BorderColor, RoundedCornerShape(12.dp)),
        colors = CardDefaults.cardColors(containerColor = WhiteSurface),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = LightText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = count,
                color = DarkText,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                color = LightText,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun ActivityLogItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    time: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(color.copy(alpha = 0.1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = DarkText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = LightText,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = time,
            color = LightText,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun HardwareInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(text = label, color = LightText, fontSize = 12.sp, modifier = Modifier.width(130.dp))
        Text(
            text = value,
            color = DarkText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
fun LiveCallBanner(state: String, number: String, name: String) {
    if (state == "idle" || XshieldRepository.deviceOnlineStatus.value == "offline") return

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    val bgColor = if (state == "ringing") {
        Color(0xFFFFD54F) // Soft yellow/orange
    } else {
        Color(0xFF81C784) // Soft green
    }
    val fgColor = if (state == "ringing") {
        Color(0xFF5D4037)
    } else {
        Color(0xFF1B5E20)
    }
    val text = if (state == "ringing") {
        "📞 Incoming Call Ringing: ${if (name.isNotEmpty()) "$name ($number)" else number}"
    } else {
        "🟢 Active Call in Progress: ${if (name.isNotEmpty()) "$name ($number)" else number}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor.copy(alpha = alpha)),
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Call,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = text,
                color = fgColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
