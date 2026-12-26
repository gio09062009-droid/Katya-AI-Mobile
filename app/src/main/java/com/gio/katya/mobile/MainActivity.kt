package com.gio.katya.mobile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.concurrent.thread

private const val KATIA_BRAIN_URL = "https://katia-braine.gio09062009.workers.dev/"

private val Ink = Color(0xFF10131C)
private val Panel = Color(0xFF1A2030)
private val Violet = Color(0xFF8875F5)
private val Muted = Color(0xFF9AA4B8)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private fun loadSavedHistory(): List<ChatMessage> {
        val raw = getSharedPreferences("katya_mobile", MODE_PRIVATE)
            .getString("chat_history", null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val sender = item.optString("sender")
                val text = item.optString("text")
                if ((sender == "Katya" || sender == "Tú") && text.isNotBlank()) {
                    ChatMessage(sender, text.take(12_000))
                } else null
            }.takeLast(60)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHistory(history: List<ChatMessage>) {
        val array = JSONArray()
        history.takeLast(60).forEach { message ->
            array.put(
                JSONObject()
                    .put("sender", message.sender)
                    .put("text", message.text.take(12_000))
            )
        }
        getSharedPreferences("katya_mobile", MODE_PRIVATE)
            .edit()
            .putString("chat_history", array.toString())
            .apply()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale("es", "PY")
        }

        setContent {
            KatyaApp(
                initialMessages = loadSavedHistory(),
                onHistoryChanged = { history -> saveHistory(history) },
                onSpeak = { text ->
                    if (ttsReady) {
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "katya_reply")
                    }
                },
                onChat = { history, callback ->
                    thread(name = "katya-brain-request") {
                        val memoryResult = try {
                            MemoryRepository(this@MainActivity).loadMemories() to null
                        } catch (error: Exception) {
                            emptyList<MemoryRecord>() to (error.message ?: "Memoria no disponible")
                        }
                        val result = requestKatiaBrain(history, memoryResult.first).copy(
                            memoryWarning = memoryResult.second
                        )
                        runOnUiThread { callback(result) }
                    }
                },
                onLoadMemories = { callback ->
                    thread(name = "katya-memory-load") {
                        val result = try {
                            MemoryRepository(this@MainActivity).loadMemories() to null
                        } catch (error: Exception) {
                            null to (error.message ?: "No se pudo cargar la memoria.")
                        }
                        runOnUiThread { callback(result.first, result.second) }
                    }
                },
                onSaveMemory = { content, callback ->
                    thread(name = "katya-memory-save") {
                        val result = try {
                            MemoryRepository(this@MainActivity).saveMemory(content) to null
                        } catch (error: Exception) {
                            null to (error.message ?: "No se pudo guardar el recuerdo.")
                        }
                        runOnUiThread { callback(result.first, result.second) }
                    }
                },
                onDeleteMemory = { id, callback ->
                    thread(name = "katya-memory-delete") {
                        val result = try {
                            MemoryRepository(this@MainActivity).deleteMemory(id) to null
                        } catch (error: Exception) {
                            null to (error.message ?: "No se pudo eliminar el recuerdo.")
                        }
                        runOnUiThread { callback(result.first, result.second) }
                    }
                },
                onClaimPairing = { code, callback ->
                    thread(name = "katya-pairing-claim") {
                        val result = try {
                            MemoryRepository(this@MainActivity).claimPairingCode(code) to null
                        } catch (error: Exception) {
                            null to (error.message ?: "No se pudo vincular el teléfono.")
                        }
                        runOnUiThread { callback(result.first, result.second) }
                    }
                },
                onMigrateLegacyMemories = { callback ->
                    thread(name = "katya-memory-import") {
                        val result = try {
                            MemoryRepository(this@MainActivity).migrateLegacyMemories() to null
                        } catch (error: Exception) {
                            null to (error.message ?: "No se pudieron importar los recuerdos.")
                        }
                        runOnUiThread { callback(result.first, result.second) }
                    }
                },
                onWebSearch = { query ->
                    val encoded = Uri.encode(query)
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/search?q=$encoded")
                    )
                    try {
                        startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        // El navegador predeterminado puede no estar disponible.
                    }
                }
            )
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }
}

