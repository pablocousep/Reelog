package io.github.pablocousep.reelog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalImportParserTest {
    @Test fun parsesLetterboxdDiaryCsv() {
        val csv = "Date,Name,Year,Letterboxd URI,Rating,Watched Date\n2024-01-02,Arrival,2016,https://letterboxd.com/film/arrival/,4,2024-01-01"
        val rows = ExternalImportParser.parse("diary.csv", csv)
        assertEquals(1, rows.size)
        assertEquals("Arrival", rows.first().title)
        assertEquals(4, rows.first().rating)
        assertEquals("2024-01-01", rows.first().date)
        assertTrue(rows.first().watched)
    }

    @Test fun recognizesLetterboxdWatchlistByFileName() {
        val csv = "Date,Name,Year,Letterboxd URI\n2024-01-02,Dune,2021,https://letterboxd.com/film/dune/"
        val row = ExternalImportParser.parse("watchlist.csv", csv).first()
        assertTrue(row.watchlist)
        assertEquals(false, row.watched)
    }

    @Test fun parsesGenericSeriesEpisodeCsv() {
        val csv = "series_name,year,type,season,episode,status\nSeverance,2022,tv,1,3,watched"
        val row = ExternalImportParser.parse("progress.csv", csv).first()
        assertEquals("tv", row.type)
        assertEquals(1, row.season)
        assertEquals(3, row.episode)
        assertTrue(row.watched)
    }

    @Test fun parsesTraktStyleJson() {
        val json = """[{"show":{"title":"Dark","year":2017,"ids":{"tmdb":70523}},"watched":true,"last_watched_at":"2024-02-03T10:00:00Z"}]"""
        val row = ExternalImportParser.parse("history.json", json).first()
        assertEquals("Dark", row.title)
        assertEquals(70523, row.tmdbId)
        assertEquals("tv", row.type)
        assertEquals("2024-02-03", row.date)
    }
}
