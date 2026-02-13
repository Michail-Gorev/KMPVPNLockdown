package ru.gorevmichael.mvp.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import ru.gorevmichael.mvp.MainActivity
import java.util.concurrent.atomic.AtomicBoolean

@RequiresApi(Build.VERSION_CODES.Q)
class AutonomousVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "ru.gorevmichael.mvp.CONNECT"
        const val ACTION_BLOCK = "ru.gorevmichael.mvp.BLOCK"
        const val ACTION_DISCONNECT = "ru.gorevmichael.mvp.DISCONNECT"

        private const val VPN_MTU = 1500
        private const val VPN_SESSION_NAME = "AutoVPN"
        private const val NOTIFICATION_ID = 1
        private const val CHANNEL_ID = "vpn_channel"

        const val EXTRA_SERVER_ADDRESS = "server_address"
        const val EXTRA_SERVER_PORT = "server_port"
        const val EXTRA_BLOCK_ALL = "block_all"
        const val EXTRA_DNS_SERVERS = "dns_servers"
        const val EXTRA_AUTO_START = "auto_start"
        const val EXTRA_ALWAYS_ON_START = "always_on_start"

        data class VpnConfig(
            val serverAddress: String = "8.8.8.8",
            val serverPort: Int = 53,
            val dnsServers: List<String> = listOf("8.8.8.8", "8.8.4.4"),
            val allowedApps: List<String>? = emptyList(),
            val blockAll: Boolean = false
        )
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var currentConfig: VpnConfig = VpnConfig(blockAll = true)
    private var vpnThread: Thread? = null
    private val isEstablishing = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForeground(NOTIFICATION_ID, createNotification("Инициализация..."))
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CONNECT -> {
                val config = extractVpnConfigFromIntent(intent)
                establishVpn(config ?: VpnConfig(blockAll = false))
            }
            ACTION_BLOCK -> {
                val config = extractVpnConfigFromIntent(intent)
                establishVpn(config ?: VpnConfig(blockAll = true))
            }
            ACTION_DISCONNECT -> stopVpn()
            else -> {
                // Запуск через Always-On VPN системы
                if (intent?.getBooleanExtra(EXTRA_ALWAYS_ON_START, false) == true) {
                    println("AutonomousVpnService: Started by Always-On VPN system")
                    establishVpn(VpnConfig(blockAll = false))
                }
                // Автозапуск при загрузке
                else if (intent?.getBooleanExtra(EXTRA_AUTO_START, false) == true) {
                    println("AutonomousVpnService: Auto-start after boot")
                    establishVpn(VpnConfig(blockAll = true))
                }
            }
        }
        return START_STICKY
    }

    private fun extractVpnConfigFromIntent(intent: Intent): VpnConfig? {
        return try {
            if (!intent.hasExtra(EXTRA_SERVER_ADDRESS)) {
                return null
            }

            val serverAddress = intent.getStringExtra(EXTRA_SERVER_ADDRESS) ?: "8.8.8.8"
            val serverPort = intent.getIntExtra(EXTRA_SERVER_PORT, 53)
            val blockAll = intent.getBooleanExtra(EXTRA_BLOCK_ALL, false)

            val dnsServers = if (intent.hasExtra(EXTRA_DNS_SERVERS)) {
                intent.getStringArrayListExtra(EXTRA_DNS_SERVERS) ?: arrayListOf("8.8.8.8", "8.8.4.4")
            } else {
                listOf("8.8.8.8", "8.8.4.4")
            }

            VpnConfig(
                serverAddress = serverAddress,
                serverPort = serverPort,
                dnsServers = dnsServers,
                blockAll = blockAll
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun establishVpn(config: VpnConfig) {
        if (isEstablishing.compareAndSet(false, true)) {
            try {
                currentConfig = config
                updateNotification(if (config.blockAll) "Режим блокировки" else "Режим разрешения")

                val builder = Builder()
                    .setSession(VPN_SESSION_NAME)
                    .setConfigureIntent(getConfigureIntent())
                    .setMtu(VPN_MTU)
                    .addAddress("10.0.0.2", 32)

                // Always-On требует маршрутизации всего трафика
                builder.addRoute("0.0.0.0", 0)

                if (!config.blockAll) {
                    config.dnsServers.forEach { dns ->
                        builder.addDnsServer(dns)
                    }
                }

                println("AutonomousVpnService: Establishing VPN for Always-On system...")

                val tunFd = builder.establish()

                if (tunFd != null) {
                    vpnInterface = tunFd
                    println("AutonomousVpnService: VPN established successfully")

                    vpnThread = Thread {
                        maintainVpnConnection(config)
                    }
                    vpnThread?.start()
                }
            } catch (e: Exception) {
                println("AutonomousVpnService: Failed to establish VPN - ${e.message}")
                e.printStackTrace()
            } finally {
                isEstablishing.set(false)
            }
        }
    }

    private fun maintainVpnConnection(config: VpnConfig) {
        try {
            // Поддерживаем VPN соединение активным
            while (vpnInterface != null && !Thread.currentThread().isInterrupted) {
                Thread.sleep(1000)

                // Проверяем состояние системного Always-On
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    try {
                        val vpnService = getSystemService(VpnService::class.java)
                        if (!vpnService.isAlwaysOn) {
                            println("AutonomousVpnService: Always-On disabled, stopping VPN")
                            break
                        }
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
            }
        } catch (e: Exception) {
            println("AutonomousVpnService: VPN maintenance error - ${e.message}")
        }
    }

    private fun stopVpn() {
        try {
            vpnThread?.interrupt()
            vpnThread = null
            vpnInterface?.close()
            vpnInterface = null
            println("AutonomousVpnService: VPN stopped")
        } catch (e: Exception) {
            println("AutonomousVpnService: Error stopping VPN - ${e.message}")
            e.printStackTrace()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun getConfigureIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
        return PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotification(statusText: String): Notification {
        createNotificationChannel()

        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Автономный VPN")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun updateNotification(statusText: String) {
        try {
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Автономный VPN")
                .setContentText(statusText)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentIntent(
                    PendingIntent.getActivity(
                        this, 0, Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                .setOngoing(true)
                .build()

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createNotificationChannel() {
        try {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "VPN Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "VPN is active"
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onDestroy() {
        stopVpn()
        super.onDestroy()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }
}