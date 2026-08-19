package com.wantedstudio.editor

import android.content.ContentValues
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wantedstudio.editor.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

enum class Mode { AI, MANUAL }
data class Suggestion(val title: String, val reason: String, val action: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { WantedStudioApp() }
    }
}

@Composable
fun WantedStudioApp() {
    var mode by remember { mutableStateOf(Mode.AI) }
    var clips by remember { mutableStateOf(listOf<Uri>()) }
    var music by remember { mutableStateOf<Uri?>(null) }
    var reference by remember { mutableStateOf<Uri?>(null) }
    var style by remember { mutableStateOf("Cinematic") }
    var backendUrl by rememberSaveable { mutableStateOf(BuildConfig.BACKEND_URL) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Ready") }
    val scope = rememberCoroutineScope()

    val suggestions = listOf(
        Suggestion("Strengthen the hook", "The opening is visually quiet.", "Start on the strongest motion peak."),
        Suggestion("Move cut to beat", "The cut is slightly late.", "Move it 150 ms earlier."),
        Suggestion("Reduce effects", "Several effects overlap.", "Keep the strongest impact and remove extra blur.")
    )

    val clipsPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) {
        clips = it
        status = "${it.size} clips selected"
    }
    val musicPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        music = it
        status = "Music selected"
    }
    val refPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        reference = it
        status = "Reference edit loaded"
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Color(0xFF07070B),
            surface = Color(0xFF12121A),
            primary = Color(0xFFA55BFF),
            secondary = Color(0xFFFF3FBF)
        )
    ) {
        Column(
            Modifier.fillMaxSize().background(Color(0xFF07070B)).padding(16.dp)
        ) {
            Text("WANTED", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text("STUDIO", color = Color(0xFF26CFFF), fontSize = 12.sp, letterSpacing = 4.sp)
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Backend URL") },
                supportingText = { Text("Emulator: http://10.0.2.2:8080/ • Phone: use your deployed HTTPS URL or computer LAN IP") }
            )
            Spacer(Modifier.height(10.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeButton("MASTER AI", mode == Mode.AI, Modifier.weight(1f)) { mode = Mode.AI }
                ModeButton("PRO MANUAL", mode == Mode.MANUAL, Modifier.weight(1f)) { mode = Mode.MANUAL }
            }
            Spacer(Modifier.height(12.dp))

            Card(
                Modifier.fillMaxWidth().height(160.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF12121A))
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("▶", color = Color(0xFFFF3FBF), fontSize = 45.sp)
                        Text(
                            if (clips.isEmpty()) "No footage loaded" else "${clips.size} clips loaded",
                            color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold
                        )
                        Text(status, color = Color.Gray, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Small("＋ Clips", Modifier.weight(1f)) { clipsPicker.launch("video/*") }
                Small("🎵 Music", Modifier.weight(1f)) { musicPicker.launch("audio/*") }
                Small("🧬 Clone Edit", Modifier.weight(1f)) { refPicker.launch("video/*") }
            }
            Spacer(Modifier.height(8.dp))

            if (reference != null) {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF171024)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("STYLE CLONER", color = Color(0xFFFF3FBF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "Uses the reference as a structural style guide. Your selected clips remain the source material.",
                            color = Color.Gray, fontSize = 9.sp
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            Text("STYLE", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Cinematic", "Phonk", "Anime", "Action", "Dark", "Emotional", "Football", "Gaming").forEach { s ->
                    FilterChip(selected = style == s, onClick = { style = s }, label = { Text(s) })
                }
            }
            Spacer(Modifier.height(10.dp))

            if (mode == Mode.AI) {
                Text("MASTER AI", color = Color(0xFF26CFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Best moments • Beat intelligence • Style Cloner • Style Mixing • AI Director • Quality pass",
                    color = Color.Gray, fontSize = 10.sp
                )
            } else {
                Text("PRO TIMELINE", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(5.dp)); Timeline()
                Spacer(Modifier.height(7.dp)); Text("AI SUGGESTIONS", color = Color(0xFF26CFFF), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                suggestions.take(2).forEach { s -> SuggestionCard(s) { status = "Applied: ${s.title}" } }
            }

            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (clips.isEmpty()) {
                        status = "Add clips first"
                        return@Button
                    }
                    if (backendUrl.isBlank()) {
                        status = "Enter a backend URL first"
                        return@Button
                    }
                    busy = true
                    status = if (reference != null) "Uploading, cloning and rendering…" else "Uploading and rendering…"
                    scope.launch {
                        val result = runRenderRequest(backendUrl, clips, music, reference, style, true)
                        busy = false
                        status = result
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(60.dp),
                shape = RoundedCornerShape(18.dp),
                contentPadding = PaddingValues(0.dp)
            ) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(listOf(Color(0xFFA55BFF), Color(0xFFFF3FBF), Color(0xFF26CFFF))),
                        RoundedCornerShape(18.dp)
                    ), contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (busy) "RENDERING…" else if (reference != null) "🧬 CLONE + ENHANCE" else "✨ MASTER EDIT AI",
                        color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Color(0xFFFF3FBF))
            Text(
                "AI editing uses the reference as a structural style guide; your own clips remain the source material.",
                color = Color(0xFF60606D), fontSize = 9.sp
            )
        }
    }
}

private suspend fun ComponentActivity.runRenderRequest(
    rawBaseUrl: String,
    clips: List<Uri>,
    music: Uri?,
    reference: Uri?,
    style: String,
    enhance: Boolean
): String = withContext(Dispatchers.IO) {
    try {
        val base = rawBaseUrl.trim().trimEnd('/')
        val client = OkHttpClient.Builder()
            .connectTimeout(60, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.MINUTES)
            .writeTimeout(15, TimeUnit.MINUTES)
            .build()

        fun jsonRequest(url: String, json: JSONObject): JSONObject {
            val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaTypeOrNull())
            val request = Request.Builder().url(url).post(body).build()
            client.newCall(request).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}: ${text.take(240)}")
                return JSONObject(text)
            }
        }

        val project = jsonRequest("$base/project", JSONObject().put("name", "WANTED Studio Project"))
        val pid = project.getString("id")

        val uploadClips = MultipartBody.Builder().setType(MultipartBody.FORM)
        clips.forEachIndexed { index, uri ->
            uploadClips.addFormDataPart(
                "file", "clip_$index.mp4",
                uri.toRequestBody(contentResolver, "video/mp4")
            )
        }
        postMultipart(client, "$base/upload/$pid", uploadClips.build())

        music?.let { uri ->
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("kind", "music")
                .addFormDataPart("file", "music", uri.toRequestBody(contentResolver, contentResolver.getType(uri) ?: "audio/*"))
                .build()
            postMultipart(client, "$base/upload/$pid", form)
        }

        reference?.let { uri ->
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("kind", "reference")
                .addFormDataPart("file", "reference.mp4", uri.toRequestBody(contentResolver, "video/mp4"))
                .build()
            postMultipart(client, "$base/upload/$pid", form)
            jsonRequest("$base/clone-edit/$pid", JSONObject().put("style", style).put("enhance", enhance))
        }

        val render = jsonRequest(
            "$base/render/$pid",
            JSONObject().put("resolution", "720p")
        )
        val relativeOutput = render.getString("file")
        val downloadUrl = if (relativeOutput.startsWith("http")) relativeOutput else "$base/${relativeOutput.trimStart('/')}"
        val request = Request.Builder().url(downloadUrl).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Download failed: HTTP ${response.code}")
            val body = response.body ?: throw IOException("Rendered video response was empty")
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, "wanted_studio_${System.currentTimeMillis()}.mp4")
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/WANTED STUDIOS ULTIMATE")
            }
            val out = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Could not create the video file on the phone")
            try {
                contentResolver.openOutputStream(out)?.use { body.byteStream().copyTo(it) }
                    ?: throw IOException("Could not write the rendered video")
            } catch (e: Exception) {
                contentResolver.delete(out, null, null)
                throw e
            }
        }
        "Done — video saved to Movies/WANTED STUDIOS ULTIMATE"
    } catch (e: Exception) {
        "Error: ${e.message ?: "unknown error"}"
    }
}

