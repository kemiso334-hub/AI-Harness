package com.aikarrar.app.shialibrary

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LocalBook(
    val id: Long,
    val title: String,
    val author: String = "",
    val category: String = "",
    val path: String,
    val format: String = "pdf"
)

@Composable
fun ShiaLibraryScreen() {
    var books by remember { mutableStateOf<List<LocalBook>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var filterCategory by remember { mutableStateOf("الكل") }
    var showImport by remember { mutableStateOf(false) }

    val categories = listOf("الكل") + books.map { it.category }.distinct().filter { it.isNotEmpty() }

    val filtered = books.filter { b ->
        (query.isBlank() || b.title.contains(query, ignoreCase = true) || b.author.contains(query, ignoreCase = true)) &&
        (filterCategory == "الكل" || b.category == filterCategory)
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("مكتبة Shia", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("بحث: عنوان أو مؤلف") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { c ->
                FilterChip(selected = filterCategory == c, onClick = { filterCategory = c }, label = { Text(c) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Button(onClick = { showImport = true }) { Text("استيراد كتاب (PDF/أي صيغة)") }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Text("لا توجد كتب. استورد كتباً من جهازك.")
        } else {
            LazyColumn {
                items(filtered) { b ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.padding(12.dp)) {
                            Text(b.title, style = MaterialTheme.typography.titleMedium)
                            if (b.author.isNotEmpty()) Text("المؤلف: ${b.author}", style = MaterialTheme.typography.bodySmall)
                            if (b.category.isNotEmpty()) Text("القسم: ${b.category}", style = MaterialTheme.typography.bodySmall)
                            Text("الصيغة: ${b.format}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showImport) {
        AlertDialog(
            onDismissRequest = { showImport = false },
            title = { Text("استيراد كتاب") },
            text = { Text("استخدم SAF (Storage Access Framework) لاختيار ملف PDF/كتاب. (قيد التنفيذ)") },
            confirmButton = { Button(onClick = { showImport = false }) { Text("إغلاق") } }
        )
    }
}
EOF
echo done
