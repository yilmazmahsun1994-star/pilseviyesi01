package com.pilseviyesi.koruma

import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Komutu çalıştırır; başarılıysa çıktıyı, değilse null döndürür. */
fun interface Shell {
    fun run(command: String): String?
}

class ProcessShell(private vararg val prefix: String) : Shell {
    override fun run(command: String): String? = try {
        val p = ProcessBuilder(*prefix, command).redirectErrorStream(true).start()
        p.outputStream.close()
        // İlk çağrıda kullanıcı root izin penceresini yanıtlayacak; süreyi geniş tut.
        if (!p.waitFor(30, TimeUnit.SECONDS)) {
            p.destroyForcibly()
            null
        } else {
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.exitValue() == 0) out else null
        }
    } catch (e: java.io.IOException) {
        null // su yok
    }
}

/**
 * [chargeSign]: şarj olurken current_now işareti (+1/-1). Cihazdan cihaza değişir;
 * 0 ise akım okuması güvenilmezdir ve yalnızca "status" kullanılır.
 */
data class RootSwitch(val path: String, val on: String, val off: String, val chargeSign: Int = 0) {
    fun encode() = listOf(path, on, off, chargeSign).joinToString("|")

    companion object {
        fun decode(s: String): RootSwitch? {
            val f = s.split("|")
            return if (f.size == 4) RootSwitch(f[0], f[1], f[2], f[3].toIntOrNull() ?: 0) else null
        }
    }
}

data class Reading(val status: String, val microAmps: Long?)

sealed class ProbeResult {
    data class Found(val switch: RootSwitch) : ProbeResult()
    object NoRoot : ProbeResult()
    object NotCharging : ProbeResult()
    data class NoneWorked(val tried: List<String>) : ProbeResult()
}

/** Çekirdeğin şarj anahtarlarını bulur, dener ve kullanır. [base] yalnızca testler içindir. */
class RootCharger(
    private val shell: Shell,
    private val base: String = "",
    private val sleep: (Long) -> Unit = Thread::sleep,
) {
    private val battery = "$base/sys/class/power_supply/battery"

    // Öncelik sırasıyla. Yalnızca var olanlar denenir.
    private val candidates = listOf(
        RootSwitch("$base/sys/class/power_supply/*/input_suspend", "0", "1"),
        RootSwitch("$base/sys/class/qcom-battery/input_suspend", "0", "1"),
        RootSwitch("$base/sys/class/power_supply/battery/charge_disable", "0", "1"),
        RootSwitch("$base/sys/class/power_supply/battery/battery_charging_enabled", "1", "0"),
        RootSwitch("$base/sys/class/power_supply/battery/charging_enabled", "1", "0"),
        RootSwitch("$base/proc/mtk_battery_cmd/current_cmd", "0 0", "0 1"),
    )

    fun read(): Reading? {
        val status = shell.run("cat $battery/status") ?: return null
        val current = shell.run("cat $battery/current_now")?.toLongOrNull()
        return Reading(status, current)
    }

    fun probe(): ProbeResult {
        if (shell.run("id -u") != "0") return ProbeResult.NoRoot
        val before = read()
        if (before?.status != "Charging") return ProbeResult.NotCharging
        val sign = before.microAmps?.takeIf { abs(it) >= RELIABLE_UA }?.let { if (it > 0) 1 else -1 } ?: 0

        val tried = mutableListOf<String>()
        for (c in candidates) {
            val paths = shell.run("ls -d ${c.path} 2>/dev/null").orEmpty().lines().filter { it.isNotBlank() }
            for (path in paths) {
                val s = c.copy(path = path, chargeSign = sign)
                tried += path.removePrefix(base)
                val works = cut(s)
                resume(s)
                if (works) return ProbeResult.Found(s)
                sleep(1000)
            }
        }
        return ProbeResult.NoneWorked(tried)
    }

    /** Yazar ve şarjın gerçekten durduğunu doğrular. Durmadıysa eski değere döner. */
    fun cut(s: RootSwitch): Boolean {
        if (write(s.path, s.off)) {
            var streak = 0
            repeat(10) {
                sleep(1000)
                streak = if (read()?.let { r -> stopped(r, s.chargeSign) } == true) streak + 1 else 0
                if (streak == 2) return true
            }
        }
        resume(s)
        return false
    }

    fun resume(s: RootSwitch): Boolean = write(s.path, s.on)

    // Bazı düğümler salt okunur gelir; chmod başarısız olsa da yazmayı dene.
    private fun write(path: String, value: String) =
        shell.run("chmod u+w '$path' 2>/dev/null; echo '$value' > '$path'") != null

    companion object {
        private const val RELIABLE_UA = 100_000L
        private const val IDLE_UA = 30_000L

        fun stopped(r: Reading, chargeSign: Int): Boolean {
            if (r.status != "Charging") return true
            val ua = r.microAmps ?: return false
            return chargeSign != 0 && ua * chargeSign < IDLE_UA
        }
    }
}
