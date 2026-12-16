package com.feldman.clock.appcontrol

import com.feldman.clock.appcontrol.settings.InvalidSettingValueException
import com.feldman.clock.appcontrol.settings.SettingCodec
import com.feldman.clock.appcontrol.settings.SettingDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingCodecTest {

    private fun def(type: String, options: List<String> = emptyList(), min: String = "", max: String = "") =
        SettingDefinition("test.key", "Test", "", type, options, min, max, read = { "" }, write = {})

    @Test fun booleansAreCaseInsensitiveAndCanonical() {
        assertEquals("true", SettingCodec.normalize(def(SettingCodec.BOOLEAN), " TRUE "))
        assertEquals("false", SettingCodec.normalize(def(SettingCodec.BOOLEAN), "False"))
        assertThrows(InvalidSettingValueException::class.java) {
            SettingCodec.normalize(def(SettingCodec.BOOLEAN), "yes")
        }
    }

    @Test fun intsRespectBounds() {
        val bounded = def(SettingCodec.INT, min = "60", max = "140")
        assertEquals("60", SettingCodec.normalize(bounded, "60"))
        assertEquals("140", SettingCodec.normalize(bounded, "140"))
        val low = assertThrows(InvalidSettingValueException::class.java) { SettingCodec.normalize(bounded, "59") }
        assertTrue(low.message!!.contains("at least 60"))
        assertThrows(InvalidSettingValueException::class.java) { SettingCodec.normalize(bounded, "141") }
        assertThrows(InvalidSettingValueException::class.java) { SettingCodec.normalize(bounded, "1.5") }
    }

    @Test fun enumsMatchOptionsIgnoringCaseAndNameThemOnError() {
        val enum = def(SettingCodec.ENUM, options = listOf("pager", "split"))
        assertEquals("split", SettingCodec.normalize(enum, "SPLIT"))
        val error = assertThrows(InvalidSettingValueException::class.java) { SettingCodec.normalize(enum, "grid") }
        assertTrue(error.message!!.contains("pager, split"))
    }

    @Test fun colorsRoundTrip() {
        assertEquals(0xFFB8C4FF.toInt(), SettingCodec.parseColor("#B8C4FF"))
        assertEquals(0x80FF0000.toInt(), SettingCodec.parseColor("#80ff0000"))
        assertEquals("#B8C4FF", SettingCodec.formatColor(0xFFB8C4FF.toInt()))
        assertEquals("#80FF0000", SettingCodec.formatColor(0x80FF0000.toInt()))
        assertEquals("#FFFFFF", SettingCodec.normalize(def(SettingCodec.COLOR), "ffffff"))
        assertNull(SettingCodec.parseColor("#FFF"))
        assertNull(SettingCodec.parseColor("#GGGGGG"))
    }

    @Test fun timesAndDurations() {
        assertEquals(7 to 5, SettingCodec.parseTime("7:05"))
        assertNull(SettingCodec.parseTime("24:00"))
        assertNull(SettingCodec.parseTime("07:60"))
        assertEquals("07:05", SettingCodec.normalize(def(SettingCodec.TIME), "7:05"))
        assertEquals("PT1M", SettingCodec.secondsToIso(60))
        assertEquals("PT30S", SettingCodec.secondsToIso(30))
        assertEquals("PT1H30M", SettingCodec.normalize(def(SettingCodec.DURATION), "pt90m"))
        assertThrows(InvalidSettingValueException::class.java) {
            SettingCodec.normalize(def(SettingCodec.DURATION), "5 minutes")
        }
    }
}
