package com.sienna.virtual.ui.settings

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sienna.virtual.R
import com.sienna.virtual.ui.diagnostics.DiagnosticsScreen
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    onTabClick: (com.sienna.virtual.ui.main.MainViewModel.Tab) -> Unit
) {
    val showSystemApps by remember { mutableStateOf(false) }
    val debugMode by remember { mutableStateOf(false) }
    val autoStartEngine by remember { mutableStateOf(true) }
    val themeMode by remember { mutableStateOf(ThemeMode.System) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(
            listOf(
                SettingsSection.General,
                SettingsSection.Storage,
                SettingsSection.Diagnostics,
                SettingsSection.About
            )
        ) { section ->
            SettingsSectionCard(section = section) {
                when (section) {
                    SettingsSection.General -> {
                        GeneralSettings(
                            showSystemApps = showSystemApps,
                            onShowSystemAppsChange = { /* update */ },
                            debugMode = debugMode,
                            onDebugModeChange = { /* update */ },
                            autoStartEngine = autoStartEngine,
                            onAutoStartEngineChange = { /* update */ },
                            themeMode = themeMode,
                            onThemeModeChange = { /* update */ }
                        )
                    }
                    SettingsSection.Storage -> {
                        StorageSettings()
                    }
                    SettingsSection.Diagnostics -> {
                        DiagnosticsScreen(onBackClick = { /* handled by parent */ })
                    }
                    SettingsSection.About -> {
                        AboutSettings()
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSectionCard(
    section: SettingsSection,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = section.title,
                fontSize = 18.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = Color(0xFFC65D3A)
            )
            androidx.compose.foundation.layout.Divider(color = Color.LightGray)
            content()
        }
    }
}

enum class SettingsSection(val title: String) {
    General("General"),
    Storage("Storage"),
    Diagnostics("Diagnostics"),
    About("About")
}

@Composable
fun GeneralSettings(
    showSystemApps: Boolean,
    onShowSystemAppsChange: (Boolean) -> Unit,
    debugMode: Boolean,
    onDebugModeChange: (Boolean) -> Unit,
    autoStartEngine: Boolean,
    onAutoStartEngineChange: (Boolean) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingRow(
            title = stringResource(R.string.label_show_system_apps),
            subtitle = "Show system applications in app list",
            trailing = {
                Switch(
                    checked = showSystemApps,
                    onCheckedChange = onShowSystemAppsChange
                )
            }
        )

        SettingRow(
            title = stringResource(R.string.label_auto_start_engine),
            subtitle = "Start virtual engine on app launch",
            trailing = {
                Switch(
                    checked = autoStartEngine,
                    onCheckedChange = onAutoStartEngineChange
                )
            }
        )

        SettingRow(
            title = stringResource(R.string.label_debug_mode),
            subtitle = "Enable debug logging and verbose output",
            trailing = {
                Switch(
                    checked = debugMode,
                    onCheckedChange = onDebugModeChange
                )
            }
        )

        SettingRow(
            title = stringResource(R.string.label_theme),
            subtitle = "Choose app theme",
            trailing = {
                androidx.compose.material3.DropdownMenuButton(
                    onClick = {}
                ) {
                    androidx.compose.material3.DropdownMenu(
                        expanded = false,
                        onDismissRequest = {}
                    ) {
                        ThemeMode.values().forEach { mode ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text(mode.label) },
                                onClick = { onThemeModeChange(mode) }
                            )
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
    content: @Composable (() -> Unit)? = null
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, fontSize = 16.sp)
            subtitle?.let {
                Text(text = it, fontSize = 12.sp, color = Color.Gray)
            }
        }
        trailing()
        content?.invoke()
    }
}

@Composable
fun StorageSettings() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingRow(
            title = stringResource(R.string.storage_virtual_path),
            subtitle = "/data/data/com.sienna.virtual/virtual/data",
            trailing = {
                androidx.compose.material3.TextButton(onClick = { /* open file manager */ }) {
                    Text(stringResource(R.string.btn_open_storage))
                }
            }
        )

        SettingRow(
            title = stringResource(R.string.storage_external_path),
            subtitle = "/sdcard/Android/data/com.sienna.virtual/virtual/sdcard",
            trailing = {
                androidx.compose.material3.TextButton(onClick = { /* open file manager */ }) {
                    Text(stringResource(R.string.btn_open_storage))
                }
            }
        )

        SettingRow(
            title = "Clear All Virtual Data",
            subtitle = "WARNING: This will delete all clone data",
            trailing = {
                androidx.compose.material3.TextButton(
                    onClick = { /* confirm and clear */ },
                    colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                        contentColor = Color.Red
                    )
                ) {
                    Text("Clear", color = Color.Red)
                }
            }
        )
    }
}

@Composable
fun AboutSettings() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingRow(
            title = stringResource(R.string.label_version),
            subtitle = "1.0.0"
        )

        SettingRow(
            title = stringResource(R.string.label_build),
            subtitle = "Debug"
        )

        SettingRow(
            title = stringResource(R.string.label_github),
            subtitle = "github.com/sienna-virtual/sienna-virtual",
            trailing = {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.filled.OpenInNew,
                    contentDescription = "Open GitHub"
                )
            }
        )

        SettingRow(
            title = stringResource(R.string.label_license),
            subtitle = "Apache License 2.0"
        )
    }
}

enum class ThemeMode(val label: String) {
    System("System Default"),
    Light("Light"),
    Dark("Dark")
}