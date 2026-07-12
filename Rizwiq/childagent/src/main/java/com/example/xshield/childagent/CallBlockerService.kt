package com.example.xshield.childagent

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.annotation.RequiresApi
import android.content.Context
import androidx.core.content.ContextCompat
import org.json.JSONArray
import android.util.Log

@RequiresApi(Build.VERSION_CODES.Q)
class CallBlockerService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val numberUri = callDetails.handle
        val number = numberUri?.schemeSpecificPart ?: ""
        Log.d("XShield", "CallBlockerService: onScreenCall triggered. Number: $number, Direction: ${callDetails.callDirection}")
        if (number.isBlank()) {
            respondWithAllow(callDetails)
            return
        }

        val safeContext = ContextCompat.createDeviceProtectedStorageContext(this) ?: this
        val prefs = safeContext.getSharedPreferences("xshield_prefs", Context.MODE_PRIVATE)

        val direction = callDetails.callDirection
        val blockAllIncoming = prefs.getBoolean("block_all_incoming", false)
        val blockAllOutgoing = prefs.getBoolean("block_all_outgoing", false)

        if (direction == Call.Details.DIRECTION_INCOMING && blockAllIncoming) {
            Log.d("XShield", "CallBlockerService: Global incoming blocking active. Rejecting call from $number")
            val response = CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
            respondToCall(callDetails, response)
            return
        }

        if (direction == Call.Details.DIRECTION_OUTGOING && blockAllOutgoing) {
            Log.d("XShield", "CallBlockerService: Global outgoing blocking active. Rejecting call to $number")
            val response = CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
            respondToCall(callDetails, response)
            return
        }

        val blockedJson = prefs.getString("blocked_numbers_json", "[]") ?: "[]"
        Log.d("XShield", "CallBlockerService: Blocked numbers list: $blockedJson")

        var shouldBlock = false
        try {
            val jsonArray = JSONArray(blockedJson)
            val incomingNormalized = normalizePhoneNumber(number)
            val direction = callDetails.callDirection

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val blockedNum = obj.optString("number", "")
                val type = obj.optString("type", "incoming") // "incoming", "outgoing", "both"
                val isBlocked = obj.optBoolean("blocked", true)

                Log.d("XShield", "CallBlockerService: Comparing incoming '$incomingNormalized' with blocked '$blockedNum' (type=$type, isBlocked=$isBlocked)")
                if (isBlocked && isNumberBlocked(incomingNormalized, blockedNum)) {
                    // Check direction compatibility
                    if (direction == Call.Details.DIRECTION_INCOMING && (type == "incoming" || type == "both")) {
                        Log.d("XShield", "CallBlockerService: Match found! Blocking incoming call from $blockedNum")
                        shouldBlock = true
                        break
                    }
                    if (direction == Call.Details.DIRECTION_OUTGOING && (type == "outgoing" || type == "both")) {
                        Log.d("XShield", "CallBlockerService: Match found! Blocking outgoing call to $blockedNum")
                        shouldBlock = true
                        break
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("XShield", "CallBlockerService: Error processing block rules", e)
        }

        if (shouldBlock) {
            Log.d("XShield", "CallBlockerService: Disallowing and rejecting call from $number")
            val response = CallResponse.Builder()
                .setDisallowCall(true)
                .setRejectCall(true)
                .setSkipCallLog(false)
                .setSkipNotification(true)
                .build()
            respondToCall(callDetails, response)
        } else {
            Log.d("XShield", "CallBlockerService: Allowing call from $number")
            respondWithAllow(callDetails)
        }
    }

    private fun respondWithAllow(callDetails: Call.Details) {
        val response = CallResponse.Builder().build()
        respondToCall(callDetails, response)
    }

    private fun normalizePhoneNumber(number: String): String {
        return number.replace(Regex("[^0-9]"), "")
    }

    private fun isNumberBlocked(normalizedIncoming: String, blockedNumber: String): Boolean {
        val normalizedBlocked = normalizePhoneNumber(blockedNumber)
        if (normalizedIncoming.isEmpty() || normalizedBlocked.isEmpty()) return false

        if (normalizedIncoming == normalizedBlocked) return true

        val incomingClean = normalizedIncoming.dropWhile { it == '0' }
        val blockedClean = normalizedBlocked.dropWhile { it == '0' }
        if (incomingClean == blockedClean) return true

        if (incomingClean.length >= 10 && blockedClean.length >= 10) {
            return incomingClean.takeLast(10) == blockedClean.takeLast(10)
        }

        val incomingLen = incomingClean.length
        val blockedLen = blockedClean.length
        if (incomingLen >= 7 && blockedLen >= 7) {
            val commonLen = minOf(incomingLen, blockedLen)
            return incomingClean.takeLast(commonLen) == blockedClean.takeLast(commonLen)
        }

        return false
    }
}
