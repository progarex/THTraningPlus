package dev.trainingplus

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.trainingplus.ui.JournalApp
import dev.trainingplus.ui.JournalViewModel

class MainActivity : ComponentActivity() {
    private val journal: JournalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { JournalApp(journal) }
    }

    override fun onStop() {
        journal.onBackground()
        super.onStop()
    }
}
