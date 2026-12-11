package com.sienna.virtual.ui.clone

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sienna.virtual.R
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.core.vfs.VFileSystem
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual
import kotlinx.coroutines.flow.collectAsStateWithLifecycle

@Composable
fun ClonesScreen(
    modifier: Modifier = Modifier,
    onTabClick: (com.sienna.virtual.ui.main.MainViewModel.Tab) -> Unit
) {
    val engine = VirtualEngine.getInstance()
    val clones by engine.clonesFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val showCreateDialog = remember { mutableStateOf(false) }
    val selectedClone = remember { mutableStateOf<com.sienna.virtual.common.model.CloneConfig?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with create button
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            androidx.compose.material3.Text(
                text = stringResource(R.string.title_my_clones),
                fontSize = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            androidx.compose.material3.FloatingActionButton(
                onClick = { showCreateDialog.value = true }
            ) {
                Icon(
                    androidx.compose.material.icons.filled.Add,
                    contentDescription = "Create Clone"
                )
            }
        }

        if (clones.isEmpty()) {
            // Empty state
            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(16.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = androidx.compose.ui.graphics.Color.Transparent
                )
            ) {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        androidx.compose.material.icons.filled.ContentCopy,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = stringResource(R.string.empty_no_clones),
                        fontSize = 20.sp,
                        color = Color.Gray
                    )
                    Text(
                        text = stringResource(R.string.empty_no_clones_desc),
                        fontSize = 14.sp,
                        color = Color.Gray,
                        textAlign = androidx.compose.ui.text.TextAlign.Center
                    )
                    androidx.compose.material3.FilledButton(
                        onClick = { showCreateDialog.value = true }
                    ) {
                        Text("Create Your First Clone")
                    }
                }
            }
        } else {
            // Clone list
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(clones) { clone ->
                    CloneCard(
                        clone = clone,
                        onClick = { selectedClone.value = clone },
                        onLaunch = { engine.launchClone(clone.id) },
                        onDelete = {
                            engine.deleteClone(clone.id)
                            // Refresh list
                        }
                    )
                }
            }
        }
    }

    // Create Clone Dialog
    if (showCreateDialog.value) {
        CreateCloneDialog(
            onDismiss = { showCreateDialog.value = false },
            engine = engine
        )
    }

    // Clone Options Menu
    selectedClone.value?.let { clone ->
        CloneOptionsMenu(
            clone = clone,
            onDismiss = { selectedClone.value = null },
            onLaunch = {
                engine.launchClone(clone.id)
                selectedClone.value = null
            },
            onSettings = {
                // Navigate to settings
                selectedClone.value = null
            },
            onDelete = {
                engine.deleteClone(clone.id)
                selectedClone.value = null
            }
        )
    }
}

@Composable
fun CloneCard(
    clone: com.sienna.virtual.common.model.CloneConfig,
    onClick: () -> Unit,
    onLaunch: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = getBadgeColor(clone.iconBadge)
    val storageStats = VFileSystem.getStorageStats(clone.packageName, clone.userId)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .clickable { onClick() },
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 4.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = androidx.compose.ui.graphics.Color.White
        )
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Icon with Badge
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.size(56.dp)
            ) {
                // Placeholder for app icon
                androidx.compose.foundation.Canvas(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(androidx.compose.ui.graphics.CornerRadius(12.dp))
                        .background(Color.LightGray)
                ) {
                    drawRect(Color.LightGray)
                }

                // Icon Badge (Material3)
                if (clone.iconBadge != com.sienna.virtual.common.model.IconBadge.NONE) {
                    val badgeText = when (clone.iconBadge) {
                        com.sienna.virtual.common.model.IconBadge.NUMBER_1 -> "1"
                        com.sienna.virtual.common.model.IconBadge.NUMBER_2 -> "2"
                        com.sienna.virtual.common.model.IconBadge.NUMBER_3 -> "3"
                        com.sienna.virtual.common.model.IconBadge.NUMBER_4 -> "4"
                        com.sienna.virtual.common.model.IconBadge.NUMBER_5 -> "5"
                        com.sienna.virtual.common.model.IconBadge.LETTER_A -> "A"
                        com.sienna.virtual.common.model.IconBadge.LETTER_B -> "B"
                        com.sienna.virtual.common.model.IconBadge.LETTER_C -> "C"
                        else -> ""
                    }
                    val badgeColor = when (clone.iconBadge) {
                        com.sienna.virtual.common.model.IconBadge.NUMBER_1 -> Color(0xFFE53935)
                        com.sienna.virtual.common.model.IconBadge.NUMBER_2 -> Color(0xFF1E88E5)
                        com.sienna.virtual.common.model.IconBadge.NUMBER_3 -> Color(0xFF43A047)
                        com.sienna.virtual.common.model.IconBadge.NUMBER_4 -> Color(0xFFFB8C00)
                        com.sienna.virtual.common.model.IconBadge.NUMBER_5 -> Color(0xFF8E24AA)
                        com.sienna.virtual.common.model.IconBadge.LETTER_A -> Color(0xFF00ACC1)
                        com.sienna.virtual.common.model.IconBadge.LETTER_B -> Color(0xFFD81B60)
                        com.sienna.virtual.common.model.IconBadge.LETTER_C -> Color(0xFF3949AB)
                        else -> Color.Gray
                    }
                    androidx.compose.material3.Badge(
                        badgeContent = {
                            if (badgeText.isNotEmpty()) {
                                androidx.compose.material3.Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                        .background(badgeColor, androidx.compose.ui.graphics.CornerRadius(8.dp))
                                        .minWidth(16.dp)
                                        .height(16.dp)
                                        .wrapContentSize(Alignment.Center)
                                )
                            }
                        },
                        alignment = Alignment.TopEnd,
                        // Badge auto-sizes; Box size 56.dp constrains the icon area
                    ) {}
                }
            }

            // Clone Info
            androidx.compose.foundation.layout.Column(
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
                Text(
                    text = "Data: ${storageStats.formatDataSize()} • Files: ${storageStats.fileCount}",
                    fontSize = 11.sp,
                    color = Color.Gray
                )
            }

            // Launch Button
            androidx.compose.material3.IconButton(
                onClick = onLaunch,
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    androidx.compose.material.icons.filled.PlayArrow,
                    contentDescription = "Launch",
                    tint = Color(0xFFC65D3A)
                )
            }

            // More Options
            androidx.compose.material3.IconButton(
                onClick = { /* Show options menu */ },
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    androidx.compose.material.icons.filled.MoreVert,
                    contentDescription = "More options",
                    tint = Color.Gray
                )
            }
        }
    }
}

