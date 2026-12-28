package com.example.guidedcomic

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

@Composable
fun GuidedComicViewer(
    pages: List<ComicPage>,
    initialPage: Int = 0,
    initialPanel: Int = 0,
    spotlightEnabled: Boolean = true,
    onProgressChanged: (pageIndex: Int, panelIndex: Int) -> Unit = { _, _ -> }
) {
    val safeInitialPage = initialPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val safeInitialPanel = initialPanel.coerceIn(
        0,
        (pages.getOrNull(safeInitialPage)?.panels?.lastIndex ?: 0).coerceAtLeast(0)
    )

    var pageIndex by remember { mutableIntStateOf(safeInitialPage) }
    var panelIndex by remember { mutableIntStateOf(safeInitialPanel) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(pageIndex, panelIndex) {
        onProgressChanged(pageIndex, panelIndex)
    }

    if (pages.isEmpty()) return

    val currentPage = pages[pageIndex]
    val currentPanel = currentPage.panels.getOrElse(panelIndex) { ComicPanel(0f, 0f, 1f, 1f) }

    val targetScale = (1f / maxOf(currentPanel.w, currentPanel.h)).coerceIn(1f, 4.5f)
    val panelCenterX = currentPanel.x + currentPanel.w / 2f
    val panelCenterY = currentPanel.y + currentPanel.h / 2f

    val targetTranslationX = (0.5f - panelCenterX) * containerSize.width * targetScale
    val targetTranslationY = (0.5f - panelCenterY) * containerSize.height * targetScale

    val animSpec = spring<Float>(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow)
    val scale by animateFloatAsState(targetScale, animSpec, label = "scale")
    val tx by animateFloatAsState(targetTranslationX, animSpec, label = "tx")
    val ty by animateFloatAsState(targetTranslationY, animSpec, label = "ty")

    fun next() {
        if (panelIndex < currentPage.panels.lastIndex) {
            panelIndex++
        } else if (pageIndex < pages.lastIndex) {
            pageIndex++
            panelIndex = 0
        }
    }

    fun prev() {
        if (panelIndex > 0) {
            panelIndex--
        } else if (pageIndex > 0) {
            pageIndex--
            panelIndex = pages[pageIndex].panels.lastIndex
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
            .pointerInput(pages, pageIndex, panelIndex) {
                detectTapGestures { offset ->
                    if (offset.x > size.width * 0.5f) next() else prev()
                }
            }
            .pointerInput(pages, pageIndex, panelIndex) {
                var totalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { totalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> totalDrag += dragAmount },
                    onDragEnd = {
                        if (totalDrag < -80f) next()
                        else if (totalDrag > 80f) prev()
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = tx
                    translationY = ty
                }
        ) {
            AsyncImage(
                model = currentPage.file,
                contentDescription = "Página ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )

            if (spotlightEnabled && targetScale > 1.05f) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    drawRect(color = Color.Black.copy(alpha = 0.65f))
                    drawRect(
                        color = Color.Transparent,
                        topLeft = Offset(currentPanel.x * size.width, currentPanel.y * size.height),
                        size = Size(currentPanel.w * size.width, currentPanel.h * size.height),
                        blendMode = BlendMode.Clear
                    )
                }
            }
        }

        Text(
            text = "Pág ${pageIndex + 1}/${pages.size}  •  Viñeta ${panelIndex + 1}/${currentPage.panels.size}",
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 12.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
                .background(Color.Black.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}
