package com.pilseviyesi.koruma

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var controller: ChargeController
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var rootStatus: TextView
    private lateinit var rootButton: Button

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = showBattery(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        controller = ChargeController(prefs)
        buildUi()
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    override fun onStart() {
        super.onStart()
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (prefs.enabled) BatteryService.sync(this)
    }

    override fun onStop() {
        unregisterReceiver(receiver)
        super.onStop()
    }

    private fun buildUi() {
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = dp(20)
            setPadding(p, p, p, p)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })

        status = text("", 22f)
        content.addView(Switch(this).apply {
            text = "Koruma açık"
            textSize = 18f
            isChecked = prefs.enabled
            setPadding(0, dp(12), 0, dp(12))
            setOnCheckedChangeListener { _, on ->
                prefs.enabled = on
                BatteryService.sync(this@MainActivity)
            }
        })

        slider("Şarjı kes", 50, 100, prefs.limit, { "%$it" }) { prefs.limit = it }
        slider("Yeniden başlat", 2, 20, prefs.gap, { "sınırın %$it altında" }) { prefs.gap = it }

        header("Şarj kesme (root gerekir)")
        rootStatus = text("", 14f)
        rootButton = button("") { if (prefs.rootSwitch == null) probeRoot() else disableRoot() }
        showRoot()

        header("Arka planda çalışması için")
        button("Otomatik başlatmaya izin ver") {
            open(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity",
                    )
                )
            )
        }
        button("Pil kısıtlamasını kaldır") { open(appDetails()) }
        button("Telefonun kendi pil ayarları") { open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
    }

    private fun showBattery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0
        val volt = i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000.0
        val state = when {
            prefs.cut -> "şarj kesildi"
            i.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING -> "şarj oluyor"
            else -> "şarj olmuyor"
        }
        status.text = "%$level · $state\n$temp °C · $volt V"
    }

    private fun showRoot() {
        val s = prefs.rootSwitch
        rootStatus.text = if (s == null) "Kapalı: şarj henüz kesilemez. Şarj aletini takıp testi başlatın." else "Etkin: ${s.path}"
        rootButton.text = if (s == null) "Root'u test et ve etkinleştir" else "Root modunu kapat"
    }

    private fun probeRoot() {
        rootButton.isEnabled = false
        rootStatus.text = "Test ediliyor, şarj birkaç kez kesilip açılabilir…"
        thread {
            val r = controller.probeRoot()
            runOnUiThread {
                rootButton.isEnabled = true
                showRoot()
                when (r) {
                    is ProbeResult.Found -> if (prefs.enabled) BatteryService.sync(this)
                    ProbeResult.NoRoot -> rootStatus.text = "Root izni alınamadı. Root olmadan hiçbir uygulama şarjı kesemez; telefonun kendi %80 pil korumasını kullanabilirsiniz."
                    ProbeResult.NotCharging -> rootStatus.text = "Telefon şarj olmuyor. Şarj aletini takıp yeniden deneyin."
                    is ProbeResult.NoneWorked -> rootStatus.text =
                        "Çalışan bir şarj anahtarı bulunamadı. Denenenler: " +
                            r.tried.joinToString().ifEmpty { "yok" }
                }
            }
        }
    }

    private fun disableRoot() {
        rootButton.isEnabled = false
        thread {
            val ok = controller.disableRoot()
            runOnUiThread {
                rootButton.isEnabled = true
                showRoot()
                if (!ok) toast("Şarj yeniden açılamadı; telefonu yeniden başlatın.")
            }
        }
    }

    private fun appDetails() =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            startActivity(appDetails())
        } catch (e: SecurityException) {
            startActivity(appDetails())
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(s: String, size: Float) = TextView(this).apply {
        text = s
        textSize = size
        content.addView(this)
    }

    private fun header(s: String) = text(s, 18f).apply { setPadding(0, dp(24), 0, dp(4)) }

    private fun button(s: String, onClick: (View) -> Unit) = Button(this).apply {
        text = s
        isAllCaps = false
        setOnClickListener(onClick)
        content.addView(this)
    }

    private fun slider(name: String, min: Int, max: Int, value: Int, label: (Int) -> String, save: (Int) -> Unit) {
        val title = text("$name: ${label(value)}", 16f).apply { setPadding(0, dp(12), 0, dp(4)) }
        content.addView(SeekBar(this).apply {
            this.max = max - min
            progress = value - min
            contentDescription = name
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, p: Int, fromUser: Boolean) {
                    title.text = "$name: ${label(p + min)}"
                }
                override fun onStartTrackingTouch(bar: SeekBar) = Unit
                override fun onStopTrackingTouch(bar: SeekBar) = commit(bar)
                private fun commit(bar: SeekBar) {
                    save(bar.progress + min)
                    if (prefs.enabled) BatteryService.sync(this@MainActivity)
                }
            })
        })
    }
}
