package com.haven.safety.data.repository

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.Build
import android.telephony.SmsManager
import com.haven.safety.data.model.CurrentLocation
import com.haven.safety.data.model.EmergencyContact
import com.haven.safety.data.model.JourneySession
import com.haven.safety.data.model.SosSettings
import com.haven.safety.data.model.SosState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class EmergencyRepository(private val context: Context) {

    companion object {
        @Volatile
        private var instance: EmergencyRepository? = null

        fun getInstance(context: Context): EmergencyRepository {
            return instance ?: synchronized(this) {
                instance ?: EmergencyRepository(context.applicationContext).also { instance = it }
            }
        }

        private const val PREFS_NAME = "hersafety_emergency_prefs"
        private const val KEY_CONTACTS_JSON = "contacts_json"
        private const val KEY_DELAY_SECONDS = "sos_delay_seconds"
        private const val KEY_COUNTDOWN_SOUND = "sos_countdown_sound"
        private const val KEY_ENABLE_SHAKE = "sos_enable_shake"
        private const val KEY_CUSTOM_NOTE = "sos_custom_note"
        private const val KEY_LAST_LAT = "last_known_lat"
        private const val KEY_LAST_LNG = "last_known_lng"
        private const val KEY_LAST_ACCURACY = "last_known_accuracy"
        private const val KEY_LAST_TIME = "last_known_time"

        private val _sosState = MutableStateFlow<SosState>(SosState.Idle)
        val sosState: StateFlow<SosState> = _sosState.asStateFlow()

        private val _journeySession = MutableStateFlow<JourneySession?>(null)
        val journeySession: StateFlow<JourneySession?> = _journeySession.asStateFlow()

        private val _lastKnownLocation = MutableStateFlow<CurrentLocation?>(null)
        val lastKnownLocation: StateFlow<CurrentLocation?> = _lastKnownLocation.asStateFlow()

        private val _contacts = MutableStateFlow<List<EmergencyContact>>(emptyList())
        val contacts: StateFlow<List<EmergencyContact>> = _contacts.asStateFlow()

        private val _sosSettings = MutableStateFlow(SosSettings())
        val sosSettings: StateFlow<SosSettings> = _sosSettings.asStateFlow()
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        if (_contacts.value.isEmpty()) {
            _contacts.value = loadContacts()
        }
        _sosSettings.value = loadSosSettings()
        if (_lastKnownLocation.value == null) {
            val savedLat = prefs.getString(KEY_LAST_LAT, null)?.toDoubleOrNull()
            val savedLng = prefs.getString(KEY_LAST_LNG, null)?.toDoubleOrNull()
            val savedAcc = prefs.getFloat(KEY_LAST_ACCURACY, 0f)
            val savedTime = prefs.getLong(KEY_LAST_TIME, 0L)
            if (savedLat != null && savedLng != null) {
                _lastKnownLocation.value = CurrentLocation(savedLat, savedLng, savedAcc, savedTime)
            }
        }
    }

    val sosState: StateFlow<SosState> get() = EmergencyRepository.sosState
    val journeySession: StateFlow<JourneySession?> get() = EmergencyRepository.journeySession
    val contacts: StateFlow<List<EmergencyContact>> get() = EmergencyRepository.contacts
    val lastKnownLocation: StateFlow<CurrentLocation?> get() = EmergencyRepository.lastKnownLocation
    val sosSettings: StateFlow<SosSettings> get() = EmergencyRepository.sosSettings

    private fun loadContacts(): List<EmergencyContact> {
        val json = prefs.getString(KEY_CONTACTS_JSON, null)
        if (json.isNullOrBlank()) {
            val defaults = listOf(
                EmergencyContact("1", "Mom", "+919876543210", "Mother", isPrimary = true, sendSms = true),
                EmergencyContact("2", "Emergency Contact", "+919876543211", "Guardian", isPrimary = false, sendSms = true)
            )
            saveContacts(defaults)
            return defaults
        }
        return try {
            val list = mutableListOf<EmergencyContact>()
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    EmergencyContact(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "Contact"),
                        phoneNumber = obj.optString("phoneNumber", ""),
                        relationship = obj.optString("relationship", "Contact"),
                        isPrimary = obj.optBoolean("isPrimary", false),
                        sendSms = obj.optBoolean("sendSms", true)
                    )
                )
            }
            if (list.isEmpty()) {
                val defaults = listOf(
                    EmergencyContact("1", "Mom", "+919876543210", "Mother", isPrimary = true, sendSms = true),
                    EmergencyContact("2", "Emergency Contact", "+919876543211", "Guardian", isPrimary = false, sendSms = true)
                )
                saveContacts(defaults)
                defaults
            } else {
                list
            }
        } catch (e: Exception) {
            listOf(
                EmergencyContact("1", "Mom", "+919876543210", "Mother", isPrimary = true, sendSms = true),
                EmergencyContact("2", "Emergency Contact", "+919876543211", "Guardian", isPrimary = false, sendSms = true)
            )
        }
    }

    private fun saveContacts(newList: List<EmergencyContact>) {
        val array = JSONArray()
        for (c in newList) {
            val obj = JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("phoneNumber", c.phoneNumber)
                put("relationship", c.relationship)
                put("isPrimary", c.isPrimary)
                put("sendSms", c.sendSms)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_CONTACTS_JSON, array.toString()).apply()
        _contacts.value = newList
    }

    private fun loadSosSettings(): SosSettings {
        return SosSettings(
            delaySeconds = prefs.getInt(KEY_DELAY_SECONDS, 5),
            playCountdownSound = prefs.getBoolean(KEY_COUNTDOWN_SOUND, true),
            enableShakeTrigger = prefs.getBoolean(KEY_ENABLE_SHAKE, true),
            customMessageNote = prefs.getString(KEY_CUSTOM_NOTE, "") ?: ""
        )
    }

    fun updateSosSettings(settings: SosSettings) {
        prefs.edit().apply {
            putInt(KEY_DELAY_SECONDS, settings.delaySeconds)
            putBoolean(KEY_COUNTDOWN_SOUND, settings.playCountdownSound)
            putBoolean(KEY_ENABLE_SHAKE, settings.enableShakeTrigger)
            putString(KEY_CUSTOM_NOTE, settings.customMessageNote)
            apply()
        }
        _sosSettings.value = settings
    }

    fun updateLocation(location: CurrentLocation) {
        _lastKnownLocation.value = location
        prefs.edit().apply {
            putString(KEY_LAST_LAT, location.latitude.toString())
            putString(KEY_LAST_LNG, location.longitude.toString())
            putFloat(KEY_LAST_ACCURACY, location.accuracy)
            putLong(KEY_LAST_TIME, location.timestamp)
            apply()
        }
    }

    fun updateContacts(newContacts: List<EmergencyContact>) {
        saveContacts(newContacts)
    }

    fun addContact(contact: EmergencyContact) {
        val current = _contacts.value
        val updated = if (contact.isPrimary) {
            current.map { it.copy(isPrimary = false) } + contact
        } else {
            current + contact
        }
        saveContacts(updated)
    }

    fun updateContact(contact: EmergencyContact) {
        val current = _contacts.value
        val updated = current.map { existing ->
            if (existing.id == contact.id) {
                contact
            } else if (contact.isPrimary && existing.isPrimary) {
                existing.copy(isPrimary = false)
            } else {
                existing
            }
        }
        saveContacts(updated)
    }

    fun removeContact(id: String) {
        val remaining = _contacts.value.filter { it.id != id }
        val updated = if (remaining.isNotEmpty() && remaining.none { it.isPrimary }) {
            remaining.mapIndexed { idx, c -> if (idx == 0) c.copy(isPrimary = true) else c }
        } else {
            remaining
        }
        saveContacts(updated)
    }

    fun setPrimaryContact(id: String) {
        val updated = _contacts.value.map {
            it.copy(isPrimary = (it.id == id))
        }
        saveContacts(updated)
    }

    fun toggleContactSms(id: String) {
        val updated = _contacts.value.map {
            if (it.id == id) it.copy(sendSms = !it.sendSms) else it
        }
        saveContacts(updated)
    }

    fun setSosState(state: SosState) {
        _sosState.value = state
    }

    fun startJourney(destination: String, durationMinutes: Int, pin: String) {
        val totalSecs = durationMinutes * 60
        _journeySession.value = JourneySession(
            id = UUID.randomUUID().toString(),
            destination = destination.ifBlank { "Home / Destination" },
            durationMinutes = durationMinutes,
            totalSeconds = totalSecs,
            secondsRemaining = totalSecs,
            safetyPin = pin.ifBlank { "1234" }
        )
    }

    fun updateJourneyRemaining(seconds: Int, isGrace: Boolean = false, graceSeconds: Int = 30) {
        _journeySession.value = _journeySession.value?.copy(
            secondsRemaining = seconds,
            isGracePeriodActive = isGrace,
            graceSecondsRemaining = graceSeconds
        )
    }

    fun extendJourney(additionalMinutes: Int) {
        _journeySession.value?.let { current ->
            val extraSeconds = additionalMinutes * 60
            _journeySession.value = current.copy(
                totalSeconds = current.totalSeconds + extraSeconds,
                secondsRemaining = current.secondsRemaining + extraSeconds,
                isGracePeriodActive = false,
                graceSecondsRemaining = 30
            )
        }
    }

    fun verifyPinAndEndJourney(enteredPin: String): Boolean {
        val current = _journeySession.value ?: return true
        if (current.safetyPin == enteredPin.trim()) {
            _journeySession.value = null
            return true
        }
        return false
    }

    fun cancelJourneyDirect() {
        _journeySession.value = null
    }

    fun getBatteryPercentage(): Int {
        val batteryStatus: Intent? = IntentFilter(Intent.ACTION_BATTERY_CHANGED).let { filter ->
            context.registerReceiver(null, filter)
        }
        val level: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale: Int = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) {
            (level * 100 / scale)
        } else {
            100
        }
    }

    fun dispatchEmergencySms(location: CurrentLocation?, isTest: Boolean = false): Int {
        val emergencyShortcodes = setOf("112", "911", "100", "108", "1091", "999")
        val contactsToAlert = _contacts.value.filter {
            it.sendSms && it.phoneNumber.isNotBlank() && it.phoneNumber.trim() !in emergencyShortcodes
        }
        if (contactsToAlert.isEmpty()) return 0

        val battery = getBatteryPercentage()
        val backendManager = CloudBackendManager.getInstance(context)
        val bestLoc = location ?: _lastKnownLocation.value
        val lat = bestLoc?.latitude ?: 0.0
        val lng = bestLoc?.longitude ?: 0.0
        val accuracy = bestLoc?.accuracy ?: 0f

        val hasValidCoords = (lat != 0.0 || lng != 0.0)
        val latStr = String.format(java.util.Locale.US, "%.6f", lat)
        val lngStr = String.format(java.util.Locale.US, "%.6f", lng)

        val customNote = _sosSettings.value.customMessageNote.trim()
        val trackingUrl = if (hasValidCoords) {
            backendManager.getGuardianTrackingUrl(backendManager.config.value.sessionId, lat, lng)
        } else ""

        val sb = StringBuilder()
        if (isTest) {
            sb.append("🛡️ [TEST ALERT - ALL SAFE] HerSafety System Check:\n")
        } else {
            sb.append("🚨 EMERGENCY SOS! I need help!\n")
        }
        if (customNote.isNotBlank()) {
            sb.append("Note: ").append(customNote).append("\n")
        }

        if (hasValidCoords) {
            sb.append("\n📍 Live Google Maps (Directions & Pin):\n")
            sb.append("https://maps.google.com/?q=").append(latStr).append(",").append(lngStr).append("\n")

            if (trackingUrl.isNotBlank() && !trackingUrl.contains("10.0.2.2") && !trackingUrl.contains("localhost")) {
                sb.append("\n🌐 Live Guardian Radar:\n")
                sb.append(trackingUrl).append("\n")
            }
        } else {
            sb.append("\n📍 Location: Acquiring GPS satellite fix...\n")
        }

        sb.append("\n🔋 Phone Battery: ").append(battery).append("%")
        if (accuracy > 0) {
            sb.append(" | Accuracy: ±").append(accuracy.toInt()).append("m")
        }
        sb.append("\n- Sent via HerSafety App")

        val message = sb.toString()

        val smsManager: SmsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }

        var successCount = 0
        for (contact in contactsToAlert) {
            try {
                val parts = smsManager.divideMessage(message)
                smsManager.sendMultipartTextMessage(contact.phoneNumber, null, parts, null, null)
                successCount++
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return successCount
    }
}
