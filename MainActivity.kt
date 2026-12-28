// Agrega este estado junto a los otros en ComicAppRoot():
var errorMessage by remember { mutableStateOf<String?>(null) }

// En el clickable del ítem de la biblioteca:
val result = ComicArchiveExtractor.extractComic(
    context,
    item.uri,
    item.title + ext
)
result.onSuccess { pages ->
    activePages = pages
    errorMessage = null
}.onFailure { err ->
    errorMessage = err.message
    activeComicKey = null
}
statusText = null
