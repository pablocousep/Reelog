package io.github.pablocousep.reelog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTitleTest {
    @Test fun movieKeyUsesM() {
        val title = MediaTitle(603, "movie", "The Matrix", "", "/matrix.jpg", null, "1999-03-31", 8.2)
        assertEquals("m603", title.key)
    }

    @Test fun seriesKeyUsesT() {
        val title = MediaTitle(1396, "tv", "Breaking Bad", "", null, null, "2008-01-20", 9.5)
        assertEquals("t1396", title.key)
        assertNull(title.posterUrl)
    }

    @Test fun imageUrlsUseTmdbImageHost() {
        val title = MediaTitle(1, "movie", "Test", "", "/poster.jpg", "/backdrop.jpg", "", 0.0)
        assertEquals("https://image.tmdb.org/t/p/w500/poster.jpg", title.posterUrl)
        assertEquals("https://image.tmdb.org/t/p/w780/backdrop.jpg", title.backdropUrl)
    }
}
