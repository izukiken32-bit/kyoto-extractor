package com.kyotoextractor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF10131B)
private val Panel = Color(0xFF1A202C)
private val Cyan = Color(0xFF79DCE8)
private val Muted = Color(0xFFA4ADBE)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { KyotoApp() }
    }
}

@Composable
private fun KyotoApp() {
    var selected by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan,
        background = Ink,
        surface = Panel,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Ink,
            bottomBar = {
                NavigationBar(containerColor = Panel) {
                    val items = listOf("Home", "Scan", "Recovered", "Settings")
                    val icons = listOf(Icons.Rounded.Home, Icons.Rounded.FolderOpen,
                        Icons.Rounded.Movie, Icons.Rounded.Settings)
                    items.forEachIndexed { index, label ->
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
                modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("KYOTO / EXTRACTOR", color = Cyan, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text(
                    when (selected) {
                        1 -> "Scan downloads"
                        2 -> "Recovered episodes"
                        3 -> "Settings"
                        else -> "Your downloads,\nunder inspection."
                    },
                    fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold
                )
                when (selected) {
                    0 -> HomeContent(onScan = { selected = 1 })
                    1 -> ScanContent()
                    2 -> InfoCard("Nothing recovered yet",
                        "Run a scan first. Only validated, complete and unprotected media will appear here.")
                    else -> InfoCard("Storage and permissions",
                        "Folder access and optional Shizuku configuration will be added in the next development stage.")
                }
            }
        }
    }
}

@Composable
private fun HomeContent(onScan: () -> Unit) {
    InfoCard("Safe recovery",
        "Kyoto Extractor inspects download fragments and metadata. It never renames EXO files blindly or changes your originals.")
    Button(
        onClick = onScan,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
    ) { Text("Start a download scan", fontWeight = FontWeight.Bold) }
    InfoCard("Recovery status", "No scan has been run yet.")
}

@Composable
private fun ScanContent() {
    InfoCard("Ready to scan",
        "The scanner is being built. Folder selection, numbered-folder discovery and EXO metadata inspection are the next milestone.")
    Text("Expected source", color = Muted, fontSize = 12.sp)
    Text("Android/data/com.kyotoplayer/files/downloads/",
        color = Color.White, fontSize = 13.sp)
    Text("Original files are read-only.", color = Cyan, fontSize = 13.sp)
}

@Composable
private fun InfoCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(body, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        }
    }
}
