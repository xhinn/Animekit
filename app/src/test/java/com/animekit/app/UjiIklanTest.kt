package com.animekit.app

import com.animekit.app.pemutar.parseIklan
import org.junit.Assert.*
import org.junit.Test

class UjiIklanTest {
    @Test fun parseVast() {
        val xml = """<VAST><Ad><InLine>
        <Impression><![CDATA[https://a.example/imp]]></Impression>
        <Tracking event="progress" offset="00:00:10.000"><![CDATA[https://a.example/t10]]></Tracking>
        <ClickThrough><![CDATA[https://a.example/klik]]></ClickThrough>
        <MediaFile type="video/mp4"><![CDATA[https://a.example/v.mp4]]></MediaFile>
        </InLine></Ad></VAST>"""
        val i = parseIklan(xml)!!
        assertEquals("https://a.example/v.mp4", i.media)
        assertEquals(listOf("https://a.example/imp"), i.kesan)
        assertEquals(10000L, i.lacak[0].first)
        assertEquals("https://a.example/klik", i.klik)
    }
    @Test fun kosongNull() { assertNull(parseIklan("<VAST/>")) }
}
