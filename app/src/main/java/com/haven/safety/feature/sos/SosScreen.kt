package com.haven.safety.feature.sos

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DirectionsWalk
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haven.safety.data.model.JourneySession
import com.haven.safety.data.model.SosState

@Composable
fun SosScreen(
    sosState: SosState,
    batteryPercentage: Int,
    contactCount: Int,
    isShakeEnabled: Boolean = true,
    isSirenActive: Boolean,
    isStrobeActive: Boolean,
    journeySession: JourneySession?,
    onTriggerSos: () -> Unit,
    onConfirmSosNow: () -> Unit = {},
    onCancelSos: () -> Unit,
    onTriggerFakeCall: () -> Unit,
    onToggleSiren: () -> Unit,
    onToggleStrobe: () -> Unit,
    onCallHelpline: () -> Unit,
    onStartJourney: (destination: String, minutes: Int, pin: String) -> Unit,
    onExtendJourney: (additionalMinutes: Int) -> Unit,
    onEndJourney: (enteredPin: String) -> Boolean
) {
    val scrollState = rememberScrollState()

    var showJourneySetupDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var pinErrorText by remember { mutableStateOf<String?>(null) }

    val infiniteTransition = rememberInfiniteTransition(label = "sosPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000),
            repeatMode = RepeatMode.Reverse
        ),
        label = "sosPulseScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // App Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "HerSafety Protection",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                )
                Text(
                    text = if (isShakeEnabled) "Shake device 3x for stealth SOS" else "Active Safeguard Protection",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (isShakeEnabled) Color(0xFF06D6A0) else Color(0xFF94A3B8)
                    )
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF1E293B))
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Shield Active",
                    tint = Color(0xFF06D6A0),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Big Tactile SOS Trigger
        Box(
            modifier = Modifier
                .size(230.dp)
                .scale(if (sosState is SosState.Active || sosState is SosState.CountingDown) pulseScale else 1.0f),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .clip(CircleShape)
                    .background(
                        when (sosState) {
                            is SosState.Active -> Color(0x33E63946)
                            is SosState.CountingDown -> Color(0x40F59E0B)
                            else -> Color(0x1AE63946)
                        }
                    )
            )

            Box(
                modifier = Modifier
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            when (sosState) {
                                is SosState.Active -> listOf(Color(0xFFE63946), Color(0xFF9B1D20))
                                is SosState.CountingDown -> listOf(Color(0xFFF59E0B), Color(0xFFB45309))
                                else -> listOf(Color(0xFFE63946), Color(0xFF9B1D20))
                            }
                        )
                    )
                    .clickable {
                        when (sosState) {
                            is SosState.Active -> onCancelSos()
                            is SosState.CountingDown -> onCancelSos()
                            else -> onTriggerSos()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = when (sosState) {
                            is SosState.Active -> "ACTIVE"
                            is SosState.CountingDown -> "${sosState.secondsRemaining}"
                            else -> "SOS"
                        },
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            letterSpacing = 2.sp,
                            fontSize = if (sosState is SosState.CountingDown) 56.sp else 36.sp
                        )
                    )
                    Text(
                        text = when (sosState) {
                            is SosState.Active -> "Tap to Cancel"
                            is SosState.CountingDown -> "Tap to Abort"
                            else -> "Hold or Tap"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color(0xFFFFD1D1)
                        )
                    )
                }
            }
        }

        // Countdown Grace Period Card
        AnimatedVisibility(visible = sosState is SosState.CountingDown) {
            val countdown = (sosState as? SosState.CountingDown)?.secondsRemaining ?: 0
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2C1D0F)),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFF59E0B))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "⚠️ SOS TRIGGERING IN $countdown SECONDS",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF59E0B)
                        )
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Accidental trigger? Tap Cancel to abort immediately without alerting emergency contacts.",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFE2E8F0)),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onCancelSos,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155)),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel SOS", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Button(
                            onClick = onConfirmSosNow,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946)),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Send Now", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // Active Emergency Details Card
        AnimatedVisibility(visible = sosState is SosState.Active) {
            val activeState = sosState as? SosState.Active
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2D1517)),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE63946))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "EMERGENCY BROADCAST ACTIVE",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFE63946)
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Live GPS & Guardian Tracker URL broadcast to contacts\n" +
                               "• Emergency SMS dispatched (${activeState?.smsSentCount ?: 0} contacts)\n" +
                               "• Background ambient audio recorder active",
                        style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onCancelSos,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("I am Safe • Cancel SOS", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // "Walk With Me" Journey Companion Section
        if (journeySession != null) {
            ActiveJourneyCard(
                session = journeySession,
                onExtend = { onExtendJourney(10) },
                onArrivedClick = {
                    pinErrorText = null
                    showPinDialog = true
                }
            )
        } else {
            StartJourneyCard(
                onClick = { showJourneySetupDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // System Status Pill Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1E293B))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                icon = Icons.Default.Vibration,
                label = "Shake SOS",
                value = if (isShakeEnabled) "Active" else "Disabled",
                accentColor = if (isShakeEnabled) Color(0xFF06D6A0) else Color(0xFF64748B)
            )
            StatusPill(
                icon = Icons.Default.Security,
                label = "Contacts",
                value = "$contactCount Ready",
                accentColor = Color(0xFF38BDF8)
            )
            StatusPill(
                icon = Icons.Default.BatteryChargingFull,
                label = "Battery",
                value = "$batteryPercentage%",
                accentColor = Color(0xFFF4A261)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Quick De-escalation & Safety Actions
        Text(
            text = "De-escalation & Quick Actions",
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF94A3B8)
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ActionCard(
                modifier = Modifier.weight(1f),
                title = "Fake Call",
                subtitle = "Simulate Call",
                icon = Icons.Default.PhoneInTalk,
                isActive = false,
                onClick = onTriggerFakeCall
            )

            ActionCard(
                modifier = Modifier.weight(1f),
                title = "Siren",
                subtitle = if (isSirenActive) "Sounding" else "Loud Alarm",
                icon = Icons.Default.Campaign,
                isActive = isSirenActive,
                onClick = onToggleSiren
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ActionCard(
                modifier = Modifier.weight(1f),
                title = "Strobe Light",
                subtitle = if (isStrobeActive) "Flashing" else "Flashlight",
                icon = Icons.Default.FlashlightOn,
                isActive = isStrobeActive,
                onClick = onToggleStrobe
            )

            ActionCard(
                modifier = Modifier.weight(1f),
                title = "Call 112",
                subtitle = "Police Helpline",
                icon = Icons.Default.Phone,
                isActive = false,
                onClick = onCallHelpline
            )
        }
    }

    // Setup Journey Dialog
    if (showJourneySetupDialog) {
        var destinationInput by remember { mutableStateOf("") }
        var selectedMinutes by remember { mutableIntStateOf(20) }
        var pinInput by remember { mutableStateOf("1234") }

        AlertDialog(
            onDismissRequest = { showJourneySetupDialog = false },
            containerColor = Color(0xFF1E293B),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.DirectionsWalk, contentDescription = null, tint = Color(0xFF06D6A0))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start 'Walk With Me'", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        "Set a destination and estimated time. If you do not enter your safe PIN before time expires, HerSafety will automatically trigger Emergency SOS to your contacts.",
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = destinationInput,
                        onValueChange = { destinationInput = it },
                        label = { Text("Destination (e.g. Home, Metro)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Estimated Travel Time:", fontSize = 12.sp, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15, 20, 30, 45).forEach { mins ->
                            FilterChip(
                                selected = selectedMinutes == mins,
                                onClick = { selectedMinutes = mins },
                                label = { Text("${mins}m") }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6) pinInput = it },
                        label = { Text("Safe Check-in PIN (4-digits)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStartJourney(
                            destinationInput.ifBlank { "Destination" },
                            selectedMinutes,
                            pinInput.ifBlank { "1234" }
                        )
                        showJourneySetupDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06D6A0))
                ) {
                    Text("Start Journey", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showJourneySetupDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }

    // Enter PIN Dialog to End Journey
    if (showPinDialog) {
        var enteredPin by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = Color(0xFF1E293B),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF38BDF8))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enter Safe PIN to Finish", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        "Please enter your secret 4-digit PIN to confirm you have arrived safely and conclude the journey.",
                        fontSize = 13.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = enteredPin,
                        onValueChange = {
                            enteredPin = it
                            pinErrorText = null
                        },
                        label = { Text("4-digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        isError = pinErrorText != null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinErrorText != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(pinErrorText!!, color = Color(0xFFE63946), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val success = onEndJourney(enteredPin)
                        if (success) {
                            showPinDialog = false
                        } else {
                            pinErrorText = "Incorrect PIN. Please re-enter."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06D6A0))
                ) {
                    Text("Confirm Arrival", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Back", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
fun StartJourneyCard(onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF162235)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E3A5F))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF06D6A0).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.DirectionsWalk,
                        contentDescription = null,
                        tint = Color(0xFF06D6A0),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Walk With Me • Safety Timer",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Solo commute or cab ride? Auto-alerts if overdue",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            }

            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Start",
                tint = Color(0xFF06D6A0),
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
fun ActiveJourneyCard(
    session: JourneySession,
    onExtend: () -> Unit,
    onArrivedClick: () -> Unit
) {
    val mins = session.secondsRemaining / 60
    val secs = session.secondsRemaining % 60
    val timeFormatted = String.format("%02d:%02d", mins, secs)
    val progress = if (session.totalSeconds > 0) {
        (session.secondsRemaining.toFloat() / session.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val isGrace = session.isGracePeriodActive

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isGrace) Color(0xFF331518) else Color(0xFF162A38)
        ),
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isGrace) Color(0xFFE63946) else Color(0xFF06D6A0)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isGrace) Icons.Default.Warning else Icons.Default.DirectionsWalk,
                        contentDescription = null,
                        tint = if (isGrace) Color(0xFFE63946) else Color(0xFF06D6A0),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isGrace) "CHECK-IN OVERDUE!" else "En Route: ${session.destination}",
                        fontWeight = FontWeight.Bold,
                        color = if (isGrace) Color(0xFFE63946) else Color(0xFF06D6A0),
                        fontSize = 13.sp
                    )
                }

                Text(
                    text = if (isGrace) "SOS in ${session.graceSecondsRemaining}s" else timeFormatted,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isGrace) Color(0xFFE63946) else Color(0xFF06D6A0),
                trackColor = Color(0xFF1E293B)
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExtend,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF38BDF8))
                ) {
                    Text("+10 Min", fontSize = 12.sp)
                }

                Button(
                    onClick = onArrivedClick,
                    modifier = Modifier.weight(1.4f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isGrace) Color(0xFFE63946) else Color(0xFF06D6A0)
                    )
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF0F172A))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "I'm Safe (PIN)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0F172A)
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(
    icon: ImageVector,
    label: String,
    value: String,
    accentColor: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column {
            Text(text = label, fontSize = 11.sp, color = Color(0xFF94A3B8))
            Text(text = value, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

@Composable
fun ActionCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    icon: ImageVector,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() },
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) Color(0xFFE63946) else Color(0xFF1E293B)
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isActive) Color(0xFFFF8B94) else Color(0xFF334155)
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isActive) Color.White else Color(0xFF06D6A0),
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.sp,
                    color = if (isActive) Color(0xFFFFD1D1) else Color(0xFF94A3B8)
                )
            )
        }
    }
}
