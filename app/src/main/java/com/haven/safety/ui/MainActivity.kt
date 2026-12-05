package com.haven.safety.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import com.haven.safety.data.model.SosState
import com.haven.safety.data.repository.CloudVaultRepository
import com.haven.safety.data.repository.EmergencyRepository
import com.haven.safety.data.repository.IncidentRepository
import com.haven.safety.feature.contacts.ContactsScreen
import com.haven.safety.feature.fakecall.FakeCallActivity
import com.haven.safety.feature.map.SafetyMapScreen
import com.haven.safety.feature.sos.SosScreen
import com.haven.safety.feature.vault.VaultScreen
import com.haven.safety.feature.tools.FlashlightTool
import com.haven.safety.feature.tools.SirenTool
import com.haven.safety.service.EmergencyForegroundService
import com.haven.safety.ui.theme.HavenSafetyTheme

class MainActivity : ComponentActivity() {

    private lateinit var emergencyRepository: EmergencyRepository
    private lateinit var cloudVaultRepository: CloudVaultRepository
    private val incidentRepository = IncidentRepository()
    private val sirenTool = SirenTool()
    private lateinit var flashlightTool: FlashlightTool

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        val smsGranted = permissions[Manifest.permission.SEND_SMS] ?: false

        if (fineLocationGranted && smsGranted) {
            startSafeguardService()
        } else {
            Toast.makeText(
                this,
                "Location & SMS permissions are essential for real-time safety.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        emergencyRepository = EmergencyRepository.getInstance(applicationContext)
        cloudVaultRepository = CloudVaultRepository(applicationContext)
        flashlightTool = FlashlightTool(applicationContext)

        checkAndRequestPermissions()

        setContent {
            HavenSafetyTheme {
                MainAppContainer()
            }
        }
    }

    private fun checkAndRequestPermissions() {
        val permissions = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.SEND_SMS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.CAMERA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            startSafeguardService()
        }
    }

    private fun startSafeguardService() {
        val serviceIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = EmergencyForegroundService.ACTION_START_MONITORING
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun triggerSosAction() {
        val serviceIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = EmergencyForegroundService.ACTION_TRIGGER_SOS
        }
        startService(serviceIntent)
        Toast.makeText(this, "Emergency SOS Broadcast Activated!", Toast.LENGTH_SHORT).show()
    }

