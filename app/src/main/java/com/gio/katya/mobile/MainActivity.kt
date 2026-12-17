package com.gio.katya.mobile

import android.content.ActivityNotFoundException
import android.content.Intent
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
import java.util.Locale

private val Ink = Color(0xFF10131C)
private val Panel = Color(0xFF1A2030)
private val Violet = Color(0xFF8875F5)
private val Muted = Color(0xFF9AA4B8)

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale("es", "PY")
        }

        setContent {
            KatyaApp(
                onSpeak = { text ->
                    if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "katya_reply")
                },
                onWebSearch = { query ->
                    val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", query)
                    try {
                        startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                            "https://www.google.com/search?q=" + android.net.Uri.encode(query)
                        )))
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

@Composable
private fun KatyaApp(
    onSpeak: (String) -> Unit,
    onWebSearch: (String) -> Unit
) {
    val messages = remember {
        mutableStateListOf(
            ChatMessage(
                "Katya",
                "¡Hola! Soy Katya. Esta es mi primera versión móvil. Ya puedo preparar búsquedas web y hablar con la voz disponible en tu Android. Mi conexión con el cerebro de IA todavía está pendiente."
            )
        )
    }
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Versión inicial · funciones básicas") }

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
        if (text.isEmpty()) return
        messages.add(ChatMessage("Tú", text))
        input = ""

        val lower = text.lowercase()
        when {
            lower.startsWith("busca ") || lower.startsWith("buscar ") -> {
                val query = text.substringAfter(" ").trim()
                if (query.isNotBlank()) {
                    messages.add(ChatMessage("Katya", "Voy a abrir una búsqueda web para: $query"))
                    onWebSearch(query)
                }
            }
            else -> {
                val reply = "Recibí tu mensaje. Mi cerebro de IA en la nube todavía no está conectado; por ahora puedo abrir búsquedas web si empezás el mensaje con «busca»."
                messages.add(ChatMessage("Katya", reply))
                onSpeak(reply)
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
                    Column(modifier = Modifier.padding(start = 12.dp)) {
                        Text("KATYA AI", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(status, color = Muted, fontSize = 11.sp)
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
                            "Base Android instalada en el proyecto. Las funciones se habilitarán por etapas y con permisos claros.",
                            color = Muted,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeaturePill("Texto")
                            FeaturePill("Voz")
                            FeaturePill("Búsqueda web")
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
                                status = "Reconocimiento de voz no disponible en este dispositivo"
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Panel)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null)
                        Text(" Voz")
                    }
                    Button(
                        onClick = { sendMessage() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Violet)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Text(" Enviar")
                    }
                    Button(
                        onClick = { onWebSearch(input.ifBlank { "Google" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = Panel)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = "Buscar en internet")
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Tip: escribí «busca clima en Asunción» para abrir Google.", color = Muted, fontSize = 11.sp)
            }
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
