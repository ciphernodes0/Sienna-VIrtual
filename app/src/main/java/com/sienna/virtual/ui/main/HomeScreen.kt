package com.sienna.virtual.ui.main

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ChoiceChip
import androidx.compose.material3.FilledButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sienna.virtual.R
import com.sienna.virtual.common.model.AppInfo
import com.sienna.virtual.common.model.CloneConfig
import com.sienna.virtual.common.model.GpsLocation
import com.sienna.virtual.common.model.IconBadge
import com.sienna.virtual.core.VirtualEngine
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectAsStateWithLifecycle

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    onTabClick: (MainViewModel.Tab) -> Unit
) {
    val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<MainViewModel>()
    val engineInitialized by viewModel.engineInitialized.collectAsStateWithLifecycle()

    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingPackageName by remember { mutableStateOf<String?>(null) }
    var pendingAppName by remember { mutableStateOf<String?>(null) }

    if (!engineInitialized) {
        LoadingScreen()
        return
    }

    val onAppClick = { appInfo: AppInfo ->
        pendingPackageName = appInfo.packageName
        pendingAppName = appInfo.appName
        showCreateDialog = true
    }

    AppListScreen(
        modifier = modifier,
        onTabClick = onTabClick,
        tabs = viewModel.tabs,
        onAppClick = onAppClick
    )

    if (showCreateDialog && pendingPackageName != null) {
        CreateCloneDialog(
            onDismiss = {
                showCreateDialog = false
                pendingPackageName = null
                pendingAppName = null
            },
            packageName = pendingPackageName!!,
            appName = pendingAppName!!
        )
    }
}

@Composable
fun LoadingScreen(modifier: Modifier = Modifier.fillMaxSize()) {
    androidx.compose.material3.CircularProgressIndicator(
        modifier = modifier
            .fillMaxSize()
            .wrapContentSize(Alignment.Center)
    )
}

@Composable
fun AppListScreen(
    modifier: Modifier = Modifier,
    onTabClick: (MainViewModel.Tab) -> Unit,
    tabs: List<MainViewModel.Tab> = listOf(MainViewModel.Tab.Home, MainViewModel.Tab.Clones, MainViewModel.Tab.Settings),
    onAppClick: (AppInfo) -> Unit = {}
) {
    val searchText = remember { mutableStateOf("") }
    val filterType = remember { mutableStateOf(FilterType.All) }
    val showSystemApps = remember { mutableStateOf(false) }
    val apps by rememberApps(showSystemApps, searchText, filterType).collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Search bar
        SearchBar(
            searchText = searchText,
            onFilterClick = { filterType.value = it }
        )

        // Filter chips
        FilterChips(selectedFilter = filterType.value, onFilterChange = { filterType.value = it })

        // Show system apps toggle
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.End
        ) {
            androidx.compose.material3.Row(
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Text("Show system apps", fontSize = 14.sp)
                androidx.compose.material3.Switch(
                    checked = showSystemApps.value,
                    onCheckedChange = { showSystemApps.value = it }
                )
            }
        }

        // App list
        androidx.compose.material3.Text(
            text = stringResource(R.string.title_installed_apps),
            fontSize = 20.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
        )

        AppList(
            apps = apps,
            onAppClick = onAppClick
        )
    }
}

