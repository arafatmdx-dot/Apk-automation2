package com.ckleaner.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.ckleaner.app.ui.CKleanerApp
import com.ckleaner.app.ui.CKleanerTheme
import com.ckleaner.app.work.Notifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifier.ensureChannel(this)
        setContent { CKleanerTheme { CKleanerApp() } }
    }
}
