package com.sade.launcher

import org.junit.Assert.*
import org.junit.Test

class ConfigTest {
    @Test fun favoriteOrder() {
        val c = Config(favorites = listOf("a", "b", "c"))
        assertEquals(listOf("b", "a", "c"), c.move("b", -1).favorites)
        assertEquals(c, c.move("a", -1))
        assertEquals(c, c.move("missing", 1))
    }
    @Test fun hidingRemovesFavorite() {
        val c = Config(favorites = listOf("a", "b")).toggleHidden("a")
        assertEquals(listOf("b"), c.favorites)
        assertTrue("a" in c.hidden)
        assertFalse("a" in c.toggleHidden("a").hidden)
    }
    @Test fun turkishSearch() {
        assertTrue(matches("İngilizce", "ing"))
        assertTrue(matches("Işık", "ış"))
        assertEquals("İ", groupOf("istanbul"))
        assertEquals("3", groupOf("3D"))
    }
}
