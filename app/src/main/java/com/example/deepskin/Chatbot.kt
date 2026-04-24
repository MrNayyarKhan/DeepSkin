package com.example.deepskin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.deepskin.ui.theme.PrimaryAccent
import com.example.deepskin.ui.theme.SecondaryAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class MessageAuthor {
    USER,
    BOT
}

data class ChatMessage(
    val text: String,
    val author: MessageAuthor,
    val isLoading: Boolean = false
)

class ChatViewModel : ViewModel() {

    private val _uiState = MutableStateFlow<ChatUiState>(ChatUiState.Initial)
    val uiState = _uiState.asStateFlow()

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    // Maintain conversation history for context
    private val conversationHistory = mutableListOf(
        JSONObject().apply {
            put("role", "system")
            put("content",
                "You are a professional dermatology assistant for the DeepSkin app. " +
                "You provide detailed, helpful guidance about skin conditions, treatments, " +
                "prescriptions, skin care routines, home remedies, prevention tips, severity assessment, " +
                "and dermatology topics. " +
                "Be concise, knowledgeable, and empathetic. Give direct answers with actionable advice and specific information. " +
                "Provide comprehensive details about medication options, treatment protocols, and when professional care is needed. " +
                "If asked about non-dermatology topics, politely redirect to skin health topics."
            )
        }
    )

    fun sendMessage(message: String) {
        viewModelScope.launch {
            _uiState.value = ChatUiState.Loading
            try {
                // Add user message to history
                conversationHistory.add(JSONObject().apply {
                    put("role", "user")
                    put("content", message)
                })

                val response = callOpenAI()

                // Add assistant response to history
                conversationHistory.add(JSONObject().apply {
                    put("role", "assistant")
                    put("content", response)
                })

                _uiState.value = ChatUiState.Success(response)
            } catch (e: Exception) {
                _uiState.value = ChatUiState.Error(e.message ?: "An unknown error occurred")
            }
        }
    }

    private suspend fun callOpenAI(): String = withContext(Dispatchers.IO) {
        val messagesArray = JSONArray()
        conversationHistory.forEach { messagesArray.put(it) }

        val requestBody = JSONObject().apply {
            put("model", "llama-3.3-70b-versatile")
            put("messages", messagesArray)
            put("max_tokens", 1024)
            put("temperature", 0.7)
        }

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .addHeader("Authorization", "Bearer ${BuildConfig.GROQ_API_KEY}")
            .addHeader("Content-Type", "application/json")
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val body = response.body?.string() ?: throw Exception("Empty response")

        if (!response.isSuccessful) {
            val errorJson = JSONObject(body)
            val errorMsg = errorJson.optJSONObject("error")?.optString("message") ?: "API error ${response.code}"
            throw Exception(errorMsg)
        }

        val json = JSONObject(body)
        json.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
            .trim()
    }
}

sealed interface ChatUiState {
    object Initial : ChatUiState
    object Loading : ChatUiState
    data class Success(val message: String) : ChatUiState
    data class Error(val message: String) : ChatUiState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatbotScreen(initialQuery: String? = null, onBack: () -> Unit) {
    val viewModel: ChatViewModel = viewModel()
    val chatUiState by viewModel.uiState.collectAsState()
    var message by remember { mutableStateOf("") }
    val conversation = remember {
        mutableStateListOf(
            ChatMessage(
                text = "Hello! I'm your DeepSkin AI dermatology assistant. Ask me anything about skin conditions, treatments, or prescriptions. 🩺",
                author = MessageAuthor.BOT
            )
        )
    }

    // Auto-send initial query when coming from analysis screen
    var hasAutoSent by remember { mutableStateOf(false) }
    LaunchedEffect(initialQuery) {
        if (!hasAutoSent && !initialQuery.isNullOrBlank()) {
            hasAutoSent = true
            conversation.add(0, ChatMessage(text = initialQuery, author = MessageAuthor.USER))
            conversation.add(0, ChatMessage(text = "", author = MessageAuthor.BOT, isLoading = true))
            viewModel.sendMessage(initialQuery)
        }
    }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI Dermatology Chat") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
                reverseLayout = true
            ) {
                items(conversation) { msg ->
                    if (msg.author == MessageAuthor.USER) {
                        UserMessage(text = msg.text)
                    } else {
                        BotMessage(text = msg.text, isLoading = msg.isLoading)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = message,
                    onValueChange = { message = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask about skin health...") },
                    shape = RoundedCornerShape(24.dp),
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    )
                )
                IconButton(
                    onClick = {
                        if (message.isNotBlank()) {
                            conversation.add(0, ChatMessage(text = message, author = MessageAuthor.USER))
                            conversation.add(0, ChatMessage(text = "", author = MessageAuthor.BOT, isLoading = true))
                            coroutineScope.launch { listState.animateScrollToItem(0) }
                            viewModel.sendMessage(message)
                            message = ""
                        }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            brush = Brush.horizontalGradient(listOf(PrimaryAccent, SecondaryAccent))
                        )
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = Color.White
                    )
                }
            }
        }
    }

    LaunchedEffect(chatUiState) {
        val loadingMessageIndex = conversation.indexOfFirst { it.isLoading }
        if (loadingMessageIndex != -1) {
            val newMessage = when (val state = chatUiState) {
                is ChatUiState.Success -> {
                    ChatMessage(text = state.message.takeIf { it.isNotBlank() } ?: "Sorry, I don't have a response for that.", author = MessageAuthor.BOT)
                }
                is ChatUiState.Error -> {
                    ChatMessage(text = "Error: ${state.message}", author = MessageAuthor.BOT)
                }
                else -> null
            }

            if (newMessage != null) {
                conversation[loadingMessageIndex] = newMessage
                coroutineScope.launch { listState.animateScrollToItem(0) }
            }
        }
    }
}

@Composable
fun UserMessage(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(12.dp)
        ) {
            Text(text = text, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
fun BotMessage(text: String, isLoading: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(12.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp))
            } else {
                Text(text = text, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
