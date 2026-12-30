package com.pilseviyesi.koruma

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.BatteryManager
import android.os.Looper
import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private val prefs = Prefs(app)
    private val written = mutableListOf<String>()
    private var works = true
    private var off = false

    /** Kesme/açma yazımlarını izleyen sahte root kabuğu. */
    private val shell = Shell { c ->
        when {
            c.contains("echo '1'") -> { written += "kes"; off = works; "" }
            c.contains("echo '0'") -> { written += "aç"; off = false; "" }
            c.endsWith("/status") -> if (off) "Not charging" else "Charging"
            else -> null
        }
    }

    @Before fun setUp() {
        prefs.enabled = true
        prefs.rootSwitch = RootSwitch("/x", "0", "1")
    }

    private fun service() = Robolectric.buildService(BatteryService::class.java).create().get().apply {
        controller = ChargeController(prefs, RootCharger(shell, sleep = {}))
    }

    private fun battery(level: Int, plugged: Boolean) = Intent(Intent.ACTION_BATTERY_CHANGED)
        .putExtra(BatteryManager.EXTRA_LEVEL, level).putExtra(BatteryManager.EXTRA_SCALE, 100)
        .putExtra(BatteryManager.EXTRA_PLUGGED, if (plugged) 1 else 0)
        .putExtra(
            BatteryManager.EXTRA_STATUS,
            if (plugged) BatteryManager.BATTERY_STATUS_CHARGING else BatteryManager.BATTERY_STATUS_DISCHARGING,
        )

    private fun statusText() =
        shadowOf(app.getSystemService(NotificationManager::class.java))
            .getNotification(BatteryService.STATUS_ID).extras.getString(Notification.EXTRA_TEXT)!!

    @Test fun varsayilanSinir95() { assertEquals(95, prefs.limit); assertEquals(90, prefs.resume) }

    @Test fun tamDongu() {
        val s = service()
        s.onBattery(battery(94, true))
        assertEquals(emptyList<String>(), written)
        s.onBattery(battery(95, true))
        assertTrue(prefs.cut)
        for (l in 95 downTo 91) s.onBattery(battery(l, false))
        assertEquals(listOf("kes"), written)
        s.onBattery(battery(90, false))
        assertEquals(listOf("kes", "aç"), written)
        assertFalse(prefs.cut)
    }

    @Test fun kesilemezseDurumDogruBildirilirVeAnahtarGeriAlinir() {
        works = false
        service().onBattery(battery(95, true))
        assertFalse(prefs.cut)
        assertEquals("aç", written.last())
        assertTrue(statusText().contains("kesilemiyor"))
    }

    @Test fun rootKapaliysaYazmaz() {
        prefs.rootSwitch = null
        service().onBattery(battery(95, true))
        assertEquals(emptyList<String>(), written)
        assertTrue(statusText().contains("kesilemiyor"))
    }

    @Test fun kapatincaSarjGeriAcilirVeServisDurur() {
        val s = service()
        s.onBattery(battery(95, true))
        prefs.enabled = false
        s.onStartCommand(null, 0, 1)
        shadowOf(s.worker.looper).idle()
        assertEquals("aç", written.last())
        assertFalse(prefs.cut)
        assertTrue(shadowOf(s).isStoppedBySelf)
    }

    @Test fun acilistaKesintiSifirlanirVeServisBaslar() {
        prefs.cut = true
        BootReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertFalse(prefs.cut)
        assertNotNull(shadowOf(RuntimeEnvironment.getApplication()).nextStartedService)
    }

    @Test @Config(sdk = [34], qualifiers = "w410dp-h1100dp-xhdpi")
    fun ekranAcilir() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        app.sendBroadcast(battery(87, true))
        shadowOf(Looper.getMainLooper()).idle()
        val v: View = a.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        File("build/ekran.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
