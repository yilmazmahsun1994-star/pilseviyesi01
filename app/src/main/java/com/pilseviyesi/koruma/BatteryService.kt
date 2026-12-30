package com.pilseviyesi.koruma

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import android.os.SystemClock

class BatteryService : Service() {
    private lateinit var prefs: Prefs
    internal lateinit var controller: ChargeController
    private lateinit var nm: NotificationManager
    private lateinit var thread: HandlerThread
    internal lateinit var worker: Handler
    private lateinit var wakeLock: PowerManager.WakeLock

    private var lastCutAttempt = 0L
    private var lastText = ""

    // Olaylar tek iş parçacığında sırayla işlenir.
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = onBattery(intent)
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        controller = ChargeController(prefs)
        nm = getSystemService(NotificationManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PilKoruma:kesim")
        createChannel()
        val n = statusNotification("Pil izleniyor")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(STATUS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(STATUS_ID, n)
        }
        thread = HandlerThread("pil").apply { start() }
        worker = Handler(thread.looper)
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), null, worker)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        worker.post {
            if (prefs.enabled) {
                // Ayar değişmiş olabilir; son bilinen pil durumuyla yeniden değerlendir.
                lastCutAttempt = 0
                registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let(::onBattery)
            } else {
                // Koruma kapatıldı: telefonu şarj olmaz halde bırakma.
                withWakeLock { controller.resume() }
                stopSelf(startId)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        thread.quitSafely()
        super.onDestroy()
    }

    internal fun onBattery(i: Intent) {
        if (!prefs.enabled) return
        val raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (raw < 0 || scale <= 0) return
        val level = raw * 100 / scale
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val charging = i.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING
        val limit = prefs.limit

        if (!plugged || level < limit) {
            lastCutAttempt = 0
        }

        when (Policy.decide(level, plugged, charging, prefs.cut, limit, prefs.resume)) {
            Action.CUT -> {
                val now = SystemClock.elapsedRealtime()
                // Pil olayları birkaç saniyede bir gelebilir; donanımı sürekli dürtme.
                if (lastCutAttempt == 0L || now - lastCutAttempt >= RETRY_MS) {
                    lastCutAttempt = now
                    withWakeLock { controller.cut() }
                }
            }
            Action.RESUME -> withWakeLock { controller.resume() }
            Action.NONE -> Unit
        }

        val text = when {
            prefs.cut -> "%$level · Şarj kesildi, %${prefs.resume} olunca devam edecek"
            plugged && level >= limit -> "%$level · Şarj kesilemiyor, uygulamayı açın"
            plugged -> "%$level · Şarj oluyor, sınır %$limit"
            else -> "%$level · Sınır %$limit"
        }
        if (text != lastText) {
            lastText = text
            nm.notify(STATUS_ID, statusNotification(text))
        }
    }

    private fun <T> withWakeLock(block: () -> T): T {
        wakeLock.acquire(120_000)
        try {
            return block()
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
        }
    }

    private fun createChannel() {
        nm.createNotificationChannel(
            NotificationChannel(STATUS_CH, "Pil durumu", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun openApp() = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun statusNotification(text: String): Notification =
        Notification.Builder(this, STATUS_CH)
            .setSmallIcon(R.drawable.ic_battery)
            .setContentTitle("Pil Koruma")
            .setContentText(text)
            .setContentIntent(openApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

    companion object {
        const val STATUS_ID = 1
        private const val STATUS_CH = "durum"
        private const val RETRY_MS = 60_000L

        /** Başlatır; zaten çalışıyorsa ayarları yeniden değerlendirir, kapatıldıysa durdurur. */
        fun sync(context: Context) {
            context.startForegroundService(Intent(context, BatteryService::class.java))
        }
    }
}
