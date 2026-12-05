package com.haven.safety.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorManager
import android.location.Location
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.app.NotificationManager
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.location.LocationManager
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.haven.safety.HavenApplication
import com.haven.safety.R
import com.haven.safety.data.model.CurrentLocation
import com.haven.safety.data.model.LiveTelemetryPayload
import com.haven.safety.data.model.SosState
import com.haven.safety.data.repository.CloudBackendManager
import com.haven.safety.data.repository.EmergencyRepository
import com.haven.safety.service.sensor.ShakeDetector
import com.haven.safety.ui.MainActivity
import java.io.File
import java.io.IOException

class EmergencyForegroundService : Service() {

    companion object {
        const val ACTION_START_MONITORING = "com.haven.safety.action.START_MONITORING"
        const val ACTION_TRIGGER_SOS = "com.haven.safety.action.TRIGGER_SOS"
        const val ACTION_CONFIRM_SOS_NOW = "com.haven.safety.action.CONFIRM_SOS_NOW"
        const val ACTION_CANCEL_SOS = "com.haven.safety.action.CANCEL_SOS"
        const val ACTION_STOP_SERVICE = "com.haven.safety.action.STOP_SERVICE"
        const val ACTION_START_JOURNEY = "com.haven.safety.action.START_JOURNEY"
        const val ACTION_EXTEND_JOURNEY = "com.haven.safety.action.EXTEND_JOURNEY"
        const val ACTION_END_JOURNEY = "com.haven.safety.action.END_JOURNEY"

        private const val NOTIFICATION_ID = 911
    }

    private lateinit var emergencyRepository: EmergencyRepository
    private lateinit var cloudBackendManager: CloudBackendManager
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var sensorManager: SensorManager
    private var shakeDetector: ShakeDetector? = null
    private var accelerometer: Sensor? = null
    private var isShakeRegistered = false

