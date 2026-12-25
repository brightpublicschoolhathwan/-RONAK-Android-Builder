package com.ronxk.storyclipstudio

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import kotlin.concurrent.thread

private const val MAX_CLIPS = 20

/** Holds export state outside the UI, so switching tabs or rotating does not lose it. */
private object ShortsExporter {
    var source by mutableStateOf<Uri?>(null)
        private set
    var durationMs by mutableStateOf(0L)
        private set
    var running by mutableStateOf(false)
        private set
    var message by mutableStateOf("पहले एक लंबी video चुनें")
        private set

    private var transformer: Transformer? = null
    private var job = 0
    private var output: File? = null
    var loading by mutableStateOf(false)
        private set

    private val pageHosts = listOf("youtube.com", "youtu.be", "instagram.com", "facebook.com", "fb.watch", "tiktok.com")

    /** Accepts direct https links to a video file. Web pages of video sites are not downloaded. */
    fun selectLink(text: String) {
        if (running || loading) return
        val link = text.trim()
        val uri = Uri.parse(link)
        val host = uri.host?.lowercase().orEmpty()
        source = null
        durationMs = 0L
        if (pageHosts.any { host == it || host.endsWith(".$it") }) {
            message = "YouTube/Instagram जैसे page link नहीं चलते। अपनी video download करके file चुनें"
            return
        }
        if (uri.scheme?.lowercase() != "https" || host.isEmpty()) {
            message = "https से शुरू होने वाला video file link डालें"
            return
        }
        loading = true
        message = "Link check हो रहा है…"
        thread {
            val retriever = MediaMetadataRetriever()
            val length = try {
                retriever.setDataSource(link, emptyMap<String, String>())
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } catch (e: Exception) {
                0L
            } finally {
                retriever.release()
            }
            Handler(Looper.getMainLooper()).post {
                loading = false
                durationMs = length
                source = if (length > 0) uri else null
                message = if (length > 0) "Video ready: ${length / 1000} seconds" else "इस link से video नहीं पढ़ी जा सकी"
            }
        }
    }

    fun select(context: Context, uri: Uri) {
        if (running || loading) return
        val retriever = MediaMetadataRetriever()
        durationMs = try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            retriever.release()
        }
        source = if (durationMs > 0) uri else null
        message = if (durationMs > 0) "Video ready: ${durationMs / 1000} seconds" else "यह video पढ़ी नहीं जा सकी"
    }

    fun clipCount(seconds: Int): Int {
        val length = seconds * 1000L
        val full = (durationMs / length).toInt()
        // A leftover shorter than 3 seconds is not worth a clip of its own.
        val extra = if (durationMs % length >= 3000 || full == 0) 1 else 0
        return (full + extra).coerceAtMost(MAX_CLIPS)
    }

    fun start(context: Context, seconds: Int) {
        val uri = source ?: return
        if (running) return
        running = true
        job += 1
        export(context.applicationContext, uri, seconds * 1000L, 0, clipCount(seconds), job, System.currentTimeMillis())
    }

    fun cancel() {
        job += 1
        transformer?.cancel()
        transformer = null
        output?.delete()
        running = false
        message = "Export रोक दिया गया"
    }

    private fun export(context: Context, uri: Uri, length: Long, index: Int, total: Int, myJob: Int, stamp: Long) {
        if (index >= total) {
            running = false
            message = if (Build.VERSION.SDK_INT >= 29) "$total shorts Gallery के Movies/RONXK folder में save हो गए"
            else "$total shorts app के Movies folder में save हो गए"
            return
        }
        message = "Short ${index + 1} / $total बन रहा है… app खुला रखें"

        val folder = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val file = File(folder, "short_${stamp}_${index + 1}.mp4")
        output = file

        val clip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(index * length)
            .setEndPositionMs(minOf((index + 1) * length, durationMs))
            .build()
        val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(clip).build()
        val vertical = Presentation.createForWidthAndHeight(720, 1280, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP)
        val edited = EditedMediaItem.Builder(item).setEffects(Effects(emptyList(), listOf(vertical))).build()

        fun fail(reason: String?) {
            file.delete()
            running = false
            message = "Short ${index + 1} नहीं बन सका: ${reason ?: "unknown error"}"
        }

        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                thread {
                    val error = runCatching { saveVideo(context, file) }.exceptionOrNull()
                    Handler(Looper.getMainLooper()).post {
                        if (myJob != job) return@post
                        if (error != null) fail(error.message)
                        else export(context, uri, length, index + 1, total, myJob, stamp)
                    }
                }
            }

            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                if (myJob == job) fail(exportException.message)
            }
        }

        try {
            transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(listener)
                .build()
                .also { it.start(edited, file.absolutePath) }
        } catch (e: Exception) {
            fail(e.message)
        }
    }
}

/** Saves a finished video to the gallery (Android 10+), else app storage. Returns where it went. */
fun saveVideo(context: Context, file: File): String {
    if (Build.VERSION.SDK_INT < 29) {
        val folder = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val kept = File(folder, file.name)
        if (kept != file) file.copyTo(kept, overwrite = true)
        return kept.absolutePath
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/RONXK")
    }
    val target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Gallery में file नहीं बन सकी")
    try {
        val stream = resolver.openOutputStream(target) ?: error("Gallery में लिख नहीं सके")
        stream.use { out -> file.inputStream().use { it.copyTo(out) } }
    } catch (e: Exception) {
        resolver.delete(target, null, null)
        throw e
    }
    file.delete()
    return "Gallery → Movies/RONXK"
}

@Composable
fun ShortsContent(fg: Color) {
    val context = LocalContext.current
    var seconds by remember { mutableStateOf(30) }
    var link by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ShortsExporter.select(context, uri)
    }

    OutlinedButton(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !ShortsExporter.running && !ShortsExporter.loading, modifier = Modifier.fillMaxWidth()) {
        Text("Choose long video")
    }
    OutlinedTextField(value = link, onValueChange = { link = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("या video file का link (https … .mp4)") })
    OutlinedButton(onClick = { ShortsExporter.selectLink(link) }, enabled = !ShortsExporter.running && !ShortsExporter.loading && link.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
        Text("Use this link")
    }
    Text("Short length", color = fg)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(15, 30, 60).forEach { option ->
            FilterChip(selected = seconds == option, onClick = { seconds = option }, enabled = !ShortsExporter.running, label = { Text("$option sec") })
        }
    }
    if (ShortsExporter.source != null) {
        Text("${ShortsExporter.clipCount(seconds)} shorts बनेंगे (ज़्यादा से ज़्यादा $MAX_CLIPS)", color = fg.copy(alpha = .7f), fontSize = 12.sp)
    }
    if (ShortsExporter.running) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedButton(onClick = { ShortsExporter.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    } else {
        Button(onClick = { ShortsExporter.start(context, seconds) }, enabled = ShortsExporter.source != null, modifier = Modifier.fillMaxWidth()) {
            Text("Make shorts (9:16)")
        }
    }
    Text(ShortsExporter.message, color = fg, fontSize = 13.sp)
    Text("Video बराबर हिस्सों में कटती है और बीच से 9:16 crop होती है। AI highlight selection अभी नहीं है।", color = fg.copy(alpha = .65f), fontSize = 12.sp)
}
