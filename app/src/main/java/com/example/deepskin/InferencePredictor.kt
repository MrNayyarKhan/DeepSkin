package com.example.deepskin

import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.pytorch.IValue
import org.pytorch.Module
import org.pytorch.Tensor
import org.pytorch.torchvision.TensorImageUtils
import kotlin.math.abs
import kotlin.math.exp

/**
 * Enhanced Prediction Processor with Dual-Validation System
 */
class InferencePredictor(private val model: Module?) {

    private val safetyProcessor = SafetyPostProcessor()

    companion object {
        const val NON_SKIN_ERROR_MESSAGE = "Please enter skin disease image."
        const val CONFIDENCE_THRESHOLD = 0.70f
        const val FUNGAL_RELAXED_CONFIDENCE = 0.45f
        const val FUNGAL_SCORE_THRESHOLD = 0.40f
        private const val MIN_SKIN_RATIO = 0.18f
        private const val MIN_CENTER_SKIN_RATIO = 0.20f
        private const val MIN_CONNECTED_SKIN_RATIO = 0.08f

        val VALID_BODY_PARTS = listOf(
            "face", "scalp", "neck", "chest", "back", "arm", "hand",
            "leg", "foot", "private_area", "other"
        )

        val BODY_PART_ADVICE = mapOf(
            "face" to "Facial skin is sensitive. Avoid harsh treatments without professional guidance.",
            "scalp" to "Scalp lesions can be hidden by hair. Part your hair for clear photo.",
            "neck" to "Neck gets sun exposure. Monitor changes regularly.",
            "chest" to "Chest lesions are common. Keep area clean and dry.",
            "back" to "Back lesions are hard to self-monitor. Ask for help.",
            "arm" to "Arms get heavy sun exposure. Use sunscreen.",
            "hand" to "Hand skin is thicker. Lesions may appear different.",
            "leg" to "Legs common for dermatofibromas and vascular lesions.",
            "foot" to "Foot lesions, esp soles, need attention - melanoma possible.",
            "private_area" to "Consult dermatologist in person.",
            "other" to ""
        )
    }

    data class EnhancedResult(
        val prediction: PredictionResult,
        val processedResult: SafetyPostProcessor.ProcessedResult,
        val bodyPart: String = "other",
        val bodyPartAdvice: String = "",
        val qualityIssues: List<String> = emptyList(),
        val validationMode: String = "strict",
        val isUncertain: Boolean = false,
        val uncertaintyMessage: String = ""
    )

    private data class SkinValidationMetrics(
        val skinRatio: Float,
        val centerSkinRatio: Float,
        val connectedSkinRatio: Float,
        val isValidSkinImage: Boolean
    )

    /**
     * Blocks non-skin/non-lesion images before model inference.
     */
    fun requireSkinImage(bitmap: Bitmap) {
        val metrics = analyzeSkinContent(bitmap)
        Log.d(
            "SkinGuard",
            "skinRatio=${metrics.skinRatio}, centerSkinRatio=${metrics.centerSkinRatio}, connectedSkinRatio=${metrics.connectedSkinRatio}"
        )
        if (!metrics.isValidSkinImage) {
            throw IllegalArgumentException(NON_SKIN_ERROR_MESSAGE)
        }
    }

