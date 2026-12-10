package io.github.pablocousep.reelog.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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

    @Test fun convertsImdbTenPointRatingsToFiveStars() {
        val csv = "Const,Your Rating,Date Rated,Title,URL,Title Type,IMDb Rating,Year,Genres\ntt0133093,8,2024-01-01,The Matrix,https://www.imdb.com/title/tt0133093/,Movie,8.7,1999,Action"
        val row = ExternalImportParser.parse("ratings.csv", csv).first()
        assertEquals(4, row.rating)
        assertTrue(row.watched)
    }

    @Test fun parsesGenericSeriesEpisodeCsv() {
        val csv = "series_name,year,type,season,episode,status\nSeverance,2022,tv,1,3,watched"
        val row = ExternalImportParser.parse("progress.csv", csv).first()
        assertEquals("tv", row.type)
        assertEquals(1, row.season)
        assertEquals(3, row.episode)
        assertTrue(row.watched)
    }

    @Test fun parsesTvTimeEpisodeRowsAsSeries() {
        val csv = "tv_show_name,episode_season_number,episode_number,status\nThe Bear,2,4,watched"
        val row = ExternalImportParser.parse("history.csv", csv).first()
        assertEquals("tv", row.type)
        assertTrue(row.watched)
        assertEquals(2, row.season)
        assertEquals(4, row.episode)
    }

    @Test fun importsIndividualTraktEpisodeHistory() {
        val json = """[{"show":{"title":"Dark","ids":{"tmdb":70523}},"episode":{"season":2,"number":5},"watched_at":"2024-02-03T10:00:00Z"}]"""
        val rows = ExternalImportParser.parse("history.json", json)
        val episode = rows.first { it.episode == 5 }
        assertEquals("Dark", episode.title)
        assertEquals(2, episode.season)
        assertTrue(episode.watched)
        assertTrue(rows.none { it.watched && it.season == null && it.episode == null })
    }

    @Test fun readsCsvFilesInsideZipArchives() {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("watched.csv"))
            zip.write("Date,Name,Year,Letterboxd URI\n2024-01-02,Arrival,2016,https://letterboxd.com/film/arrival/".toByteArray())
            zip.closeEntry()
        }
        val records = ExternalImportParser.parseBytes("letterboxd.zip", output.toByteArray())
        assertEquals("Arrival", records.first().title)
        assertTrue(records.first().watched)
    }

    @Test fun encodesAndDecodesPreviewRecords() {
        val record = ExternalImportRecord("Dark", 2017, "tv", 70523, true, false, 5, "2024-02-03", 1, 2)
        val decoded = ExternalImportParser.decode(ExternalImportParser.encode(listOf(record))).single()
        assertEquals(record, decoded)
    }

    @Test fun parsesTraktStyleJson() {
        val json = """[{"show":{"title":"Dark","year":2017,"ids":{"tmdb":70523}},"watched":true,"last_watched_at":"2024-02-03T10:00:00Z"}]"""
        val row = ExternalImportParser.parse("history.json", json).first()
        assertEquals("Dark", row.title)
        assertEquals(70523, row.tmdbId)
        assertEquals("tv", row.type)
        assertEquals("2024-02-03", row.date)
    }

    @Test fun parsesQuotedCsvFieldsContainingCommas() {
        val csv = "Date,Name,Year,Letterboxd URI\n2024-01-02,\"Arrival, Redux\",2016,https://letterboxd.com/film/arrival/"
        val row = ExternalImportParser.parse("diary.csv", csv).single()
        assertEquals("Arrival, Redux", row.title)
    }

    @Test fun rejectsCsvWithUnclosedQuotedField() {
        val csv = "Date,Name,Year,Letterboxd URI\n2024-01-02,\"Arrival,2016,https://letterboxd.com/film/arrival/"
        assertThrows(IllegalArgumentException::class.java) {
            ExternalImportParser.parse("diary.csv", csv)
        }
    }

    @Test fun parsesSeriesGuideStyleEpisodeExport() {
        val csv = "Show Title,Season Number,Episode Number,Status,Watched Date\nSeverance,1,4,watched,2024-02-01"
        val row = ExternalImportParser.parse("seriesguide.csv", csv).single()
        assertEquals("Severance", row.title)
        assertEquals("tv", row.type)
        assertEquals(1, row.season)
        assertEquals(4, row.episode)
        assertEquals("2024-02-01", row.date)
        assertTrue(row.watched)
    }

    @Test fun parsesMoviebaseStyleExplicitWatchlistRows() {
        val csv = "Title,Year,Type,Status,TMDB ID\nArrival,2016,Movie,watchlist,329865"
        val row = ExternalImportParser.parse("moviebase.csv", csv).single()
        assertEquals("Arrival", row.title)
        assertEquals(329865, row.tmdbId)
        assertTrue(row.watchlist)
        assertEquals(false, row.watched)
    }

    @Test fun parsesSimklStyleCompletedJsonRows() {
        val json = """[{"title":"Arrival","year":2016,"type":"movie","status":"completed","ids":{"tmdb":329865},"last_watched_at":"2024-02-01T10:00:00Z"}]"""
        val row = ExternalImportParser.parse("simkl-export.json", json).single()
        assertEquals("Arrival", row.title)
        assertEquals(329865, row.tmdbId)
        assertEquals("movie", row.type)
        assertTrue(row.watched)
        assertEquals("2024-02-01", row.date)
    }

    @Test fun parsesSeriesGuideShowBackupWithWatchedEpisodesAndMillisDates() {
        val json = """{
          "shows": [{
            "tmdb_id": 95396,
            "title": "Severance",
            "rating_user": 5,
            "last_watched_ms": 1738368000000,
            "seasons": [{
              "season": 1,
              "episodes": [
                {"episode": 1, "watched": true, "last_watched_ms": 1738368000000},
                {"episode": 2, "watched": false}
              ]
            }]
          }]
        }"""
        val rows = ExternalImportParser.parse("seriesguide-shows-backup.json", json)
        val show = rows.first { it.season == null }
        val episode = rows.single { it.episode == 1 }
        assertEquals("Severance", show.title)
        assertEquals(95396, show.tmdbId)
        assertEquals("tv", show.type)
        assertEquals(5, show.rating)
        assertTrue(!show.watched)
        assertEquals("2025-02-01", episode.date)
        assertEquals(1, episode.season)
        assertEquals(1, episode.episode)
        assertEquals(false, rows.any { it.episode == 2 })
    }

    @Test fun parsesSeriesGuideMovieBackupAndCollectionFlags() {
        val json = """{
          "movies": [{
            "tmdb_id": 329865,
            "title": "Arrival",
            "watched": true,
            "plays": 2,
            "last_watched_ms": 1738368000000,
            "in_watchlist": false,
            "in_collection": true,
            "rating_user": 4
          }]
        }"""
        val row = ExternalImportParser.parse("seriesguide-movies-backup.json", json).single()
        assertEquals("Arrival", row.title)
        assertEquals("movie", row.type)
        assertEquals(329865, row.tmdbId)
        assertEquals(4, row.rating)
        assertEquals("2025-02-01", row.date)
        assertTrue(row.watched)
    }

    @Test fun parsesSimklBackupWithSeparateMoviesShowsAndAnimeArrays() {
        val json = """{
          "movies": [{"status":"completed","last_watched_at":"2024-06-05T12:00:00Z",
            "user_rating":8,"movie":{"title":"Arrival","year":2016,"ids":{"tmdb":329865}}}],
          "shows": [{"status":"watching","last_watched_at":"2024-03-01T10:00:00Z",
            "show":{"title":"Dark","year":2017,"ids":{"tmdb":70523}}}],
          "anime": [
            {"status":"plantowatch","show":{"title":"Cowboy Bebop","year":1998,"ids":{"tmdb":30991}}},
            {"status":"completed","anime_type":"movie","last_watched_at":"2024-07-12T10:00:00Z",
              "user_rating":9,"show":{"title":"Perfect Blue","year":1997,"ids":{"tmdb":10494}}}
          ]
        }"""
        val rows = ExternalImportParser.parse("SimklBackup.json", json)
        assertEquals(3, rows.size)
        val movie = rows.single { it.title == "Arrival" }
        val pending = rows.single { it.title == "Cowboy Bebop" }
        val animeMovie = rows.single { it.title == "Perfect Blue" }
        assertEquals("movie", movie.type)
        assertEquals(4, movie.rating)
        assertTrue(movie.watched)
        assertEquals("tv", pending.type)
        assertTrue(pending.watchlist)
        assertEquals("movie", animeMovie.type)
        assertEquals(5, animeMovie.rating)
        assertTrue(animeMovie.watched)
        // Simkl's "watching" is a separate state: do not mislabel it as watched or pending-to-watch.
        assertTrue(rows.none { it.title == "Dark" })
    }

    @Test fun parsesSimklCsvWatchStatusLastEpisodeAndMonthFirstDate() {
        val csv = "SIMKL_ID,Title,Type,Year,Watchlist,LastEpWatched,WatchedDate,Rating,Memo,TVDB,TMDB,IMDB\n" +
            "123,Dark,TV,2017,watching,S02E05,02-28-2024 15:58:41,8,,70523,70523,tt5753856"
        val row = ExternalImportParser.parse("simkl-export.csv", csv).single()
        assertEquals("Dark", row.title)
        assertEquals("tv", row.type)
        assertEquals(70523, row.tmdbId)
        assertEquals(2, row.season)
        assertEquals(5, row.episode)
        assertEquals("2024-02-28", row.date)
        assertEquals(4, row.rating)
        assertTrue(row.watched)
        assertTrue(!row.watchlist)
    }

    @Test fun readsSimklJsonBackupFromWatchlistsZipEntry() {
        val json = """{
          "movies": [{"status":"completed","movie":{"title":"Arrival","ids":{"tmdb":329865}}}],
          "shows": [{"status":"watching","show":{"title":"Dark","ids":{"tmdb":70523}}}]
        }"""
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.putNextEntry(ZipEntry("watchlists.json"))
            zip.write(json.toByteArray())
            zip.closeEntry()
        }
        val rows = ExternalImportParser.parseBytes("SimklBackup.zip", output.toByteArray())
        val movie = rows.single { it.title == "Arrival" }
        assertTrue(movie.watched)
        assertEquals(329865, movie.tmdbId)
        assertTrue(rows.none { it.title == "Dark" })
    }

    @Test fun parsesSimklPlanToWatchCsvWithoutMarkingItWatched() {
        val csv = "SIMKL_ID,Title,Type,Year,Watchlist,LastEpWatched,WatchedDate,Rating,TMDB\n" +
            "1,Cowboy Bebop,anime,1998,plan to watch,,,,30991"
        val row = ExternalImportParser.parse("simkl-export.csv", csv).single()
        assertEquals("tv", row.type)
        assertTrue(row.watchlist)
        assertTrue(!row.watched)
    }

    @Test fun preservesExplicitFavoritesFromCsvAndJsonImports() {
        val csv = "Title,Type,Favorite\nArrival,Movie,true"
        val csvRow = ExternalImportParser.parse("moviebase.csv", csv).single()
        val json = """[{"title":"Dark","type":"show","favorite":true}]"""
        val jsonRow = ExternalImportParser.parse("simkl-export.json", json).single()
        assertTrue(csvRow.favorite)
        assertTrue(jsonRow.favorite)
        val roundTrip = ExternalImportParser.decode(ExternalImportParser.encode(listOf(jsonRow))).single()
        assertTrue(roundTrip.favorite)
    }

    @Test fun rejectsImpossibleIsoDatesFromImports() {
        val csv = "Date,Name,Year,Letterboxd URI\n2024-02-31,Arrival,2016,https://letterboxd.com/film/arrival/"
        val row = ExternalImportParser.parse("diary.csv", csv).single()
        assertEquals(null, row.date)
    }

    @Test fun validatesDayFirstDatesAndLeapYears() {
        val valid = "Date,Name,Year,Letterboxd URI\n29/02/2024,Arrival,2016,https://letterboxd.com/film/arrival/"
        val invalid = "Date,Name,Year,Letterboxd URI\n29/02/2023,Arrival,2016,https://letterboxd.com/film/arrival/"
        assertEquals("2024-02-29", ExternalImportParser.parse("diary.csv", valid).single().date)
        assertEquals(null, ExternalImportParser.parse("diary.csv", invalid).single().date)
    }
}