    private fun cancelSosAction() {
        val serviceIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = EmergencyForegroundService.ACTION_CANCEL_SOS
        }
        startService(serviceIntent)
        Toast.makeText(this, "Emergency SOS Cancelled.", Toast.LENGTH_SHORT).show()
    }

    private fun confirmSosNowAction() {
        val serviceIntent = Intent(this, EmergencyForegroundService::class.java).apply {
            action = EmergencyForegroundService.ACTION_CONFIRM_SOS_NOW
        }
        startService(serviceIntent)
    }

    private fun launchFakeCall() {
        val intent = Intent(this, FakeCallActivity::class.java).apply {
            putExtra(FakeCallActivity.EXTRA_CALLER_NAME, "Inspector Sharma")
            putExtra(FakeCallActivity.EXTRA_CALLER_NUMBER, "Police Patrol HQ")
        }
        startActivity(intent)
    }

    private fun callEmergencyHelpline() {
        val callIntent = Intent(Intent.ACTION_DIAL).apply {
            data = Uri.parse("tel:112")
        }
        startActivity(callIntent)
    }

    @Composable
    private fun MainAppContainer() {
        var selectedTab by remember { mutableIntStateOf(0) }
        val scope = rememberCoroutineScope()
        var isSirenPlaying by remember { mutableStateOf(false) }
        var isStrobePlaying by remember { mutableStateOf(false) }
        var showCallConfirmDialog by remember { mutableStateOf(false) }

        val sosState by emergencyRepository.sosState.collectAsState()
        val sosSettings by emergencyRepository.sosSettings.collectAsState()
        val journeySession by emergencyRepository.journeySession.collectAsState()
        val lastLocation by emergencyRepository.lastKnownLocation.collectAsState()
        val contacts by emergencyRepository.contacts.collectAsState()
        val incidents by incidentRepository.incidents.collectAsState()

        Scaffold(
            bottomBar = {
                NavigationBar(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color.White
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Default.Security, contentDescription = "SOS") },
                        label = { Text("SOS Alert") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFE63946),
                            indicatorColor = Color(0xFF334155),
                            unselectedIconColor = Color(0xFF94A3B8)
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.Map, contentDescription = "Safe Map") },
                        label = { Text("Safe Map") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF06D6A0),
                            indicatorColor = Color(0xFF334155),
                            unselectedIconColor = Color(0xFF94A3B8)
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Lock, contentDescription = "Vault") },
                        label = { Text("Vault") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFFF59E0B),
                            indicatorColor = Color(0xFF334155),
                            unselectedIconColor = Color(0xFF94A3B8)
                        )
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.Group, contentDescription = "Circle") },
                        label = { Text("Circle") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color(0xFF38BDF8),
                            indicatorColor = Color(0xFF334155),
                            unselectedIconColor = Color(0xFF94A3B8)
                        )
                    )
                }
            }
        ) { paddingValues ->
            androidx.compose.foundation.layout.Box(modifier = Modifier.padding(paddingValues)) {
                when (selectedTab) {
                    0 -> SosScreen(
                        sosState = sosState,
                        batteryPercentage = emergencyRepository.getBatteryPercentage(),
                        contactCount = contacts.size,
                        isShakeEnabled = sosSettings.enableShakeTrigger,
                        isSirenActive = isSirenPlaying,
                        isStrobeActive = isStrobePlaying,
                        journeySession = journeySession,
                        onTriggerSos = { triggerSosAction() },
                        onConfirmSosNow = { confirmSosNowAction() },
                        onCancelSos = { cancelSosAction() },
                        onTriggerFakeCall = { launchFakeCall() },
                        onToggleSiren = {
                            sirenTool.toggleSiren(scope) { active ->
                                isSirenPlaying = active
                            }
                        },
                        onToggleStrobe = {
                            flashlightTool.toggleStrobe(scope) { active ->
                                isStrobePlaying = active
                            }
                        },
                        onCallHelpline = { showCallConfirmDialog = true },
                        onStartJourney = { destination, minutes, pin ->
                            emergencyRepository.startJourney(destination, minutes, pin)
                            val serviceIntent = Intent(this@MainActivity, EmergencyForegroundService::class.java).apply {
                                action = EmergencyForegroundService.ACTION_START_JOURNEY
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                startForegroundService(serviceIntent)
                            } else {
                                startService(serviceIntent)
                            }
                            Toast.makeText(this@MainActivity, "Journey active to $destination", Toast.LENGTH_SHORT).show()
                        },
                        onExtendJourney = { extraMinutes ->
                            emergencyRepository.extendJourney(extraMinutes)
                            val serviceIntent = Intent(this@MainActivity, EmergencyForegroundService::class.java).apply {
                                action = EmergencyForegroundService.ACTION_EXTEND_JOURNEY
                            }
                            startService(serviceIntent)
                            Toast.makeText(this@MainActivity, "+$extraMinutes min added to journey", Toast.LENGTH_SHORT).show()
                        },
                        onEndJourney = { enteredPin ->
                            val isValid = emergencyRepository.verifyPinAndEndJourney(enteredPin)
                            if (isValid) {
                                val serviceIntent = Intent(this@MainActivity, EmergencyForegroundService::class.java).apply {
                                    action = EmergencyForegroundService.ACTION_END_JOURNEY
                                }
                                startService(serviceIntent)
                                Toast.makeText(this@MainActivity, "Safe arrival verified!", Toast.LENGTH_SHORT).show()
                                true
                            } else {
                                false
                            }
                        }
                    )
                    1 -> SafetyMapScreen(
                        userLatitude = lastLocation?.latitude ?: 12.9716,
                        userLongitude = lastLocation?.longitude ?: 77.5946,
                        incidents = incidents,
                        onReportIncident = { title, desc, cat ->
                            val reportLat = lastLocation?.latitude ?: 12.9716
                            val reportLng = lastLocation?.longitude ?: 77.5946
                            incidentRepository.reportIncident(title, desc, cat, reportLat, reportLng)
                            Toast.makeText(this@MainActivity, "Safety hazard reported!", Toast.LENGTH_SHORT).show()
                        }
                    )
                    2 -> VaultScreen(
                        vaultRepository = cloudVaultRepository,
                        currentLocation = lastLocation
                    )
                    3 -> ContactsScreen(
                        contacts = contacts,
                        sosSettings = sosSettings,
                        onAddContact = { contact ->
                            emergencyRepository.addContact(contact)
                        },
                        onUpdateContact = { contact ->
                            emergencyRepository.updateContact(contact)
                        },
                        onDeleteContact = { id ->
                            emergencyRepository.removeContact(id)
                        },
                        onSetPrimaryContact = { id ->
                            emergencyRepository.setPrimaryContact(id)
                        },
                        onToggleContactSms = { id ->
                            emergencyRepository.toggleContactSms(id)
                        },
                        onUpdateSosSettings = { settings ->
                            emergencyRepository.updateSosSettings(settings)
                        },
                        onSendTestSms = {
                            val count = emergencyRepository.dispatchEmergencySms(lastLocation, isTest = true)
                            Toast.makeText(this@MainActivity, "Test alert sent to $count contacts", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        if (showCallConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showCallConfirmDialog = false },
                containerColor = Color(0xFF1E293B),
                title = {
                    Text(
                        "Confirm Emergency Call",
                        color = Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        "You are about to dial national emergency response (112). Only proceed if you intend to place an actual emergency call.",
                        color = Color(0xFFCBD5E1)
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showCallConfirmDialog = false
                            callEmergencyHelpline()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946))
                    ) {
                        Text("Dial 112")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCallConfirmDialog = false }) {
                        Text("Cancel", color = Color(0xFF94A3B8))
                    }
                }
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        sirenTool.stopSiren()
        flashlightTool.stopStrobe()
    }
}
