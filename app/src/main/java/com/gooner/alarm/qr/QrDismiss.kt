package com.gooner.alarm.qr

import com.gooner.alarm.data.QrMode

object QrDismiss {
    private const val PREFIX = "ALARM-DISMISS:"

    fun payloadFor(token: String): String = "$PREFIX$token"

    /**
     * ANY accepts every decoded QR payload. GENERATED accepts only this alarm's own code.
     * OFF is handled by the caller as a normal (non-QR) dismiss.
     */
    fun accepts(mode: QrMode, token: String, scannedPayload: String): Boolean {
        val payload = scannedPayload.trim()
        if (payload.isEmpty()) return false
        return when (mode) {
            QrMode.ANY -> true
            QrMode.GENERATED -> payload == payloadFor(token) || payload == token
            QrMode.OFF -> true
        }
    }
}
