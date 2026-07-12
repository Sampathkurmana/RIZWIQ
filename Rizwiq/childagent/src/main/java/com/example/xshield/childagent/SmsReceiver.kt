package com.example.xshield.childagent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.database.FirebaseDatabase
import com.google.android.gms.tasks.Tasks
import java.util.concurrent.Executors

/**
 * Real-time BroadcastReceiver that listens for incoming SMS broadcasts (SMS_RECEIVED).
 * Automatically intercepts incoming SMS and writes them directly to Firestore
 * immediately even if the app's foreground sync service is killed.
 */
class SmsReceiver : BroadcastReceiver() {
    private val executor = Executors.newSingleThreadExecutor()

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
            if (messages != null && messages.isNotEmpty()) {
                val pendingResult = goAsync()
                
                executor.execute {
                    try {
                        val safeContext = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                            context.createDeviceProtectedStorageContext()
                        } else {
                            context
                        }
                        
                        val prefs = safeContext.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)
                        val deviceId = prefs.getString("device_id", "") ?: ""
                        if (deviceId.isBlank()) {
                            android.util.Log.w("XShield", "SmsReceiver: Device ID is blank, skipping logging")
                            return@execute
                        }

                        val isUnlocked = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                            val userManager = context.getSystemService(Context.USER_SERVICE) as android.os.UserManager
                            userManager.isUserUnlocked
                        } else {
                            true
                        }
                        val firebaseContext = if (isUnlocked) context.applicationContext else safeContext
                        FirebaseConfigManager.initialize(firebaseContext)

                        val syncApp = com.google.firebase.FirebaseApp.getApps(firebaseContext).find { it.name == "sync_app" } ?: com.google.firebase.FirebaseApp.getInstance()
                        val auth = FirebaseAuth.getInstance(syncApp)
                        if (auth.currentUser == null) {
                            android.util.Log.d("XShield", "SmsReceiver: No active session, signing in anonymously to Sync project...")
                            try {
                                Tasks.await(auth.signInAnonymously())
                                android.util.Log.d("XShield", "SmsReceiver: Anonymous sign-in succeeded for Sync")
                            } catch (e: Exception) {
                                android.util.Log.e("XShield", "SmsReceiver: Anonymous sign-in failed for Sync", e)
                            }
                        }

                        val db = FirebaseConfigManager.getSyncFirestore()
                        val rtdb = FirebaseConfigManager.getSyncDb()

                        messages.forEach { sms ->
                            val sender = sms.originatingAddress ?: "Unknown"
                            val body = sms.messageBody ?: ""
                            val timestamp = sms.timestampMillis
                            val id = "${timestamp}_${sender.hashCode()}"

                            val msgMap = mapOf(
                                "id" to id,
                                "number" to sender,
                                "message" to body,
                                "type" to "Incoming",
                                "date" to timestamp
                            )

                            android.util.Log.d("XShield", "SmsReceiver: Writing incoming SMS (ID: $id) to Firestore & RTDB")

                            val firestoreTask = db.collection("devices").document(deviceId)
                                .collection("sms").document(id)
                                .set(msgMap, SetOptions.merge())

                            val rtdbTask = rtdb.getReference("live_sms_logs/$deviceId/$id").setValue(msgMap)

                            // Wait synchronously for writes to complete on the background thread
                            try {
                                Tasks.await(firestoreTask)
                                android.util.Log.d("XShield", "SmsReceiver: Firestore write succeeded for $id")
                            } catch (e: Exception) {
                                android.util.Log.e("XShield", "SmsReceiver: Firestore write failed for $id: ${e.message}", e)
                            }

                            try {
                                Tasks.await(rtdbTask)
                                android.util.Log.d("XShield", "SmsReceiver: RTDB write succeeded for $id")
                            } catch (e: Exception) {
                                android.util.Log.e("XShield", "SmsReceiver: RTDB write failed for $id: ${e.message}", e)
                            }
                        }
                    } catch (e: Exception) {
                        android.util.Log.e("XShield", "SmsReceiver: Error processing incoming SMS", e)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
