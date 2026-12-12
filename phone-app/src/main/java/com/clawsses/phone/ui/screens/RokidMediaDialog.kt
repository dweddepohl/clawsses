package com.clawsses.phone.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.clawsses.phone.glasses.RokidSdkManager
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SelectedMedia(val uri: Uri, val type: String, val name: String)

@Composable
internal fun RokidMediaDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableStateOf<SelectedMedia?>(null) }
    var preview by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var exportSource by remember { mutableStateOf<Uri?>(null) }
    var captureNumber by remember { mutableIntStateOf(0) }
    val savePhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/jpeg")
    ) { destination ->
        val source = exportSource
        exportSource = null
        if (source != null && destination != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val resolver = context.contentResolver
                        val input = checkNotNull(resolver.openInputStream(source))
                        input.use {
                            val output = checkNotNull(resolver.openOutputStream(destination))
                            output.use { out -> input.copyTo(out) }
                        }
                    }.isSuccess
                }
                error = if (saved) null else "The photo could not be saved."
                notice = if (saved) "Saved. You can now attach the photo from Files in your Dot chat." else null
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                error = null
                selection = withContext(Dispatchers.IO) {
                    runCatching {
                        val resolver = context.contentResolver
                        val type = resolver.getType(uri) ?: return@runCatching null
                        if (!type.startsWith("image/") && !type.startsWith("video/")) {
                            return@runCatching null
                        }
                        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Selected media"
                        SelectedMedia(uri, type, name)
                    }.getOrNull()
                }
                if (selection == null) error = "This item could not be opened as a photo or video."
            }
        }
    }

    LaunchedEffect(selection) {
        notice = null
        val selected = selection
        preview = null
        if (selected != null && selected.type.startsWith("image/")) {
            preview = withContext(Dispatchers.IO) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, selected.uri)) { decoder, info, _ ->
                        val size = info.size
                        val scale = minOf(1f, 480f / maxOf(size.width, size.height))
                        decoder.setTargetSize(
                            (size.width * scale).roundToInt().coerceAtLeast(1),
                            (size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }.asImageBitmap()
                }.getOrNull()
            }
        }
    }
    LaunchedEffect(busy, captureNumber) {
        if (busy) {
            delay(12_000)
            busy = false
            error = "No photo returned. Check that the glasses are connected and try again."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rokid media") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pick a photo or video after importing it in Hi Rokid, or capture a new photo from connected glasses.")
                OutlinedButton(enabled = !busy, onClick = {
                    picker.launch(arrayOf("image/*", "video/*"))
                }) { Text("Pick photo or video") }
                OutlinedButton(enabled = !busy, onClick = {
                    error = null
                    if (!RokidSdkManager.isConnected()) {
                        error = "Connect the glasses in Clawsses first, or pick an imported file."
                    } else {
                        busy = true
                        val request = ++captureNumber
                        val result = runCatching {
                            RokidSdkManager.captureMediaPhoto { bytes ->
                                scope.launch {
                                    if (!busy || request != captureNumber) return@launch
                                    val media = withContext(Dispatchers.IO) {
                                        runCatching {
                                            if (bytes == null) return@runCatching null
                                            val dir = File(context.cacheDir, "rokid-shared")
                                            if (!dir.isDirectory && !dir.mkdirs()) return@runCatching null
                                            val staleBefore = System.currentTimeMillis() - 86_400_000L
                                            dir.listFiles()?.filter { it.isFile && it.lastModified() < staleBefore }
                                                ?.forEach { it.delete() }
                                            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                                ?: return@runCatching null
                                            val file = File.createTempFile("rokid-photo-", ".jpg", dir)
                                            try {
                                                val saved = file.outputStream().use {
                                                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
                                                }
                                                check(saved)
                                                val uri = FileProvider.getUriForFile(
                                                    context, "${context.packageName}.rokidmedia", file
                                                )
                                                SelectedMedia(uri, "image/jpeg", "Rokid photo")
                                            } catch (problem: Exception) {
                                                file.delete()
                                                throw problem
                                            } finally {
                                                bitmap.recycle()
                                            }
                                        }.getOrNull()
                                    }
                                    if (!busy || request != captureNumber) return@launch
                                    busy = false
                                    if (media != null) selection = media else error = "The glasses did not return a usable photo."
                                }
                            }
                        }.getOrNull()
                        if (result == null) {
                            busy = false
                            error = "Could not start the glasses camera."
                        }
                    }
                }) { Text(if (busy) "Waiting for glasses…" else "Take glasses photo") }
                preview?.let { Image(it, "Selected Rokid photo", Modifier.fillMaxWidth().heightIn(max = 160.dp)) }
                selection?.let { media ->
                    Text(media.name)
                    if (media.uri.authority == "${context.packageName}.rokidmedia") {
                        TextButton(onClick = {
                            exportSource = media.uri
                            savePhoto.launch("rokid-photo.jpg")
                        }) { Text("Save photo to Files") }
                    }
                }
                notice?.let { Text(it) }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Text("Nothing is sent automatically. Choose where to share, then review it before sending.")
            }
        },
        confirmButton = {
            TextButton(enabled = selection != null && !busy, onClick = {
                selection?.let { media ->
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = media.type
                        putExtra(Intent.EXTRA_STREAM, media.uri)
                        clipData = ClipData.newUri(context.contentResolver, media.name, media.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching { context.startActivity(Intent.createChooser(intent, "Share Rokid media")) }
                        .onFailure { error = "No sharing app could be opened. Attach the file from this Dot chat instead." }
                }
            }) { Text("Share…") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
