package com.ckleaner.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ckleaner.app.core.Perms
import com.ckleaner.app.core.toast
import com.ckleaner.app.work.Scheduler

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    var days by remember { mutableIntStateOf(Scheduler.current(ctx)) }
    val allFiles = rememberOnResume { Perms.hasAllFiles(ctx) }
    val usage = rememberOnResume { Perms.hasUsage(ctx) }
    val acc = rememberOnResume { Perms.hasAccessibility(ctx) }
    val notif = rememberOnResume { Perms.hasNotifications(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("অটো ক্লিন শিডিউল", fontWeight = FontWeight.Bold)
                Text(
                    "নির্দিষ্ট সময় পরপর টেম্প ফাইল, থাম্বনেইল, খালি ফোল্ডার নিজে থেকে মুছবে এবং নোটিফিকেশন দেবে।",
                    style = MaterialTheme.typography.bodySmall
                )
                listOf(0 to "বন্ধ", 1 to "প্রতিদিন", 7 to "প্রতি সপ্তাহে").forEach { (d, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { days = d; Scheduler.set(ctx, d) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = days == d, onClick = { days = d; Scheduler.set(ctx, d) })
                        Text(label)
                    }
                }
                OutlinedButton(onClick = { Scheduler.cleanNow(ctx); ctx.toast("ব্যাকগ্রাউন্ডে ক্লিন শুরু হয়েছে") }) {
                    Text("এখনই অটো ক্লিন চালান")
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("পারমিশন", fontWeight = FontWeight.Bold)
                PermRow("সব ফাইল অ্যাক্সেস", "জাঙ্ক ও ফাইল মোছার জন্য", allFiles) {
                    if (Build.VERSION.SDK_INT >= 30) ctx.startActivity(Perms.allFilesIntent(ctx))
                    else legacy.launch(Perms.legacyStorage)
                }
                PermRow("Usage access", "অ্যাপের সাইজ, ক্যাশ, ব্যবহার", usage) { ctx.startActivity(Perms.usageIntent()) }
                PermRow("Accessibility", "অটো ক্যাশ ক্লিন ও হাইবারনেট", acc) { ctx.startActivity(Perms.accessibilityIntent()) }
                PermRow("নোটিফিকেশন", "অটো ক্লিনের ফলাফল জানাতে", notif) {
                    if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text("হোম স্ক্রিন উইজেট", fontWeight = FontWeight.Bold)
                Text(
                    "হোম স্ক্রিনে চেপে ধরে Widgets → CKleaner যোগ করুন। স্টোরেজ/RAM দেখাবে, \"ক্লিন\" চাপলে অটো ক্লিন হবে।",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun PermRow(title: String, sub: String, granted: Boolean, onGrant: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        if (granted) Text("✅ চালু") else Button(onClick = onGrant) { Text("চালু করুন") }
    }
}
