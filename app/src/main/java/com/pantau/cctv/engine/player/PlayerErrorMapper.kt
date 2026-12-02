package com.pantau.cctv.engine.player

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import java.security.cert.CertPathValidatorException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException

internal object PlayerErrorMapper {
    @OptIn(UnstableApi::class)
    fun map(error: PlaybackException): PlayerErrorState {
        val tlsCause = hasTlsCause(error)
        val detail = when {
            tlsCause ->
                "Sertifikat keamanan (TLS/SSL) portal CCTV tidak valid atau kedaluwarsa."
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "Server menolak koneksi (${error.errorCodeName}). Periksa status kamera."
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Koneksi ke server CCTV terputus atau timeout."
            else -> error.localizedMessage ?: error.errorCodeName
        }
        return PlayerErrorState(
            title = "Gagal memuat siaran langsung",
            detail = detail
        )
    }

    private fun hasTlsCause(throwable: Throwable?): Boolean {
        var cursor: Throwable? = throwable
        while (cursor != null) {
            if (cursor is SSLHandshakeException || cursor is CertPathValidatorException || cursor is SSLException) {
                return true
            }
            cursor = cursor.cause
        }
        return false
    }
}