@Composable
fun AppList(
    apps: List<AppInfo>,
    onAppClick: (AppInfo) -> Unit = {}
) {
    if (apps.isEmpty()) {
        androidx.compose.material3.Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(16.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(
                containerColor = Color.Transparent
            )
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.filled.Apps,
                    contentDescription = null,
                    tint = Color.Gray,
                    modifier = Modifier.size(64.dp)
                )
                androidx.compose.material3.Text(
                    text = "No apps found",
                    fontSize = 18.sp,
                    color = Color.Gray
                )
                androidx.compose.material3.Text(
                    text = "Try adjusting search or filter",
                    fontSize = 14.sp,
                    color = Color.Gray,
                    textAlign = androidx.compose.ui.text.TextAlign.Center
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(apps) { app ->
            AppCard(app = app, onClick = { onAppClick(app) })
        }
    }
}

@Composable
fun AppCard(
    app: AppInfo,
    onClick: () -> Unit = {}
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clickable { onClick() },
        elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Icon
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(androidx.compose.ui.graphics.CornerRadius(12.dp))
            ) {
                if (app.icon != null) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.graphics.painter.Painter.fromImageBitmap(app.icon.asImageBitmap()),
                        contentDescription = app.appName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier.fillMaxSize(),
                        onDraw = { drawRect(Color.LightGray) }
                    )
                }
            }

            // App Info
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = app.appName,
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.TextOverflow.Ellipsis
                )
                Text(
                    text = "${app.packageName} • v${app.versionName} (${app.versionCode})",
                    fontSize = 12.sp,
                    color = Color.Gray
                )
                if (app.isSystemApp) {
                    androidx.compose.material3.Text(
                        text = "System app",
                        fontSize = 11.sp,
                        color = Color(0xFF8E24AA),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                    )
                }
            }

            // Clone Action
            androidx.compose.material3.IconButton(
                onClick = onClick,
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    androidx.compose.material.icons.filled.ContentCopy,
                    contentDescription = "Clone",
                    tint = Color(0xFFC65D3A)
                )
            }
        }
    }
}

