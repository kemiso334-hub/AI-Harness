package com.aikarrar.app.shialibrary

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun ShiaLibraryScreen() {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Shia Library (scaffold)", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Foundation only. Indexing shiabooks.net and downloads are pending.")
    }
}