@Composable
fun BadgeContent(badge: com.sienna.virtual.common.model.IconBadge) {
    val (text, color) = when (badge) {
        com.sienna.virtual.common.model.IconBadge.NUMBER_1 -> "1" to Color(0xFFE53935)
        com.sienna.virtual.common.model.IconBadge.NUMBER_2 -> "2" to Color(0xFF1E88E5)
        com.sienna.virtual.common.model.IconBadge.NUMBER_3 -> "3" to Color(0xFF43A047)
        com.sienna.virtual.common.model.IconBadge.NUMBER_4 -> "4" to Color(0xFFFB8C00)
        com.sienna.virtual.common.model.IconBadge.NUMBER_5 -> "5" to Color(0xFF8E24AA)
        com.sienna.virtual.common.model.IconBadge.LETTER_A -> "A" to Color(0xFF00ACC1)
        com.sienna.virtual.common.model.IconBadge.LETTER_B -> "B" to Color(0xFFD81B60)
        com.sienna.virtual.common.model.IconBadge.LETTER_C -> "C" to Color(0xFF3949AB)
        else -> "" to Color.Gray
    }

    if (text.isNotEmpty()) {
        androidx.compose.material3.Text(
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
}

@Composable
fun CreateCloneDialog(
    onDismiss: () -> Unit,
    engine: com.sienna.virtual.core.VirtualEngine
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pickApkLauncher = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
        .rememberLauncherForActivityResult()
    var displayName by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<String?>(null) }
    var selectedBadge by remember { mutableStateOf(com.sienna.virtual.common.model.IconBadge.NUMBER_1) }
    var spoofSignature by remember { mutableStateOf(true) }
    var randomizeDeviceId by remember { mutableStateOf(true) }
    var fakeGpsEnabled by remember { mutableStateOf(false) }
    var latitude by remember { mutableStateOf("") }
    var longitude by remember { mutableStateOf("") }
    var selectedApkUri by remember { mutableStateOf<Uri?>(null) }
    var apkPath by remember { mutableStateOf<String?>(null) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.title_create_clone), fontSize = 20.sp) },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // App Selection (package name or APK file)
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = selectedApp ?: "",
                        onValueChange = { selectedApp = it },
                        label = { Text(stringResource(R.string.label_app_package)) },
                        placeholder = { Text(stringResource(R.string.hint_app_package)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Text
                        )
                    )
                    androidx.compose.material3.OutlinedButton(
                        onClick = { pickApkLauncher.launch(arrayOf("application/vnd.android.package-archive")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.foundation.layout.Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.filled.FileUpload,
                                contentDescription = null
                            )
                            androidx.compose.material3.Text(text = "Pick APK File", modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    selectedApkUri?.let { uri ->
                        androidx.compose.material3.Text(
                            text = "Selected: ${uri.lastPathSegment}",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                }

                // Display Name
                androidx.compose.material3.OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text(stringResource(R.string.label_display_name)) },
                    placeholder = { Text(stringResource(R.string.hint_display_name)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                // Badge Selection
                Text("Icon Badge", fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)
                androidx.compose.foundation.layout.Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    com.sienna.virtual.common.model.IconBadge.values().filter { it != com.sienna.virtual.common.model.IconBadge.NONE }.forEach { badge ->
                        androidx.compose.material3.ChoiceChip(
                            selected = selectedBadge == badge,
                            onClick = { selectedBadge = badge },
                            label = { BadgeContent(badge) }
                        )
                    }
                }

                // Advanced Options
                androidx.compose.material3.Text(
                    text = stringResource(R.string.label_advanced_options),
                    fontSize = 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                )

                androidx.compose.material3.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = spoofSignature,
                        onCheckedChange = { spoofSignature = it }
                    )
                    Text(stringResource(R.string.option_spoof_signature))
                }

                androidx.compose.material3.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = randomizeDeviceId,
                        onCheckedChange = { randomizeDeviceId = it }
                    )
                    Text(stringResource(R.string.option_randomize_device_id))
                }

                androidx.compose.material3.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = fakeGpsEnabled,
                        onCheckedChange = { fakeGpsEnabled = it }
                    )
                    Text(stringResource(R.string.option_fake_gps))
                }

                if (fakeGpsEnabled) {
                    androidx.compose.foundation.layout.Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = latitude,
                            onValueChange = { latitude = it },
                            label = { Text(stringResource(R.string.hint_latitude)) },
                            keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = longitude,
                            onValueChange = { longitude = it },
                            label = { Text(stringResource(R.string.hint_longitude)) },
                            keyboardOptions = androidx.compose.ui.text.input.KeyboardOptions(
                                keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = {
                    // Create clone
                    onDismiss()
                }
            ) {
                Text(stringResource(R.string.btn_cancel))
            }
            androidx.compose.material3.FilledButton(
                onClick = {
                    val pkg = selectedApp?.trim()
                    if (pkg.isNullOrBlank() || displayName.isBlank()) {
                        onDismiss()
                    } else {
                        val gpsLocation = if (fakeGpsEnabled) {
                            val lat = latitude.toDoubleOrNull() ?: 0.0
                            val lon = longitude.toDoubleOrNull() ?: 0.0
                            com.sienna.virtual.common.model.GpsLocation(latitude = lat, longitude = lon)
                        } else {
                            null
                        }
                        val config = engine.createClone(
                            packageName = pkg,
                            displayName = displayName,
                            iconBadge = selectedBadge,
                            spoofSignature = spoofSignature,
                            randomizeDeviceId = randomizeDeviceId,
                            fakeGpsEnabled = fakeGpsEnabled,
                            fakeGpsLocation = gpsLocation,
                            networkIsolation = false
                        )
                        Log.d("ClonesScreen", "Created clone: ${config.displayName} (userId=${config.userId})")

                        // If APK was selected, install it
                        selectedApkUri?.let { uri ->
                            context.contentResolver.openInputStream(uri)?.use { input ->
                                val tempFile = java.io.File(context.cacheDir, "temp_apk_${System.currentTimeMillis()}.apk")
                                java.io.FileOutputStream(tempFile).use { output ->
                                    input.copyTo(output)
                                }
                                engine.installApk(config.id, tempFile.absolutePath)
                                tempFile.delete()
                            }
                        }

                        onDismiss()
                    }
                }
            ) {
                Text(stringResource(R.string.btn_create))
            }
        }
    )
}

