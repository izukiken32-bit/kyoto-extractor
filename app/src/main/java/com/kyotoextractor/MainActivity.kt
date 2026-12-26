package com.kyotoextractor

import android.content.ContentValues
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File
import java.util.Locale

private val Ink = Color(0xFF10131B)
private val Panel = Color(0xFF1A202C)
private val Cyan = Color(0xFF79DCE8)
private val Muted = Color(0xFFA4ADBE)
private const val SHIZUKU_REQUEST = 701
private const val DOWNLOADS_PATH = "/storage/emulated/0/Android/data/com.kyotoplayer/files/downloads"

private data class FoundFile(val path: String, val name: String, val bytes: Long, val status: String) {
    val sizeLabel: String
        get() = if (bytes >= 1024L * 1024L) String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
        else String.format(Locale.US, "%.1f KB", bytes / 1024.0)
}

class MainActivity : ComponentActivity() {
    private var fileService: IFileService? = null
    private val files = mutableStateListOf<FoundFile>()
    private val status = mutableStateOf("Shizuku connection not checked yet.")
    private val busy = mutableStateOf(false)
    private val savedCount = mutableIntStateOf(0)
    private lateinit var userServiceArgs: Shizuku.UserServiceArgs

    private val serviceConnection = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: android.os.IBinder) {
            fileService = IFileService.Stub.asInterface(service)
            status.value = try { fileService?.accessStatus() ?: "Service unavailable." }
            catch (e: Exception) { "Connected, but folder check failed: ${e.message}" }
        }
        override fun onServiceDisconnected(name: ComponentName) {
            fileService = null
            status.value = "Shizuku service disconnected. Reconnect to scan."
        }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_REQUEST) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) bindFileService()
            else status.value = "Shizuku permission was not granted."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        userServiceArgs = Shizuku.UserServiceArgs(ComponentName(this, KyotoUserService::class.java))
            .tag("kyoto-extractor-files-v1")
            .version(1)
            .daemon(false)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        setContent {
            var selected by remember { mutableIntStateOf(0) }
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Cyan, background = Ink, surface = Panel,
                onBackground = Color.White, onSurface = Color.White
            )) {
                Scaffold(
                    containerColor = Ink,
                    bottomBar = {
                        NavigationBar(containerColor = Panel) {
                            val labels = listOf("Home", "Scan", "Saved", "Settings")
                            val icons = listOf(Icons.Rounded.Home, Icons.Rounded.FolderOpen,
                                Icons.Rounded.Movie, Icons.Rounded.Settings)
                            labels.forEachIndexed { index, label ->
                                NavigationBarItem(
                                    selected = selected == index,
                                    onClick = { selected = index },
                                    icon = { Icon(icons[index], contentDescription = label) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Column(
                        Modifier.fillMaxSize().padding(padding).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text("KYOTO / EXTRACTOR", color = Cyan, fontSize = 12.sp,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text(
                            when (selected) {
                                1 -> "Inspect downloads"
                                2 -> "Saved videos"
                                3 -> "Connection settings"
                                else -> "Your downloads, under inspection."
                            },
                            fontSize = 27.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold
                        )
                        when (selected) {
                            0 -> {
                                InfoCard("Read-only recovery",
                                    "Scan Kyoto Player's downloads folder, identify complete MP4 files, and export verified videos. Original cache files are never changed.")
                                Button(onClick = { selected = 1; connectAndScan() },
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)) {
                                    Text("Connect and scan", fontWeight = FontWeight.Bold)
                                }
                                InfoCard("Connection", status.value)
                                InfoCard("Export location", "Movies/Kyoto Extractor")
                            }
                            1 -> {
                                InfoCard("Source folder", DOWNLOADS_PATH)
                                InfoCard("Status", status.value)
                                Button(onClick = { connectAndScan() }, enabled = !busy.value,
                                    modifier = Modifier.fillMaxWidth()) {
                                    Text(if (busy.value) "Scanning…" else "Scan downloads")
                                }
                                if (files.isEmpty()) InfoCard("No results yet",
                                    "Connect Shizuku, grant permission, then scan. Cache fragments are listed separately and are not treated as ready-to-play videos.")
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(files.filter { it.status == "VALID_MP4" || it.status == "CACHE_FRAGMENT" }) { item ->
                                        FileCard(item, onExport = { exportVideo(item) })
                                    }
                                }
                            }
                            2 -> {
                                InfoCard("Exported this session", "${savedCount.intValue} video(s) saved to Movies/Kyoto Extractor.")
                                InfoCard("Where to find them", "Open your phone's Gallery or Files app and check Movies/Kyoto Extractor.")
                                InfoCard("Note", "The Saved tab tracks exports made during this app session. Your exported files remain in the phone's Movies folder.")
                            }
                            else -> {
                                InfoCard("Shizuku", status.value)
                                Button(onClick = { connectShizuku() }, modifier = Modifier.fillMaxWidth()) {
                                    Text("Connect / request Shizuku access")
                                }
                                InfoCard("Setup",
                                    "Install and start Shizuku first. On Android 11+, its wireless-debugging setup can be completed on-device. Then return here and approve Kyoto Extractor's permission request.")
                                InfoCard("Access limits",
                                    "Shizuku's ADB mode may still be blocked from Android/data on some Android builds. If your phone denies access, this app will report that rather than claiming the folder was scanned.")
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindFileService()
        }
    }

    private fun connectAndScan() {
        if (!Shizuku.pingBinder()) {
            status.value = "Shizuku is not running. Start Shizuku, then tap Connect and scan."
            return
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(SHIZUKU_REQUEST)
            status.value = "Waiting for Shizuku permission approval."
            return
        }
        if (fileService == null) bindFileService()
        lifecycleScope.launch {
            repeat(20) {
                if (fileService != null) {
                    scan()
                    return@launch
                }
                kotlinx.coroutines.delay(150)
            }
            if (fileService == null) status.value = "Shizuku permission is ready, but the file service did not connect."
        }
    }

    private fun connectShizuku() = connectAndScan()

    private fun bindFileService() {
        if (!Shizuku.pingBinder()) {
            status.value = "Shizuku is not running."
            return
        }
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
            status.value = "Connecting to the Shizuku file service…"
        } catch (e: Exception) {
            status.value = "Could not start Shizuku service: ${e.message}"
        }
    }

    private fun scan() {
        val service = fileService ?: run {
            status.value = "File service is not connected yet."
            return
        }
        busy.value = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) { service.scanDownloads().mapNotNull { raw ->
                    try {
                        val obj = JSONObject(raw)
                        val path = String(android.util.Base64.decode(obj.getString("path"), android.util.Base64.NO_WRAP))
                        val name = String(android.util.Base64.decode(obj.getString("name"), android.util.Base64.NO_WRAP))
                        FoundFile(path, name, obj.getLong("bytes"), obj.getString("status"))
                    } catch (_: Exception) { null }
                } }
                files.clear()
                files.addAll(result)
                val valid = result.count { it.status == "VALID_MP4" }
                val fragments = result.count { it.status == "CACHE_FRAGMENT" }
                status.value = "Scan complete: $valid validated MP4 file(s), $fragments .v3.exo cache fragment(s)."
            } catch (e: Exception) {
                status.value = "Scan failed: ${e.message ?: "folder access was denied"}"
            } finally {
                busy.value = false
            }
        }
    }

    private fun exportVideo(item: FoundFile) {
        val service = fileService ?: run {
            status.value = "Reconnect Shizuku before exporting."
            return
        }
        if (item.status != "VALID_MP4") return
        lifecycleScope.launch {
            busy.value = true
            var uri: android.net.Uri? = null
            try {
                withContext(Dispatchers.IO) {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, item.name)
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Kyoto Extractor")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                        ?: throw IllegalStateException("Android could not create the export file.")
                    val pipe = ParcelFileDescriptor.createPipe()
                    val copy = async(Dispatchers.IO) {
                        try { service.copyValidatedMp4(item.path, pipe[1]) }
                        finally { try { pipe[1].close() } catch (_: Exception) {} }
                    }
                    try {
                        val output = contentResolver.openOutputStream(uri!!)
                            ?: throw IllegalStateException("Could not open the export destination.")
                        output.use { out ->
                            ParcelFileDescriptor.AutoCloseInputStream(pipe[0]).use { input ->
                                input.copyTo(out, 64 * 1024)
                            }
                        }
                        copy.await()
                    } catch (e: Exception) {
                        try { pipe[0].close() } catch (_: Exception) {}
                        throw e
                    }
                    val complete = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                    contentResolver.update(uri!!, complete, null, null)
                }
                savedCount.intValue++
                status.value = "Saved ${item.name} to Movies/Kyoto Extractor."
            } catch (e: Exception) {
                uri?.let { contentResolver.delete(it, null, null) }
                status.value = "Export failed: ${e.message ?: "unknown error"}"
            } finally {
                busy.value = false
            }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        try { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) } catch (_: Exception) {}
        super.onDestroy()
    }
}

@androidx.compose.runtime.Composable
private fun InfoCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(body, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@androidx.compose.runtime.Composable
private fun FileCard(item: FoundFile, onExport: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.name, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text("${item.sizeLabel} • ${if (item.status == "VALID_MP4") "Complete MP4 verified" else "Cache fragment, not exportable"}",
                color = Muted, fontSize = 12.sp)
            if (item.status == "VALID_MP4") {
                Button(onClick = onExport, modifier = Modifier.fillMaxWidth(),
                    enabled = true, colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)) {
                    Text("Save to phone")
                }
            }
        }
    }
}
