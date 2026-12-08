package com.aikarrar.app.shialibrary

data class ShiaBook(
    val id: Long,
    val title: String,
    val author: String? = null,
    val section: String? = null,
    val pageUrl: String,
    val volumes: List<ShiaVolume> = emptyList(),
    val description: String? = null
)

data class ShiaVolume(
    val index: Int,
    val title: String,
    val url: String,
    val sizeBytes: Long? = null
)
