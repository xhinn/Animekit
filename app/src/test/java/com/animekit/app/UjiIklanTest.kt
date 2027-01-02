package com.animekit.app

import com.animekit.app.pemutar.parseIklan
import com.animekit.app.pemutar.rangkaiIklan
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
    // Struktur asli respons iklan: MediaFile di dalam pembungkus
    // MediaFiles, Tracking di dalam TrackingEvents, dan ada
    // IconClickThrough yang tidak boleh terbaca sebagai klik.
    @Test fun parseVastAsliBerpembungkus() {
        val xml = """<VAST version="3.0"><Ad><InLine>
        <Impression id="x"><![CDATA[https://a.example/imp]]></Impression>
        <Creatives><Creative><Linear>
        <Duration>00:00:12.0</Duration>
        <TrackingEvents>
        <Tracking event="progress" offset="00:00:02.000"><![CDATA[https://a.example/t2]]></Tracking>
        <Tracking event="progress" offset="00:00:10.000"><![CDATA[https://a.example/t10]]></Tracking>
        </TrackingEvents>
        <VideoClicks><ClickThrough><![CDATA[https://a.example/klik]]></ClickThrough></VideoClicks>
        <MediaFiles>
        <MediaFile delivery="progressive" type="video/mp4"><![CDATA[https://a.example/v.mp4]]></MediaFile>
        </MediaFiles>
        <Icons><Icon><IconClicks>
        <IconClickThrough><![CDATA[https://a.example/ikon]]></IconClickThrough>
        </IconClicks></Icon></Icons>
        </Linear></Creative></Creatives>
        </InLine></Ad></VAST>"""
        val i = parseIklan(xml)!!
        assertEquals("https://a.example/v.mp4", i.media)
        assertEquals(listOf("https://a.example/imp"), i.kesan)
        assertEquals(listOf(2000L, 10000L), i.lacak.map { it.first })
        assertEquals("https://a.example/klik", i.klik)
    }
    @Test fun kosongNull() { assertNull(parseIklan("<VAST/>")) }
    @Test fun cdataBerbarisBaru() {
        val xml = """<MediaFile type="video/mp4">
            <![CDATA[https://a.example/v.mp4]]>
        </MediaFile>"""
        assertEquals("https://a.example/v.mp4", parseIklan(xml)!!.media)
    }
    @Test fun ikutiWrapper() {
        val halaman = mapOf(
            "https://a.example/w" to """<Wrapper>
                <Impression><![CDATA[https://a.example/imp1]]></Impression>
                <VASTAdTagURI><![CDATA[https://a.example/isi]]></VASTAdTagURI></Wrapper>""",
            "https://a.example/isi" to """<InLine>
                <Impression><![CDATA[https://a.example/imp2]]></Impression>
                <MediaFile type="video/mp4"><![CDATA[https://a.example/v.mp4]]></MediaFile></InLine>""")
        val i = rangkaiIklan("https://a.example/w") { halaman.getValue(it) }!!
        assertEquals(listOf("https://a.example/imp1", "https://a.example/imp2"), i.kesan)
    }
}
