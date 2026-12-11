package com.sienna.virtual.ui.clone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual

/**
 * Activity for creating a new clone
 * Uses Compose UI from ClonesScreen
 */
class CreateCloneActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SiennaVirtual {
                Surface(
                    modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    color = androidx.compose.ui.graphics.Color.White
                ) {
                    // Would show create clone UI
                    // For now, redirect to main app
                }
            }
        }
    }
}