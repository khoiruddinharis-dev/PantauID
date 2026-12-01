package com.pantau.cctv.engine.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi

internal object PlayerErrorMapper {
    @OptIn(UnstableApi::class)
    fun map(error: PlaybackException): PlayerErrorState {
        val detail = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Server menolak koneksi (${error.errorCodeName}). Periksa status kamera."
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Koneksi ke server CCTV terputus atau timeout."
            else -> error.localizedMessage ?: error.errorCodeName
        }
        return PlayerErrorState(
            title = "Gagal memuat siaran langsung",
            detail = detail
        )
    }
}
