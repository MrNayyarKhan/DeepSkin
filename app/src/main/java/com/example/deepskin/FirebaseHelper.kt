package com.example.deepskin

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

object FirebaseHelper {

    private val auth get() = FirebaseAuth.getInstance()
    private val database get() = FirebaseDatabase.getInstance().reference

    val currentUser get() = auth.currentUser
    val isLoggedIn get() = auth.currentUser != null

    fun signOut() {
        auth.signOut()
    }

    /**
     * Save a scan result to the user's history in Firebase Realtime Database.
     * Structure: users/{uid}/scanHistory/{pushId}/...
     */
    fun saveScanResult(result: PredictionResult) {
        val uid = currentUser?.uid ?: return
        val scanData = mapOf(
            "diseaseName" to result.disease.name,
            "diseaseFullName" to result.disease.fullName,
            "confidence" to result.confidence.toDouble(),
            "severity" to result.disease.severity.label,
            "isCancerous" to result.disease.isCancerous,
            "recommendation" to result.disease.recommendation,
            "timestamp" to System.currentTimeMillis()
        )

        database.child("users")
            .child(uid)
            .child("scanHistory")
            .push()
            .setValue(scanData)
    }

    /**
     * Save user profile info after signup.
     */
    fun saveUserProfile(name: String, email: String) {
        val uid = currentUser?.uid ?: return
        val userData = mapOf(
            "name" to name,
            "email" to email,
            "updatedAt" to System.currentTimeMillis()
        )
        database.child("users")
            .child(uid)
            .updateChildren(userData)
    }
}

