package com.example.xshield

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.xshield.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun HostingerImagePreview(
    fileId: Int,
    token: String,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(fileId) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(fileId) { mutableStateOf(true) }
    var hasError by remember(fileId) { mutableStateOf(false) }

    LaunchedEffect(fileId, token) {
        if (token.isEmpty()) {
            isLoading = false
            hasError = true
            return@LaunchedEffect
        }
        isLoading = true
        hasError = false
        withContext(Dispatchers.IO) {
            try {
                val url = java.net.URL("https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=preview&token=$token")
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

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (isLoading) {
            CircularProgressIndicator(color = AccentTeal)
        } else if (hasError || bitmap == null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.BrokenImage, contentDescription = "Error", tint = LightText, modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(8.dp))
                Text("Failed to load preview", color = LightText, fontSize = 12.sp)
            }
        } else {
            Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Preview Image",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}

@Composable
fun HostingerVideoPreview(
    fileId: Int,
    token: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    val uri = Uri.parse("https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=preview&token=$token")
                    setVideoURI(uri)
                    
                    val mediaController = MediaController(ctx)
                    mediaController.setAnchorView(this)
                    setMediaController(mediaController)
                    
                    setOnPreparedListener { mp -> mp.isLooping = true }
                    setOnErrorListener { _, _, _ ->
                        Toast.makeText(context, "Error playing video preview", Toast.LENGTH_SHORT).show()
                        true
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun HostingerAudioPreview(
    fileId: Int,
    token: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var isPrepared by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableStateOf(0) }
    var duration by remember { mutableStateOf(0) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (isPlaying && mediaPlayer != null) {
                currentPosition = mediaPlayer?.currentPosition ?: 0
                delay(500)
            }
        }
    }

    DisposableEffect(fileId, token) {
        onDispose {
            mediaPlayer?.release()
            mediaPlayer = null
        }
    }

    fun playAudio() {
        if (mediaPlayer == null) {
            isLoading = true
            val mp = MediaPlayer()
            try {
                val uri = Uri.parse("https://skillsupriselab.com/kss/download.php?file_id=$fileId&version=preview&token=$token")
                mp.setDataSource(context, uri)
                mp.setOnPreparedListener {
                    isPrepared = true
                    isLoading = false
                    duration = it.duration
                    it.start()
                    isPlaying = true
                }
                mp.setOnCompletionListener {
                    isPlaying = false
                    currentPosition = 0
                }
                mp.setOnErrorListener { _, _, _ ->
                    isLoading = false
                    Toast.makeText(context, "Error playing audio", Toast.LENGTH_SHORT).show()
                    true
                }
                mp.prepareAsync()
                mediaPlayer = mp
            } catch (e: Exception) {
                e.printStackTrace()
                isLoading = false
                Toast.makeText(context, "Failed to initialize player", Toast.LENGTH_SHORT).show()
            }
        } else {
            if (isPrepared) {
                if (isPlaying) {
                    mediaPlayer?.pause()
                    isPlaying = false
                } else {
                    mediaPlayer?.start()
                    isPlaying = true
                }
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
                onClick = { playAudio() },
                enabled = !isLoading,
                modifier = Modifier.size(48.dp).background(AccentTeal, CircleShape)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isPlaying) "Playing Preview" else if (isLoading) "Loading..." else "Audio Preview Available",
                    color = DarkText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                
                if (isPrepared && duration > 0) {
                    val progress = currentPosition.toFloat() / duration.toFloat()
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), color = AccentTeal, trackColor = BorderColor)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(currentPosition), color = LightText, fontSize = 10.sp)
                        Text(formatDuration(duration), color = LightText, fontSize = 10.sp)
                    }
                } else {
                    Text("Tap play to stream audio preview securely.", color = LightText, fontSize = 11.sp)
                }
            }
        }
    }
}

private fun formatDuration(ms: Int): String {
    val sec = (ms / 1000) % 60
    val min = (ms / 1000) / 60
    return String.format(Locale.getDefault(), "%02d:%02d", min, sec)
}