private fun requestKatiaBrain(
    history: List<ChatMessage>,
    memories: List<MemoryRecord>
): ChatResult {
    var connection: HttpURLConnection? = null
    return try {
        val messages = JSONArray()
        if (memories.isNotEmpty()) {
            val memoryContext = buildString {
                append("RECUERDOS GUARDADOS EXPLÍCITAMENTE POR EL USUARIO. ")
                append("Usalos como contexto cuando sean relevantes; no inventes datos ni asumas que siguen vigentes. ")
                append("Si hay contradicciones con el mensaje actual, priorizá lo que el usuario diga ahora.\n")
                memories.take(12).forEachIndexed { index, memory ->
                    append(index + 1)
                    append(". ")
                    append(memory.content.take(450))
                    append("\n")
                }
            }
            messages.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", memoryContext.take(6_000))
            )
        }
        history.takeLast(18).forEach { item ->
            val role = if (item.sender == "Tú") "user" else "assistant"
            messages.put(
                JSONObject()
                    .put("role", role)
                    .put("content", item.text.take(4_000))
            )
        }

        val payload = JSONObject()
            .put("provider", "auto")
            .put("task", "chat")
            .put("messages", messages)

        connection = (URL(KATIA_BRAIN_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 65_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }

        connection.outputStream.use { output ->
            output.write(payload.toString().toByteArray(Charsets.UTF_8))
        }

        val statusCode = connection.responseCode
        val responseStream = if (statusCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }
        val responseText = responseStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val responseJson = JSONObject(responseText.ifBlank { "{}" })

        if (statusCode !in 200..299) {
            val detail = responseJson.optString("error").ifBlank {
                "El servidor respondió con código $statusCode."
            }
            ChatResult(error = detail)
        } else {
            val reply = responseJson.optString("reply").trim()
            if (reply.isBlank()) {
                ChatResult(error = "El cerebro de Katya devolvió una respuesta vacía.")
            } else {
                ChatResult(
                    reply = reply,
                    provider = responseJson.optString("provider").ifBlank { "IA" },
                    memoryCount = memories.size
                )
            }
        }
    } catch (error: Exception) {
        ChatResult(error = when (error) {
            is java.net.SocketTimeoutException -> "La respuesta tardó demasiado. Intentá de nuevo."
            is java.net.UnknownHostException -> "No se pudo encontrar el servidor. Revisá tu conexión a internet."
            else -> "No se pudo conectar con Katia Brain. Revisá internet e intentá de nuevo."
        })
    } finally {
        connection?.disconnect()
    }
}

