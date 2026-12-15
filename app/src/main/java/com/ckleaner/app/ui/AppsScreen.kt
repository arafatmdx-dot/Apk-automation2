package com.ckleaner.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ckleaner.app.core.AppItem
import com.ckleaner.app.core.AppsRepo
import com.ckleaner.app.core.daysAgo
import com.ckleaner.app.core.toSize
import com.ckleaner.app.service.CacheCleanerService

enum class AppSort(val label: String) {
    SIZE("সাইজ"), CACHE("ক্যাশ"), UNUSED("অব্যবহৃত"), USAGE("বেশি ব্যবহৃত"), NAME("নাম")
}

@Composable
fun AppsScreen(hibernateMode: Boolean) = NeedsUsage {
    val ctx = LocalContext.current
    var apps by remember { mutableStateOf<List<AppItem>?>(null) }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    val sel = remember { mutableStateMapOf<String, Boolean>() }
    val finished by CacheCleanerService.finished.collectAsState()

    val queue = remember { ArrayDeque<String>() }
    var step by remember { mutableIntStateOf(0) }
    val uninstaller = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { step++ }
    LaunchedEffect(step) {
        if (step == 0) return@LaunchedEffect
        val p = queue.removeFirstOrNull()
        if (p != null) uninstaller.launch(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:$p")).putExtra(Intent.EXTRA_RETURN_RESULT, true)
        ) else reload++
    }

    LaunchedEffect(showSystem, reload, finished) {
        apps = null
        apps = AppsRepo.load(ctx, showSystem)
        sel.clear()
    }

    val list = apps
    if (list == null) LoadingBox("অ্যাপের তথ্য আনা হচ্ছে…") else AppsBody(list, hibernateMode, sel, showSystem, { showSystem = !showSystem }) { pkgs ->
        queue.clear(); queue.addAll(pkgs); step++
    }
}

@Composable
private fun AppsBody(
    list: List<AppItem>,
    hibernateMode: Boolean,
    sel: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Boolean>,
    showSystem: Boolean,
    onToggleSystem: () -> Unit,
    onUninstall: (List<String>) -> Unit
) {
    val ctx = LocalContext.current
    var sort by rememberSaveable { mutableStateOf(if (hibernateMode) AppSort.USAGE else AppSort.SIZE) }

    val sorted = remember(list, sort) {
        when (sort) {
            AppSort.SIZE -> list.sortedByDescending { it.total }
            AppSort.CACHE -> list.sortedByDescending { it.cacheBytes }
            AppSort.UNUSED -> list.sortedBy { it.lastUsed }
            AppSort.USAGE -> list.sortedByDescending { it.fgTime }
            AppSort.NAME -> list.sortedBy { it.label.lowercase() }
        }
    }
    val chosen = sorted.filter { sel[it.pkg] == true }

    Column(Modifier.fillMaxSize()) {
        if (hibernateMode) Text(
            "বাছাই করা অ্যাপগুলো Force stop হবে — ব্যাকগ্রাউন্ডে চলা বন্ধ, ব্যাটারি ও RAM বাঁচবে। আবার খুললে স্বাভাবিকভাবে চলবে।",
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AppSort.entries.forEach { s ->
                FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text(s.label) })
            }
            FilterChip(selected = showSystem, onClick = onToggleSystem, label = { Text("সিস্টেম অ্যাপ") })
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${list.size} টি অ্যাপ • মোট ${list.sumOf { it.total }.toSize()}",
                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
            )
            TextButton(onClick = { if (chosen.isEmpty()) sorted.forEach { sel[it.pkg] = true } else sel.clear() }) {
                Text(if (chosen.isEmpty()) "সব বাছাই" else "বাতিল")
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            items(sorted, key = { it.pkg }) { a ->
                AppRow(a, sel[a.pkg] == true, onToggle = { sel[a.pkg] = sel[a.pkg] != true }) {
                    AppsRepo.openInfo(ctx, a.pkg)
                }
            }
        }
        if (chosen.isNotEmpty()) Surface(tonalElevation = 3.dp) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (hibernateMode) {
                    Button(modifier = Modifier.weight(1f), onClick = {
                        CacheCleanerService.start(ctx, chosen.map { it.pkg }, CacheCleanerService.Mode.FORCE_STOP)
                    }) { Text("হাইবারনেট (${chosen.size})") }
                } else {
                    Button(modifier = Modifier.weight(1f), onClick = {
                        onUninstall(chosen.map { it.pkg })
                    }) { Text("আনইনস্টল") }
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                        CacheCleanerService.start(ctx, chosen.map { it.pkg }, CacheCleanerService.Mode.CLEAR_CACHE)
                    }) { Text("ক্যাশ মুছুন") }
                    OutlinedButton(modifier = Modifier.weight(1f), onClick = {
                        CacheCleanerService.start(ctx, chosen.map { it.pkg }, CacheCleanerService.Mode.FORCE_STOP)
                    }) { Text("হাইবারনেট") }
                }
            }
        }
    }
}

@Composable
private fun AppRow(a: AppItem, checked: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(a.icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(a.label, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                "মোট ${a.total.toSize()} • ক্যাশ ${a.cacheBytes.toSize()}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                "শেষ ব্যবহার: ${daysAgo(a.lastUsed)} • ${a.fgTime / 60000} মিনিট",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun AppIcon(bmp: Bitmap?) {
    if (bmp != null) Image(bmp.asImageBitmap(), null, Modifier.size(44.dp))
    else Spacer(Modifier.size(44.dp))
}