@Composable
fun SearchBar(
    searchText: androidx.compose.runtime.MutableState<String>,
    onFilterClick: (FilterType) -> Unit
) {
    androidx.compose.material3.TextField(
        value = searchText.value,
        onValueChange = { searchText.value = it },
        label = { androidx.compose.material3.Text(stringResource(R.string.search_hint)) },
        leadingIcon = { androidx.compose.material3.Icon(
            androidx.compose.material.icons.filled.Search,
            contentDescription = null
        ) },
        trailingIcon = {
            androidx.compose.material3.IconButton(onClick = { onFilterClick(FilterType.All) }) {
                androidx.compose.material3.Icon(
                    androidx.compose.material.icons.filled.FilterList,
                    contentDescription = "Filter"
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}

@Composable
fun FilterChips(
    selectedFilter: FilterType,
    onFilterChange: (FilterType) -> Unit
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
    ) {
        FilterType.values().forEach { filter ->
            androidx.compose.material3.FilterChip(
                selected = selectedFilter == filter,
                onClick = { onFilterChange(filter) },
                label = { androidx.compose.material3.Text(filter.label) }
            )
        }
    }
}

enum class FilterType(val label: String) {
    All("All"),
    Cloned("Cloned"),
    NotCloned("Not Cloned")
}

private fun rememberApps(
    showSystemApps: androidx.compose.runtime.MutableState<Boolean>,
    searchText: androidx.compose.runtime.MutableState<String>,
    filterType: androidx.compose.runtime.MutableState<FilterType>
): MutableStateFlow<List<AppInfo>> {
    val appsFlow = remember { MutableStateFlow<List<AppInfo>>(emptyList()) }

    val scope = remember { CoroutineScope(Dispatchers.IO) }

    androidx.compose.runtime.DisposableEffect(
        showSystemApps.value,
        searchText.value,
        filterType.value
    ) {
        scope.launch {
            val engine = com.sienna.virtual.core.VirtualEngine.getInstance()
            val context = engine.hostContext
            val pm = context.packageManager

            val flags = PackageManager.GET_META_DATA or PackageManager.GET_SHARED_LIBRARY_FILES
            val installedApps = pm.getInstalledApplications(flags)

            val filteredApps = installedApps
                .filter { app ->
                    val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    val isUpdatedSystem = (app.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                    val show = showSystemApps.value || !isSystem || isUpdatedSystem
                    show
                }
                .map { app ->
                    val pkgInfo = try {
                        pm.getPackageInfo(app.packageName, 0)
                    } catch (e: Exception) {
                        null
                    }
                    val label = pm.getApplicationLabel(app)
                    val icon = try {
                        pm.getApplicationIcon(app)
                    } catch (e: Exception) {
                        null
                    }

                    AppInfo.fromPackageInfo(
                        pkgInfo = pkgInfo ?: PackageInfo(),
                        appInfo = app,
                        label = label.toString(),
                        icon = icon
                    )
                }
                .filter { app ->
                    // Search filter
                    if (searchText.value.isNotBlank()) {
                        val query = searchText.value.lowercase()
                        app.appName.lowercase().contains(query) ||
                        app.packageName.lowercase().contains(query)
                    } else true
                }
                .filter { app ->
                    // Type filter
                    when (filterType.value) {
                        FilterType.All -> true
                        FilterType.Cloned -> engine.isVirtualized(app.packageName)
                        FilterType.NotCloned -> !engine.isVirtualized(app.packageName)
                    }
                }
                .sortedBy { it.appName.lowercase() }

            appsFlow.value = filteredApps
        }

        onDispose {
            scope.cancel()
        }
    }

    return appsFlow
}

@Composable
fun CreateCloneDialog(
    onDismiss: () -> Unit,
    packageName: String,
    appName: String
) {
    val engine = VirtualEngine.getInstance()
    var displayName by remember { mutableStateOf(appName) }
    var selectedBadge by remember { mutableStateOf(IconBadge.NUMBER_1) }
    var spoofSignature by remember { mutableStateOf(true) }
    var randomizeDeviceId by remember { mutableStateOf(true) }
    var fakeGpsEnabled by remember { mutableStateOf(false) }
    var fakeGpsLocation by remember { mutableStateOf<com.sienna.virtual.common.model.GpsLocation?>(null) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Clone", fontSize = 20.sp) },
        text = {
            androidx.compose.foundation.layout.Column(
                modifier = Modifier.padding(16.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // App Info
                androidx.compose.material3.Text(
                    text = "Create clone for: $appName",
                    fontSize = 16.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium
                )
                androidx.compose.material3.Text(
                    text = "Package: $packageName",
                    fontSize = 12.sp,
                    color = Color.Gray
                )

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
                    IconBadge.values().filter { it != IconBadge.NONE }.forEach { badge ->
                        androidx.compose.material3.ChoiceChip(
                            selected = selectedBadge == badge,
                            onClick = { selectedBadge = badge },
                            label = {
                                val (text, color) = when (badge) {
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
                        )
                    }
                }

                // Advanced Options
                androidx.compose.material3.Text(
                    text = "Advanced Options",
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
                    Text("Spoof Signature")
                }

                androidx.compose.material3.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = randomizeDeviceId,
                        onCheckedChange = { randomizeDeviceId = it }
                    )
                    Text("Randomize Device ID")
                }

                androidx.compose.material3.Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    androidx.compose.material3.Checkbox(
                        checked = fakeGpsEnabled,
                        onCheckedChange = { fakeGpsEnabled = it }
                    )
                    Text("Fake GPS")
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(
                onClick = onDismiss
            ) {
                Text("Cancel")
            }
            androidx.compose.material3.FilledButton(
                onClick = {
                    val config = engine.createClone(
                        packageName = packageName,
                        displayName = displayName,
                        iconBadge = selectedBadge,
                        spoofSignature = spoofSignature,
                        randomizeDeviceId = randomizeDeviceId,
                        fakeGpsEnabled = fakeGpsEnabled,
                        fakeGpsLocation = fakeGpsLocation,
                        networkIsolation = false
                    )
                    Log.d("HomeScreen", "Created clone: ${config.displayName} (userId=${config.userId})")
                    onDismiss()
                }
            ) {
                Text("Create Clone")
            }
        }
    )
}