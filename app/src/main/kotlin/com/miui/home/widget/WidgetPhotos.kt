package com.miui.home.widget

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.miui.home.BuildConfig
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.miui.home.model.Item
import com.miui.home.model.parsedIntent
import com.miui.home.ui.Interactions
import com.miui.home.ui.pressScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

private const val ALBUM = "open_home.photoAlbum"
private const val INDEX = "open_home.photoIndex"
private const val COVER = "stock.png"
private const val GALLERY_PACKAGE = "com.miui.gallery"
private const val GALLERY_QUERY_IMAGE = "content://com.miui.gallery.widget/maml/queryImage"
private val galleryAccessCache = ConcurrentHashMap<String, Boolean>()

internal val Item.photoIndex get() = parsedIntent()?.getIntExtra(INDEX, 0) ?: 0

internal val ThemeEditorAction.editsPhotos: Boolean
    get() = action == "com.miui.gallery.action.WIDGET_EDIT" &&
        uri?.let(Uri::parse)?.takeIf { it.isHierarchical }?.getQueryParameter("widgetType") == "custom"

internal fun preferNativeGalleryWidget(
    signatureMatches: Boolean,
    providerOpenAllowed: Boolean?,
): Boolean = signatureMatches || providerOpenAllowed == true

/** Check through official Android/Gallery APIs whether com.miui.gallery authorizes
 * this launcher to read and edit custom photo widgets natively. Falls back to the
 * local photo album only when Gallery rejects a non-platform signing key.
 */
internal fun Item.canUseNativeGalleryWidget(context: Context): Boolean {
    if (BuildConfig.FLAVOR != "system") return false
    val signatureMatches = runCatching {
        context.packageManager.checkSignatures(context.packageName, GALLERY_PACKAGE) ==
            PackageManager.SIGNATURE_MATCH
    }.getOrDefault(false)
    if (signatureMatches) return true
    val key = "$profile-$mamlLocalId"
    galleryAccessCache[key]?.let { return it }
    val size = parsedIntent()?.let { mamlSize(it) } ?: MamlSize(spanX, spanY)
    val widgetSize = "SIZE_${size.x}_${size.y}"
    val providerOpenAllowed = runCatching {
        val queryUri = Uri.parse(GALLERY_QUERY_IMAGE).buildUpon()
            .appendQueryParameter("widgetId", mamlLocalId)
            .appendQueryParameter("widgetType", "custom")
            .appendQueryParameter("widgetSize", widgetSize)
            .appendQueryParameter("inPicker", "0")
            .appendQueryParameter("forceRefreshNotified", "0")
            .appendQueryParameter("isFirstRequest", "1")
            .appendQueryParameter("queryId", "0")
            .build()
        val imageUri = context.contentResolver.query(
            queryUri, arrayOf("widgetImageInfo"), null, null, null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) null else {
                val col = cursor.getColumnIndex("widgetImageInfo")
                if (col >= 0) cursor.getString(col)?.takeIf(String::isNotBlank) else null
            }
        } ?: return@runCatching null
        val parsed = Uri.parse(imageUri)
        if (parsed.scheme != "content" || parsed.authority != "com.miui.gallery.widget") return@runCatching null
        val openUri = parsed.buildUpon()
            .appendQueryParameter("widgetId", mamlLocalId)
            .appendQueryParameter("w", "0")
            .appendQueryParameter("h", "0")
            .appendQueryParameter("widgetSize", widgetSize)
            .appendQueryParameter("inPicker", "0")
            .appendQueryParameter("widgetType", "custom")
            .build()
        context.contentResolver.openAssetFileDescriptor(openUri, "r")?.use { true } ?: false
    }.getOrElse { false }
    val allowed = preferNativeGalleryWidget(signatureMatches = false, providerOpenAllowed = providerOpenAllowed)
    if (providerOpenAllowed != null) galleryAccessCache[key] = allowed
    return allowed
}

internal fun Item.photoDirectory(context: Context) = File(context.filesDir, "widget_photos/$profile-$widgetId")

internal fun Item.photoAlbum(context: Context): File? {
    if (intent?.contains(ALBUM) != true) return null
    val id = parsedIntent()?.getStringExtra(ALBUM) ?: return null
    if (runCatching { UUID.fromString(id).toString() }.getOrNull() != id) return null
    return File(photoDirectory(context), id)
}

