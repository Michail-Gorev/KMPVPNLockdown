package ru.gorevmichael.mvp

import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import ru.gorevmichael.mvp.ui.screens.VpnScreen
import ru.gorevmichael.mvp.vpn.VpnController

class MainActivity : ComponentActivity() {

    private lateinit var vpnController: VpnController
    private val VPN_PERMISSION_REQUEST = 100

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        vpnController = VpnController(this)

        // Проверяем разрешение VPN при старте
        checkVpnPermission()

        // Обновляем статус системных настроек
        vpnController.updateSystemVpnStatus()

        setContent {
            VpnScreen(
                controller = vpnController,
                onRequestVpnPermission = { requestVpnPermission() },
                onCustomVpnConfig = { config ->
                    val customConfig = vpnController.configureVpnProfile(
                        serverAddress = config.serverAddress,
                        serverPort = config.serverPort,
                        dnsServers = config.dnsServers
                    )
                }
            )
        }
    }

    private fun checkVpnPermission() {
        if (VpnService.prepare(this) == null) {
            // Разрешение уже есть
            println("MainActivity: VPN permission already granted")
        }
    }

    private fun requestVpnPermission() {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            startActivityForResult(intent, VPN_PERMISSION_REQUEST)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == VPN_PERMISSION_REQUEST) {
            if (resultCode == RESULT_OK) {
                println("MainActivity: VPN permission granted")
                // Разрешение получено - можно запускать VPN
            } else {
                println("MainActivity: VPN permission denied")
            }
        }
    }
}