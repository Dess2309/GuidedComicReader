package com.example.guidedcomic

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                ComicAppRoot()
            }
        }
    }
}

@Composable
fun ComicAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var library by remember { mutableStateOf<List<LibraryItem>>(emptyList()) }
    var activePages by remember { mutableStateOf<List<ComicPage>>(emptyList()) }
    var statusText by remember { mutableStateOf<String?>(null) }

    var activeComicKey by remember { mutableStateOf<String?>(null) }
    var initialProgress by remember { mutableStateOf(ReadingProgress()) }
    var progressRefreshTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        LibraryManager.getSavedFolderUri(context)?.let { savedUri ->
            statusText = "Escaneando biblioteca..."
            library = LibraryManager.scanLibrary(context, savedUri)
            statusText = null
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            LibraryManager.saveFolderUri(context, uri)
            scope.launch {
                statusText = "Escaneando biblioteca y extrayendo portadas..."
                library = LibraryManager.scanLibrary(context, uri)
                statusText = null
            }
        }
    }

    BackHandler(enabled = activePages.isNotEmpty()) {
        activePages = emptyList()
        activeComicKey = null
        progressRefreshTrigger++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E10))
    ) {
        when {
            statusText != null -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(color = Color(0xFFE62429))
                    Spacer(Modifier.height(12.dp))
                    Text(statusText ?: "", color = Color.White)
                }
            }
            activePages.isNotEmpty() -> {
                GuidedComicViewer(
                    pages = activePages,
                    initialPage = initialProgress.pageIndex,
                    initialPanel = initialProgress.panelIndex,
                    onProgressChanged = { pageIdx, panelIdx ->
                        activeComicKey?.let { key ->
                            ReadingProgressManager.saveProgress(
                                context = context,
                                comicKey = key,
                                pageIndex = pageIdx,
                                panelIndex = panelIdx,
                                totalPages = activePages.size
                            )
                        }
                    }
                )
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Mi Biblioteca",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White
                        )
                        Button(
                            onClick = { folderPicker.launch(null) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE62429))
                        ) {
                            Text(if (library.isEmpty()) "Elegir carpeta" else "Cambiar carpeta")
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    if (library.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "Selecciona la carpeta donde guardas tus .cbz y .cbr",
                                color = Color.Gray
                            )
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 115.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(library) { item ->
                                val comicKey = item.uri.toString()
                                val saved = remember(comicKey, progressRefreshTrigger) {
                                    ReadingProgressManager.getProgress(context, comicKey)
                                }

                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF1A1A1E))
                                        .clickable {
                                            scope.launch {
                                                statusText = "Abriendo y detectando viñetas..."
                                                activeComicKey = comicKey
                                                initialProgress = saved ?: ReadingProgress()
                                                val ext = if (item.isCbr) ".cbr" else ".cbz"
                                                activePages = ComicArchiveExtractor.extractComic(
                                                    context,
                                                    item.uri,
                                                    item.title + ext
                                                )
                                                statusText = null
                                            }
                                        }
                                        .padding(6.dp)
                                ) {
                                    Box {
                                        AsyncImage(
                                            model = item.coverFile,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.66f)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.DarkGray)
                                        )
                                        if (saved != null && saved.fraction > 0f) {
                                            LinearProgressIndicator(
                                                progress = { saved.fraction },
                                                color = Color(0xFFE62429),
                                                trackColor = Color.Black.copy(alpha = 0.6f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = item.title,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
