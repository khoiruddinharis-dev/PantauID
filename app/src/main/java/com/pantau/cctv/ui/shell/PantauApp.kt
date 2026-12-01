package com.pantau.cctv.ui.shell

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pantau.cctv.domain.grid.AdaptiveGridColumnCalculator
import com.pantau.cctv.ui.navigation.AdaptiveScaffold
import com.pantau.cctv.ui.navigation.PantauNavTab

/**
 * Root shell composable connecting [AdaptiveShellViewModel] to [AdaptiveScaffold].
 */
@Composable
fun PantauApp(
    windowSizeClass: WindowSizeClass,
    viewModel: AdaptiveShellViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AdaptiveScaffold(
        widthSizeClass = windowSizeClass.widthSizeClass,
        selectedTab = uiState.selectedTab,
        onSelectTab = { tab -> viewModel.onEvent(AdaptiveShellEvent.SelectTab(tab)) },
        modifier = modifier
    ) { contentPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
        ) {
            val availableWidthDp = maxWidth.value.toInt().coerceAtLeast(0)
            val widthTier = AdaptiveGridColumnCalculator.resolveWidthTier(availableWidthDp)
            val columns = AdaptiveGridColumnCalculator.calculateColumns(
                widthDp = availableWidthDp,
                densityMode = uiState.densityMode
            )

            Column(modifier = Modifier.fillMaxSize()) {
                PantauTopBar(
                    onShortcutClick = { action ->
                        viewModel.onEvent(AdaptiveShellEvent.OpenShortcut(action))
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                when (uiState.selectedTab) {
                    PantauNavTab.MONITOR -> {
                        PantauMonitorSection(
                            state = uiState,
                            columns = columns,
                            widthTier = widthTier,
                            availableWidthDp = availableWidthDp,
                            onSelectDensity = { mode ->
                                viewModel.onEvent(AdaptiveShellEvent.SelectDensityMode(mode))
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    else -> {
                        TabFoundationSection(
                            tab = uiState.selectedTab,
                            widthTierLabel = widthTier.displayLabel,
                            columns = columns,
                            availableWidthDp = availableWidthDp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    val activeShortcut = uiState.activeShortcut
    if (activeShortcut != null) {
        AlertDialog(
            onDismissRequest = { viewModel.onEvent(AdaptiveShellEvent.DismissShortcut) },
            title = { Text(text = activeShortcut.title) },
            text = { Text(text = activeShortcut.description) },
            confirmButton = {
                TextButton(onClick = { viewModel.onEvent(AdaptiveShellEvent.DismissShortcut) }) {
                    Text(text = "Tutup")
                }
            }
        )
    }
}

@Composable
private fun TabFoundationSection(
    tab: PantauNavTab,
    widthTierLabel: String,
    columns: Int,
    availableWidthDp: Int,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp)
            .testTag("tab_foundation_${tab.name.lowercase()}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = tab.label,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "Fondasi Layar ${tab.label}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = tab.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Konfigurasi layar aktif: $widthTierLabel (${availableWidthDp}dp) · $columns kolom.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
