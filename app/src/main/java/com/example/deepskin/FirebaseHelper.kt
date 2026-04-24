package com.example.deepskin

import android.util.Log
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
     * Save a scan result to the user's history in Firebase Realtime Database (asynchronously safe).
     * Structure: users/{uid}/scanHistory/{pushId}/...
     */
    fun saveScanResult(result: PredictionResult) {
        try {
            val uid = currentUser?.uid ?: run {
                Log.w("FirebaseHelper", "User not logged in, skipping save")
                return
            }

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
                .addOnSuccessListener {
                    Log.d("FirebaseHelper", "Scan result saved successfully")
                }
                .addOnFailureListener { e ->
                    Log.e("FirebaseHelper", "Failed to save scan result: ${e.message}", e)
                }
        } catch (e: Exception) {
            Log.e("FirebaseHelper", "Error in saveScanResult: ${e.message}", e)
        }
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

