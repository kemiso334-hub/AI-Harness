package com.aikarrar.app.shialibrary

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ShiaLibraryScreen() {
    var status by remember { mutableStateOf("جاهز") }
    var books by remember { mutableStateOf<List<ShiaLibraryScraper.ScrapedBook>>(emptyList()) }
    var sectionId by remember { mutableStateOf("30") }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Shia Library Manager", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = sectionId, onValueChange = { sectionId = it }, label = { Text("رقم القسم (catid)") })
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            status = "جاري جلب الفهرس..."
            // run in background via LaunchedEffect? use a simple thread
            Thread {
                val s = sectionId.toIntOrNull() ?: 30
                val res = ShiaLibraryScraper.scrapeSection(s)
                books = res
                status = "تم جلب ${res.size} كتاب"
            }.start()
        }) { Text("جلب فهرس القسم") }
        Spacer(Modifier.height(8.dp))
        Text(status)
        Spacer(Modifier.height(8.dp))
        Text("الكتب: ${books.size}")
        books.take(20).forEach { b ->
            Text("- ${b.title} (id=${b.id})")
        }
    }
}
