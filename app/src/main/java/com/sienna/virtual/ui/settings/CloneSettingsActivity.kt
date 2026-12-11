package com.sienna.virtual.ui.settings

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Chip
import androidx.compose.material3.ChipGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.ImageIcon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui graphics.painter.Painter
import androidx.compose.ui.graphics.painter.Painter.fromImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sienna.virtual.R
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.IconBadge
import com.sienna.virtual.common.model.NetworkType
import com.sienna.virtual.common.model.ResourceLimits
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.service.VStorageManager

/**
 * Activity for editing clone settings
 */
class CloneSettingsActivity : ComponentActivity() {

    private var currentCloneId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SiennaVirtual {
                Surface(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color.White
                ) {
                    CloneSettingsScreen(
                        onCloneSelected = { cloneId ->
                            currentCloneId = cloneId
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun CloneSettingsScreen(
    onCloneSelected: (String?) -> Unit
) {
    val engine = VirtualEngine.getInstance()
    val clones by engine.clonesFlow.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )

    var selectedClone by remember { mutableStateOf<String?>(null) }
    var spoofSignature by remember { mutableStateOf(true) }
    var randomizeDeviceId by remember { mutableStateOf(true) }
    var fakeGpsEnabled by remember { mutableStateOf(false) }
    var deviceId by remember { mutableStateOf("") }
    var gpsEnabled by remember { mutableStateOf("") }
    var resourceLimits by remember { mutableStateOf(ResourceLimits()) }
    var customEnvVars by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (clones.isEmpty()) {
            Text(
                text = "No clones created yet",
                fontSize = 18.sp,
                color = androidx.compose.ui.graphics.Color.Gray,
                textAlign = androidx.compose.ui.text.TextAlign.Center
            )
            return@Column
        }

        // Clone selector
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(clones) { clone ->
                CloneSelectorCard(
                    clone = clone,
                    onSelect = { selectedClone = clone.id; Log.d("CloneSettings", "Selected: ${clone.displayName}") }
                )
            }
        }

        // Only show settings UI when a clone is selected
        if (selectedClone != null) {
            val clone = clones.first { it.id == selectedClone }

            spoofSignature = clone?.spoofSignature ?: true
            randomizeDeviceId = clone?.randomizeDeviceId ?: true
            fakeGpsEnabled = clone?.fakeGpsEnabled ?: false

            Card(
                modifier = Modifier.fillMaxWidth(),
                elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Spoof Signature
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Spoof App Signature",
                            fontSize = 16.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                        Switch(
                            checked = spoofSignature,
                            onCheckedChange = { spoofSignature = it }
                        )
                    }

                    // Randomize Device ID
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Randomize Device ID",
                            fontSize = 16.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                        Switch(
                            checked = randomizeDeviceId,
                            onCheckedChange = { randomizeDeviceId = it }
                        )
                    }

                    // Fake GPS
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Enable Fake GPS",
                            fontSize = 16.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                        )
                        Switch(
                            checked = fakeGpsEnabled,
                            onCheckedChange = { fakeGpsEnabled = it }
                        )
                    }

                    if (fakeGpsEnabled) {
                        // Fake GPS Location
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Location:",
                                fontSize = 14.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                            )
                            Text(
                                text = gpsEnabled ?: "Not set",
                                fontSize = 14.sp,
                                color = Color(0xFFC65D3A)
                            )
                        }
                    }

                    // Apply button
                    androidx.compose.material3.FilledButton(
                        onClick = {
                            // Update the clone config
                            if (selectedClone != null) {
                                val cloneConfig = engine.getClone(selectedClone)!!
                                val updatedConfig = cloneConfig.copy(
                                    spoofSignature = spoofSignature,
                                    randomizeDeviceId = randomizeDeviceId,
                                    fakeGpsEnabled = fakeGpsEnabled
                                )
                                engine.updateClone(selectedClone) { updatedConfig ->
                                    Log.d("CloneSettings", "Updated clone: ${updatedConfig.displayName}")
                                }
                                selectedClone = null
                            }
                        }
                    ) {
                        Text("Apply Changes")
                    }
                }
            }
        }
    }
}

@Composable
fun CloneSelectorCard(
    clone: CloneConfig,
    onSelect: () -> Unit
) {
    val badgeColor = when (clone.iconBadge) {
        IconBadge.NUMBER_1 -> Color(0xFFE53935)
        IconBadge.NUMBER_2 -> Color(0xFF1E88E5)
        IconBadge.NUMBER_3 -> Color(0xFF43A047)
        IconBadge.NUMBER_4 -> Color(0xFFFB8C00)
        IconBadge.NUMBER_5 -> Color(0xFF8E24AA)
        IconBadge.LETTER_A -> Color(0xFF00ACC1)
        IconBadge.LETTER_B -> Color(0xFFD81B60)
        IconBadge.LETTER_C -> Color(0xFF3949AB)
        else -> Color.Gray
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color.White
        )
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon Badge
            Box(
                modifier = Modifier.size(48.dp)
            ) {
                androidx.compose.foundation.Canvas(
                    modifier = Modifier.size(48.dp).clip(androidx.compose.ui.graphics.CornerRadius(12.dp)).background(Color.LightGray)
                ) {
                    drawRect(Color.LightGray)
                }

                if (clone.iconBadge != IconBadge.NONE) {
                    Badge(
                        badgeContent = {
                            val (text, color) = when (clone.iconBadge) {
                                IconBadge.NUMBER_1 -> "1" to Color(0xFFE53935)
                                IconBadge.NUMBER_2 -> "2" to Color(0xFF1E88E5)
                                IconBadge.NUMBER_3 -> "3" to Color(0xFF43A047)
                                IconBadge.NUMBER_4 -> "4" to Color(0xFFFB8C00)
                                IconBadge.NUMBER_5 -> "5" to Color(0xFF8E24AA)
                                IconBadge.LETTER_A -> "A" to Color(0xFF00ACC1)
                                IconBadge.LETTER_B -> "B" to Color(0xFFD81B60)
                                IconBadge.LETTER_C -> "C" to Color(0xFF3949AB)
                                else -> "" to Color.Gray
                            }
                            if (text.isNotEmpty()) {
                                Text(
                                    text = text,
                                    fontSize = 10.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .background(color, androidx.compose.ui.graphics.CornerRadius(8.dp))
                                        .minWidth(16.dp)
                                        .height(16.dp)
                                        .wrapContentSize(Alignment.Center)
                                )
                            }
                        },
                        alignment = Alignment.TopEnd
                    ) {}
                }
            }

            // Clone Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = clone.displayName,
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.TextOverflow.Ellipsis
                )
                Text(
                    text = "${clone.packageName} • User ${clone.userId}",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }

            // Select indicator
            androidx.compose.material3.Icon(
                imageVector = androidx.compose.material.icons.filled.Check,
                contentDescription = "Selected clone",
                tint = if (selectedClone == clone.id) Color(0xFFC65D3A) else Color.Gray
            )
        }
    }
}