    /**
     * Enhanced prediction with dual-validation pass and Skin Detection Guard
     */
    suspend fun predictEnhanced(
        bitmap: Bitmap,
        bodyPart: String = "other",
        skipValidation: Boolean = false
    ): EnhancedResult = withContext(Dispatchers.IO) {
        try {
            // Step 1: Skin Detection Guard
            val skinMetrics = analyzeSkinContent(bitmap)
            val skinRatio = skinMetrics.skinRatio
            val fungalScore = calculateFungalScore(bitmap)
            
            Log.d(
                "DualValidation",
                "Skin Ratio: $skinRatio, Center: ${skinMetrics.centerSkinRatio}, Connected: ${skinMetrics.connectedSkinRatio}, Fungal Score: $fungalScore"
            )

            // Critical check: Is this even skin?
            if (!skipValidation) {
                requireSkinImage(bitmap)
            }

            // Step 2: Determine Validation Mode & Check Quality
            var validationMode = "strict"
            val qualityIssues = mutableListOf<String>()
            
            if (!skipValidation) {
                // Pass 1: Strict Validation
                val strictIssues = checkImageQuality(bitmap, mode = "strict", skinRatio)
                
                if (strictIssues.isNotEmpty() && (fungalScore > FUNGAL_SCORE_THRESHOLD || skinRatio > 0.25f)) {
                    // Fallback Pass 2: Fungal-Relaxed
                    Log.d("DualValidation", "Strict failed, attempting fungal-relaxed mode")
                    val relaxedIssues = checkImageQuality(bitmap, mode = "fungal-relaxed", skinRatio)
                    if (relaxedIssues.size < strictIssues.size) {
                        validationMode = "fungal-relaxed"
                        qualityIssues.addAll(relaxedIssues)
                    } else {
                        qualityIssues.addAll(strictIssues)
                    }
                } else {
                    qualityIssues.addAll(strictIssues)
                }
            }

            // Step 3: Get raw prediction
            val rawPrediction = runInference(bitmap)

            // Step 4: Apply safety post-processing
            val processedResult = safetyProcessor.postProcess(rawPrediction)

            // Step 5: Add body part context
            val normalizedBodyPart = bodyPart.lowercase().trim()
            val validBodyPart = if (normalizedBodyPart in VALID_BODY_PARTS) normalizedBodyPart else "other"
            val advice = BODY_PART_ADVICE[validBodyPart] ?: ""

            // Step 6: Check uncertainty based on mode
            val threshold = if (validationMode == "fungal-relaxed") FUNGAL_RELAXED_CONFIDENCE else CONFIDENCE_THRESHOLD
            val isUncertain = rawPrediction.confidence < threshold
            val uncertaintyMsg = if (isUncertain) {
                "Confidence is low (${String.format("%.1f", rawPrediction.confidence * 100)}%). " +
                "Validation Mode: $validationMode. This may not be accurate."
            } else ""

            EnhancedResult(
                prediction = rawPrediction,
                processedResult = processedResult,
                bodyPart = validBodyPart,
                bodyPartAdvice = advice,
                qualityIssues = qualityIssues,
                validationMode = validationMode,
                isUncertain = isUncertain,
                uncertaintyMessage = uncertaintyMsg
            )
        } catch (e: Exception) {
            Log.e("InferencePredictor", "Error during prediction", e)
            throw e
        }
    }

    private fun checkImageQuality(bitmap: Bitmap, mode: String, skinRatio: Float): List<String> {
        val issues = mutableListOf<String>()
        
        // Basic checks
        if (detectBlur(bitmap)) issues.add("Image appears blurry")
        
        val brightness = calculateBrightness(bitmap)
        if (brightness < 40) issues.add("Image is too dark")
        if (brightness > 220) issues.add("Image is overexposed")

        // Mode-specific thresholds
        if (mode == "strict") {
            if (skinRatio < 0.15f) issues.add("Lesion too small or not centered")
            if (skinRatio > 0.40f) issues.add("Image too zoomed in")
        } else { // fungal-relaxed
            if (skinRatio < 0.05f) issues.add("No skin characteristics detected")
        }

        return issues
    }

    /**
     * Fungal Score: Detects reddish/brownish scaly patterns
     */
    private fun calculateFungalScore(bitmap: Bitmap): Float {
        val resized = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        var fungalPixels = 0
        val totalPixels = resized.width * resized.height
        
        val hsv = FloatArray(3)
        for (y in 0 until resized.height) {
            for (x in 0 until resized.width) {
                val pixel = resized.getPixel(x, y)
                Color.colorToHSV(pixel, hsv)
                
                // Hue 0-40 (Red/Brown), Saturation > 0.2
                if ((hsv[0] < 40f || hsv[0] > 320f) && hsv[1] > 0.2f && hsv[2] > 0.3f) {
                    fungalPixels++
                }
            }
        }
        return fungalPixels.toFloat() / totalPixels
    }

