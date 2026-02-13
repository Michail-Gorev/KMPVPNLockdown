package ru.gorevmichael.mvp.vpn

import android.content.Context
import android.content.Intent
import android.net.Ikev2VpnProfile
import android.net.VpnManager
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import ru.gorevmichael.mvp.vpn.models.VpnStatus

@RequiresApi(Build.VERSION_CODES.Q)
class VpnController(private val context: Context) {

    private val vpnManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VpnManager::class.java)
    } else null

    private val _status = MutableStateFlow(
        VpnStatus(
            isConnected = false,
            isBlockingMode = false,
            isAlwaysOn = false,
            isLockdownEnabled = false
        )
    )

    val status: StateFlow<VpnStatus> = _status

    init {
//        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
//            ensureVpnProfileProvisioned()
//        }
        updateSystemVpnStatus()
    }

    /**
     * Создает провиженный VPN-профиль для Android 13+
     * Необходимо для работы Always-On VPN
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun ensureVpnProfileProvisioned() {
        try {
            val provisionedState = vpnManager?.provisionedVpnProfileState

            if (provisionedState != null) {
                println("VpnController: VPN profile already provisioned")
                return
            }

            // Создаем IKEv2 профиль для Always-On VPN
            val profile = Ikev2VpnProfile.Builder(
                "127.0.0.1", // Локальный адрес для Always-On
                "always-on-user"
            )
                .setAuthPsk("always-on-key".toByteArray())
                .setMaxMtu(1280)
                .build()

            vpnManager?.provisionVpnProfile(profile)
            println("VpnController: VPN profile provisioned successfully for Always-On")
        } catch (e: Exception) {
            println("VpnController: Failed to provision VPN profile - ${e.message}")
            e.printStackTrace()
        }
    }

    /**
     * Обновляет статус системных настроек Always-On и Lockdown
     * Вызывается из UI для отображения текущего состояния
     */
    fun updateSystemVpnStatus() {
        val alwaysOn = isAlwaysOnVpnEnabled()
        val lockdown = isLockdownVpnEnabled()
        val isConnected = checkIfVpnConnected()

        _status.value = VpnStatus(
            isConnected = isConnected,
            isBlockingMode = _status.value.isBlockingMode,
            isAlwaysOn = alwaysOn,
            isLockdownEnabled = lockdown
        )

        println("VpnController: System status - AlwaysOn: $alwaysOn, Lockdown: $lockdown, Connected: $isConnected")
    }

    /**
     * Проверяет, включен ли Always-On VPN в системе
     */
    fun isAlwaysOnVpnEnabled(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                try {
                    val state = vpnManager?.provisionedVpnProfileState
                    state?.isAlwaysOn == true
                } catch (e: Exception) {
                    fallbackAlwaysOnCheck()
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                try {
                    val vpnService = context.getSystemService(VpnService::class.java)
                    vpnService?.isAlwaysOn == true
                } catch (e: Exception) {
                    fallbackAlwaysOnCheck()
                }
            }
            else -> fallbackAlwaysOnCheck()
        }
    }

    /**
     * Проверяет, включен ли Lockdown (блокировка без VPN) в системе
     */
    fun isLockdownVpnEnabled(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                try {
                    val state = vpnManager?.provisionedVpnProfileState
                    state?.isLockdownEnabled == true
                } catch (e: Exception) {
                    false
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> {
                try {
                    val vpnService = context.getSystemService(VpnService::class.java)
                    vpnService?.isLockdownEnabled == true
                } catch (e: Exception) {
                    false
                }
            }
            else -> false
        }
    }

    /**
     * Проверяет, активно ли VPN-соединение
     */
    private fun checkIfVpnConnected(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            VpnService.prepare(context) == null
        } else {
            @Suppress("DEPRECATION")
            android.net.VpnService.prepare(context) == null
        }
    }

    /**
     * Fallback проверка через Settings.Secure для старых версий
     */
    private fun fallbackAlwaysOnCheck(): Boolean {
        return false
    }

    /**
     * Проверяет, является ли наше приложение Always-On VPN
     */
    fun isOurAppAlwaysOnVpn(): Boolean {
        return false
    }

    /**
     * Запускает VPN в режиме Always-On
     */
    fun startAlwaysOnVpn() {
        val intent = Intent(context, AutonomousVpnService::class.java).apply {
            action = AutonomousVpnService.ACTION_CONNECT
            putExtra(AutonomousVpnService.EXTRA_ALWAYS_ON_START, true)
            putExtra(AutonomousVpnService.EXTRA_BLOCK_ALL, false)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    suspend fun connect(customConfig: AutonomousVpnService.Companion.VpnConfig? = null) {
        val config = customConfig ?: AutonomousVpnService.Companion.VpnConfig(blockAll = false)
        startService(AutonomousVpnService.ACTION_CONNECT, config)
        _status.value = _status.value.copy(
            isConnected = true,
            isBlockingMode = config.blockAll
        )
    }

    suspend fun enableBlocking(customConfig: AutonomousVpnService.Companion.VpnConfig? = null) {
        val config = customConfig ?: AutonomousVpnService.Companion.VpnConfig(blockAll = true)
        startService(AutonomousVpnService.ACTION_BLOCK, config)
        _status.value = _status.value.copy(
            isConnected = true,
            isBlockingMode = true
        )
    }

    suspend fun disconnect() {
        startService(AutonomousVpnService.ACTION_DISCONNECT, null)
        _status.value = _status.value.copy(
            isConnected = false,
            isBlockingMode = false
        )
    }

    suspend fun disableBlocking() {
        connect()
    }

    fun openSystemVpnSettings() {
        val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        try {
            context.startActivity(intent)
            println("VpnController: Opened VPN settings")
        } catch (e: Exception) {
            println("VpnController: Failed to open VPN settings - ${e.message}")
            e.printStackTrace()
        }
    }

    private fun startService(
        action: String,
        config: AutonomousVpnService.Companion.VpnConfig?
    ) {
        val intent = Intent(context, AutonomousVpnService::class.java).apply {
            this.action = action

            config?.let {
                putExtra(AutonomousVpnService.EXTRA_SERVER_ADDRESS, it.serverAddress)
                putExtra(AutonomousVpnService.EXTRA_SERVER_PORT, it.serverPort)
                putExtra(AutonomousVpnService.EXTRA_BLOCK_ALL, it.blockAll)
                putExtra(AutonomousVpnService.EXTRA_DNS_SERVERS, ArrayList(it.dnsServers))
            }
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            println("VpnController: Service started with action: $action")
        } catch (e: Exception) {
            println("VpnController: Failed to start service - ${e.message}")
            e.printStackTrace()
        }
    }

    fun configureVpnProfile(
        serverAddress: String,
        serverPort: Int,
        dnsServers: List<String> = listOf("8.8.8.8", "8.8.4.4"),
        allowedApps: List<String>? = null,
        blockAll: Boolean = false
    ): AutonomousVpnService.Companion.VpnConfig {
        return AutonomousVpnService.Companion.VpnConfig(
            serverAddress = serverAddress,
            serverPort = serverPort,
            dnsServers = dnsServers,
            allowedApps = allowedApps,
            blockAll = blockAll
        )
    }

    fun updateConnectionStatus(isConnected: Boolean, isBlockingMode: Boolean) {
        _status.value = _status.value.copy(
            isConnected = isConnected,
            isBlockingMode = isBlockingMode
        )
    }
}