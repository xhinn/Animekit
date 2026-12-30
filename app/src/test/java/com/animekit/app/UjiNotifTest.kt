package com.animekit.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UjiNotifTest {
    @Test fun izinTepatBerandaSekali() {
        assertTrue(perluMintaIzinNotif(36, false, false, true))
        assertFalse(perluMintaIzinNotif(36, false, false, false))
        assertFalse(perluMintaIzinNotif(36, false, true, true))
        assertFalse(perluMintaIzinNotif(36, true, false, true))
        assertFalse(perluMintaIzinNotif(32, false, false, true))
    }
}
