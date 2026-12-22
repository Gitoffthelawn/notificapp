package dev.gaferneira.notificapp.domain

fun interface DeviceCredentialStatus {
    fun isDeviceSecure(): Boolean
}
