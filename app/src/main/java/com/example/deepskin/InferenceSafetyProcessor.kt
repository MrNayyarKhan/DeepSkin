package com.example.deepskin

/**
 * Safety Post-Processor - Kotlin version of safety_post_processor.py
 * Improves prediction accuracy with safety rules for high-risk conditions
 */
class SafetyPostProcessor {

    data class ProcessedResult(
        val prediction: PredictionResult,
        val alert: String? = null,
        val needsReview: Boolean = false,
        val requiresDermatologist: Boolean = false,
        val lowConfidence: Boolean = false,
        val note: String? = null
    )

    fun postProcess(prediction: PredictionResult): ProcessedResult {
        val classCode = prediction.disease.name.lowercase()
        val confidence = prediction.confidence * 100f

        var alert: String? = null
        var needsReview = false
        var requiresDermatologist = false
        var lowConfidence = false
        var note: String? = null

        when {
            // MELANOMA - MAXIMUM CAUTION
            classCode == "mel" -> {
                requiresDermatologist = true
                alert = if (confidence < 70f) {
                    "⚠️ POSSIBLE MELANOMA - REQUIRES IMMEDIATE DERMATOLOGIST REVIEW"
                } else {
                    "🚨 MELANOMA LIKELY - REQUIRES IMMEDIATE DERMATOLOGIST REVIEW"
                }
            }

            // HIGH RISK - Actinic Keratosis & BCC
            classCode in listOf("akiec", "bcc") -> {
                requiresDermatologist = true
                if (confidence < 65f) {
                    alert = "⚠️ Possible ${prediction.disease.fullName} - Professional review needed"
                }
            }

            // BENIGN but check confidence
            classCode in listOf("nv", "bkl", "df", "vasc") -> {
                if (confidence < 60f) needsReview = true
                if (confidence < 40f) lowConfidence = true
            }
        }

        // Check overall confidence requirements
        val requiredConf = when (classCode) {
            "mel" -> 70f
            "akiec" -> 65f
            "bcc" -> 50f
            else -> 50f
        }

        if (confidence < requiredConf && alert == null) {
            lowConfidence = true
            note = "Professional dermatologist review recommended"
        }

        return ProcessedResult(
            prediction, alert, needsReview, requiresDermatologist, lowConfidence, note
        )
    }
}

