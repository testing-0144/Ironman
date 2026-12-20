package com.example

import com.example.ai.KokoroProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KokoroTtsTest {

    @Test
    fun parseVoicesJson_stringListObject() {
        val raw = """{"voices": ["af_bella", "hm_omega", "bf_emma"]}"""
        val parsed = KokoroProtocol.parseVoicesJson(raw)
        assertEquals(3, parsed.size)
        assertEquals("af_bella", parsed[0].id)
        assertEquals("US", parsed[0].region)
        assertEquals("Female", parsed[0].gender)
        assertEquals("Hindi", parsed[1].region)
        assertEquals("Male", parsed[1].gender)
        assertEquals("UK", parsed[2].region)
    }

    @Test
    fun parseVoicesJson_objectListAndBareArray() {
        val objList = """{"voices": [{"id": "bf_emma", "name": "Emma"}]}"""
        val fromObj = KokoroProtocol.parseVoicesJson(objList)
        assertEquals(1, fromObj.size)
        assertEquals("bf_emma", fromObj[0].id)
        assertEquals("Emma", fromObj[0].label)
        assertEquals("UK", fromObj[0].region)

        val bareArray = """["am_adam", "custom_voice"]"""
        val fromArray = KokoroProtocol.parseVoicesJson(bareArray)
        assertEquals(2, fromArray.size)
        assertEquals("am_adam", fromArray[0].id)
        assertEquals("US", fromArray[0].region)
        assertEquals("Male", fromArray[0].gender)
        assertEquals("Other", fromArray[1].region)
    }

    @Test
    fun parseVoicesJson_blankOrMalformedReturnsEmpty() {
        assertTrue(KokoroProtocol.parseVoicesJson("").isEmpty())
        assertTrue(KokoroProtocol.parseVoicesJson("{invalid").isEmpty())
        assertTrue(KokoroProtocol.parseVoicesJson("""{"other":[]}""").isEmpty())
    }

    @Test
    fun evenByteCount_alignsPcmFrames() {
        assertEquals(0, KokoroProtocol.evenByteCount(0))
        assertEquals(0, KokoroProtocol.evenByteCount(1))
        assertEquals(2, KokoroProtocol.evenByteCount(2))
        assertEquals(2, KokoroProtocol.evenByteCount(3))
        assertEquals(4096, KokoroProtocol.evenByteCount(4097))
    }

    @Test
    fun cacheKey_isDeterministicAndParameterSensitive() {
        val base = KokoroProtocol.cacheKey("Hello Ironman", "af_bella", 1.0f, "mp3")
        val same = KokoroProtocol.cacheKey("Hello Ironman", "af_bella", 1.00f, "mp3")
        val diffVoice = KokoroProtocol.cacheKey("Hello Ironman", "bf_emma", 1.0f, "mp3")
        val diffSpeed = KokoroProtocol.cacheKey("Hello Ironman", "af_bella", 1.25f, "mp3")
        val diffFormat = KokoroProtocol.cacheKey("Hello Ironman", "af_bella", 1.0f, "wav")

        assertEquals(24, base.length)
        assertEquals(base, same)
        assertNotEquals(base, diffVoice)
        assertNotEquals(base, diffSpeed)
        assertNotEquals(base, diffFormat)
    }
}
