package com.pilseviyesi.koruma

enum class Action { NONE, CUT, RESUME }

/** Karar mantığı: Android'e bağımlı değildir. */
object Policy {
    /**
     * Kesim sonrası bazı cihazlar "fiş çekili" bildirir. Bu yüzden devam kararı fişe değil,
     * yalnızca seviyeye bakar; aksi halde sınırda sürekli aç/kapa olurdu.
     */
    fun decide(level: Int, plugged: Boolean, charging: Boolean, cut: Boolean, limit: Int, resume: Int) = when {
        cut && level <= resume -> Action.RESUME
        !cut && plugged && level >= limit -> Action.CUT
        // Kesildi sanılıyor ama hâlâ şarj oluyor (sistem ayarı geri aldı, başka prize takıldı).
        cut && charging && level >= limit -> Action.CUT
        else -> Action.NONE
    }
}
