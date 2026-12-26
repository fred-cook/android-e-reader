package uk.leaf.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class StyleTest {
    @Test fun roundTrip() {
        val style = Style(170, 2, 0, 1, 2)
        assertEquals(style, Style.decode(style.encode()))
    }

    @Test fun invalidSettingsRestoreDefaults() {
        listOf(null, "", "110,1", "100,2,8,0,0", "abc,1,2,0,0").forEach {
            assertEquals(Style(), Style.decode(it))
        }
    }

    @Test fun boundedText() {
        assertEquals(70, Style().resize(-100).size)
        assertEquals(240, Style().resize(200).size)
    }
}