private fun postMultipart(client: OkHttpClient, url: String, body: RequestBody) {
    val request = Request.Builder().url(url).post(body).build()
    client.newCall(request).execute().use { response ->
        val text = response.body?.string().orEmpty()
        if (!response.isSuccessful) throw IOException("HTTP ${response.code}: ${text.take(240)}")
    }
}

private fun Uri.toRequestBody(resolver: android.content.ContentResolver, contentType: String): RequestBody =
    object : RequestBody() {
        override fun contentType() = contentType.toMediaTypeOrNull()
        override fun contentLength(): Long = try {
            resolver.openAssetFileDescriptor(this@toRequestBody, "r")?.use { it.length } ?: -1L
        } catch (_: Exception) { -1L }
        override fun writeTo(sink: okio.BufferedSink) {
            resolver.openInputStream(this@toRequestBody)?.use { input ->
                input.source().use { source -> sink.writeAll(source) }
            } ?: throw IOException("Cannot read selected file")
        }
    }

@Composable
fun ModeButton(t: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) Color(0xFFA55BFF) else Color(0xFF12121A)),
        shape = RoundedCornerShape(12.dp)
    ) { Text(t, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun Small(t: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier) { Text(t, fontSize = 9.sp) }
}

@Composable
fun Timeline() {
    Column {
        Box(
            Modifier.fillMaxWidth().height(82.dp).background(Color(0xFF0D0D14), RoundedCornerShape(12.dp)).padding(7.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Track("VIDEO", listOf("CLIP", "ACTION", "DROP", "CLIP"))
                Track("FX", listOf("ZOOM", "SHAKE", "FLASH", "GLOW"))
                Track("AUDIO", listOf("MUSIC", "BEAT", "BEAT", "DROP"))
            }
        }
        Text("Split • Trim • Speed • Keyframes • Masks • Tracking • Color • Effects", color = Color.Gray, fontSize = 8.sp)
    }
}

@Composable
fun Track(n: String, b: List<String>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(n, color = Color.Gray, fontSize = 7.sp, modifier = Modifier.width(38.dp))
        b.forEach { x ->
            Box(
                Modifier.padding(end = 3.dp).height(19.dp).width(58.dp).background(Color(0xFF242434), RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center
            ) { Text(x, color = Color.White, fontSize = 7.sp) }
        }
    }
}

@Composable
fun SuggestionCard(s: Suggestion, onApply: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF101923)),
        shape = RoundedCornerShape(10.dp)
    ) {
        Row(Modifier.padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(s.reason, color = Color.Gray, fontSize = 8.sp)
                Text(s.action, color = Color(0xFF26CFFF), fontSize = 8.sp)
            }
            TextButton(onClick = onApply) { Text("APPLY", color = Color(0xFFFF3FBF), fontSize = 8.sp) }
        }
    }
}
