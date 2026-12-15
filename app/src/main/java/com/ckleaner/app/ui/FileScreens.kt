package com.ckleaner.app.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ckleaner.app.core.FEntry
import com.ckleaner.app.core.FileTools
import com.ckleaner.app.core.Photos
import com.ckleaner.app.core.toSize
import com.ckleaner.app.core.toast
import kotlinx.coroutines.launch
import java.io.File

/**
 * One screen for every "find files → pick → act" feature.
 * [preselect] gets (index inside group, group size) and decides the default tick.
 */
@Composable
fun GroupedFileScreen(
    emptyText: String,
    grouped: Boolean,
    thumbs: Boolean,
    preselect: (Int, Int) -> Boolean,
    actionVerb: String,
    confirmText: String,
    loader: suspend (Context, (String) -> Unit) -> List<List<FEntry>>,
    action: suspend (Context, List<File>, (String) -> Unit) -> String
) = NeedsAllFiles {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<List<FEntry>>?>(null) }
    var progress by remember { mutableStateOf("খোঁজা হচ্ছে…") }
    var busy by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    val sel = remember { mutableStateMapOf<String, FEntry>() }

    LaunchedEffect(reload) {
        groups = null
        val r = loader(ctx) { progress = it }
        sel.clear()
        r.forEach { g -> g.forEachIndexed { i, e -> if (preselect(i, g.size)) sel[e.file.path] = e } }
        groups = r
    }

    val list = groups
    when {
        busy -> LoadingBox(progress)
        list == null -> LoadingBox(progress)
        list.isEmpty() -> EmptyBox(emptyText)
        else -> Column(Modifier.fillMaxSize()) {
            val all = list.flatten()
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${all.size} টি ফাইল • ${all.sumOf { it.size }.toSize()}",
                    Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium
                )
                TextButton(onClick = {
                    if (sel.size == all.size) sel.clear() else all.forEach { sel[it.file.path] = it }
                }) { Text(if (sel.size == all.size) "কোনোটাই না" else "সব বাছাই") }
            }
            LazyColumn(Modifier.weight(1f)) {
                list.forEachIndexed { gi, g ->
                    if (grouped) item(key = "h$gi") {
                        Text(
                            "গ্রুপ ${gi + 1} • ${g.size} টি • প্রতিটি ${g.first().size.toSize()}",
                            Modifier.padding(start = 12.dp, top = 12.dp, bottom = 2.dp),
                            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary
                        )
                    }
                    items(g, key = { it.file.path }) { e ->
                        FileRow(e.file, e.size, sel.containsKey(e.file.path), thumbs) {
                            if (sel.containsKey(e.file.path)) sel.remove(e.file.path) else sel[e.file.path] = e
                        }
                    }
                    if (grouped) item(key = "d$gi") { HorizontalDivider() }
                }
            }
            BottomAction(
                "$actionVerb — ${sel.size} টি (${sel.values.sumOf { it.size }.toSize()})",
                sel.isNotEmpty()
            ) { confirm = true }
        }
    }
    if (confirm) ConfirmDialog(
        "নিশ্চিত?", "${sel.size} টি ফাইল: $confirmText",
        onDismiss = { confirm = false }
    ) {
        confirm = false
        val files = sel.values.map { it.file }
        scope.launch {
            busy = true
            val msg = action(ctx, files) { progress = it }
            busy = false
            ctx.toast(msg)
            reload++
        }
    }
}

private val deleteAction: suspend (Context, List<File>, (String) -> Unit) -> String = { ctx, files, p ->
    p("মুছে ফেলা হচ্ছে…")
    "${FileTools.delete(ctx, files).toSize()} জায়গা খালি হয়েছে"
}

@Composable
fun LargeFilesScreen() = GroupedFileScreen(
    emptyText = "৫০ MB-র বেশি কোনো ফাইল নেই", grouped = false, thumbs = false,
    preselect = { _, _ -> false }, actionVerb = "মুছুন", confirmText = "স্থায়ীভাবে মুছে যাবে।",
    loader = { _, p -> listOf(FileTools.largeFiles(onProgress = p)).filter { it.isNotEmpty() } },
    action = deleteAction
)

@Composable
fun OldDownloadsScreen() = GroupedFileScreen(
    emptyText = "পুরনো কোনো ডাউনলোড নেই", grouped = false, thumbs = false,
    preselect = { _, _ -> false }, actionVerb = "মুছুন", confirmText = "স্থায়ীভাবে মুছে যাবে।",
    loader = { _, p -> listOf(FileTools.oldDownloads(onProgress = p)).filter { it.isNotEmpty() } },
    action = deleteAction
)

@Composable
fun DuplicatesScreen() = GroupedFileScreen(
    emptyText = "কোনো ডুপ্লিকেট নেই", grouped = true, thumbs = false,
    preselect = { i, _ -> i > 0 }, actionVerb = "মুছুন",
    confirmText = "মুছে যাবে। প্রতিটি গ্রুপে অন্তত একটি না-বাছাই রাখুন।",
    loader = { _, p -> FileTools.duplicates(p) },
    action = deleteAction
)

@Composable
fun SimilarPhotosScreen() = GroupedFileScreen(
    emptyText = "একই রকম কোনো ছবি নেই", grouped = true, thumbs = true,
    preselect = { i, _ -> i > 0 }, actionVerb = "মুছুন",
    confirmText = "ছবিগুলো মুছে যাবে। প্রতিটি গ্রুপের সবচেয়ে ভালো (বড়) ছবিটা রাখা হয়েছে।",
    loader = { ctx, p -> Photos.similar(ctx, p) },
    action = deleteAction
)

@Composable
fun OptimizeScreen() = GroupedFileScreen(
    emptyText = "অপ্টিমাইজ করার মতো বড় ছবি নেই", grouped = false, thumbs = true,
    preselect = { _, _ -> true }, actionVerb = "অপ্টিমাইজ",
    confirmText = "ছবি ছোট করে মূল ফাইলের জায়গায় রাখা হবে (২৫৬০px, ভালো মান)। আগের ভার্সন ফেরত আনা যাবে না।",
    loader = { ctx, p -> listOf(Photos.optimizable(ctx, onProgress = p)).filter { it.isNotEmpty() } },
    action = { ctx, files, p -> "${Photos.optimize(ctx, files, p).toSize()} জায়গা বাঁচানো হয়েছে" }
)
