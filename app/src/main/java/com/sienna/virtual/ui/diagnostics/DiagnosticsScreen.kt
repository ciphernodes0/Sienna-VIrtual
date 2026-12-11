package com.sienna.virtual.ui.diagnostics

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sienna.virtual.R
import com.sienna.virtual.core.utils.RootUtils
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual

@Composable
fun DiagnosticsScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val capabilities by remember { mutableStateOf<RootUtils.RootCapabilities?>(null) }
    val showRecommendation by remember { mutableStateOf(false) }

    // Run capability check on first composition
    androidx.compose.runtime.LaunchedEffect(Unit) {
        capabilities = RootUtils.checkCapabilities(context)
    }

    val summary = capabilities?.let { RootUtils.getCapabilitiesSummary(it) } ?: "Checking..."
    val recommendation = capabilities?.let { RootUtils.getRecommendation(it) } ?: ""

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Diagnostics & Capabilities",
                fontSize = 24.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = androidx.compose.material.icons.filled.ArrowBack,
                    contentDescription = "Back"
                )
            }
        }

        // Run diagnostics button
        androidx.compose.material3.FilledButton(
            onClick = {
                capabilities = RootUtils.checkCapabilities(context)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Run Diagnostics", fontSize = 16.sp)
        }

        // Summary card
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Capabilities Summary",
                    fontSize = 18.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                )
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 8.dp))
                Text(
                    text = summary,
                    fontSize = 14.sp,
                    color = if (summary.startsWith("✅")) Color.Green else Color.Red
                )
            }
        }

        // Details card (if root available)
        capabilities?.hasRoot?.let { hasRoot ->
            if (hasRoot) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Root Details",
                            fontSize = 18.sp,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 8.dp))
                        Text(
                            text = capabilities.details,
                            fontSize = 12.sp,
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Recommendation dialog
        androidx.compose.material3.Button(
            onClick = { showRecommendation = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Show Recommendations", fontSize = 16.sp)
        }

        // Version info
        Text(
            text = "Sienna Virtual v1.0.0 | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            fontSize = 12.sp,
            color = Color.Gray,
            textAlign = TextAlign.Center
        )
    }

    // Recommendation Dialog
    if (showRecommendation) {
        AlertDialog(
            onDismissRequest = { showRecommendation = false },
            title = { Text("Recommendations", fontSize = 20.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold) },
            text = {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.padding(16.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = recommendation, fontSize = 14.sp)
                }
            },
            confirmButton = {
                Button(onClick = { showRecommendation = false }) {
                    Text("Got it")
                }
            }
        )
    }
}