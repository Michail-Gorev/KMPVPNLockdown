package ru.gorevmichael.mvp.vpn.models

data class VpnStatus(
    val isConnected: Boolean,
    val isBlockingMode: Boolean,
    val isAlwaysOn: Boolean,
    val isLockdownEnabled: Boolean
)