package com.example.deepskin

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deepskin.ui.theme.DeepSkinTheme
import com.example.deepskin.ui.theme.PrimaryAccent
import com.example.deepskin.ui.theme.SecondaryAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import org.pytorch.torchvision.TensorImageUtils
import java.io.File
import java.io.FileOutputStream
import kotlin.math.exp

enum class Screen {
    LOGIN,
    HOME,
    ANALYSIS,
    CHAT
}

data class PredictionResult(
    val disease: Disease,
    val confidence: Float,
    val allProbabilities: List<Float>
)

class MainActivity : ComponentActivity() {

    private var model: Module? = null
    private var modelError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            model = Module.load(assetFilePath("deepskin_model_ts.pt"))
        } catch (e: Exception) {
            Log.e("DeepSkin", "Failed to load model", e)
            modelError = "Failed to load AI model: ${e.message}"
        }

        setContent {
            DeepSkinTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    // Start at LOGIN if not authenticated, HOME if already logged in
                    var currentScreen by remember {
                        mutableStateOf(if (FirebaseHelper.isLoggedIn) Screen.HOME else Screen.LOGIN)
                    }
                    var previousScreen by remember { mutableStateOf<Screen?>(null) }
                    var chatQuery by remember { mutableStateOf<String?>(null) }

                    // Handle system back button
                    BackHandler(enabled = currentScreen != Screen.HOME && currentScreen != Screen.LOGIN) {
                        when (currentScreen) {
                            Screen.CHAT -> {
                                chatQuery = null
                                currentScreen = previousScreen ?: Screen.HOME
                                previousScreen = null
                            }
                            Screen.ANALYSIS -> {
                                currentScreen = Screen.HOME
                                previousScreen = null
                            }
                            else -> {}
                        }
                    }

                    when (currentScreen) {
                        Screen.LOGIN -> {
                            AuthScreen(
                                onAuthSuccess = {
                                    currentScreen = Screen.HOME
                                }
                            )
                        }
                        Screen.HOME -> {
                            HomeScreen(
                                onAnalysisClicked = {
                                    previousScreen = Screen.HOME
                                    currentScreen = Screen.ANALYSIS
                                },
                                onChatClicked = {
                                    chatQuery = null
                                    previousScreen = Screen.HOME
                                    currentScreen = Screen.CHAT
                                },
                                onLogout = {
                                    FirebaseHelper.signOut()
                                    currentScreen = Screen.LOGIN
                                }
                            )
                        }
                        Screen.ANALYSIS -> {
                            AnalysisScreen(
                                onPredict = { bitmap -> runInference(bitmap) },
                                onBack = {
                                    currentScreen = Screen.HOME
                                    previousScreen = null
                                },
                                onAskAI = { diseaseQuery ->
                                    chatQuery = diseaseQuery
                                    previousScreen = Screen.ANALYSIS
                                    currentScreen = Screen.CHAT
                                },
                                modelError = modelError
                            )
                        }
                        Screen.CHAT -> {
                            ChatbotScreen(initialQuery = chatQuery) {
                                chatQuery = null
                                currentScreen = previousScreen ?: Screen.HOME
                                previousScreen = null
                            }
                        }
                    }
                }
            }
        }
    }

    private suspend fun runInference(bitmap: Bitmap): PredictionResult = withContext(Dispatchers.IO) {
        val loadedModel = model ?: throw IllegalStateException("Model not loaded")

        // Resize to 224x224 as expected by the model
        val resizedBitmap = Bitmap.createScaledBitmap(bitmap, 224, 224, true)

        val inputTensor: Tensor = TensorImageUtils.bitmapToFloat32Tensor(
            resizedBitmap,
            TensorImageUtils.TORCHVISION_NORM_MEAN_RGB,
            TensorImageUtils.TORCHVISION_NORM_STD_RGB
        )
        val outputTensor = loadedModel.forward(IValue.from(inputTensor)).toTensor()
        val scores = outputTensor.dataAsFloatArray

        // Apply softmax to get probabilities
        val maxScore = scores.max()
        val expScores = scores.map { exp((it - maxScore).toDouble()).toFloat() }
        val sumExp = expScores.sum()
        val probabilities = expScores.map { it / sumExp }

        val maxIndex = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0
        val confidence = probabilities[maxIndex]

        PredictionResult(
            disease = diseaseList[maxIndex],
            confidence = confidence,
            allProbabilities = probabilities
        )
    }

    private fun assetFilePath(assetName: String): String {
        val file = File(filesDir, assetName)
        // Always overwrite to ensure the latest model is used after an update
        assets.open(assetName).use { inStream ->
            FileOutputStream(file).use { outStream ->
                val buffer = ByteArray(4096)
                var read: Int
                while (inStream.read(buffer).also { read = it } != -1) {
                    outStream.write(buffer, 0, read)
                }
            }
        }
        return file.absolutePath
    }
}

