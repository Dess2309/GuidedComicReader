package com.example.guidedcomic

import android.content.Context

data class ReadingProgress(
    val pageIndex: Int = 0,
    val panelIndex: Int = 0,
    val totalPages: Int = 1
) {
    val fraction: Float
        get() = if (totalPages <= 1) 0f else ((pageIndex + 1).toFloat() / totalPages).coerceIn(0f, 1f)
}

object ReadingProgressManager {

    private const val PREFS = "reading_progress_prefs"

    fun saveProgress(
        context: Context,
        comicKey: String,
        pageIndex: Int,
        panelIndex: Int,
        totalPages: Int
    ) {
        val value = "$pageIndex,$panelIndex,$totalPages"
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(comicKey, value)
            .apply()
    }

    fun getProgress(context: Context, comicKey: String): ReadingProgress? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(comicKey, null) ?: return null
        val parts = raw.split(",")
        if (parts.size != 3) return null
        return ReadingProgress(
            pageIndex = parts[0].toIntOrNull() ?: 0,
            panelIndex = parts[1].toIntOrNull() ?: 0,
            totalPages = parts[2].toIntOrNull() ?: 1
        )
    }
}
