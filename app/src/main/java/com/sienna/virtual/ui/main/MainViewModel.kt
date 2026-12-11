package com.sienna.virtual.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sienna.virtual.core.VirtualEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Main ViewModel for the app's primary navigation
 */
class MainViewModel : ViewModel() {

    enum class Tab(val route: String, val label: Int, val iconRes: Int) {
        Home("home", R.string.ic_apps, R.drawable.ic_apps),
        Clones("clones", R.string.ic_clones, R.drawable.ic_clones),
        Settings("settings", R.string.ic_settings, R.drawable.ic_settings);

    private val _selectedTab = MutableStateFlow(Tab.Home)
    val selectedTab = _selectedTab.asStateFlow()

    fun selectTab(tab: Tab) {
        _selectedTab.value = tab
    }

    // Engine state
    private val _engineInitialized = MutableStateFlow(false)
    val engineInitialized = _engineInitialized.asStateFlow()

    init {
        checkEngineStatus()
    }

    private fun checkEngineStatus() {
        viewModelScope.launch {
            val engine = VirtualEngine.getInstance()
            _engineInitialized.value = engine.isInitialized

            // Observe engine initialization
            while (!engine.isInitialized) {
                kotlinx.coroutines.delay(500)
            }
            _engineInitialized.value = true
        }
    }
}