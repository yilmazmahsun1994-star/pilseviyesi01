package com.pilseviyesi.koruma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Komutlar gerçek sh ile, sahte bir sysfs ağacında çalışır. */
class RootChargerTest {
    @get:Rule val tmp = TemporaryFolder()
    private val real = ProcessShell("sh", "-c")
    private var uid = "0"
    private var react: () -> Unit = {}

    private fun file(p: String) = File(tmp.root, p)
    private fun put(p: String, v: String) = file(p).apply { parentFile!!.mkdirs(); writeText("$v\n") }
    private fun get(p: String) = file(p).readText().trim()

    private val charger by lazy {
        RootCharger({ c -> if (c == "id -u") uid else real.run(c).also { react() } }, tmp.root.path, {})
    }

    @Before fun setUp() {
        put("$BAT/status", "Charging")
        put("$BAT/current_now", "-2000000")
    }

    @Test fun rootYok() { uid = "2000"; assertEquals(ProbeResult.NoRoot, charger.probe()) }

    @Test fun suYoksaCokmez() = assertEquals(null, ProcessShell("boyle-bir-su-yok", "-c").run("id -u"))

    @Test fun sarjOlmuyor() { put("$BAT/status", "Discharging"); assertEquals(ProbeResult.NotCharging, charger.probe()) }

    @Test fun etkisizDugumuAtlarCalisaniBulurVeGeriAcar() {
        put("$BAT/input_suspend", "0") // var ama etkisiz
        put(MTK, "0")
        react = { put("$BAT/status", if (get(MTK) == "1") "Not charging" else "Charging") }
        val r = charger.probe() as ProbeResult.Found
        assertTrue(r.switch.path.endsWith("mtk-master-charger/input_suspend"))
        assertEquals("0", get("$BAT/input_suspend"))
        assertEquals("0", get(MTK))
        assertEquals(r.switch, RootSwitch.decode(r.switch.encode()))
    }

    @Test fun durumDegismeseDeAkimdanAnlar() {
        put(CMD, "0 0")
        react = { put("$BAT/current_now", if (get(CMD) == "0 1") "350000" else "-2000000") }
        val r = charger.probe() as ProbeResult.Found
        assertEquals("0 1", r.switch.off)
        assertEquals("0 0", get(CMD))
    }

    @Test fun hicbiriCalismazsaEskiHalineDoner() {
        put("$BAT/charging_enabled", "1")
        assertEquals(listOf("/$BAT/charging_enabled"), (charger.probe() as ProbeResult.NoneWorked).tried)
        assertEquals("1", get("$BAT/charging_enabled"))
    }

    @Test fun akimGuvenilmezseDurmusSayilmaz() {
        assertFalse(RootCharger.stopped(Reading("Charging", 20), 0))
        assertFalse(RootCharger.stopped(Reading("Charging", null), 1))
    }

    private companion object {
        const val BAT = "sys/class/power_supply/battery"
        const val MTK = "sys/class/power_supply/mtk-master-charger/input_suspend"
        const val CMD = "proc/mtk_battery_cmd/current_cmd"
    }
}