@Composable
private fun KatyaApp(
    initialMessages: List<ChatMessage>,
    onHistoryChanged: (List<ChatMessage>) -> Unit,
    onSpeak: (String) -> Unit,
    onChat: (List<ChatMessage>, (ChatResult) -> Unit) -> Unit,
    onLoadMemories: (((List<MemoryRecord>?, String?) -> Unit) -> Unit),
    onSaveMemory: (String, (List<MemoryRecord>?, String?) -> Unit) -> Unit,
    onDeleteMemory: (String, (List<MemoryRecord>?, String?) -> Unit) -> Unit,
    onClaimPairing: (String, (Int?, String?) -> Unit) -> Unit,
    onMigrateLegacyMemories: ((List<MemoryRecord>?, String?) -> Unit) -> Unit,
    onWebSearch: (String) -> Unit
) {
    val messages = remember {
        mutableStateListOf<ChatMessage>().apply {
            addAll(initialMessages.takeLast(60))
            if (isEmpty()) {
                add(
                    ChatMessage(
                        "Katya",
                        "¡Hola! Soy Katya. Ya estoy preparada para conectarme a mi cerebro de IA. Podés escribirme o dictarme un mensaje."
                    )
                )
            }
        }
    }
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Asistente móvil · conectando al servicio") }
    var isLoading by remember { mutableStateOf(false) }
    var memoryDialogOpen by remember { mutableStateOf(false) }
    val memoryRecords = remember { mutableStateListOf<MemoryRecord>() }
    var memoryDraft by remember { mutableStateOf("") }
    var memoryLoading by remember { mutableStateOf(false) }
    var memoryError by remember { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var legacyMemoryCount by remember { mutableStateOf<Int?>(null) }

    fun loadMemoryRecords() {
        memoryLoading = true
        memoryError = ""
        onLoadMemories { records, error ->
            memoryLoading = false
            if (records != null) {
                memoryRecords.clear()
                memoryRecords.addAll(records)
            }
            memoryError = error.orEmpty()
        }
    }

    fun saveMemoryRecord() {
        val content = memoryDraft.trim()
        if (content.isBlank() || memoryLoading) return
        memoryLoading = true
        memoryError = ""
        onSaveMemory(content) { records, error ->
            memoryLoading = false
            if (records != null) {
                memoryRecords.clear()
                memoryRecords.addAll(records)
                memoryDraft = ""
            }
            memoryError = error.orEmpty()
        }
    }

    fun deleteMemoryRecord(id: String) {
        if (memoryLoading) return
        memoryLoading = true
        memoryError = ""
        onDeleteMemory(id) { records, error ->
            memoryLoading = false
            if (records != null) {
                memoryRecords.clear()
                memoryRecords.addAll(records)
            }
            memoryError = error.orEmpty()
        }
    }

    fun claimDevice() {
        if (memoryLoading || pairingCode.isBlank()) return
        memoryLoading = true
        memoryError = ""
        onClaimPairing(pairingCode) { count, error ->
            memoryLoading = false
            if (count != null) {
                pairingCode = ""
                legacyMemoryCount = count
                loadMemoryRecords()
                memoryError = "Teléfono vinculado correctamente."
            } else {
                memoryError = error.orEmpty()
            }
        }
    }

    fun importLegacyMemories() {
        if (memoryLoading) return
        memoryLoading = true
        memoryError = ""
        onMigrateLegacyMemories { records, error ->
            memoryLoading = false
            if (records != null) {
                memoryRecords.clear()
                memoryRecords.addAll(records)
                legacyMemoryCount = null
                memoryError = "Recuerdos antiguos importados. Los duplicados se omitieron."
            } else {
                memoryError = error.orEmpty()
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
        if (!spoken.isNullOrBlank()) input = spoken
    }

    fun sendMessage() {
        val text = input.trim()
        if (text.isEmpty() || isLoading) return

        messages.add(ChatMessage("Tú", text))
        if (messages.size > 60) {
            repeat(messages.size - 60) { messages.removeAt(0) }
        }
        onHistoryChanged(messages.toList())
        input = ""
        isLoading = true
        status = "Conectando con Katia Brain…"

        onChat(messages.toList()) { result ->
            isLoading = false
            if (!result.reply.isNullOrBlank()) {
                messages.add(ChatMessage("Katya", result.reply))
                onHistoryChanged(messages.toList())
                status = if (result.memoryWarning != null) {
                    "Conectada · memoria sin sincronizar"
                } else {
                    "Conectada · ${result.provider ?: "IA"} · ${result.memoryCount} recuerdos"
                }
                onSpeak(result.reply)
            } else {
                val errorText = result.error ?: "Ocurrió un error desconocido."
                messages.add(ChatMessage("Katya", "No pude responder esta vez. $errorText"))
                onHistoryChanged(messages.toList())
                status = "Sin conexión · servicio no disponible"
            }
        }
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0xFF17182A), Ink)))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(Violet.copy(alpha = 0.18f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("K", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    }
                    Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
                        Text("KATYA AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(status, color = Muted, fontSize = 11.sp)
                    }
                    TextButton(onClick = {
                        memoryDialogOpen = true
                        loadMemoryRecords()
                    }) {
                        Text("Memoria", color = Color(0xFFD8D1FF))
                    }
                }

                Spacer(Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Tu asistente móvil", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "Conectada al servicio de IA de Katya. El historial se guarda en este teléfono; la automatización se añadirá con permisos y confirmaciones.",
                            color = Muted,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeaturePill("Texto")
                            FeaturePill("Voz")
                            FeaturePill("IA en la nube")
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text("CONVERSACIÓN", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { message ->
                        MessageBubble(message)
                    }
                    if (isLoading) {
                        item {
                            Text("Katya está pensando…", color = Muted, fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Escribile a Katya…", color = Muted) },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-PY")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Hablá con Katya")
                            }
                            try {
                                speechLauncher.launch(intent)
                            } catch (_: ActivityNotFoundException) {
                                status = "Reconocimiento de voz no disponible"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Panel),
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Text(" Voz")
                    }
                    Button(
                        onClick = { sendMessage() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Violet),
                        enabled = !isLoading && input.isNotBlank()
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Text(if (isLoading) " Enviando…" else " Enviar")
                    }
                    Button(
                        onClick = { onWebSearch(input.ifBlank { "Google" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = Panel),
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Default.Language, contentDescription = "Buscar en Google")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("La búsqueda web de Katya se activa cuando la consulta necesita información actual.", color = Muted, fontSize = 11.sp)
            }
        }
        if (memoryDialogOpen) {
            AlertDialog(
                onDismissRequest = { memoryDialogOpen = false },
                title = { Text("Memoria de Katya") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Vinculá este teléfono con la memoria de Katya en la web usando un código temporal.",
                            color = Muted,
                            fontSize = 13.sp
                        )
                        OutlinedTextField(
                            value = pairingCode,
                            onValueChange = { pairingCode = it.filter { ch -> ch.isLetterOrDigit() }.take(32) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Código de 32 caracteres de la web") },
                            singleLine = true
                        )
                        Button(
                            onClick = { claimDevice() },
                            enabled = pairingCode.length == 32 && !memoryLoading,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Violet)
                        ) {
                            Text("Vincular con la web")
                        }
                        if (legacyMemoryCount != null && legacyMemoryCount!! > 0) {
                            Text(
                                "Encontré ${legacyMemoryCount} recuerdos en el perfil antiguo de este teléfono. Siguen separados hasta que confirmes.",
                                color = Color(0xFFFFD58A),
                                fontSize = 12.sp
                            )
                            Button(
                                onClick = { importLegacyMemories() },
                                enabled = !memoryLoading,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Panel)
                            ) {
                                Text("Importar ${legacyMemoryCount} recuerdos antiguos")
                            }
                        } else if (legacyMemoryCount == 0) {
                            Text("No había recuerdos antiguos para importar.", color = Muted, fontSize = 12.sp)
                        }
                        OutlinedTextField(
                            value = memoryDraft,
                            onValueChange = { memoryDraft = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("Ej.: Estoy aprendiendo soporte técnico…") },
                            minLines = 2,
                            maxLines = 4
                        )
                        if (memoryLoading) {
                            Text("Sincronizando…", color = Muted, fontSize = 12.sp)
                        }
                        if (memoryError.isNotBlank()) {
                            Text(memoryError, color = Color(0xFFFF9A9A), fontSize = 12.sp)
                        }
                        if (memoryRecords.isEmpty() && !memoryLoading) {
                            Text("Todavía no hay recuerdos guardados.", color = Muted, fontSize = 12.sp)
                        }
                        LazyColumn(
                            modifier = Modifier.heightIn(max = 220.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(memoryRecords, key = { it.id }) { memory ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        memory.content,
                                        modifier = Modifier.weight(1f),
                                        color = Color(0xFFF2F3F8),
                                        fontSize = 12.sp
                                    )
                                    TextButton(
                                        enabled = !memoryLoading,
                                        onClick = { deleteMemoryRecord(memory.id) }
                                    ) {
                                        Text("Borrar", color = Color(0xFFFFA0A0))
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = memoryDraft.isNotBlank() && !memoryLoading,
                        onClick = { saveMemoryRecord() }
                    ) {
                        Text("Guardar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { memoryDialogOpen = false }) {
                        Text("Cerrar")
                    }
                }
            )
        }
    }
}

@Composable
private fun FeaturePill(label: String) {
    Surface(color = Violet.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = Color(0xFFD8D1FF), fontSize = 11.sp)
    }
}

@Composable
private fun MessageBubble(message: ChatMessage) {
    val isKatya = message.sender == "Katya"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isKatya) Alignment.Start else Alignment.End
    ) {
        Text(message.sender, color = Muted, fontSize = 10.sp)
        Surface(
            color = if (isKatya) Panel else Violet.copy(alpha = 0.24f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                message.text,
                modifier = Modifier.padding(12.dp),
                color = Color(0xFFF2F3F8),
                fontSize = 14.sp
            )
        }
    }
}

private data class ChatMessage(val sender: String, val text: String)
private data class ChatResult(
    val reply: String? = null,
    val provider: String? = null,
    val error: String? = null,
    val memoryCount: Int = 0,
    val memoryWarning: String? = null
)