// ─── Home Screen ────────────────────────────────────────────────────────────────

@Composable
fun HomeScreen(onAnalysisClicked: () -> Unit, onChatClicked: () -> Unit, onLogout: () -> Unit) {
    val userName = FirebaseHelper.currentUser?.displayName ?: "User"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(32.dp))

        // Top row: Logo + Logout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppLogo()
            TextButton(onClick = onLogout) {
                Icon(
                    Icons.Default.ExitToApp,
                    contentDescription = "Logout",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "Logout",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Greeting
        Text(
            text = "Hello, $userName 👋",
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "AI-Powered Skin Analysis",
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            lineHeight = 36.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Detect potential skin conditions using deep learning. Capture or upload a photo for instant analysis.",
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(40.dp))

        ActionCard(
            title = "Skin Analysis",
            subtitle = "Scan a skin lesion for AI classification",
            icon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(28.dp)) },
            onClick = onAnalysisClicked
        )

        Spacer(modifier = Modifier.height(16.dp))

        ActionCard(
            title = "AI Dermatology Chat",
            subtitle = "Ask questions about skin health",
            icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(28.dp)) },
            onClick = onChatClicked
        )

    }
}

@Composable
fun ActionCard(
    title: String,
    subtitle: String = "",
    icon: @Composable () -> Unit = {},
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .padding(20.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                icon()
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(text = title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    if (subtitle.isNotEmpty()) {
                        Text(
                            text = subtitle,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
        }
    }
}

// ─── Analysis Screen ────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(
    onPredict: suspend (Bitmap) -> PredictionResult,
    onBack: () -> Unit,
    onAskAI: (String?) -> Unit,
    modelError: String? = null
) {
    var prediction by remember { mutableStateOf<PredictionResult?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCamera by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val input = context.contentResolver.openInputStream(it)
            bitmap = BitmapFactory.decodeStream(input)
            prediction = null
            errorMessage = null
        }
    }

    if (showCamera) {
        CameraCapture {
            bitmap = it
            prediction = null
            errorMessage = null
            showCamera = false
        }
    } else {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Skin Analysis") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { onAskAI(null) }) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Ask AI", tint = PrimaryAccent)
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Model error banner
                if (modelError != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = modelError,
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Image preview card
                Card(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        bitmap?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = "Selected Image",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } ?: Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Placeholder icon",
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                "Select or capture an image of a skin lesion for analysis",
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Image source buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { imagePicker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Gallery")
                    }
                    OutlinedButton(
                        onClick = { showCamera = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Camera")
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Predict button
                Button(
                    onClick = {
                        bitmap?.let {
                            coroutineScope.launch {
                                isLoading = true
                                errorMessage = null
                                try {
                                    val result = onPredict(it)
                                    prediction = result
                                    // Save scan result to Firebase
                                    FirebaseHelper.saveScanResult(result)
                                } catch (e: Exception) {
                                    errorMessage = "Analysis failed: ${e.message}"
                                } finally {
                                    isLoading = false
                                }
                            }
                        }
                    },
                    enabled = bitmap != null && !isLoading && modelError == null,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                    contentPadding = PaddingValues(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.horizontalGradient(colors = listOf(PrimaryAccent, SecondaryAccent)),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Analyze Skin Lesion", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                // Error message
                errorMessage?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Results
                prediction?.let { result ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically()
                    ) {
                        Column {
                            ResultCard(result)

                            Spacer(modifier = Modifier.height(16.dp))

                            // Ask AI button
                            Button(
                                onClick = {
                                    val disease = result.disease
                                    val query = "I was diagnosed with ${disease.fullName} (${disease.name.uppercase()}) " +
                                        "with ${"%.1f".format(result.confidence * 100)}% confidence. " +
                                        "Please provide detailed information about this condition including: " +
                                        "treatment options, recommended medications, home remedies, " +
                                        "prevention tips, and when to see a doctor urgently."
                                    onAskAI(query)
                                },
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp),
                                contentPadding = PaddingValues(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            brush = Brush.horizontalGradient(colors = listOf(SecondaryAccent, PrimaryAccent)),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Ask AI About This", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

// ─── Result Card ────────────────────────────────────────────────────────────────

@Composable
fun ResultCard(result: PredictionResult) {
    val disease = result.disease
    val confidence = result.confidence
    val severityColor = when (disease.severity) {
        Severity.LOW -> Color(0xFF4CAF50)
        Severity.MEDIUM -> Color(0xFFFFC107)
        Severity.HIGH -> Color(0xFFF44336)
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {

        // ── Header Card ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = disease.fullName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "(${disease.name.uppercase()})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text(disease.severity.label, fontSize = 12.sp) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = severityColor.copy(alpha = 0.2f),
                            labelColor = severityColor
                        )
                    )
                    if (disease.isCancerous) {
                        SuggestionChip(
                            onClick = {},
                            label = { Text("⚠ Cancerous", fontSize = 12.sp) },
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = Color(0xFFF44336).copy(alpha = 0.2f),
                                labelColor = Color(0xFFF44336)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("Confidence: ${"%.1f".format(confidence * 100)}%", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { confidence },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = severityColor,
                    trackColor = severityColor.copy(alpha = 0.15f)
                )

                Spacer(modifier = Modifier.height(14.dp))
                Text(text = disease.description, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            }
        }

        // ── Infection Info Chart ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("📊 Infection Analysis Chart", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(16.dp))
                InfectionBarChart(
                    probabilities = result.allProbabilities,
                    highlightIndex = diseaseList.indexOf(disease)
                )
            }
        }

        // ── Symptoms ──
        InfoSectionCard(
            title = "🩺 Symptoms",
            items = disease.symptoms
        )

        // ── Causes ──
        InfoSectionCard(
            title = "🔬 Causes",
            items = disease.causes
        )

        // ── Prescriptions / Treatment ──
        InfoSectionCard(
            title = "💊 Prescriptions & Treatment",
            items = disease.prescriptions
        )

        // ── Recommendation ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (disease.isCancerous)
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                else
                    PrimaryAccent.copy(alpha = 0.1f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("💡 Recommendation", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = disease.recommendation, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            }
        }
    }
}

// ─── Info Section Card ──────────────────────────────────────────────────────────

@Composable
fun InfoSectionCard(title: String, items: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(10.dp))
            items.forEach { item ->
                Row(
                    modifier = Modifier.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text("•", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp, top = 1.dp))
                    Text(text = item, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                }
            }
        }
    }
}

// ─── Infection Bar Chart ────────────────────────────────────────────────────────

@Composable
fun InfectionBarChart(probabilities: List<Float>, highlightIndex: Int) {
    val barColors = listOf(
        Color(0xFFF44336), // akiec - red
        Color(0xFFE91E63), // bcc - pink
        Color(0xFF4CAF50), // bkl - green
        Color(0xFF2196F3), // df - blue
        Color(0xFFFF5722), // mel - deep orange
        Color(0xFF8BC34A), // nv - light green
        Color(0xFF9C27B0)  // vasc - purple
    )
    val labels = diseaseList.map { it.name.uppercase() }

    Column {
        probabilities.forEachIndexed { index, prob ->
            val isHighlight = index == highlightIndex
            val percentage = prob * 100f

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Label
                Text(
                    text = labels[index],
                    fontSize = 12.sp,
                    fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                    color = if (isHighlight) barColors[index] else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.width(52.dp)
                )

                // Bar
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColors[index].copy(alpha = 0.1f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction = prob.coerceIn(0.01f, 1f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isHighlight)
                                    Brush.horizontalGradient(listOf(barColors[index], barColors[index].copy(alpha = 0.7f)))
                                else
                                    Brush.horizontalGradient(listOf(barColors[index].copy(alpha = 0.5f), barColors[index].copy(alpha = 0.3f)))
                            )
                    )
                }

                // Percentage
                Text(
                    text = "${"%.1f".format(percentage)}%",
                    fontSize = 11.sp,
                    fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                    color = if (isHighlight) barColors[index] else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.width(48.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}