/** Each selection is private to one instance. A migrated preview stays
 * available until an entire new selection has been saved successfully.
 */
internal fun Item.widgetPhotos(context: Context): List<Uri> {
    val files = photoAlbum(context)?.listFiles().orEmpty().filter {
        it.isFile && (it.extension == "webp" || it.extension == "png")
    }
    if (files.isNotEmpty()) return files.sortedBy { it.name }.map(Uri::fromFile)
    return listOfNotNull(File(photoDirectory(context), COVER).takeIf { it.isFile }?.let(Uri::fromFile))
}

internal fun widgetPhoto(context: Context, uri: Uri, limit: Int, forEncoding: Boolean = false): Bitmap {
    val source = if (uri.scheme == "file") ImageDecoder.createSource(File(requireNotNull(uri.path)))
        else ImageDecoder.createSource(context.contentResolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        if (forEncoding) decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val size = info.size
        val scale = limit.toFloat() / maxOf(size.width, size.height)
        if (scale < 1f) {
            decoder.setTargetSize((size.width * scale).roundToInt().coerceAtLeast(1),
                (size.height * scale).roundToInt().coerceAtLeast(1))
        }
    }
}

/** Decode while the picker grant is valid. Keep the previous album on
 * cancellation or an unreadable source, including a partial multi-select.
 */
internal suspend fun Item.saveWidgetPhotos(context: Context, sources: List<Uri>): File = withContext(Dispatchers.IO) {
    val previous = widgetPhotos(context).toSet()
    require(sources.isNotEmpty() && sources.all { it.scheme == "content" || it in previous })
    val folder = File(photoDirectory(context), UUID.randomUUID().toString())
    check(folder.mkdirs())
    try {
        for ((index, uri) in sources.withIndex()) {
            ensureActive()
            val name = index.toString().padStart(5, '0')
            if (uri in previous) {
                val retained = File(requireNotNull(uri.path))
                retained.copyTo(File(folder, "$name.${retained.extension}"))
                continue
            }
            val bitmap = widgetPhoto(context, uri, 2048, forEncoding = true)
            try {
                val file = File(folder, "$name.webp")
                file.outputStream().buffered().use { check(bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, 96, it)) }
            } finally {
                bitmap.recycle()
            }
        }
        folder
    } catch (error: Throwable) {
        folder.deleteRecursively()
        throw error
    }
}

internal fun Intent.withAlbum(folder: File?, index: Int?) {
    if (folder != null) putExtra(ALBUM, folder.name)
    if (index != null) putExtra(INDEX, index)
}

@Composable
internal fun WidgetPhotos(
    ui: Interactions, item: Item, sources: List<Uri>, interval: Long,
    active: Boolean, modifier: Modifier, previewIndex: Int? = null,
) {
    val context = LocalContext.current
    if (sources.isEmpty()) return
    val key = item.profile to item.widgetId
    var selected by remember(key) { mutableStateOf<Pair<Uri, Bitmap>?>(null) }
    LaunchedEffect(key, sources, active, interval, previewIndex, item.intent) {
        val shown = ui.displayedPhotos[key]?.takeIf { it.first == item.intent }?.second
        var index = (previewIndex ?: shown ?: item.photoIndex).coerceIn(sources.indices)
        while (true) {
            if (selected?.first != sources[index]) {
                val uri = sources[index]
                val bitmap = withContext(Dispatchers.IO) { runCatching { widgetPhoto(context, uri, 1536) }.getOrNull() }
                if (bitmap != null) selected = uri to bitmap
            }
            if (previewIndex != null) break
            if (selected?.first == sources[index]) ui.displayedPhotos[key] = item.intent to index
            if (!active || sources.size == 1) break
            delay(interval)
            index = (index + 1) % sources.size
        }
    }
    val (uri, bitmap) = selected ?: return
    val display = if (previewIndex != null) modifier else modifier.pressScale {
        val file = File(requireNotNull(uri.path))
        val content = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val request = Intent(Intent.ACTION_VIEW).setDataAndType(content, "image/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ui.openWidget(item, item.themePackage(), request)
    }
    Image(bitmap.asImageBitmap(), item.title, display, contentScale = ContentScale.Crop)
}
