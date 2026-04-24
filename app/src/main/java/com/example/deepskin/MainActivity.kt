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
// ...existing imports...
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
    private var inferencePredictor: InferencePredictor? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        try {
            model = Module.load(assetFilePath("deepskin_model_ts.pt"))
            inferencePredictor = InferencePredictor(model)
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

                    // Handle system back button - disable on HOME and LOGIN, handle navigation on others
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
                                inferencePredictor = inferencePredictor,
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

        try {
            Log.d("Inference", "Starting inference with bitmap: ${bitmap.width}x${bitmap.height}")

            // Resize to 224x224 as expected by the model
            val resizedBitmap = try {
                Bitmap.createScaledBitmap(bitmap, 224, 224, true)
            } catch (e: Exception) {
                Log.e("Inference", "Failed to resize bitmap: ${e.message}", e)
                throw RuntimeException("Bitmap resize failed: ${e.message}", e)
            }

            Log.d("Inference", "Bitmap resized to 224x224")

            val inputTensor: Tensor = try {
                TensorImageUtils.bitmapToFloat32Tensor(
                    resizedBitmap,
                    TensorImageUtils.TORCHVISION_NORM_MEAN_RGB,
                    TensorImageUtils.TORCHVISION_NORM_STD_RGB
                )
            } catch (e: Exception) {
                Log.e("Inference", "Failed to create tensor: ${e.message}", e)
                throw RuntimeException("Tensor creation failed: ${e.message}", e)
            }

            Log.d("Inference", "Input tensor created successfully")

            val outputTensor = try {
                loadedModel.forward(IValue.from(inputTensor)).toTensor()
            } catch (e: Exception) {
                Log.e("Inference", "Model forward pass failed: ${e.message}", e)
                throw RuntimeException("Model inference failed: ${e.message}", e)
            }

            val scores = try {
                outputTensor.dataAsFloatArray
            } catch (e: Exception) {
                Log.e("Inference", "Failed to get scores: ${e.message}", e)
                throw RuntimeException("Failed to extract scores: ${e.message}", e)
            }

            Log.d("Inference", "Got scores with ${scores.size} values")

            if (scores.isEmpty()) {
                Log.e("Inference", "Scores array is empty!")
                throw RuntimeException("Model returned empty scores")
            }

            if (scores.size != diseaseList.size) {
                Log.w("Inference", "Score count (${scores.size}) doesn't match disease list (${diseaseList.size})")
            }

            // Apply softmax to get probabilities
            val maxScore = scores.maxOrNull() ?: 0f
            val expScores = scores.map { exp((it - maxScore).toDouble()).toFloat() }
            val sumExp = expScores.sum()

            if (sumExp <= 0f) {
                Log.e("Inference", "Sum of exponentials is zero or negative!")
                throw RuntimeException("Softmax calculation failed")
            }

            val probabilities = expScores.map { it / sumExp }

            val maxIndex = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0

            // Validate maxIndex
            if (maxIndex < 0 || maxIndex >= diseaseList.size) {
                Log.e("Inference", "Invalid maxIndex: $maxIndex, diseaseList size: ${diseaseList.size}")
                throw RuntimeException("Invalid prediction index: $maxIndex")
            }

            val confidence = probabilities[maxIndex]

            Log.d("Inference", "Prediction: ${diseaseList[maxIndex].name} with confidence: ${"%.2f".format(confidence * 100)}%")

            return@withContext PredictionResult(
                disease = diseaseList[maxIndex],
                confidence = confidence,
                allProbabilities = probabilities
            )
        } catch (e: Exception) {
            Log.e("Inference", "Inference failed: ${e.message}", e)
            throw RuntimeException("Inference failed: ${e.message}", e)
        }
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
                    Icons.AutoMirrored.Filled.ArrowBack,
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
    inferencePredictor: InferencePredictor?,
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
        try {
            uri?.let { imageUri ->
                coroutineScope.launch(Dispatchers.IO) {
                    try {
                        Log.d("ImagePicker", "Loading image from URI: $imageUri")
                        val input = context.contentResolver.openInputStream(imageUri)

                        if (input != null) {
                            try {
                                // Read and decode the bitmap
                                val decodedBitmap = BitmapFactory.decodeStream(input)
                                input.close()

                                if (decodedBitmap != null) {
                                    // Verify bitmap dimensions
                                    if (decodedBitmap.width > 0 && decodedBitmap.height > 0) {
                                        withContext(Dispatchers.Main) {
                                            bitmap = decodedBitmap
                                            prediction = null
                                            errorMessage = null
                                            Log.d("ImagePicker", "Image loaded successfully: ${decodedBitmap.width}x${decodedBitmap.height}")
                                        }
                                    } else {
                                        withContext(Dispatchers.Main) {
                                            errorMessage = "Image has invalid dimensions"
                                            Log.e("ImagePicker", "Invalid bitmap dimensions: ${decodedBitmap.width}x${decodedBitmap.height}")
                                        }
                                    }
                                } else {
                                    withContext(Dispatchers.Main) {
                                        errorMessage = "Failed to decode image - try a different image"
                                        Log.e("ImagePicker", "BitmapFactory returned null for URI: $imageUri")
                                    }
                                }
                            } catch (e: OutOfMemoryError) {
                                withContext(Dispatchers.Main) {
                                    errorMessage = "Image is too large - please use a smaller image"
                                    Log.e("ImagePicker", "Out of memory while decoding image", e)
                                }
                            } finally {
                                try {
                                    input.close()
                                } catch (e: Exception) {
                                    Log.e("ImagePicker", "Error closing stream", e)
                                }
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                errorMessage = "Failed to read image file"
                                Log.e("ImagePicker", "Could not open input stream for URI: $imageUri")
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            Log.e("ImagePicker", "Error loading image from URI: $imageUri", e)
                            errorMessage = "Error loading image: ${e.message}"
                        }
                    }
                }
            } ?: run {
                errorMessage = "No image selected"
                Log.w("ImagePicker", "No image URI provided")
            }
        } catch (e: Exception) {
            Log.e("ImagePicker", "Unexpected error in image picker", e)
            errorMessage = "Unexpected error: ${e.message}"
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

                Spacer(modifier = Modifier.height(12.dp))

                // Ask Me button (general dermatology questions)
                Button(
                    onClick = { onAskAI("I have general questions about skin health and dermatology. Can you help me?") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
                    contentPadding = PaddingValues(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                brush = Brush.horizontalGradient(colors = listOf(SecondaryAccent, PrimaryAccent)),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ask Me", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Predict button
                Button(
                    onClick = {
                        bitmap?.let { originalBitmap ->
                            // Validate bitmap
                            if (originalBitmap.width <= 0 || originalBitmap.height <= 0) {
                                errorMessage = "Invalid bitmap dimensions"
                                Log.e("AnalysisScreen", "Invalid bitmap: ${originalBitmap.width}x${originalBitmap.height}")
                                return@let
                            }
                            
                            coroutineScope.launch {
                                isLoading = true
                                errorMessage = null
                                try {
                                    Log.d("AnalysisScreen", "Starting analysis with bitmap: ${originalBitmap.width}x${originalBitmap.height}")

                                    // Block non-skin images before any inference path (enhanced or fallback).
                                    inferencePredictor?.requireSkinImage(originalBitmap)

                                    // Use enhanced predictor with safety processing
                                    val enhancedResult = try {
                                        if (inferencePredictor != null) {
                                            Log.d("AnalysisScreen", "Using enhanced predictor")
                                            inferencePredictor.predictEnhanced(originalBitmap)
                                        } else {
                                            Log.w("AnalysisScreen", "InferencePredictor is null")
                                            null
                                        }
                                    } catch (e: IllegalArgumentException) {
                                        // This is our Skin Guard triggering
                                        withContext(Dispatchers.Main) {
                                            errorMessage = e.message
                                            isLoading = false
                                        }
                                        return@launch
                                    } catch (e: Exception) {
                                        Log.e("AnalysisScreen", "Enhanced prediction failed: ${e.message}", e)
                                        null
                                    }

                                    prediction = enhancedResult?.prediction ?: run {
                                        Log.d("AnalysisScreen", "Fallback to basic prediction")
                                        // If enhanced failed but NOT due to skin guard, try basic
                                        try {
                                            onPredict(originalBitmap)
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }

                                    if (prediction != null) {
                                        Log.d("AnalysisScreen", "Prediction complete: ${prediction!!.disease.name}, confidence: ${"%.2f".format(prediction!!.confidence * 100)}%")
                                    } else {
                                        Log.e("AnalysisScreen", "Prediction returned null!")
                                        errorMessage = "Prediction failed: no result"
                                        return@launch
                                    }

                                    // Show quality warnings if any
                                    if (enhancedResult != null && enhancedResult.qualityIssues.isNotEmpty()) {
                                        errorMessage = "Quality issues: ${enhancedResult.qualityIssues.joinToString(", ")}"
                                    }

                                    // Save scan result to Firebase (async, non-blocking)
                                    try {
                                        if (prediction != null) {
                                            FirebaseHelper.saveScanResult(prediction!!)
                                            Log.d("AnalysisScreen", "Scan result saved to Firebase")
                                        }
                                    } catch (e: Exception) {
                                        Log.e("AnalysisScreen", "Failed to save to Firebase: ${e.message}", e)
                                        // Don't fail the entire analysis if Firebase save fails
                                    }
                                } catch (e: OutOfMemoryError) {
                                    Log.e("AnalysisScreen", "Out of memory during analysis", e)
                                    errorMessage = "Analysis failed: insufficient memory. Try a smaller image."
                                } catch (e: IllegalArgumentException) {
                                    Log.e("AnalysisScreen", "Image rejected by skin guard: ${e.message}", e)
                                    errorMessage = e.message ?: InferencePredictor.NON_SKIN_ERROR_MESSAGE
                                } catch (e: Exception) {
                                    Log.e("AnalysisScreen", "Analysis failed: ${e.message}", e)
                                    errorMessage = "Analysis failed: ${e.message}"
                                } finally {
                                    isLoading = false
                                }
                            }
                        } ?: run {
                            Log.e("AnalysisScreen", "Bitmap is null when trying to analyze")
                            errorMessage = "No image selected"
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

        // ── Safety Alert ──
        if (disease.isCancerous || disease.severity == Severity.HIGH) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFF44336).copy(alpha = 0.15f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "🚨 ALERT",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFFF44336)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (disease.name == "mel") {
                        Text(
                            if (confidence * 100 < 70) {
                                "⚠️ Possible Melanoma - REQUIRES IMMEDIATE DERMATOLOGIST REVIEW"
                            } else {
                                "🚨 Melanoma Likely - REQUIRES IMMEDIATE DERMATOLOGIST REVIEW"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp,
                            color = Color(0xFFF44336)
                        )
                    } else if (disease.name in listOf("akiec", "bcc")) {
                        Text(
                            "This is a high-risk condition. Professional evaluation needed.",
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp,
                            color = Color(0xFFF44336)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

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
                            label = { Text("⚠ Potentially Cancerous", fontSize = 12.sp) },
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

        // ── Symptoms ──
        InfoSectionCard(
            title = "🩺 Common Symptoms",
            items = disease.symptoms
        )

        // ── Causes ──
        InfoSectionCard(
            title = "🔬 Known Causes & Risk Factors",
            items = disease.causes
        )

        // ── Prevention ──
        InfoSectionCard(
            title = "🛡️ Prevention Tips",
            items = disease.prevention
        )

        // ── Diagnostics ──
        InfoSectionCard(
            title = "🔍 Diagnostic Steps",
            items = disease.diagnosticSteps
        )

        // ── Prescriptions / Treatment ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("💊 Treatment Options & Prescriptions", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(10.dp))
                disease.prescriptions.forEach { prescription ->
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text("✓", fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(end = 8.dp, top = 1.dp), color = PrimaryAccent)
                        Text(text = prescription, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
                    }
                }
            }
        }

        // ── Risk Level & Urgency ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = when {
                    disease.isCancerous && disease.severity == Severity.HIGH -> Color(0xFFF44336).copy(alpha = 0.15f)
                    disease.severity == Severity.HIGH -> Color(0xFFFF9800).copy(alpha = 0.15f)
                    disease.severity == Severity.MEDIUM -> Color(0xFFFFC107).copy(alpha = 0.15f)
                    else -> PrimaryAccent.copy(alpha = 0.1f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("⚡ Risk Assessment", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(8.dp))
                val riskText = when {
                    disease.isCancerous && disease.severity == Severity.HIGH ->
                        "This condition may be cancerous. Seek immediate medical evaluation from a qualified dermatologist."
                    disease.severity == Severity.HIGH ->
                        "This is a high-risk condition requiring prompt professional medical attention."
                    disease.severity == Severity.MEDIUM ->
                        "This condition requires medical evaluation. Schedule an appointment with your dermatologist."
                    else ->
                        "This is generally a benign condition. Regular monitoring and proper skincare are recommended."
                }
                Text(text = riskText, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            }
        }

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
                Text("💡 Professional Recommendation", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = disease.recommendation, style = MaterialTheme.typography.bodyMedium, lineHeight = 20.sp)
            }
        }

        // ── Important Disclaimer ──
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("ℹ️ Important Notice", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "This analysis is AI-powered and should not replace professional medical diagnosis. Always consult with a licensed dermatologist for accurate diagnosis and treatment planning.",
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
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
        Color(0xFFF44336), // akiec
        Color(0xFFE91E63), // bcc
        Color(0xFF9C27B0), // bkl
        Color(0xFF673AB7), // df
        Color(0xFF3F51B5), // fungal
        Color(0xFF2196F3), // infection
        Color(0xFF03A9F4), // mel
        Color(0xFF00BCD4), // normal
        Color(0xFF009688), // nv
        Color(0xFF4CAF50)  // vasc
    )
    val labels = diseaseList.map { it.name.uppercase() }

    Column {
        probabilities.forEachIndexed { index, prob ->
            val isHighlight = index == highlightIndex
            val percentage = prob * 100f
            
            // Use a fallback color if index is out of bounds for barColors
            val barColor = if (index < barColors.size) barColors[index] else Color.Gray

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
                    color = if (isHighlight) barColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.width(52.dp)
                )

                // Bar
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(20.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor.copy(alpha = 0.1f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction = prob.coerceIn(0.01f, 1f))
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isHighlight)
                                    Brush.horizontalGradient(listOf(barColor, barColor.copy(alpha = 0.7f)))
                                else
                                    Brush.horizontalGradient(listOf(barColor.copy(alpha = 0.5f), barColor.copy(alpha = 0.3f)))
                            )
                    )
                }

                // Percentage
                Text(
                    text = "${"%.1f".format(percentage)}%",
                    fontSize = 11.sp,
                    fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
                    color = if (isHighlight) barColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.width(48.dp),
                    textAlign = TextAlign.End
                )
            }
        }
    }
}
