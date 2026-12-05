package com.haven.safety.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.haven.safety.data.model.BackendProvider
import com.haven.safety.data.model.CloudBackendConfig
import com.haven.safety.data.model.LiveTelemetryPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class CloudBackendManager(private val context: Context) {

    companion object {
        @Volatile
        private var instance: CloudBackendManager? = null

        fun getInstance(context: Context): CloudBackendManager {
            return instance ?: synchronized(this) {
                instance ?: CloudBackendManager(context.applicationContext).also { instance = it }
            }
        }

        private const val PREFS_NAME = "haven_backend_prefs"
        private const val KEY_PROVIDER = "provider"
        private const val KEY_FIREBASE_URL = "firebase_url"
        private const val KEY_SUPABASE_URL = "supabase_url"
        private const val KEY_SUPABASE_KEY = "supabase_key"
        private const val KEY_RELAY_URL = "relay_url"
        private const val KEY_SESSION_ID = "session_id"
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<CloudBackendConfig> = _config.asStateFlow()

    private val _isLiveSyncing = MutableStateFlow(false)
    val isLiveSyncing: StateFlow<Boolean> = _isLiveSyncing.asStateFlow()

    private val _lastLatencyMs = MutableStateFlow<Long?>(null)
    val lastLatencyMs: StateFlow<Long?> = _lastLatencyMs.asStateFlow()

    private fun loadConfig(): CloudBackendConfig {
        val providerStr = prefs.getString(KEY_PROVIDER, BackendProvider.CUSTOM_RELAY.name)
        val provider = try {
            BackendProvider.valueOf(providerStr ?: BackendProvider.CUSTOM_RELAY.name)
        } catch (e: Exception) {
            BackendProvider.CUSTOM_RELAY
        }

        val savedRelay = prefs.getString(KEY_RELAY_URL, null)
        val relayUrl = if (savedRelay.isNullOrBlank() || savedRelay.contains("10.0.2.2") || savedRelay.contains("lay-government-anywhere-argument") || savedRelay.contains("ray-southeast-playlist-enquiries") || savedRelay.contains("supporting-playstation-bonds-remains") || savedRelay.contains("lasting-found-illustration-private") || savedRelay.contains("ira-starting-directly-unique")) {
            "https://comedy-fathers-contracts-position.trycloudflare.com"
        } else {
            savedRelay
        }

        return CloudBackendConfig(
            provider = provider,
            firebaseDbUrl = prefs.getString(KEY_FIREBASE_URL, "https://hersafety-demo-default-rtdb.firebaseio.com") ?: "",
            supabaseUrl = prefs.getString(KEY_SUPABASE_URL, "") ?: "",
            supabaseAnonKey = prefs.getString(KEY_SUPABASE_KEY, "") ?: "",
            customRelayUrl = relayUrl,
            sessionId = prefs.getString(KEY_SESSION_ID, "HERSAFETY-LIVE") ?: "HERSAFETY-LIVE"
        )
    }

    fun updateConfig(newConfig: CloudBackendConfig) {
        prefs.edit().apply {
            putString(KEY_PROVIDER, newConfig.provider.name)
            putString(KEY_FIREBASE_URL, newConfig.firebaseDbUrl)
            putString(KEY_SUPABASE_URL, newConfig.supabaseUrl)
            putString(KEY_SUPABASE_KEY, newConfig.supabaseAnonKey)
            putString(KEY_RELAY_URL, newConfig.customRelayUrl)
            putString(KEY_SESSION_ID, newConfig.sessionId)
            apply()
        }
        _config.value = newConfig
    }

    suspend fun sendTelemetry(payload: LiveTelemetryPayload): Boolean = withContext(Dispatchers.IO) {
        val current = _config.value
        val jsonMediaType = "application/json; charset=utf-8".toMediaType()
        val jsonBody = payload.toJson().toRequestBody(jsonMediaType)

        try {
            val request = when (current.provider) {
                BackendProvider.FIREBASE -> {
                    val cleanUrl = current.firebaseDbUrl.trimEnd('/')
                    Request.Builder()
                        .url("$cleanUrl/sessions/${payload.sessionId}.json")
                        .put(jsonBody)
                        .build()
                }
                BackendProvider.SUPABASE -> {
                    val cleanUrl = current.supabaseUrl.trimEnd('/')
                    val reqBuilder = Request.Builder()
                        .url("$cleanUrl/rest/v1/sessions?on_conflict=sessionId")
                        .post(jsonBody)
                        .addHeader("Prefer", "resolution=merge-duplicates")
                    if (current.supabaseAnonKey.isNotBlank()) {
                        reqBuilder.addHeader("apikey", current.supabaseAnonKey)
                        reqBuilder.addHeader("Authorization", "Bearer ${current.supabaseAnonKey}")
                    }
                    reqBuilder.build()
                }
                BackendProvider.CUSTOM_RELAY -> {
                    val cleanUrl = current.customRelayUrl.trimEnd('/')
                    Request.Builder()
                        .url("$cleanUrl/api/telemetry")
                        .post(jsonBody)
                        .build()
                }
            }

            client.newCall(request).execute().use { response ->
                val success = response.isSuccessful
                _isLiveSyncing.value = success
                success
            }
        } catch (e: Exception) {
            if (current.provider == BackendProvider.CUSTOM_RELAY && !current.customRelayUrl.contains("127.0.0.1")) {
                try {
                    val localReq = Request.Builder()
                        .url("http://127.0.0.1:8080/api/telemetry")
                        .post(jsonBody)
                        .build()
                    client.newCall(localReq).execute().use { resp ->
                        val ok = resp.isSuccessful
                        _isLiveSyncing.value = ok
                        if (ok) return@withContext true
                    }
                } catch (_: Exception) {}
            }
            _isLiveSyncing.value = false
            false
        }
    }

    suspend fun uploadAudioEvidence(
        file: File,
        onProgress: (Float) -> Unit = {}
    ): Result<String> = withContext(Dispatchers.IO) {
        val current = _config.value
        if (!file.exists() || file.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("Audio file is empty or does not exist"))
        }

        try {
            onProgress(0.1f)
            val audioMediaType = "audio/mp4".toMediaType()

            when (current.provider) {
                BackendProvider.FIREBASE -> {
                    // For Firebase without full Storage SDK, store encrypted metadata and base64 evidence payload chunk
                    val cleanUrl = current.firebaseDbUrl.trimEnd('/')
                    val bytes = file.readBytes()
                    val base64Data = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                    val jsonPayload = org.json.JSONObject().apply {
                        put("fileName", file.name)
                        put("fileSizeBytes", file.length())
                        put("timestamp", System.currentTimeMillis())
                        put("base64Audio", base64Data)
                    }
                    val body = jsonPayload.toString().toRequestBody("application/json".toMediaType())
                    onProgress(0.5f)

                    val request = Request.Builder()
                        .url("$cleanUrl/evidence/${file.nameWithoutExtension}.json")
                        .put(body)
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            onProgress(1.0f)
                            val cloudUrl = "$cleanUrl/evidence/${file.nameWithoutExtension}.json"
                            Result.success(cloudUrl)
                        } else {
                            Result.failure(Exception("Firebase upload error: ${response.code}"))
                        }
                    }
                }
                BackendProvider.SUPABASE -> {
                    val cleanUrl = current.supabaseUrl.trimEnd('/')
                    val fileBody = file.asRequestBody(audioMediaType)
                    onProgress(0.5f)

                    val request = Request.Builder()
                        .url("$cleanUrl/storage/v1/object/evidence-vault/${file.name}")
                        .post(fileBody)
                        .addHeader("apikey", current.supabaseAnonKey)
                        .addHeader("Authorization", "Bearer ${current.supabaseAnonKey}")
                        .addHeader("Content-Type", "audio/mp4")
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            onProgress(1.0f)
                            val publicUrl = "$cleanUrl/storage/v1/object/public/evidence-vault/${file.name}"
                            Result.success(publicUrl)
                        } else {
                            Result.failure(Exception("Supabase storage error: ${response.code}"))
                        }
                    }
                }
                BackendProvider.CUSTOM_RELAY -> {
                    val cleanUrl = current.customRelayUrl.trimEnd('/')
                    val fileBody = file.asRequestBody(audioMediaType)
                    val multipartBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("file", file.name, fileBody)
                        .addFormDataPart("sessionId", current.sessionId)
                        .build()
                    onProgress(0.5f)

                    val request = Request.Builder()
                        .url("$cleanUrl/api/upload")
                        .post(multipartBody)
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            onProgress(1.0f)
                            val cloudUrl = "$cleanUrl/evidence/${file.name}"
                            Result.success(cloudUrl)
                        } else {
                            Result.failure(Exception("Relay upload error: ${response.code}"))
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (current.provider == BackendProvider.CUSTOM_RELAY && !current.customRelayUrl.contains("127.0.0.1")) {
                try {
                    val audioMediaType = "audio/mp4".toMediaType()
                    val fileBody = file.asRequestBody(audioMediaType)
                    val multipartBody = MultipartBody.Builder()
                        .setType(MultipartBody.FORM)
                        .addFormDataPart("file", file.name, fileBody)
                        .addFormDataPart("sessionId", current.sessionId)
                        .build()
                    val localReq = Request.Builder()
                        .url("http://127.0.0.1:8080/api/upload")
                        .post(multipartBody)
                        .build()
                    client.newCall(localReq).execute().use { localResp ->
                        if (localResp.isSuccessful) {
                            onProgress(1.0f)
                            return@withContext Result.success("http://127.0.0.1:8080/evidence/${file.name}")
                        }
                    }
                } catch (_: Exception) {}
            }
            Result.failure(e)
        }
    }

    suspend fun testConnection(): Result<Long> = withContext(Dispatchers.IO) {
        val current = _config.value
        val startTime = System.currentTimeMillis()

        try {
            val url = when (current.provider) {
                BackendProvider.FIREBASE -> "${current.firebaseDbUrl.trimEnd('/')}/.json?shallow=true"
                BackendProvider.SUPABASE -> "${current.supabaseUrl.trimEnd('/')}/rest/v1/"
                BackendProvider.CUSTOM_RELAY -> "${current.customRelayUrl.trimEnd('/')}/api/ping"
            }

            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - startTime
                _lastLatencyMs.value = elapsed
                if (response.isSuccessful || response.code == 401 || response.code == 403) {
                    // Even 401/403 means server reached and responding!
                    Result.success(elapsed)
                } else {
                    Result.failure(Exception("HTTP ${response.code}"))
                }
            }
        } catch (e: Exception) {
            // Intelligent fallback for local USB / ADB reverse
            if (current.provider == BackendProvider.CUSTOM_RELAY && !current.customRelayUrl.contains("127.0.0.1")) {
                try {
                    val localReq = Request.Builder().url("http://127.0.0.1:8080/api/ping").get().build()
                    client.newCall(localReq).execute().use { localResp ->
                        if (localResp.isSuccessful) {
                            val elapsed = System.currentTimeMillis() - startTime
                            _lastLatencyMs.value = elapsed
                            return@withContext Result.success(elapsed)
                        }
                    }
                } catch (_: Exception) {}
            }
            _lastLatencyMs.value = null
            Result.failure(e)
        }
    }

    fun getGuardianTrackingUrl(sessionId: String, lat: Double, lng: Double): String {
        val current = _config.value
        val encodedSession = URLEncoder.encode(sessionId, "UTF-8")
        val formattedLat = String.format(java.util.Locale.US, "%.6f", lat)
        val formattedLng = String.format(java.util.Locale.US, "%.6f", lng)

        return when (current.provider) {
            BackendProvider.FIREBASE -> {
                val encodedDb = URLEncoder.encode(current.firebaseDbUrl, "UTF-8")
                "https://comedy-fathers-contracts-position.trycloudflare.com/tracker.html?session=$encodedSession&provider=firebase&db=$encodedDb&lat=$formattedLat&lng=$formattedLng"
            }
            BackendProvider.SUPABASE -> {
                val encodedUrl = URLEncoder.encode(current.supabaseUrl, "UTF-8")
                val encodedKey = URLEncoder.encode(current.supabaseAnonKey, "UTF-8")
                "https://comedy-fathers-contracts-position.trycloudflare.com/tracker.html?session=$encodedSession&provider=supabase&url=$encodedUrl&key=$encodedKey&lat=$formattedLat&lng=$formattedLng"
            }
            BackendProvider.CUSTOM_RELAY -> {
                val cleanRelay = current.customRelayUrl.trimEnd('/')
                val publicBase = if (cleanRelay.contains("10.0.2.2") || cleanRelay.contains("localhost") || cleanRelay.contains("127.0.0.1") || cleanRelay.contains("ray-southeast-playlist-enquiries") || cleanRelay.contains("supporting-playstation-bonds-remains") || cleanRelay.contains("lasting-found-illustration-private") || cleanRelay.contains("ira-starting-directly-unique") || cleanRelay.contains("lay-government-anywhere-argument")) {
                    "https://comedy-fathers-contracts-position.trycloudflare.com"
                } else {
                    cleanRelay
                }
                "$publicBase/tracker.html?session=$encodedSession&provider=relay&lat=$formattedLat&lng=$formattedLng"
            }
        }
    }
}
