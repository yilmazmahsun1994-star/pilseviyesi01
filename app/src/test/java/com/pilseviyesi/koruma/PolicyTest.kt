package com.pilseviyesi.koruma

import org.junit.Assert.assertEquals
import org.junit.Test

class PolicyTest {
    private fun d(level: Int, plugged: Boolean, charging: Boolean, cut: Boolean) =
        Policy.decide(level, plugged, charging, cut, 95, 90)

    @Test fun sinirinAltindaDokunmaz() = assertEquals(Action.NONE, d(94, true, true, false))
    @Test fun sinirdaKeser() = assertEquals(Action.CUT, d(95, true, true, false))
    @Test fun fisYoksaKesmez() = assertEquals(Action.NONE, d(97, false, false, false))
    @Test fun kesiktenSonraArabolgedeBekler() {
        for (l in 91..95) for (p in listOf(true, false)) assertEquals(Action.NONE, d(l, p, false, true))
    }
    @Test fun altEsikteDevamEder() {
        assertEquals(Action.RESUME, d(90, false, false, true))
        assertEquals(Action.RESUME, d(40, true, false, true))
    }
    @Test fun kesikkenSarjSurerseYenidenKeser() = assertEquals(Action.CUT, d(96, true, true, true))
}
