package com.pilseviyesi.koruma

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()
    var limit: Int
        get() = sp.getInt("limit", 95)
        set(v) = sp.edit().putInt("limit", v).apply()
    /** Şarj, sınırın bu kadar altına inince yeniden başlar. */
    var gap: Int
        get() = sp.getInt("gap", 5)
        set(v) = sp.edit().putInt("gap", v).apply()
    val resume: Int get() = limit - gap

    /** Testten geçmiş root anahtarı; null ise root modu kapalı. */
    var rootSwitch: RootSwitch?
        get() = sp.getString("rootSwitch", null)?.let(RootSwitch::decode)
        set(v) = sp.edit().putString("rootSwitch", v?.encode()).apply()

    /** Şarj şu an uygulama tarafından kesik mi? Süreç ölürse kaybolmasın diye commit. */
    var cut: Boolean
        get() = sp.getBoolean("cut", false)
        set(v) { sp.edit().putBoolean("cut", v).commit() }
}
