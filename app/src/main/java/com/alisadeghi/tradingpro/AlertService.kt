package com.alisadeghi.tradingpro

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AlertService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    override fun onCreate() {
        super.onCreate()
        Prefs.init(applicationContext)
        SignalNotifications.ensureChannels(applicationContext)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification: Notification = NotificationCompat.Builder(this, "signals")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Ali Sadeghi Trading Pro")
            .setContentText("پایش سیگنال‌ها فعال است")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        ServiceCompat.startForeground(this, 1001, notification, type)

        if (job?.isActive != true) {
            job = scope.launch {
                var cycle = 0
                while (isActive) {
                    if (Prefs.alertsEnabled && Prefs.serviceEnabled) {
                        runCatching {
                            val symbols = SymbolRepository.getAll(applicationContext)
                            AlertsEngine.scanWatchlist(applicationContext, symbols, Prefs.indicator)
                        }
                        if (Prefs.autoGroupScan && cycle % 5 == 0) {
                            val g = when (Prefs.autoGroupScanType) {
                                "FOREX" -> AssetGroup.FOREX
                                "CRYPTO" -> AssetGroup.CRYPTO
                                else -> null
                            }
                            if (g != null) {
                                runCatching {
                                    val all = SymbolRepository.getAll(applicationContext)
                                    val universe = GroupUniverse.resolve(all, g)
                                    GroupScanner.scanGroup(
                                        applicationContext,
                                        universe,
                                        Prefs.scanTimeframe,
                                        Prefs.indicator,
                                        bars = 200,
                                        concurrency = 3
                                    ) { _, _, _, _, _ -> }
                                }
                            }
                        }
                    }
                    cycle++
                    delay(Prefs.pollSeconds * 1000L)
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, AlertService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlertService::class.java))
        }
    }
}
