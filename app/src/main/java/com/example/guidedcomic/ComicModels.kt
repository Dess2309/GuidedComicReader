package com.example.guidedcomic

import android.net.Uri
import java.io.File

data class ComicBook(
    val title: String,
    val uri: Uri,
    val isCbr: Boolean
)

/**
 * Coordenadas normalizadas (0.0 a 1.0) respecto al tamaño de la página.
 */
data class ComicPanel(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
)

data class ComicPage(
    val index: Int,
    val file: File,
    val panels: List<ComicPanel> = listOf(ComicPanel(0f, 0f, 1f, 1f))
)
