package com.haven.safety.feature.map

import android.preference.PreferenceManager
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAlert
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import com.haven.safety.data.model.IncidentCategory
import com.haven.safety.data.model.IncidentReport
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SafetyMapScreen(
    userLatitude: Double = 12.9716,
    userLongitude: Double = 77.5946,
    incidents: List<IncidentReport>,
    onReportIncident: (String, String, IncidentCategory) -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<IncidentCategory?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportTitle by remember { mutableStateOf("") }
    var reportDesc by remember { mutableStateOf("") }
    var reportCategory by remember { mutableStateOf(IncidentCategory.POOR_LIGHTING) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    val filteredIncidents = remember(selectedCategory, incidents) {
        if (selectedCategory == null) incidents
        else incidents.filter { it.category == selectedCategory }
    }

    DisposableEffect(Unit) {
        onDispose {
            mapViewRef?.onDetach()
        }
    }

    Scaffold(
        containerColor = Color(0xFF0F172A),
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End) {
                SmallFloatingActionButton(
                    onClick = {
                        mapViewRef?.controller?.animateTo(GeoPoint(userLatitude, userLongitude))
                        mapViewRef?.controller?.setZoom(16.5)
                    },
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFF06D6A0)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Center on me")
                }
                Spacer(modifier = Modifier.height(12.dp))
                FloatingActionButton(
                    onClick = { showReportDialog = true },
                    containerColor = Color(0xFFE63946),
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.AddAlert, contentDescription = "Report Safety Issue")
                }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Live Interactive Map View (Top Section)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
            ) {
                AndroidView(
                    factory = { ctx ->
                        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
                        Configuration.getInstance().userAgentValue = ctx.packageName

                        MapView(ctx).apply {
                            setTileSource(TileSourceFactory.MAPNIK)
                            setMultiTouchControls(true)
                            controller.setZoom(15.5)
                            controller.setCenter(GeoPoint(userLatitude, userLongitude))

                            // Location overlay
                            val locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(ctx), this)
                            locationOverlay.enableMyLocation()
                            overlays.add(locationOverlay)

                            mapViewRef = this
                        }
                    },
                    update = { mapView ->
                        if (userLatitude != 0.0 && userLongitude != 0.0) {
                            val targetPoint = GeoPoint(userLatitude, userLongitude)
                            val center = mapView.mapCenter
                            if (center == null || targetPoint.distanceToAsDouble(center) > 10.0) {
                                mapView.controller.animateTo(targetPoint)
                            }
                        }

                        // Clear old incident markers (keep location overlay at index 0)
                        val locationOverlay = mapView.overlays.firstOrNull { it is MyLocationNewOverlay }
                        mapView.overlays.clear()
                        if (locationOverlay != null) {
                            mapView.overlays.add(locationOverlay)
                        }

                        // Add markers for filtered incidents
                        for (incident in filteredIncidents) {
                            val marker = Marker(mapView).apply {
                                position = GeoPoint(incident.latitude, incident.longitude)
                                title = incident.title
                                snippet = "${incident.category.displayName} • ${incident.verificationCount} verified"
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                            }
                            mapView.overlays.add(marker)
                        }
                        mapView.invalidate()
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Map Overlay Info Badge
                Box(
                    modifier = Modifier
                        .padding(12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC0F172A))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .align(Alignment.TopStart)
                ) {
                    Text(
                        text = "● Live Safe Map • OSM Real-time",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF06D6A0)
                    )
                }
            }

            // Bottom Section: Category Filter & Incident Cards
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${incidents.size})") }
                    )
                    FilterChip(
                        selected = selectedCategory == IncidentCategory.SAFE_HAVEN,
                        onClick = { selectedCategory = IncidentCategory.SAFE_HAVEN },
                        label = { Text("Safe Havens") }
                    )
                    FilterChip(
                        selected = selectedCategory == IncidentCategory.POOR_LIGHTING,
                        onClick = { selectedCategory = IncidentCategory.POOR_LIGHTING },
                        label = { Text("Poor Lighting") }
                    )
                    FilterChip(
                        selected = selectedCategory == IncidentCategory.DESERTED_AREA,
                        onClick = { selectedCategory = IncidentCategory.DESERTED_AREA },
                        label = { Text("Deserted Zones") }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredIncidents, key = { it.id }) { incident ->
                        IncidentCard(
                            incident = incident,
                            onFocusOnMap = {
                                mapViewRef?.controller?.animateTo(GeoPoint(incident.latitude, incident.longitude))
                                mapViewRef?.controller?.setZoom(17.0)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            containerColor = Color(0xFF1E293B),
            title = {
                Text("Report Safety Hazard", color = Color.White, fontWeight = FontWeight.Bold)
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = reportTitle,
                        onValueChange = { reportTitle = it },
                        label = { Text("Location / Hazard Name") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reportDesc,
                        onValueChange = { reportDesc = it },
                        label = { Text("Description / Details") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Category:", color = Color.White, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { reportCategory = IncidentCategory.POOR_LIGHTING },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (reportCategory == IncidentCategory.POOR_LIGHTING) Color(0xFFF4A261) else Color(0xFF334155)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Lighting", fontSize = 11.sp)
                        }
                        Button(
                            onClick = { reportCategory = IncidentCategory.SAFE_HAVEN },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (reportCategory == IncidentCategory.SAFE_HAVEN) Color(0xFF06D6A0) else Color(0xFF334155)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Safe Spot", fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (reportTitle.isNotBlank()) {
                            onReportIncident(reportTitle.trim(), reportDesc.trim(), reportCategory)
                            reportTitle = ""
                            reportDesc = ""
                            showReportDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE63946))
                ) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) {
                    Text("Cancel", color = Color(0xFF94A3B8))
                }
            }
        )
    }
}

@Composable
fun IncidentCard(
    incident: IncidentReport,
    onFocusOnMap: () -> Unit = {}
) {
    val (badgeColor, badgeIcon) = when (incident.category) {
        IncidentCategory.SAFE_HAVEN -> Pair(Color(0xFF06D6A0), Icons.Default.Shield)
        IncidentCategory.POOR_LIGHTING -> Pair(Color(0xFFF4A261), Icons.Default.Lightbulb)
        IncidentCategory.DESERTED_AREA -> Pair(Color(0xFFE76F51), Icons.Default.Visibility)
        else -> Pair(Color(0xFFE63946), Icons.Default.Warning)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = incident.category.displayName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor
                    )
                }

                TextButton(onClick = onFocusOnMap) {
                    Text("View on Map", fontSize = 11.sp, color = Color(0xFF38BDF8))
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = incident.title,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(3.dp))

            Text(
                text = incident.description,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
        }
    }
}
