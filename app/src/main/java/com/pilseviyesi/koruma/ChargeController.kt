package com.pilseviyesi.koruma

/** Seçili root anahtarıyla şarjı keser/başlatır ve kesik olma durumunu kalıcı tutar. */
class ChargeController(
    private val prefs: Prefs,
    private val root: RootCharger = RootCharger(ProcessShell("su", "-c")),
) {
    fun cut(): Boolean = synchronized(LOCK) {
        val s = prefs.rootSwitch ?: return false
        // Önce kaydet: süreç tam bu anda ölürse, yeniden başlayınca şarj geri açılabilsin.
        prefs.cut = true
        root.cut(s).also { if (!it) prefs.cut = false }
    }

    /** Başarısız olursa durum "kesik" kalır ve sonraki pil olayında yeniden denenir. */
    fun resume(): Boolean = synchronized(LOCK) {
        if (!prefs.cut) return true
        val ok = prefs.rootSwitch?.let(root::resume) ?: true
        if (ok) prefs.cut = false
        ok
    }

    fun probeRoot(): ProbeResult = synchronized(LOCK) {
        root.probe().also { if (it is ProbeResult.Found) prefs.rootSwitch = it.switch }
    }

    /** Şarj kesikse önce açar; açılamazsa modu kapatmaz. */
    fun disableRoot(): Boolean = synchronized(LOCK) {
        if (!resume()) return false
        prefs.rootSwitch = null
        true
    }

    companion object {
        private val LOCK = Any() // Etkinlik ve servis aynı düğüme aynı anda yazmasın.
    }
}
