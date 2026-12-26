package uk.leaf.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class ChaptersTest {
    private val chapters = Chapters(listOf("cover", "one", "two", "extra", "three"),
        listOf("one" to "First", "two#start" to "Second", "two#end" to "Interlude", "three" to "Third"))

    @Test fun missingSpineEntries() {
        assertEquals(0, chapters.at("cover", null, 2))
        assertEquals(1, chapters.at("extra", null, 1))
        assertEquals(3, chapters.at("three", null, 1))
    }

    @Test fun multipleSectionsInOneResource() {
        assertEquals(2, chapters.at("two", "Interlude", 1))
        assertEquals(2, chapters.at("two", null, 2))
        assertEquals(1, chapters.at("two", "Second", 2))
    }
}