    private var mediaRecorder: MediaRecorder? = null
    private var isRecordingAudio = false
    private var currentAudioFile: File? = null
    private var lastKnownLocation: CurrentLocation? = null
    private lateinit var telephonyManager: TelephonyManager
    private var isSosActive = false
    private var telephonyCallback: Any? = null
    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private var journeyCountdownJob: Job? = null
    private var sosCountdownJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let { location: Location ->
                val current = CurrentLocation(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = location.accuracy,
                    timestamp = location.time
                )
                lastKnownLocation = current
                emergencyRepository.updateLocation(current)

                if (isSosActive || emergencyRepository.journeySession.value != null) {
                    dispatchLiveTelemetry(current, isSosActive)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        emergencyRepository = EmergencyRepository.getInstance(applicationContext)
        cloudBackendManager = CloudBackendManager.getInstance(applicationContext)
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager

        lastKnownLocation = emergencyRepository.lastKnownLocation.value
        startLocationUpdates()
        requestImmediateHighAccuracyFix()

        setupShakeDetection()
        setupCallPriorityListener()
    }

    private fun dispatchLiveTelemetry(
        location: CurrentLocation?,
        sos: Boolean,
        journey: com.haven.safety.data.model.JourneySession? = emergencyRepository.journeySession.value
    ) {
        serviceScope.launch {
            val lat = location?.latitude ?: lastKnownLocation?.latitude ?: 0.0
            val lng = location?.longitude ?: lastKnownLocation?.longitude ?: 0.0
            val accuracy = location?.accuracy ?: lastKnownLocation?.accuracy ?: 10f
            val battery = emergencyRepository.getBatteryPercentage()

            val status = when {
                sos -> "EMERGENCY_SOS"
                journey != null && journey.isGracePeriodActive -> "OVERDUE_GRACE_PERIOD"
                journey != null -> "WALK_WITH_ME"
                else -> "SAFE_STANDBY"
            }

            val payload = LiveTelemetryPayload(
                sessionId = cloudBackendManager.config.value.sessionId,
                timestamp = System.currentTimeMillis(),
                latitude = lat,
                longitude = lng,
                accuracy = accuracy,
                battery = battery,
                sosActive = sos,
                status = status,
                destination = journey?.destination,
                secondsRemaining = journey?.secondsRemaining
            )
            cloudBackendManager.sendTelemetry(payload)
        }
    }

    private fun setupCallPriorityListener() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val callback = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                override fun onCallStateChanged(state: Int) {
                    handleCallStateChanged(state)
                }
            }
            telephonyCallback = callback
            try {
                telephonyManager.registerTelephonyCallback(mainExecutor, callback)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {
                @Deprecated("Deprecated in Java")
                override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                    handleCallStateChanged(state)
                }
            }
            telephonyCallback = listener
            @Suppress("DEPRECATION")
            telephonyManager.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
        }
    }

    private fun handleCallStateChanged(state: Int) {
        when (state) {
            TelephonyManager.CALL_STATE_RINGING,
            TelephonyManager.CALL_STATE_OFFHOOK -> {
                // Incoming phone call or call connected!
                // Instantly release microphone hardware so operator and user hear each other clearly.
                stopAudioEvidenceCapture()
            }
            TelephonyManager.CALL_STATE_IDLE -> {
                // Voice call ended! If SOS is still active, resume background evidence capture
                if (isSosActive && !isRecordingAudio) {
                    startAudioEvidenceCapture()
                }
            }
        }
    }

    private fun setupShakeDetection() {
        shakeDetector = ShakeDetector {
            // Rapid shake detected! Automatically trigger emergency SOS with countdown if enabled
            if (emergencyRepository.sosSettings.value.enableShakeTrigger) {
                initiateSosTrigger(skipCountdown = false)
            }
        }

        // Dynamically monitor shake settings to register or unregister accelerometer sensor
        serviceScope.launch {
            emergencyRepository.sosSettings.collect { settings ->
                updateShakeSensorState(settings.enableShakeTrigger)
            }
        }
    }

    private fun updateShakeSensorState(enable: Boolean) {
        if (enable && !isShakeRegistered) {
            accelerometer?.let { sensor ->
                shakeDetector?.let { detector ->
                    sensorManager.registerListener(
                        detector,
                        sensor,
                        SensorManager.SENSOR_DELAY_UI
                    )
                    isShakeRegistered = true
                }
            }
        } else if (!enable && isShakeRegistered) {
            shakeDetector?.let { detector ->
                sensorManager.unregisterListener(detector)
            }
            isShakeRegistered = false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_MONITORING -> {
                startForegroundServiceNotification("HerSafety is actively safeguarding your journey")
                startLocationUpdates()
            }
            ACTION_TRIGGER_SOS -> {
                initiateSosTrigger(skipCountdown = false)
            }
            ACTION_CONFIRM_SOS_NOW -> {
                initiateSosTrigger(skipCountdown = true)
            }
            ACTION_CANCEL_SOS -> {
                handleCancelSos()
            }
            ACTION_START_JOURNEY -> {
                handleStartJourney()
            }
            ACTION_EXTEND_JOURNEY -> {
                handleExtendJourney()
            }
            ACTION_END_JOURNEY -> {
                handleEndJourney()
            }
            ACTION_STOP_SERVICE -> {
                stopForegroundService()
            }
        }
        return START_STICKY
    }

    private fun startForegroundServiceNotification(statusText: String) {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, HavenApplication.EMERGENCY_CHANNEL_ID)
            .setContentTitle("HerSafety Active Protection")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startLocationUpdates() {
        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setMinUpdateIntervalMillis(1000)
            .setMinUpdateDistanceMeters(0f)
            .setMaxUpdateDelayMillis(2000)
            .setGranularity(Granularity.GRANULARITY_FINE)
            .setWaitForAccurateLocation(true)
            .build()

        try {
            fusedLocationClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestImmediateHighAccuracyFix(onLocationAcquired: ((CurrentLocation) -> Unit)? = null) {
        try {
            // 1. Instant FusedLocation lastLocation check
            fusedLocationClient.lastLocation.addOnSuccessListener { loc ->
                loc?.let {
                    val current = CurrentLocation(it.latitude, it.longitude, it.accuracy, it.time)
                    updateIfBetterLocation(current)
                    onLocationAcquired?.invoke(current)
                }
            }

            // 2. Active satellite/Wi-Fi high-accuracy query
            val cts = CancellationTokenSource()
            fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
                .addOnSuccessListener { loc ->
                    loc?.let {
                        val current = CurrentLocation(it.latitude, it.longitude, it.accuracy, it.time)
                        updateIfBetterLocation(current)
                        onLocationAcquired?.invoke(current)
                    }
                }

            // 3. Native Android LocationManager GPS & Network provider fallback
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            lm?.let {
                val gpsLoc = try { it.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (e: Exception) { null }
                val netLoc = try { it.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { null }

                val bestFallback = when {
                    gpsLoc != null && netLoc != null -> if (gpsLoc.accuracy <= netLoc.accuracy) gpsLoc else netLoc
                    gpsLoc != null -> gpsLoc
                    netLoc != null -> netLoc
                    else -> null
                }

                bestFallback?.let { fb ->
                    val current = CurrentLocation(fb.latitude, fb.longitude, fb.accuracy, fb.time)
                    updateIfBetterLocation(current)
                    onLocationAcquired?.invoke(current)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateIfBetterLocation(newLoc: CurrentLocation) {
        val curr = lastKnownLocation
        if (curr == null) {
            lastKnownLocation = newLoc
            emergencyRepository.updateLocation(newLoc)
            return
        }

        val ageDiff = newLoc.timestamp - curr.timestamp
        val isNewer = ageDiff > 0
        val isSignificantlyNewer = ageDiff > 30000 // 30s
        val accuracyDelta = (newLoc.accuracy - curr.accuracy).toInt()
        val isMoreAccurate = accuracyDelta < 0

        if (isSignificantlyNewer || isMoreAccurate || (isNewer && accuracyDelta <= 5)) {
            lastKnownLocation = newLoc
            emergencyRepository.updateLocation(newLoc)
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestAvailableLocation(): CurrentLocation? {
        val inMemory = lastKnownLocation
        if (inMemory != null && inMemory.accuracy <= 25f && (System.currentTimeMillis() - inMemory.timestamp) < 30000) {
            return inMemory
        }

        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            if (lm != null) {
                val gpsLoc = try { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) } catch (e: Exception) { null }
                val netLoc = try { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) } catch (e: Exception) { null }

                val candidates = mutableListOf<Location>()
                inMemory?.let {
                    candidates.add(Location("memory").apply {
                        latitude = it.latitude
                        longitude = it.longitude
                        accuracy = it.accuracy
                        time = it.timestamp
                    })
                }
                gpsLoc?.let { candidates.add(it) }
                netLoc?.let { candidates.add(it) }

                val best = candidates.minByOrNull { loc ->
                    val ageSec = (System.currentTimeMillis() - loc.time) / 1000
                    loc.accuracy + (ageSec * 0.4f)
                }

                if (best != null) {
                    val current = CurrentLocation(best.latitude, best.longitude, best.accuracy, best.time)
                    lastKnownLocation = current
                    emergencyRepository.updateLocation(current)
                    return current
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        return inMemory ?: emergencyRepository.lastKnownLocation.value
    }

    private fun playCountdownBeep() {
        try {
            if (toneGenerator == null) {
                toneGenerator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
            }
            toneGenerator?.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
        } catch (e: Exception) {
            // Audio fallback
        }
    }

    private fun triggerVibration(durationMs: Long = 100) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(durationMs)
            }
        } catch (e: Exception) {
            // Vibrator fallback
        }
    }

    private fun updateCountdownNotification(secondsRemaining: Int) {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cancelIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = ACTION_CANCEL_SOS
        }
        val cancelPendingIntent = PendingIntent.getService(
            this,
            1,
            cancelIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val confirmIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = ACTION_CONFIRM_SOS_NOW
        }
        val confirmPendingIntent = PendingIntent.getService(
            this,
            2,
            confirmIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, HavenApplication.EMERGENCY_CHANNEL_ID)
            .setContentTitle("⚠️ SOS TRIGGERING IN $secondsRemaining SECONDS")
            .setContentText("Tap Cancel to abort without alerting contacts")
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel SOS", cancelPendingIntent)
            .addAction(android.R.drawable.ic_dialog_alert, "Send Now", confirmPendingIntent)
            .build()

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun initiateSosTrigger(skipCountdown: Boolean = false) {
        if (isSosActive) return

        requestImmediateHighAccuracyFix()

        val delaySecs = emergencyRepository.sosSettings.value.delaySeconds
        if (skipCountdown || delaySecs <= 0) {
            sosCountdownJob?.cancel()
            sosCountdownJob = null
            handleTriggerSos()
            return
        }

        sosCountdownJob?.cancel()
        sosCountdownJob = serviceScope.launch {
            for (remaining in delaySecs downTo 1) {
                if (!isActive) return@launch
                emergencyRepository.setSosState(SosState.CountingDown(remaining))
                updateCountdownNotification(remaining)
                if (emergencyRepository.sosSettings.value.playCountdownSound) {
                    playCountdownBeep()
                }
                triggerVibration(80)
                requestImmediateHighAccuracyFix()
                delay(1000)
            }

            if (isActive) {
                handleTriggerSos()
            }
        }
    }

    private fun handleTriggerSos() {
        sosCountdownJob?.cancel()
        sosCountdownJob = null
        startForegroundServiceNotification("EMERGENCY SOS ACTIVE! Broadcasting location...")
        isSosActive = true

        val locationToSend = getBestAvailableLocation()
        
        // 1. Dispatch emergency SMS to all contacts with current coordinates & battery
        val sentCount = emergencyRepository.dispatchEmergencySms(locationToSend)

        // 2. Start background audio recording evidence only if not on a phone call
        val isCallActive = telephonyManager.callState != TelephonyManager.CALL_STATE_IDLE
        if (!isCallActive) {
            startAudioEvidenceCapture()
        }

        // 3. Update SOS State
        emergencyRepository.setSosState(
            SosState.Active(
                triggeredAt = System.currentTimeMillis(),
                latitude = locationToSend?.latitude ?: 0.0,
                longitude = locationToSend?.longitude ?: 0.0,
                batteryPercentage = emergencyRepository.getBatteryPercentage(),
                isAudioRecording = isRecordingAudio,
                smsSentCount = sentCount
            )
        )

        // 4. Stream real-time emergency telemetry to Cloud backend
        dispatchLiveTelemetry(locationToSend, true)
    }

    private fun handleCancelSos() {
        sosCountdownJob?.cancel()
        sosCountdownJob = null
        isSosActive = false
        stopAudioEvidenceCapture()
        emergencyRepository.setSosState(SosState.Idle)
        startForegroundServiceNotification("HerSafety is actively safeguarding your journey")
        dispatchLiveTelemetry(lastKnownLocation, false)
    }

    private fun handleStartJourney() {
        startLocationUpdates()
        dispatchLiveTelemetry(lastKnownLocation, false)
        journeyCountdownJob?.cancel()
        journeyCountdownJob = serviceScope.launch {
            val session = emergencyRepository.journeySession.value ?: return@launch
            val initialMins = (session.secondsRemaining / 60) + 1
            startForegroundServiceNotification("Walk With Me Active • ${initialMins}m to ${session.destination}")

            while (isActive) {
                delay(1000)
                val currentSession = emergencyRepository.journeySession.value ?: break
                val newRemaining = currentSession.secondsRemaining - 1
                if (newRemaining <= 0) {
                    break
                }
                emergencyRepository.updateJourneyRemaining(newRemaining, isGrace = false)
                if (newRemaining % 30 == 0) {
                    val m = (newRemaining / 60) + 1
                    startForegroundServiceNotification("Walk With Me • ${m}m to ${currentSession.destination}")
                    dispatchLiveTelemetry(lastKnownLocation, false)
                }
            }

            if (!isActive || emergencyRepository.journeySession.value == null) return@launch

            // Grace period: 30 seconds with urgent vibration
            var graceRemaining = 30
            startForegroundServiceNotification("SAFETY CHECK-IN OVERDUE! Alerting in ${graceRemaining}s...")
            triggerGraceVibration()
            dispatchLiveTelemetry(lastKnownLocation, false)

            while (isActive && graceRemaining > 0) {
                delay(1000)
                if (emergencyRepository.journeySession.value == null) return@launch
                graceRemaining--
                emergencyRepository.updateJourneyRemaining(0, isGrace = true, graceSeconds = graceRemaining)
                if (graceRemaining % 5 == 0) {
                    triggerGraceVibration()
                }
            }

            if (isActive && emergencyRepository.journeySession.value != null) {
                // Time expired without safe PIN! Auto-escalate to full Emergency SOS!
                emergencyRepository.cancelJourneyDirect()
                handleTriggerSos()
            }
        }
    }

    private fun handleExtendJourney() {
        val session = emergencyRepository.journeySession.value ?: return
        val mins = (session.secondsRemaining / 60) + 1
        startForegroundServiceNotification("Walk With Me • ${mins}m to ${session.destination}")
        dispatchLiveTelemetry(lastKnownLocation, false)
    }

    private fun handleEndJourney() {
        journeyCountdownJob?.cancel()
        journeyCountdownJob = null
        emergencyRepository.cancelJourneyDirect()
        startForegroundServiceNotification("HerSafety is actively safeguarding your journey")
        dispatchLiveTelemetry(lastKnownLocation, false)
    }

    private fun triggerGraceVibration() {
        try {
            val pattern = longArrayOf(0, 500, 200, 500, 200, 500)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, -1)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @Suppress("DEPRECATION")
    private fun startAudioEvidenceCapture() {
        if (isRecordingAudio) return
        try {
            val audioDir = File(cacheDir, "evidence")
            if (!audioDir.exists()) audioDir.mkdirs()
            val audioFile = File(audioDir, "sos_audio_${System.currentTimeMillis()}.m4a")

            mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                MediaRecorder()
            }.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128000)
                setAudioSamplingRate(44100)
                setOutputFile(audioFile.absolutePath)
                prepare()
                start()
            }
            currentAudioFile = audioFile
            isRecordingAudio = true
        } catch (e: Exception) {
            e.printStackTrace()
            isRecordingAudio = false
            currentAudioFile = null
        }
    }

    private fun stopAudioEvidenceCapture() {
        if (!isRecordingAudio) return
        try {
            mediaRecorder?.stop()
            mediaRecorder?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        mediaRecorder = null
        isRecordingAudio = false

        val fileToUpload = currentAudioFile
        if (fileToUpload != null && fileToUpload.exists() && fileToUpload.length() > 0L) {
            serviceScope.launch {
                cloudBackendManager.uploadAudioEvidence(fileToUpload)
            }
        }
        currentAudioFile = null
    }

    private fun stopForegroundService() {
        sosCountdownJob?.cancel()
        sosCountdownJob = null
        toneGenerator?.release()
        toneGenerator = null
        journeyCountdownJob?.cancel()
        journeyCountdownJob = null
        stopAudioEvidenceCapture()
        fusedLocationClient.removeLocationUpdates(locationCallback)
        if (isShakeRegistered) {
            shakeDetector?.let { detector ->
                sensorManager.unregisterListener(detector)
            }
            isShakeRegistered = false
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (telephonyCallback as? TelephonyCallback)?.let {
                try {
                    telephonyManager.unregisterTelephonyCallback(it)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        } else {
            @Suppress("DEPRECATION")
            (telephonyCallback as? PhoneStateListener)?.let {
                try {
                    telephonyManager.listen(it, PhoneStateListener.LISTEN_NONE)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopForegroundService()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
