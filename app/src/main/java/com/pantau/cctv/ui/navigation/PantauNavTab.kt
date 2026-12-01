package com.pantau.cctv.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Primary 5-tab navigation destinations for PantauID.
 */
enum class PantauNavTab(
    val label: String,
    val icon: ImageVector,
    val subtitle: String
) {
    HOME(
        label = "Beranda",
        icon = Icons.Rounded.Home,
        subtitle = "Ringkasan wilayah, kamera sekitar, dan akses cepat rute."
    ),
    MONITOR(
        label = "Pantau",
        icon = Icons.Rounded.GridView,
        subtitle = "Pantauan grid responsif berhemat daya dengan thumbnail statis."
    ),
    LIST(
        label = "Daftar",
        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
        subtitle = "Direktori lengkap titik CCTV berdasarkan wilayah dan status."
    ),
    SNAPSHOTS(
        label = "Jepretan",
        icon = Icons.Rounded.PhotoCamera,
        subtitle = "Galeri tangkapan frame ber-watermark di Pictures/PantauID."
    ),
    MORE(
        label = "Lainnya",
        icon = Icons.Rounded.Tune,
        subtitle = "Pengaturan interval harvester, tema, sumber JSON, dan info sistem."
    )
}