@Composable
fun CloneOptionsMenu(
    clone: com.sienna.virtual.common.model.CloneConfig,
    onDismiss: () -> Unit,
    onLaunch: () -> Unit,
    onSettings: () -> Unit,
    onDelete: () -> Unit
) {
    androidx.compose.material3.DropdownMenu(
        expanded = true,
        onDismissRequest = onDismiss
    ) {
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Launch") },
            leadingIcon = { Icon(androidx.compose.material.icons.filled.PlayArrow, contentDescription = null) },
            onClick = { onLaunch() }
        )
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Settings") },
            leadingIcon = { Icon(androidx.compose.material.icons.filled.Settings, contentDescription = null) },
            onClick = { onSettings() }
        )
        androidx.compose.material3.DropdownMenuItem(
            text = { Text("Delete", color = Color.Red) },
            leadingIcon = { Icon(androidx.compose.material.icons.filled.Delete, contentDescription = null, tint = Color.Red) },
            onClick = {
                // Show confirmation dialog
                onDelete()
            }
        )
    }
}

private fun getBadgeColor(badge: com.sienna.virtual.common.model.IconBadge): Color {
    return when (badge) {
        com.sienna.virtual.common.model.IconBadge.NUMBER_1 -> Color(0xFFE53935)
        com.sienna.virtual.common.model.IconBadge.NUMBER_2 -> Color(0xFF1E88E5)
        com.sienna.virtual.common.model.IconBadge.NUMBER_3 -> Color(0xFF43A047)
        com.sienna.virtual.common.model.IconBadge.NUMBER_4 -> Color(0xFFFB8C00)
        com.sienna.virtual.common.model.IconBadge.NUMBER_5 -> Color(0xFF8E24AA)
        com.sienna.virtual.common.model.IconBadge.LETTER_A -> Color(0xFF00ACC1)
        com.sienna.virtual.common.model.IconBadge.LETTER_B -> Color(0xFFD81B60)
        com.sienna.virtual.common.model.IconBadge.LETTER_C -> Color(0xFF3949AB)
        else -> Color.Gray
    }
}