package com.ckleaner.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ckleaner.app.core.DeviceInfo
import com.ckleaner.app.core.toSize
import com.ckleaner.app.service.CacheCleanerService
import kotlinx.coroutines.delay

enum class Screen(val title: String) {
    Home("CKleaner"),
    Junk("জাঙ্ক ক্লিনার"),
    Large("বড় ফাইল"),
    Duplicates("ডুপ্লিকেট ফাইল"),
    OldDownloads("পুরনো ডাউনলোড"),
    Similar("একই রকম ছবি"),
    Optimize("ফটো অপ্টিমাইজার"),
    Apps("অ্যাপ ম্যানেজার"),
    Hibernate("হাইবারনেট"),
    Device("ফোনের অবস্থা"),
    Settings("সেটিংস ও শিডিউল")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CKleanerApp() {
    var screen by rememberSaveable { mutableStateOf(Screen.Home) }
    BackHandler(enabled = screen != Screen.Home) { screen = Screen.Home }
    val running by CacheCleanerService.status.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screen.title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    if (screen != Screen.Home) IconButton(onClick = { screen = Screen.Home }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "ফিরে যান")
                    }
                }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            running?.let {
                Card(Modifier.fillMaxWidth().padding(8.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(it, Modifier.weight(1f))
                        Button(onClick = { CacheCleanerService.stop() }) { Text("থামান") }
                    }
                }
            }
            Box(Modifier.weight(1f)) {
                when (screen) {
                    Screen.Home -> HomeScreen { screen = it }
                    Screen.Junk -> JunkScreen()
                    Screen.Large -> LargeFilesScreen()
                    Screen.Duplicates -> DuplicatesScreen()
                    Screen.OldDownloads -> OldDownloadsScreen()
                    Screen.Similar -> SimilarPhotosScreen()
                    Screen.Optimize -> OptimizeScreen()
                    Screen.Apps -> AppsScreen(hibernateMode = false)
                    Screen.Hibernate -> AppsScreen(hibernateMode = true)
                    Screen.Device -> DeviceScreen()
                    Screen.Settings -> SettingsScreen()
                }
            }
        }
    }
}

private data class Tile(val screen: Screen, val icon: ImageVector, val sub: String)

private val tiles = listOf(
    Tile(Screen.Junk, Icons.Filled.CleaningServices, "ক্যাশ, টেম্প, খালি ফোল্ডার"),
    Tile(Screen.Apps, Icons.Filled.Apps, "সাইজ, অব্যবহৃত, আনইনস্টল"),
    Tile(Screen.Large, Icons.Filled.FolderOpen, "৫০ MB-র বেশি"),
    Tile(Screen.Duplicates, Icons.Filled.ContentCopy, "হুবহু একই ফাইল"),
    Tile(Screen.Similar, Icons.Filled.PhotoLibrary, "বার্স্ট ও প্রায় একই ছবি"),
    Tile(Screen.Optimize, Icons.Filled.Compress, "ছবি ছোট করে জায়গা বাঁচান"),
    Tile(Screen.OldDownloads, Icons.Filled.Download, "৯০ দিনের পুরনো"),
    Tile(Screen.Hibernate, Icons.Filled.AcUnit, "ব্যাকগ্রাউন্ড অ্যাপ বন্ধ"),
    Tile(Screen.Device, Icons.Filled.PhoneAndroid, "RAM, CPU, ব্যাটারি"),
    Tile(Screen.Settings, Icons.Filled.Settings, "অটো ক্লিন, পারমিশন"),
)

@Composable
fun HomeScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    var st by remember { mutableStateOf(DeviceInfo.storage()) }
    var ram by remember { mutableStateOf(DeviceInfo.ram(ctx)) }
    LaunchedEffect(Unit) {
        while (true) { delay(3000); st = DeviceInfo.storage(); ram = DeviceInfo.ram(ctx) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        item {
            Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { st.pct / 100f }, modifier = Modifier.size(110.dp), strokeWidth = 10.dp
                        )
                        Text("${st.pct}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column {
                        Text("স্টোরেজ", style = MaterialTheme.typography.titleMedium)
                        Text("${st.used.toSize()} / ${st.total.toSize()}")
                        Spacer(Modifier.height(10.dp))
                        Text("RAM ${ram.pct}%", style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator(progress = { ram.pct / 100f }, modifier = Modifier.width(140.dp))
                        Text("${ram.free.toSize()} খালি", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button(
                onClick = { go(Screen.Junk) },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Icon(Icons.Filled.CleaningServices, null); Spacer(Modifier.width(8.dp)); Text("কুইক ক্লিন") }
            Spacer(Modifier.height(8.dp))
        }
        tiles.chunked(2).forEach { pair ->
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t ->
                        Card(Modifier.weight(1f).padding(vertical = 4.dp).clickable { go(t.screen) }) {
                            Column(Modifier.padding(14.dp)) {
                                Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.height(6.dp))
                                Text(t.screen.title, fontWeight = FontWeight.Bold)
                                Text(t.sub, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
