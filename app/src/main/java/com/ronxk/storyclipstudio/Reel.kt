package com.ronxk.storyclipstudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

private const val SILENT_SCENE_MS = 3000L

/** Turns story scenes into a 1080x1920 MP4 on the phone, outside the UI lifecycle. */
private object ReelExporter {
    var running by mutableStateOf(false)
        private set
    var message by mutableStateOf("")
        private set

    private val main = Handler(Looper.getMainLooper())
    private var job = 0
    private var tts: TextToSpeech? = null
    private var transformer: Transformer? = null
    private var folder: File? = null

    fun start(context: Context, scenes: List<String>, language: String, voice: String) {
        if (running || scenes.isEmpty()) return
        val app = context.applicationContext
        running = true
        job += 1
        val myJob = job
        message = "तैयारी हो रही है… app खुला रखें"
        val work = File(app.cacheDir, "reel_${System.currentTimeMillis()}").apply { mkdirs() }
        folder = work
        if (voice == "No narration") {
            render(app, work, scenes, emptyList(), myJob)
            return
        }
        tts = TextToSpeech(app) { status ->
            main.post {
                if (myJob != job) return@post
                val engine = tts
                if (status != TextToSpeech.SUCCESS || engine == null) {
                    fail("Text-to-Speech शुरू नहीं हुआ")
                    return@post
                }
                val result = engine.setLanguage(if (language == "Hindi") Locale.forLanguageTag("hi-IN") else Locale.US)
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    fail("इस भाषा की voice phone में नहीं है")
                    return@post
                }
                engine.setPitch(pitchFor(voice))
                speakToFile(app, work, engine, scenes, 0, mutableListOf(), myJob)
            }
        }
    }

    private fun speakToFile(context: Context, work: File, engine: TextToSpeech, scenes: List<String>, index: Int, audio: MutableList<File>, myJob: Int) {
        if (index >= scenes.size) {
            render(context, work, scenes, audio, myJob)
            return
        }
        message = "आवाज़ बन रही है ${index + 1} / ${scenes.size}"
        val file = File(work, "voice_$index.wav")
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                main.post {
                    if (myJob != job || utteranceId != "reel_${myJob}_$index") return@post
                    audio.add(file)
                    speakToFile(context, work, engine, scenes, index + 1, audio, myJob)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                main.post { if (myJob == job) fail("आवाज़ file नहीं बन सकी") }
            }
        })
        if (engine.synthesizeToFile(scenes[index], Bundle(), file, "reel_${myJob}_$index") != TextToSpeech.SUCCESS) {
            fail("आवाज़ file नहीं बन सकी")
        }
    }

    private fun render(context: Context, work: File, scenes: List<String>, audio: List<File>, myJob: Int) {
        message = "Video बन रही है…"
        thread {
            val prepared = runCatching {
                val durations = scenes.indices.map { if (audio.isEmpty()) SILENT_SCENE_MS else durationOf(audio[it]) }
                val frames = scenes.mapIndexed { index, text -> drawScene(work, text, index, scenes.size) }
                frames to durations
            }
            main.post {
                if (myJob != job) return@post
                val (frames, durations) = prepared.getOrElse {
                    fail(it.message)
                    return@post
                }
                encode(context, work, frames, durations, audio, myJob)
            }
        }
    }

    private fun durationOf(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (ms > 0) ms else error("आवाज़ file खाली है")
        } finally {
            retriever.release()
        }
    }

    /** Cream and red scenes alternate; text stays inside the Reels safe zones. */
    private fun drawScene(work: File, text: String, index: Int, total: Int): File {
        val cream = AndroidColor.rgb(0xF8, 0xE4, 0xB0)
        val red = AndroidColor.rgb(0xAC, 0x08, 0x0E)
        val background = if (index % 2 == 0) cream else red
        val foreground = if (index % 2 == 0) red else cream
        val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(background)

        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = foreground
            typeface = Typeface.DEFAULT_BOLD
            textSize = 96f
        }
        fun layout() = StaticLayout.Builder.obtain(text, 0, text.length, paint, 920)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .build()
        var block = layout()
        while (block.height > 1200 && paint.textSize > 24f) {
            paint.textSize -= 4f
            block = layout()
        }
        canvas.save()
        canvas.translate(80f, 220f + (1360 - block.height) / 2f)
        block.draw(canvas)
        canvas.restore()

        paint.textSize = 40f
        canvas.drawText("${index + 1} / $total", 80f, 270f, paint)
        canvas.drawRect(80f, 1550f, 80f + 920f * (index + 1) / total, 1566f, paint)

        val file = File(work, "scene_$index.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        return file
    }

    private fun encode(context: Context, work: File, frames: List<File>, durations: List<Long>, audio: List<File>, myJob: Int) {
        val pictures = frames.mapIndexed { index, file ->
            val item = MediaItem.Builder().setUri(Uri.fromFile(file)).setImageDurationMs(durations[index]).build()
            EditedMediaItem.Builder(item).setDurationUs(durations[index] * 1000).setFrameRate(30).build()
        }
        val sequences = mutableListOf(EditedMediaItemSequence(pictures))
        if (audio.isNotEmpty()) {
            sequences.add(EditedMediaItemSequence(audio.map { EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(it))).build() }))
        }
        val output = File(work, "reel_${System.currentTimeMillis()}.mp4")

        try {
            transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (myJob != job) return
                        thread {
                            val saved = runCatching { saveVideo(context, output) }
                            main.post {
                                if (myJob != job) return@post
                                saved.fold({ finish("Reel तैयार है: $it") }, { fail(it.message) })
                            }
                        }
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (myJob == job) fail(exportException.message)
                    }
                })
                .build()
                .also { it.start(Composition.Builder(sequences).build(), output.absolutePath) }
        } catch (e: Exception) {
            fail(e.message)
        }
    }

    fun cancel() {
        job += 1
        transformer?.cancel()
        finish("Reel रोक दी गई")
    }

    private fun fail(reason: String?) = finish("Reel नहीं बन सकी: ${reason ?: "unknown error"}")

    private fun finish(text: String) {
        transformer = null
        tts?.shutdown()
        tts = null
        folder?.deleteRecursively()
        folder = null
        running = false
        message = text
    }
}

fun pitchFor(voice: String): Float = when {
    voice.startsWith("Alpha") -> 1.15f
    voice.startsWith("Beta") -> 1.35f
    voice.startsWith("Omega") -> 0.8f
    voice.startsWith("Psi") -> 0.65f
    else -> 1f
}

@Composable
fun ReelContent(scenes: List<String>, language: String, voice: String, fg: Color) {
    val context = LocalContext.current
    val usable = scenes.map { it.trim() }.filter { it.isNotBlank() }
    if (ReelExporter.running) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedButton(onClick = { ReelExporter.cancel() }, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    } else {
        Button(onClick = { ReelExporter.start(context, usable, language, voice) }, enabled = usable.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("Make reel video (9:16 MP4)")
        }
    }
    if (ReelExporter.message.isNotEmpty()) Text(ReelExporter.message, color = fg, fontSize = 13.sp)
    Text("Scenes से text वाली reel बनती है, चुनी हुई narration के साथ।", color = fg.copy(alpha = .65f), fontSize = 12.sp)
}
