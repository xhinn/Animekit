package com.animekit.app

import com.animekit.app.pemutar.batasBufferMs
import org.junit.Assert.assertEquals
import org.junit.Test

class UjiBufferPutarTest {
    @Test fun bufferMengikutiJaringanDanMemori() {
        assertEquals(100_000 to 120_000, batasBufferMs(true, 256))
        assertEquals(75_000 to 90_000, batasBufferMs(false, 512))
        assertEquals(50_000 to 60_000, batasBufferMs(true, 192))
    }
}
