package com.example.xshield.childagent

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONObject

object FirebaseConfigManager {
    private const val TAG = "FirebaseConfigManager"
    private var isInitialized = false
    private lateinit var appContext: Context

    fun initialize(context: Context) {
        if (isInitialized) return
        appContext = context.applicationContext
        isInitialized = true

        // 1. Initialize default app (automatically done by SDK via google-services.json)
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            Log.d(TAG, "Default FirebaseApp initialized successfully.")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing default FirebaseApp via provider, trying asset fallbacks", e)
        }

        // If default app is still not initialized, try secondary configs or dummy options as default
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                // Parity with the parent app: try the SAME asset order so the "default" project
                // resolves to the same Firebase project on both sides. Starting at
                // google-services2.json (the webrtc project) used to risk the child's default db
                // pointing at a different project than the parent's, silently breaking every
                // default-db channel (status, commands/instant, devices, live_locations).
                val fallbackOptions = loadFirebaseOptionsFromAsset(appContext, "google-services.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services1.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services2.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services3.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services4.json")
                    ?: try {
                        FirebaseOptions.Builder()
                            .setApplicationId("1:256260164480:android:04d0e2f9c2232eec624f65")
                            .setApiKey("AIzaSyAPtwowoo8WM5NIyunyXAqhEh2kWgZh3ko")
                            .setProjectId("xsheild-3973c")
                            .setDatabaseUrl("https://xsheild-3973c-default-rtdb.firebaseio.com")
                            .build()
                    } catch (ex: Exception) {
                        null
                    }

                if (fallbackOptions != null) {
                    FirebaseApp.initializeApp(appContext, fallbackOptions)
                    Log.d(TAG, "Default FirebaseApp initialized using fallback options.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Critical: Failed to initialize any default FirebaseApp instance", e)
        }

