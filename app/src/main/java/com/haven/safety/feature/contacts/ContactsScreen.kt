package com.haven.safety.feature.contacts

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haven.safety.data.model.EmergencyContact
import com.haven.safety.data.model.SosSettings
import java.util.UUID

@Composable
fun ContactsScreen(
    contacts: List<EmergencyContact>,
    sosSettings: SosSettings,
    onAddContact: (EmergencyContact) -> Unit,
    onUpdateContact: (EmergencyContact) -> Unit,
    onDeleteContact: (String) -> Unit,
    onSetPrimaryContact: (String) -> Unit,
    onToggleContactSms: (String) -> Unit,
    onUpdateSosSettings: (SosSettings) -> Unit,
    onSendTestSms: () -> Unit
) {
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var contactToEdit by remember { mutableStateOf<EmergencyContact?>(null) }
    var contactToDelete by remember { mutableStateOf<EmergencyContact?>(null) }
    var showSettingsCard by remember { mutableStateOf(false) }

    var nameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    var relationInput by remember { mutableStateOf("Family") }
    var isPrimaryInput by remember { mutableStateOf(false) }
    var sendSmsInput by remember { mutableStateOf(true) }

    // Robust Native Android Contact & Phone Picker Launcher
    val contactPhonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data ?: return@rememberLauncherForActivityResult
            try {
                var foundName = ""
                var foundPhone = ""

                // 1. First attempt: Query as Phone record (URI from CommonDataKinds.Phone)
                val phoneProjection = arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                )
                try {
                    context.contentResolver.query(contactUri, phoneProjection, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                            val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            if (nameCol >= 0) foundName = cursor.getString(nameCol) ?: ""
                            if (numCol >= 0) foundPhone = cursor.getString(numCol) ?: ""
                        }
                    }
                } catch (e: Exception) {
                    // Fallthrough to contact ID resolution if URI is not a direct phone record
                }

                // 2. Second attempt: If phone wasn't found directly, resolve Contact ID then query Phone table
                if (foundPhone.isBlank()) {
                    val idProjection = arrayOf(
                        ContactsContract.Contacts._ID,
                        ContactsContract.Contacts.DISPLAY_NAME
                    )
                    var contactId = ""
                    context.contentResolver.query(contactUri, idProjection, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val idIdx = c.getColumnIndex(ContactsContract.Contacts._ID)
                            val nameIdx = c.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
                            if (idIdx >= 0) contactId = c.getString(idIdx) ?: ""
                            if (nameIdx >= 0 && foundName.isBlank()) foundName = c.getString(nameIdx) ?: ""
                        }
                    }

                    if (contactId.isNotBlank()) {
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                            arrayOf(contactId),
                            null
                        )?.use { pc ->
                            if (pc.moveToFirst()) {
                                val numIdx = pc.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                                if (numIdx >= 0) foundPhone = pc.getString(numIdx) ?: ""
                            }
                        }
                    }
                }

                if (foundName.isNotBlank() || foundPhone.isNotBlank()) {
                    nameInput = foundName
                    phoneInput = foundPhone.replace(" ", "").replace("-", "")
                    relationInput = "Family"
                    isPrimaryInput = contacts.isEmpty()
                    sendSmsInput = true
                    showAddDialog = true
                } else {
                    Toast.makeText(context, "No phone number found for this contact.", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Failed to import contact: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val openContactPicker: () -> Unit = {
        try {
            val phonePickIntent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            contactPhonePickerLauncher.launch(phonePickIntent)
        } catch (e: Exception) {
            try {
                val genericIntent = Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI)
                contactPhonePickerLauncher.launch(genericIntent)
            } catch (ex: Exception) {
                Toast.makeText(context, "Cannot open contacts: ${ex.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        containerColor = Color(0xFF0F172A),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    nameInput = ""
                    phoneInput = ""
                    relationInput = "Family"
                    isPrimaryInput = contacts.isEmpty()
                    sendSmsInput = true
                    showAddDialog = true
                },
                containerColor = Color(0xFFE63946),
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Contact")
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Emergency Circle",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    )
                    Text(
                        text = "${contacts.size} trusted contacts alerted via SMS & GPS",
                        style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFF94A3B8))
                    )
                }

                IconButton(
                    onClick = { showSettingsCard = !showSettingsCard },
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (showSettingsCard) Color(0xFF334155) else Color(0xFF1E293B))
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "SOS Delay & Settings",
                        tint = if (showSettingsCard) Color(0xFF06D6A0) else Color(0xFF94A3B8)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Expandable SOS Delay & Safeguard Settings Card
            AnimatedVisibility(visible = showSettingsCard) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "SOS Delay & Safeguards",
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 15.sp
                                )
                            }
                            Text(
                                text = "${sosSettings.delaySeconds}s delay",
                                color = Color(0xFFF59E0B),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = "Grace window to cancel accidental taps or shake triggers before emergency SMS is broadcast:",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        // Delay Options Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "0s (Instant)", 3 to "3s", 5 to "5s", 10 to "10s").forEach { (secs, label) ->
                                val isSelected = sosSettings.delaySeconds == secs
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        onUpdateSosSettings(sosSettings.copy(delaySeconds = secs))
                                    },
                                    label = { Text(label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFF59E0B),
                                        selectedLabelColor = Color(0xFF0F172A),
                                        containerColor = Color(0xFF0F172A),
                                        labelColor = Color(0xFFCBD5E1)
                                    )
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Countdown Beep Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Audible Warning Beeps",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Emits beeps during the countdown window",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = sosSettings.playCountdownSound,
                                onCheckedChange = { checked ->
                                    onUpdateSosSettings(sosSettings.copy(playCountdownSound = checked))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF06D6A0)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Shake Trigger Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Shake Device to Trigger SOS",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Rapidly shake phone 3x in emergency to trigger alarm",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = sosSettings.enableShakeTrigger,
                                onCheckedChange = { checked ->
                                    onUpdateSosSettings(sosSettings.copy(enableShakeTrigger = checked))
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF06D6A0)
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Custom SMS Note Field
                        OutlinedTextField(
                            value = sosSettings.customMessageNote,
                            onValueChange = { newNote ->
                                onUpdateSosSettings(sosSettings.copy(customMessageNote = newNote))
                            },
                            label = { Text("Personal Emergency Note (Optional)") },
                            placeholder = { Text("e.g., Apt 4B, call building security") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF06D6A0),
                                unfocusedBorderColor = Color(0xFF334155),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedLabelColor = Color(0xFF06D6A0),
                                unfocusedLabelColor = Color(0xFF94A3B8)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                    }
                }
            }

            // Quick Actions & Import Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Import from Phone Contacts
                Button(
                    onClick = openContactPicker,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContactPhone, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFF38BDF8))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Import Contact", fontSize = 12.sp, color = Color.White)
                }

                // Test Offline SMS Dispatch
                Button(
                    onClick = onSendTestSms,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2A9D8F)),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test SMS", fontSize = 12.sp, color = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Contact Cards List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(contacts, key = { it.id }) { contact ->
                    ContactCard(
                        contact = contact,
                        onSetPrimary = { onSetPrimaryContact(contact.id) },
                        onToggleSms = { onToggleContactSms(contact.id) },
                        onEdit = {
                            contactToEdit = contact
                            nameInput = contact.name
                            phoneInput = contact.phoneNumber
                            relationInput = contact.relationship
                            isPrimaryInput = contact.isPrimary
                            sendSmsInput = contact.sendSms
                        },
                        onDelete = { contactToDelete = contact }
                    )
                }
            }
        }
    }

    // Add Contact Dialog
    if (showAddDialog) {
        ContactFormDialog(
            title = "Add Trusted Contact",
            confirmButtonLabel = "Add Contact",
            nameInput = nameInput,
            onNameChange = { nameInput = it },
            phoneInput = phoneInput,
            onPhoneChange = { phoneInput = it },
            relationInput = relationInput,
            onRelationChange = { relationInput = it },
            isPrimaryInput = isPrimaryInput,
            onPrimaryChange = { isPrimaryInput = it },
            sendSmsInput = sendSmsInput,
            onSendSmsChange = { sendSmsInput = it },
            onPickPhonebook = openContactPicker,
            onConfirm = {
                if (nameInput.isNotBlank() && phoneInput.isNotBlank()) {
                    onAddContact(
                        EmergencyContact(
                            id = UUID.randomUUID().toString(),
                            name = nameInput.trim(),
                            phoneNumber = phoneInput.trim(),
                            relationship = relationInput.trim(),
                            isPrimary = isPrimaryInput,
                            sendSms = sendSmsInput
                        )
                    )
                    showAddDialog = false
                }
            },
            onDismiss = { showAddDialog = false }
        )
    }

    // Edit Contact Dialog
    contactToEdit?.let { existing ->
        ContactFormDialog(
            title = "Edit Trusted Contact",
            confirmButtonLabel = "Save Changes",
            nameInput = nameInput,
            onNameChange = { nameInput = it },
            phoneInput = phoneInput,
            onPhoneChange = { phoneInput = it },
            relationInput = relationInput,
            onRelationChange = { relationInput = it },
            isPrimaryInput = isPrimaryInput,
            onPrimaryChange = { isPrimaryInput = it },
            sendSmsInput = sendSmsInput,
            onSendSmsChange = { sendSmsInput = it },
            onPickPhonebook = openContactPicker,
            onConfirm = {
                if (nameInput.isNotBlank() && phoneInput.isNotBlank()) {
                    onUpdateContact(
                        existing.copy(
                            name = nameInput.trim(),
                            phoneNumber = phoneInput.trim(),
                            relationship = relationInput.trim(),
                            isPrimary = isPrimaryInput,
                            sendSms = sendSmsInput
                        )
                    )
                    contactToEdit = null
                }
            },
            onDismiss = { contactToEdit = null }
        )
    }

    // Delete Contact Confirmation Dialog
    contactToDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = { contactToDelete = null },
            containerColor = Color(0xFF1E293B),
            title = {
                Text("Remove Contact", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Are you sure you want to remove ${contact.name} from your Emergency Circle? They will no longer receive emergency alerts.",
                    color = Color(0xFFCBD5E1)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteContact(contact.id)
                        contactToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946))
                ) {
                    Text("Remove", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { contactToDelete = null }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
private fun ContactCard(
    contact: EmergencyContact,
    onSetPrimary: () -> Unit,
    onToggleSms: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() },
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(14.dp),
        border = if (contact.isPrimary) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)) else null
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Avatar & Info
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (contact.isPrimary) Color(0xFFF59E0B) else Color(0xFF334155)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = contact.name.take(1).uppercase(),
                        fontWeight = FontWeight.Bold,
                        color = if (contact.isPrimary) Color(0xFF0F172A) else Color(0xFF06D6A0),
                        fontSize = 18.sp
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = contact.name,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 15.sp
                        )
                        if (contact.isPrimary) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0x33F59E0B))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("PRIMARY", color = Color(0xFFF59E0B), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${contact.phoneNumber} • ${contact.relationship}",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onToggleSms() }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (contact.sendSms) Color(0xFF06D6A0) else Color(0xFF64748B))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (contact.sendSms) "SMS Active" else "SMS Muted",
                            fontSize = 11.sp,
                            color = if (contact.sendSms) Color(0xFF06D6A0) else Color(0xFF64748B)
                        )
                    }
                }
            }

            // Quick Actions
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Star / Primary Toggle
                IconButton(onClick = onSetPrimary, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = if (contact.isPrimary) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Set Primary",
                        tint = if (contact.isPrimary) Color(0xFFF59E0B) else Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Edit Button
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit Contact",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Delete Button
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove Contact",
                        tint = Color(0xFFE63946),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactFormDialog(
    title: String,
    confirmButtonLabel: String,
    nameInput: String,
    onNameChange: (String) -> Unit,
    phoneInput: String,
    onPhoneChange: (String) -> Unit,
    relationInput: String,
    onRelationChange: (String) -> Unit,
    isPrimaryInput: Boolean,
    onPrimaryChange: (Boolean) -> Unit,
    sendSmsInput: Boolean,
    onSendSmsChange: (Boolean) -> Unit,
    onPickPhonebook: () -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val relationshipPresets = listOf("Mother", "Father", "Sister", "Brother", "Partner", "Friend", "Guardian", "Roommate")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E293B),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                IconButton(onClick = onPickPhonebook) {
                    Icon(Icons.Default.ContactPhone, contentDescription = "Pick Contact", tint = Color(0xFF38BDF8))
                }
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = onNameChange,
                    label = { Text("Full Name") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFE63946),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFFE63946),
                        unfocusedLabelColor = Color(0xFF94A3B8)
                    ),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = onPhoneChange,
                    label = { Text("Phone Number (with country code)") },
                    placeholder = { Text("+919876543210") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFFE63946),
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFFE63946),
                        unfocusedLabelColor = Color(0xFF94A3B8)
                    ),
                    singleLine = true
                )
                Spacer(modifier = Modifier.height(12.dp))

                Text("Relationship:", fontSize = 12.sp, color = Color(0xFF94A3B8))
                Spacer(modifier = Modifier.height(6.dp))

                // Presets wrap
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        relationshipPresets.take(4).forEach { preset ->
                            val isSelected = relationInput.equals(preset, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color(0xFFE63946) else Color(0xFF0F172A))
                                    .clickable { onRelationChange(preset) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(preset, fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        relationshipPresets.drop(4).forEach { preset ->
                            val isSelected = relationInput.equals(preset, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color(0xFFE63946) else Color(0xFF0F172A))
                                    .clickable { onRelationChange(preset) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(preset, fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Primary Emergency Contact", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = isPrimaryInput,
                        onCheckedChange = onPrimaryChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFF59E0B)
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Send Emergency SMS", color = Color.White, fontSize = 13.sp)
                    Switch(
                        checked = sendSmsInput,
                        onCheckedChange = onSendSmsChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF06D6A0)
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946)),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(confirmButtonLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color(0xFF94A3B8))
            }
        }
    )
}
