package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.domain.DeviceCredentialStatus

class FakeDeviceCredentialStatus(var secure: Boolean = false) : DeviceCredentialStatus {
    override fun isDeviceSecure(): Boolean = secure
}
