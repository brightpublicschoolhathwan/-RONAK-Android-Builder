package com.ronxk.storyclipstudio

import android.os.Bundle
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StoryClipApp() }
    }
}

private val styles = listOf("Flat Cartoon", "Classic Stickman", "Paper Cutout", "Voxel / Blocky", "Pixel Art", "Painterly", "Comic", "Chalkboard", "Silhouette", "3D Animation", "Realistic Cinematic", "Anime")

@Composable
fun StoryClipApp() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf("Home") }
    var theme by rememberSaveable { mutableStateOf("Cyberpunk") }
    var story by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("Hindi") }
    var selectedStyle by rememberSaveable { mutableStateOf("Anime") }
    var voice by rememberSaveable { mutableStateOf("No narration") }
    var aspect by rememberSaveable { mutableStateOf("9:16") }
    var scenes by rememberSaveable { mutableStateOf(listOf<String>()) }
    var status by rememberSaveable { mutableStateOf("AI providers not connected") }
    var savedProjects by remember { mutableStateOf(LocalProjectStore.load(context)) }
    val speechEngine = remember { TextToSpeech(context) { } }
    DisposableEffect(speechEngine) {
        onDispose { speechEngine.shutdown() }
    }
    val dark = theme != "White"
    val bg = when (theme) { "White" -> Color(0xFFF5F7FB); "Dark" -> Color(0xFF121212); "Neon" -> Color(0xFF07130D); else -> Color(0xFF080B16) }
    val panel = when (theme) { "White" -> Color.White; "Dark" -> Color(0xFF1E1E1E); "Neon" -> Color(0xFF102318); else -> Color(0xFF141A2B) }
    val fg = if (dark) Color(0xFFF4F6FF) else Color(0xFF171A27)
    val accent = when (theme) { "White" -> Color(0xFF6554E8); "Dark" -> Color(0xFF90CAF9); "Neon" -> Color(0xFF39FF88); else -> Color(0xFF00D9F5) }

    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = accent, background = bg, surface = panel) else lightColorScheme(primary = accent, background = bg, surface = panel)) {
        Scaffold(containerColor = bg, bottomBar = {
            NavigationBar(containerColor = panel) {
                NavigationBarItem(selected = tab == "Home", onClick = { tab = "Home" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                NavigationBarItem(selected = tab == "Shorts", onClick = { tab = "Shorts" }, icon = { Icon(Icons.Default.ContentCut, null) }, label = { Text("Shorts") })
                NavigationBarItem(selected = tab == "Beta", onClick = { tab = "Beta" }, icon = { Icon(Icons.Default.Science, null) }, label = { Text("Beta") })
                NavigationBarItem(selected = tab == "Videos", onClick = { tab = "Videos" }, icon = { Icon(Icons.Default.Movie, null) }, label = { Text("Videos") })
            }
        }) { padding ->
            androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Spacer(Modifier.height(12.dp))
                    Text("RONXK", color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                    Text("Story Clip Studio", color = fg, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Turn your story into a scene-by-scene video", color = fg.copy(alpha = .7f), fontSize = 13.sp)
                }
                when (tab) {
                    "Home" -> {
                        item { SectionCard(panel, fg, "Workspace") {
                            Text("Theme", color = fg, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { listOf("Dark", "White", "Cyberpunk", "Neon").forEach { option -> FilterChip(selected = theme == option, onClick = { theme = option }, label = { Text(option) }) } }
                            Text("Story language", color = fg, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Hindi", "English").forEach { option -> FilterChip(selected = language == option, onClick = { language = option }, label = { Text(option) }) } }
                        } }
                        item { SectionCard(panel, fg, "1 · Your story") {
                            OutlinedTextField(value = story, onValueChange = { story = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp), placeholder = { Text("अपनी कहानी यहाँ लिखें… / Write your story…") }, minLines = 5)
                            OutlinedButton(onClick = {
                                story = if (language == "Hindi") {
                                    "एक छोटे से गाँव में आरव नाम का लड़का रहता था। उसका सपना था कि वह अपने गाँव के लिए एक शानदार पुस्तकालय बनाए। उसने दोस्तों को साथ जोड़ा और सबने मिलकर पुरानी किताबें इकट्ठी कीं। कुछ महीनों की मेहनत के बाद गाँव में सुंदर पुस्तकालय खुल गया। अब हर बच्चा वहाँ नई कहानियाँ पढ़ सकता था।"
                                } else {
                                    "In a small village lived a boy named Aarav. He dreamed of building a wonderful library for his village. He invited his friends and together they collected old books. After months of teamwork, the village library opened. Every child could now discover a new story."
                                }
                                scenes = story.split(Regex("(?<=[.!?।])\\s+|\\n+")).map { it.trim() }.filter { it.isNotBlank() }
                                status = "Offline sample story inserted — edit it or replace it with your own"
                            }, modifier = Modifier.fillMaxWidth()) { Text("Insert free sample story") }
                            Button(onClick = {
                                scenes = story.split(Regex("(?<=[.!?।])\\s+|\\n+")).map { it.trim() }.filter { it.isNotBlank() }
                                status = if (scenes.isEmpty()) "पहले कहानी लिखें" else "Local scene split ready — AI story service is not connected"
                            }, modifier = Modifier.fillMaxWidth()) { Text("Create scenes from story") }
                            Text("AI Story Writer: Not connected · Scene splitting works on-device", color = fg.copy(alpha = .65f), fontSize = 12.sp)
                            OutlinedButton(onClick = {
                                if (story.isBlank()) status = "पहले कहानी लिखें" else {
                                    LocalProjectStore.save(context, Project(story, scenes, selectedStyle, voice, aspect, language))
                                    savedProjects = LocalProjectStore.load(context)
                                    status = "Draft इस फोन में सेव हो गया"
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Save project on this phone") }
                        } }
                        item { SectionCard(panel, fg, "2 · Visual art style") {
                            styles.chunked(2).forEach { pair ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    pair.forEach { style ->
                                        Surface(modifier = Modifier.weight(1f).clickable { selectedStyle = style }, shape = RoundedCornerShape(12.dp), color = if (selectedStyle == style) accent.copy(alpha = .18f) else bg, border = androidx.compose.foundation.BorderStroke(1.dp, if (selectedStyle == style) accent else fg.copy(alpha = .12f))) {
                                            Text(style, Modifier.padding(12.dp), color = fg, fontSize = 12.sp, fontWeight = if (selectedStyle == style) FontWeight.Bold else FontWeight.Normal)
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } }
                        item { SectionCard(panel, fg, "3 · Voice & video settings") {
                            Text("Narration", color = fg, fontWeight = FontWeight.SemiBold)
                            Text("Preview uses your phone's speech voice; each option only changes the pitch.", color = fg.copy(alpha = .65f), fontSize = 12.sp)
                            OutlinedButton(onClick = {
                                if (story.isBlank()) {
                                    status = "पहले कहानी लिखें"
                                } else if (voice == "No narration") {
                                    speechEngine.stop()
                                    status = "Narration बंद है — preview के लिए कोई voice चुनें"
                                } else {
                                    val locale = if (language == "Hindi") Locale.forLanguageTag("hi-IN") else Locale.US
                                    val result = speechEngine.setLanguage(locale)
                                    if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                                        status = "इस फोन में चुनी हुई भाषा का Text-to-Speech voice उपलब्ध नहीं है"
                                    } else {
                                        speechEngine.setPitch(when {
                                            voice.startsWith("Alpha") -> 1.15f
                                            voice.startsWith("Beta") -> 1.35f
                                            voice.startsWith("Omega") -> 0.8f
                                            voice.startsWith("Psi") -> 0.65f
                                            else -> 1f
                                        })
                                        speechEngine.speak(story, TextToSpeech.QUEUE_FLUSH, null, "ronxk-story-preview")
                                        status = "फोन के installed voice से narration preview चल रहा है"
                                    }
                                }
                            }, modifier = Modifier.fillMaxWidth()) { Text("Preview narration on this phone") }
                            listOf("Alpha - Hindi Woman", "Beta - Hindi Woman", "Omega - Hindi Man", "Psi - Hindi Man", "No narration").forEach { v ->
                                Row(Modifier.fillMaxWidth().clickable { voice = v }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = voice == v, onClick = { voice = v })
                                    Text(v, color = fg, fontSize = 13.sp)
                                }
                            }
                            Text("Aspect ratio", color = fg, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("9:16", "16:9", "1:1").forEach { a -> FilterChip(selected = aspect == a, onClick = { aspect = a }, label = { Text(a) }) } }
                            Text("720p / 1080p MP4 export: not available until video renderer is connected", color = fg.copy(alpha = .65f), fontSize = 12.sp)
                        } }
                        if (scenes.isNotEmpty()) {
                            item { Text("Editable scenes", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                            items(scenes.size) { index ->
                                OutlinedTextField(value = scenes[index], onValueChange = { scenes = scenes.toMutableList().also { list -> list[index] = it } }, modifier = Modifier.fillMaxWidth(), label = { Text("Scene " + (index + 1)) })
                            }
                        }
                        item {
                            Text(status, color = if (scenes.isEmpty()) Color(0xFFFFB45C) else accent, fontSize = 12.sp)
                            Text("Selected: " + selectedStyle + " · " + voice + " · " + aspect, color = fg.copy(alpha = .7f), fontSize = 12.sp)
                        }
                    }
                    "Shorts" -> item { SectionCard(panel, fg, "Long → Short video") { ShortsContent(fg) } }
                    "Beta" -> item { SectionCard(panel, fg, "AI integrations") {
                        listOf("AI Story Writer", "AI Script Generator", "AI Scene Generator", "AI Image Generator", "AI Voice Generator", "AI Subtitle Generator", "AI Video Generator").forEach {
                            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(it, color = fg, fontSize = 14.sp)
                                Text("Not configured", color = Color(0xFFFFB45C), fontSize = 11.sp)
                            }
                            HorizontalDivider(color = fg.copy(alpha = .1f))
                        }
                        Text("Connect providers through a secure backend. Never paste secret API keys into the Android app.", color = fg.copy(alpha = .7f), fontSize = 12.sp)
                    } }
                    else -> {
                        item { SectionCard(panel, fg, "Saved projects on this phone") {
                            if (savedProjects.isEmpty()) Text("No saved projects yet. Create a story and tap Save project.", color = fg.copy(alpha = .7f), fontSize = 13.sp)
                            savedProjects.forEachIndexed { index, project ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(project.summary, color = fg, modifier = Modifier.weight(1f), fontSize = 13.sp)
                                    TextButton(onClick = {
                                        story = project.story
                                        scenes = project.scenes
                                        selectedStyle = project.style
                                        voice = project.voice
                                        aspect = project.aspect
                                        language = project.language
                                        status = "Saved project खुल गया"
                                        tab = "Home"
                                    }, enabled = project.story.isNotBlank()) { Text("Open") }
                                    TextButton(onClick = { LocalProjectStore.delete(context, index); savedProjects = LocalProjectStore.load(context) }) { Text("Delete") }
                                }
                                HorizontalDivider(color = fg.copy(alpha = .1f))
                            }
                        } }
                        item { SectionCard(panel, fg, "Video exports") {
                            Icon(Icons.Default.Movie, null, tint = accent, modifier = Modifier.size(36.dp))
                            Text("No exported videos yet", color = fg, fontWeight = FontWeight.SemiBold)
                            Text("MP4 rendering, cloud sync, download and sharing are not connected yet. Saved story drafts are stored locally on this phone.", color = fg.copy(alpha = .7f), fontSize = 12.sp)
                        } }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SectionCard(panel: Color, fg: Color, title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(title, color = fg, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            content()
        }
    }
}


private data class Project(
    val story: String,
    val scenes: List<String>,
    val style: String,
    val voice: String,
    val aspect: String,
    val language: String,
    val oldSummary: String = ""
) {
    val summary: String
        get() = oldSummary.ifBlank {
            story.trim().replace(Regex("\\s+"), " ").take(48) + " · ${scenes.size} scenes · $style · $voice · $aspect"
        }

    fun toJson(): JSONObject = JSONObject()
        .put("story", story).put("scenes", JSONArray(scenes)).put("style", style)
        .put("voice", voice).put("aspect", aspect).put("language", language)
        .put("oldSummary", oldSummary)

    companion object {
        fun fromJson(json: JSONObject): Project {
            val array = json.getJSONArray("scenes")
            return Project(
                json.getString("story"), List(array.length()) { array.getString(it) },
                json.getString("style"), json.getString("voice"), json.getString("aspect"),
                json.getString("language"), json.optString("oldSummary")
            )
        }
    }
}

private object LocalProjectStore {
    private const val PREFS = "ronxk_local_projects"
    private const val KEY = "projects"
    private const val OLD_KEY = "titles"

    private fun prefs(context: android.content.Context) =
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    fun load(context: android.content.Context): List<Project> {
        val json = prefs(context).getString(KEY, null)
        if (json != null) {
            val array = JSONArray(json)
            return List(array.length()) { Project.fromJson(array.getJSONObject(it)) }
        }
        // Drafts from the earlier version only kept a summary line; keep them listed.
        return prefs(context).getString(OLD_KEY, "")!!.split("\n").filter { it.isNotBlank() }
            .map { Project("", emptyList(), "Anime", "No narration", "9:16", "Hindi", it) }
    }

    private fun write(context: android.content.Context, projects: List<Project>) {
        val array = JSONArray()
        projects.forEach { array.put(it.toJson()) }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    fun save(context: android.content.Context, project: Project) =
        write(context, (listOf(project) + load(context)).distinct().take(50))

    fun delete(context: android.content.Context, index: Int) {
        val updated = load(context).toMutableList()
        if (index in updated.indices) updated.removeAt(index)
        write(context, updated)
    }
}
