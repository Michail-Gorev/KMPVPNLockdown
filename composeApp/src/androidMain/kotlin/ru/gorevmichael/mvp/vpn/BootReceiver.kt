package ru.gorevmichael.mvp.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*

@RequiresApi(Build.VERSION_CODES.TIRAMISU)

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {

            CoroutineScope(Dispatchers.IO).launch {
                delay(10000)

                // Создаем контроллер для проверки статуса
                val controller = VpnController(context)

                // Проверяем статус Always-On
                val alwaysOnEnabled = controller.isAlwaysOnVpnEnabled()
                val isOurAppAlwaysOn = controller.isOurAppAlwaysOnVpn()

                println("BootReceiver: Always-On enabled: $alwaysOnEnabled")
                println("BootReceiver: Our app is Always-On: $isOurAppAlwaysOn")

                if (alwaysOnEnabled && isOurAppAlwaysOn) {
                    // Если наше приложение настроено как Always-On,
                    // система сама запустит VPN, ничего делать не нужно
                    println("BootReceiver: Our app is Always-On VPN, waiting for system to start")
                } else {
                    // Иначе запускаем обычный режим блокировки
                    val serviceIntent = Intent(context, AutonomousVpnService::class.java).apply {
                        action = AutonomousVpnService.ACTION_BLOCK
                        putExtra(AutonomousVpnService.EXTRA_AUTO_START, true)
                        putExtra(AutonomousVpnService.EXTRA_BLOCK_ALL, true)
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        context.startForegroundService(serviceIntent)
                    } else {
                        context.startService(serviceIntent)
                    }
                    println("BootReceiver: Started blocking mode VPN")
                }
            }
        }
    }
}