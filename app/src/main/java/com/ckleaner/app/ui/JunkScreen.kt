package com.ckleaner.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ckleaner.app.core.AppItem
import com.ckleaner.app.core.AppsRepo
import com.ckleaner.app.core.JunkGroup
import com.ckleaner.app.core.JunkScanner
import com.ckleaner.app.core.Perms
import com.ckleaner.app.core.toSize
import com.ckleaner.app.core.toast
import com.ckleaner.app.service.CacheCleanerService
import com.ckleaner.app.widget.CleanWidget
import kotlinx.coroutines.launch

@Composable
fun JunkScreen() = NeedsAllFiles {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<JunkGroup>?>(null) }
    var apps by remember { mutableStateOf<List<AppItem>>(emptyList()) }
    var progress by remember { mutableStateOf("স্ক্যান হচ্ছে…") }
    var reload by remember { mutableIntStateOf(0) }
    val sel = remember { mutableStateMapOf<String, Boolean>() }
    val finished by CacheCleanerService.finished.collectAsState()
    val hasUsage = rememberOnResume { Perms.hasUsage(ctx) }

    LaunchedEffect(reload, finished, hasUsage) {
        groups = null
        val g = JunkScanner.scan(ctx) { progress = it }
        if (hasUsage) { progress = "অ্যাপ ক্যাশ মাপা হচ্ছে…"; apps = AppsRepo.load(ctx, true) }
        sel.clear(); g.forEach { sel[it.id] = it.preselect }
        groups = g
    }

    val list = groups
    if (list == null) LoadingBox(progress) else JunkBody(list, apps, hasUsage, sel) {
        scope.launch {
            groups = null; progress = "মুছে ফেলা হচ্ছে…"
            val freed = JunkScanner.delete(ctx, it)
            ctx.toast("${freed.toSize()} জায়গা খালি হয়েছে")
            CleanWidget.updateAll(ctx)
            reload++
        }
    }
}

@Composable
private fun JunkBody(
    list: List<JunkGroup>,
    apps: List<AppItem>,
    hasUsage: Boolean,
    sel: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>,
    onClean: (List<com.ckleaner.app.core.FEntry>) -> Unit
) {
    val ctx = LocalContext.current

    val chosen = list.filter { sel[it.id] == true }
    val cacheApps = apps.filter { it.cacheBytes > 512 * 1024 }.sortedByDescending { it.cacheBytes }
    val appCache = cacheApps.sumOf { it.cacheBytes }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            item {
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("পাওয়া গেছে", style = MaterialTheme.typography.titleMedium)
                        Text(
                            (list.sumOf { it.total } + appCache).toSize(),
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("অ্যাপ ক্যাশ", fontWeight = FontWeight.Bold)
                        if (!hasUsage) {
                            Text("মাপতে Usage access দিন", style = MaterialTheme.typography.bodySmall)
                            OutlinedButton(onClick = { ctx.startActivity(Perms.usageIntent()) }) { Text("অনুমতি দিন") }
                        } else {
                            Text("${cacheApps.size} টি অ্যাপ • ${appCache.toSize()}", style = MaterialTheme.typography.bodySmall)
                            cacheApps.take(5).forEach { StatRow(it.label, it.cacheBytes.toSize()) }
                            Spacer(Modifier.height(6.dp))
                            Button(
                                enabled = cacheApps.isNotEmpty(),
                                onClick = {
                                    CacheCleanerService.start(
                                        ctx, cacheApps.map { it.pkg }, CacheCleanerService.Mode.CLEAR_CACHE
                                    )
                                }
                            ) { Text("সব অ্যাপের ক্যাশ অটো মুছুন") }
                            Text(
                                "Accessibility দিয়ে প্রতিটা অ্যাপের সেটিংসে গিয়ে নিজে থেকে \"Clear cache\" চাপবে।",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
            items(list, key = { it.id }) { g ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { sel[g.id] = sel[g.id] != true }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name, fontWeight = FontWeight.Bold)
                            Text("${g.items.size} টি • ${g.total.toSize()}", style = MaterialTheme.typography.bodySmall)
                            if (g.note.isNotEmpty()) Text(g.note, style = MaterialTheme.typography.bodySmall)
                        }
                        Checkbox(checked = sel[g.id] == true, onCheckedChange = { sel[g.id] = it })
                    }
                }
            }
            if (list.isEmpty()) item { Text("✨ ফাইলের জাঙ্ক নেই", Modifier.padding(16.dp)) }
        }
        BottomAction("ক্লিন করুন — ${chosen.sumOf { it.total }.toSize()}", chosen.isNotEmpty()) {
            onClean(chosen.flatMap { it.items })
        }
    }
}
