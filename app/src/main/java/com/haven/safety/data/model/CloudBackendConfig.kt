package com.haven.safety.data.model

enum class BackendProvider(val displayName: String) {
    FIREBASE("Firebase Realtime DB"),
    SUPABASE("Supabase Cloud"),
    CUSTOM_RELAY("Local / Custom Relay")
}

data class CloudBackendConfig(
    val provider: BackendProvider = BackendProvider.CUSTOM_RELAY,
    val firebaseDbUrl: String = "https://hersafety-demo-default-rtdb.firebaseio.com",
    val supabaseUrl: String = "",
    val supabaseAnonKey: String = "",
    val customRelayUrl: String = "https://comedy-fathers-contracts-position.trycloudflare.com",
    val sessionId: String = "HERSAFETY-LIVE"
)
