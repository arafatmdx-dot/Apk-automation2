package com.ckleaner.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ckleaner.app.core.AppsRepo
import com.ckleaner.app.core.DeviceInfo
import com.ckleaner.app.core.toSize
import com.ckleaner.app.core.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DeviceScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(DeviceInfo.read(ctx)) }
    var boosting by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) { delay(2000); info = withContext(Dispatchers.IO) { DeviceInfo.read(ctx) } }
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        items(info, key = { it.title }) { s ->
            Card(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text(s.title, fontWeight = FontWeight.Bold)
                    s.progress?.let {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                    }
                    s.rows.forEach { (k, v) -> StatRow(k, v) }
                    if (s.title == "RAM") Button(
                        enabled = !boosting,
                        onClick = {
                            scope.launch {
                                boosting = true
                                val freed = AppsRepo.ramBoost(ctx)
                                boosting = false
                                ctx.toast("RAM বুস্ট: ${freed.toSize()} খালি হয়েছে")
                            }
                        }
                    ) { Text(if (boosting) "বুস্ট হচ্ছে…" else "RAM বুস্ট") }
                }
            }
        }
    }
}
