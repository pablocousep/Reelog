package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PersonFilmographyTest {
    @Test
    fun actingFiltersUnsupportedRowsAndDeduplicatesByMediaKey() {
        val rows = JSONArray()
            .put(JSONObject().put("media_type", "tv").put("id", 1).put("name", "Low popularity")
                .put("poster_path", "/one.jpg").put("popularity", 5).put("character", "Old role"))
            .put(JSONObject().put("media_type", "movie").put("id", 2).put("title", "Film")
                .put("poster_path", "/film.jpg").put("popularity", 8).put("character", "Self"))
            .put(JSONObject().put("media_type", "tv").put("id", 1).put("name", "High popularity")
                .put("poster_path", "/two.jpg").put("popularity", 12).put("character", "New role"))
            .put(JSONObject().put("media_type", "tv").put("id", 3).put("name", "News")
                .put("poster_path", "/news.jpg").put("genre_ids", JSONArray(listOf(10763))))
            .put(JSONObject().put("media_type", "person").put("id", 4).put("name", "Person")
                .put("poster_path", "/person.jpg"))
            .put(JSONObject().put("media_type", "movie").put("id", 5).put("title", "No poster"))
            .put(JSONObject().put("media_type", "tv").put("id", 6).put("name", "Talk")
                .put("poster_path", "/talk.jpg").put("genre_ids", JSONArray(listOf(10767))))

        val credits = PersonFilmography.acting(rows)

        assertEquals(listOf("t1", "m2"), credits.map { it.media.key })
        assertEquals("High popularity", credits.first().media.title)
        assertEquals("New role", credits.first().role)
    }

    @Test
    fun directingIncludesDirectorsCreatorsAndDirectingDepartmentOnly() {
        val rows = JSONArray()
            .put(JSONObject().put("media_type", "movie").put("id", 1).put("title", "Directed")
                .put("poster_path", "/a.jpg").put("job", "Director"))
            .put(JSONObject().put("media_type", "tv").put("id", 2).put("name", "Created")
                .put("poster_path", "/b.jpg").put("job", "Creator"))
            .put(JSONObject().put("media_type", "movie").put("id", 3).put("title", "Other directing")
                .put("poster_path", "/c.jpg").put("department", "Directing").put("job", "Editor"))
            .put(JSONObject().put("media_type", "movie").put("id", 4).put("title", "Produced")
                .put("poster_path", "/d.jpg").put("department", "Production").put("job", "Producer"))

        val credits = PersonFilmography.directing(rows)

        assertEquals(setOf("m1", "t2", "m3"), credits.map { it.media.key }.toSet())
        assertEquals("Director", credits.first { it.media.key == "m1" }.role)
        assertEquals("Editor", credits.first { it.media.key == "m3" }.role)
    }

    @Test
    fun emptyCreditsReturnAnEmptyList() {
        assertTrue(PersonFilmography.acting(null).isEmpty())
        assertTrue(PersonFilmography.directing(JSONArray()).isEmpty())
    }
}