    private fun analyzeSkinContent(bitmap: Bitmap): SkinValidationMetrics {
        val resized = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
        val width = resized.width
        val height = resized.height
        val totalPixels = width * height
        val skinMask = BooleanArray(totalPixels)

        var skinPixels = 0
        var centerSkinPixels = 0
        var centerTotalPixels = 0

        val centerStartX = width / 4
        val centerEndX = width * 3 / 4
        val centerStartY = height / 4
        val centerEndY = height * 3 / 4

        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val isSkin = isLikelySkinPixel(resized.getPixel(x, y))
                skinMask[index] = isSkin

                if (isSkin) {
                    skinPixels++
                }

                if (x in centerStartX until centerEndX && y in centerStartY until centerEndY) {
                    centerTotalPixels++
                    if (isSkin) {
                        centerSkinPixels++
                    }
                }
            }
        }

        val skinRatio = skinPixels.toFloat() / totalPixels
        val centerSkinRatio = if (centerTotalPixels == 0) 0f else centerSkinPixels.toFloat() / centerTotalPixels
        val connectedSkinRatio = largestConnectedSkinComponentRatio(skinMask, width, height, totalPixels)

        val isValidSkinImage = skinRatio >= MIN_SKIN_RATIO &&
            centerSkinRatio >= MIN_CENTER_SKIN_RATIO &&
            connectedSkinRatio >= MIN_CONNECTED_SKIN_RATIO

        return SkinValidationMetrics(
            skinRatio = skinRatio,
            centerSkinRatio = centerSkinRatio,
            connectedSkinRatio = connectedSkinRatio,
            isValidSkinImage = isValidSkinImage
        )
    }

    private fun isLikelySkinPixel(pixel: Int): Boolean {
        val r = Color.red(pixel)
        val g = Color.green(pixel)
        val b = Color.blue(pixel)

        val rgbRule = r > 95 && g > 40 && b > 20 &&
            (maxOf(r, g, b) - minOf(r, g, b) > 15) &&
            kotlin.math.abs(r - g) > 15 && r > g && r > b

        val hsv = FloatArray(3)
        Color.colorToHSV(pixel, hsv)
        val hue = hsv[0]
        val saturation = hsv[1]
        val value = hsv[2]
        val hsvRule = (hue in 0f..50f || hue >= 340f) && saturation in 0.08f..0.75f && value >= 0.2f

        val cb = 128 - 0.168736 * r - 0.331264 * g + 0.5 * b
        val cr = 128 + 0.5 * r - 0.418688 * g - 0.081312 * b
        val yCbCrRule = cb in 77.0..127.0 && cr in 133.0..173.0

        val matchCount = (if (rgbRule) 1 else 0) + (if (hsvRule) 1 else 0) + (if (yCbCrRule) 1 else 0)
        return matchCount >= 2
    }

    private fun largestConnectedSkinComponentRatio(
        skinMask: BooleanArray,
        width: Int,
        height: Int,
        totalPixels: Int
    ): Float {
        val visited = BooleanArray(skinMask.size)
        val queue = IntArray(skinMask.size)
        var largest = 0

        for (start in skinMask.indices) {
            if (!skinMask[start] || visited[start]) continue

            var queueHead = 0
            var queueTail = 0
            var componentSize = 0
            queue[queueTail++] = start
            visited[start] = true

            while (queueHead < queueTail) {
                val current = queue[queueHead++]
                componentSize++
                val x = current % width
                val y = current / width

                fun visit(nx: Int, ny: Int) {
                    if (nx !in 0 until width || ny !in 0 until height) return
                    val ni = ny * width + nx
                    if (!visited[ni] && skinMask[ni]) {
                        visited[ni] = true
                        queue[queueTail++] = ni
                    }
                }

                visit(x - 1, y)
                visit(x + 1, y)
                visit(x, y - 1)
                visit(x, y + 1)
            }

            if (componentSize > largest) {
                largest = componentSize
            }
        }

        return largest.toFloat() / totalPixels
    }

    private fun detectBlur(bitmap: Bitmap): Boolean {
        val resized = Bitmap.createScaledBitmap(bitmap, 100, 100, true)
        var edgeCount = 0
        for (y in 1 until resized.height - 1) {
            for (x in 1 until resized.width - 1) {
                val curr = resized.getPixel(x, y) and 0xFF
                val next = resized.getPixel(x + 1, y) and 0xFF
                if (abs(curr - next) > 35) edgeCount++
            }
        }
        return (edgeCount * 100f / (resized.width * resized.height)) < 4.0f
    }

    private fun calculateBrightness(bitmap: Bitmap): Int {
        val resized = Bitmap.createScaledBitmap(bitmap, 40, 40, true)
        var total = 0L
        for (y in 0 until resized.height) {
            for (x in 0 until resized.width) {
                val p = resized.getPixel(x, y)
                total += (Color.red(p) * 0.299 + Color.green(p) * 0.587 + Color.blue(p) * 0.114).toInt()
            }
        }
        return (total / (resized.width * resized.height)).toInt()
    }

    private suspend fun runInference(bitmap: Bitmap): PredictionResult = withContext(Dispatchers.IO) {
        val loadedModel = model ?: throw IllegalStateException("Model not loaded")
        val resizedBitmap = Bitmap.createScaledBitmap(bitmap, 224, 224, true)
        
        val inputTensor = TensorImageUtils.bitmapToFloat32Tensor(
            resizedBitmap,
            TensorImageUtils.TORCHVISION_NORM_MEAN_RGB,
            TensorImageUtils.TORCHVISION_NORM_STD_RGB
        )

        val outputTensor = loadedModel.forward(IValue.from(inputTensor)).toTensor()
        val scores = outputTensor.dataAsFloatArray

        val maxScore = scores.maxOrNull() ?: 0f
        val expScores = scores.map { exp((it - maxScore).toDouble()).toFloat() }
        val sumExp = expScores.sum()
        val probabilities = expScores.map { it / sumExp }
        val maxIndex = probabilities.indices.maxByOrNull { probabilities[it] } ?: 0

        PredictionResult(
            disease = diseaseList[maxIndex],
            confidence = probabilities[maxIndex],
            allProbabilities = probabilities
        )
    }
}