        // 2. Initialize secondary apps from assets if files are present
        initSecondaryApp("google-services2.json", "webrtc_app")
        initSecondaryApp("google-services3.json", "sync_app")
        initSecondaryApp("google-services4.json", "media_app")
    }

    private fun initSecondaryApp(assetName: String, appName: String) {
        try {
            val options = loadFirebaseOptionsFromAsset(appContext, assetName)
            if (options != null) {
                if (FirebaseApp.getApps(appContext).none { it.name == appName }) {
                    FirebaseApp.initializeApp(appContext, options, appName)
                    Log.d(TAG, "Secondary FirebaseApp '$appName' initialized successfully from '$assetName'.")
                }
            } else {
                Log.w(TAG, "Could not load options for '$appName' from '$assetName', will fallback to default app.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize secondary app '$appName'", e)
        }
    }

    private fun loadFirebaseOptionsFromAsset(context: Context, assetName: String): FirebaseOptions? {
        return try {
            val jsonString = context.assets.open(assetName).bufferedReader().use { it.readText() }
            val root = JSONObject(jsonString)
            val projectInfo = root.getJSONObject("project_info")
            val projectId = projectInfo.getString("project_id")
            val databaseUrl = projectInfo.optString("firebase_url")

            val clientArray = root.getJSONArray("client")
            var client: JSONObject? = null
            val pkgName = context.packageName

            // Find matching package name client
            for (i in 0 until clientArray.length()) {
                val c = clientArray.getJSONObject(i)
                val cInfo = c.getJSONObject("client_info")
                val androidClientInfo = cInfo.getJSONObject("android_client_info")
                if (androidClientInfo.getString("package_name") == pkgName) {
                    client = c
                    break
                }
            }

            // Fallback to first client if package matching fails
            if (client == null && clientArray.length() > 0) {
                client = clientArray.getJSONObject(0)
            }

            if (client == null) return null

            val clientInfo = client.getJSONObject("client_info")
            val mobSdkAppId = clientInfo.getString("mobilesdk_app_id")

            val apiKeyArray = client.getJSONArray("api_key")
            val apiKey = apiKeyArray.getJSONObject(0).getString("current_key")

            FirebaseOptions.Builder()
                .setApplicationId(mobSdkAppId)
                .setApiKey(apiKey)
                .setProjectId(projectId)
                .apply {
                    if (!databaseUrl.isNullOrEmpty() && databaseUrl != "null") {
                        setDatabaseUrl(databaseUrl)
                    } else {
                        // Set fallback database URL standard naming pattern if not set in JSON
                        setDatabaseUrl("https://$projectId-default-rtdb.firebaseio.com")
                    }
                }
                .build()
        } catch (e: Exception) {
            Log.w(TAG, "Asset '$assetName' is not present or failed to parse: ${e.message}")
            null
        }
    }

    // --- Sign In Helpers ---

    fun signInAnonymouslyAll(onComplete: () -> Unit = {}) {
        val apps = try {
            FirebaseApp.getApps(appContext)
        } catch (e: Exception) {
            emptyList<FirebaseApp>()
        }
        if (apps.isEmpty()) {
            onComplete()
            return
        }
        // Atomic so the per-app auth callbacks (which fire on the main thread) and the
        // synchronous already-authenticated/catch paths can't race on the counter or invoke
        // onComplete more than once.
        val pending = java.util.concurrent.atomic.AtomicInteger(apps.size)
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)

        fun checkComplete() {
            if (pending.decrementAndGet() <= 0 && finished.compareAndSet(false, true)) {
                onComplete()
            }
        }

        for (app in apps) {
            try {
                val auth = FirebaseAuth.getInstance(app)
                if (auth.currentUser == null) {
                    auth.signInAnonymously()
                        .addOnSuccessListener {
                            Log.d(TAG, "Auth successful for app: ${app.name}")
                            checkComplete()
                        }
                        .addOnFailureListener { e ->
                            Log.e(TAG, "Auth failed for app: ${app.name}: ${e.message}")
                            checkComplete()
                        }
                } else {
                    Log.d(TAG, "Already authenticated for app: ${app.name}")
                    checkComplete()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Auth initialization failed for app: ${app.name}: ${e.message}")
                checkComplete()
            }
        }
    }


    private fun ensureDefaultAppInitialized() {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                val fallbackOptions = loadFirebaseOptionsFromAsset(appContext, "google-services.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services1.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services2.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services3.json")
                    ?: loadFirebaseOptionsFromAsset(appContext, "google-services4.json")
                    ?: try {
                        FirebaseOptions.Builder()
                            .setApplicationId("1:256260164480:android:04d0e2f9c2232eec624f65")
                            .setApiKey("AIzaSyAPtwowoo8WM5NIyunyXAqhEh2kWgZh3ko")
                            .setProjectId("xsheild-3973c")
                            .setDatabaseUrl("https://xsheild-3973c-default-rtdb.firebaseio.com")
                            .build()
                    } catch (ex: Exception) {
                        null
                    }

                if (fallbackOptions != null) {
                    FirebaseApp.initializeApp(appContext, fallbackOptions)
                    Log.d(TAG, "Default FirebaseApp initialized on-the-fly.")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize default FirebaseApp on-the-fly", e)
        }
    }

    private fun ensureSecondaryAppInitialized(appName: String, assetName: String): FirebaseApp? {
        ensureDefaultAppInitialized()
        try {
            val apps = FirebaseApp.getApps(appContext)
            val app = apps.find { it.name == appName }
            if (app != null) return app

            val options = loadFirebaseOptionsFromAsset(appContext, assetName)
            if (options != null) {
                val newApp = FirebaseApp.initializeApp(appContext, options, appName)
                Log.d(TAG, "Secondary FirebaseApp '$appName' initialized on-the-fly from '$assetName'.")
                return newApp
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize secondary app '$appName' on-the-fly", e)
        }
        return null
    }

    // --- Safe Database/Firestore Getters ---

    fun getWebRtcDb(defaultDbUrl: String = "https://xsheild-3973c-default-rtdb.firebaseio.com"): FirebaseDatabase {
        return try {
            val app = ensureSecondaryAppInitialized("webrtc_app", "google-services2.json")
            if (app != null) {
                val url = app.options.databaseUrl ?: "https://thinkindex-official-default-rtdb.firebaseio.com"
                FirebaseDatabase.getInstance(app, url)
            } else {
                val defaultApp = FirebaseApp.getInstance()
                FirebaseDatabase.getInstance(defaultApp, defaultDbUrl)
            }
        } catch (e: Exception) {
            Log.e(TAG, "getWebRtcDb failed", e)
            try {
                FirebaseDatabase.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getSyncDb(defaultDbUrl: String = "https://xsheild-3973c-default-rtdb.firebaseio.com"): FirebaseDatabase {
        return try {
            val app = ensureSecondaryAppInitialized("sync_app", "google-services3.json")
            if (app != null) {
                val url = app.options.databaseUrl ?: "https://xshield3-default-rtdb.firebaseio.com"
                FirebaseDatabase.getInstance(app, url)
            } else {
                val defaultApp = FirebaseApp.getInstance()
                FirebaseDatabase.getInstance(defaultApp, defaultDbUrl)
            }
        } catch (e: Exception) {
            Log.e(TAG, "getSyncDb failed", e)
            try {
                FirebaseDatabase.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getSyncFirestore(): FirebaseFirestore {
        return try {
            val app = ensureSecondaryAppInitialized("sync_app", "google-services3.json")
            if (app != null) {
                FirebaseFirestore.getInstance(app)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.e(TAG, "getSyncFirestore failed", e)
            try {
                FirebaseFirestore.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getMediaDb(defaultDbUrl: String = "https://xsheild-3973c-default-rtdb.firebaseio.com"): FirebaseDatabase {
        return try {
            val app = ensureSecondaryAppInitialized("media_app", "google-services4.json")
            if (app != null) {
                val url = app.options.databaseUrl ?: "https://xshield4-a6b04-default-rtdb.firebaseio.com"
                FirebaseDatabase.getInstance(app, url)
            } else {
                val defaultApp = FirebaseApp.getInstance()
                FirebaseDatabase.getInstance(defaultApp, defaultDbUrl)
            }
        } catch (e: Exception) {
            Log.e(TAG, "getMediaDb failed", e)
            try {
                FirebaseDatabase.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getMediaFirestore(): FirebaseFirestore {
        return try {
            val app = ensureSecondaryAppInitialized("media_app", "google-services4.json")
            if (app != null) {
                FirebaseFirestore.getInstance(app)
            } else {
                FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.e(TAG, "getMediaFirestore failed", e)
            try {
                FirebaseFirestore.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getDefaultDb(defaultDbUrl: String = "https://xsheild-3973c-default-rtdb.firebaseio.com"): FirebaseDatabase {
        return try {
            ensureDefaultAppInitialized()
            val app = FirebaseApp.getInstance()
            val url = app.options.databaseUrl ?: defaultDbUrl
            FirebaseDatabase.getInstance(app, url)
        } catch (e: Exception) {
            Log.e(TAG, "getDefaultDb failed", e)
            try {
                FirebaseDatabase.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }

    fun getDefaultFirestore(): FirebaseFirestore {
        return try {
            ensureDefaultAppInitialized()
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "getDefaultFirestore failed", e)
            try {
                FirebaseFirestore.getInstance()
            } catch (ex: Exception) {
                throw IllegalStateException("Firebase not initialized and fallback failed", ex)
            }
        }
    }
}
