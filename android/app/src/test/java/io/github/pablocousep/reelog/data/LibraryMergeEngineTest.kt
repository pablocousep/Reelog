package io.github.pablocousep.reelog.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryMergeEngineTest {
    private fun ids(array: JSONArray?): Set<String> =
        if (array == null) emptySet() else (0 until array.length()).map { array.optString(it) }.toSet()

    private fun objects(array: JSONArray?): Map<String, JSONObject> {
        if (array == null) return emptyMap()
        return (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            .associateBy { it.optString("id") }
    }


    @Test fun firstLoginCombinesGuestLibraryWithoutOverwritingAccountConflicts() {
        val guest = JSONObject()
            .put("watchlist", JSONArray(listOf("m1", "m2")))
            .put("watched", JSONArray(listOf("t3")))
            .put("ratings", JSONObject().put("m1", 2).put("m2", 4))
            .put("diary", JSONArray().put(JSONObject().put("id", "guest-event").put("k", "m1").put("note", "local")))
        val account = JSONObject()
            .put("watchlist", JSONArray(listOf("m4")))
            .put("watched", JSONArray(listOf("m1")))
            .put("ratings", JSONObject().put("m1", 5).put("t9", 3))
            .put("diary", JSONArray().put(JSONObject().put("id", "account-event").put("k", "t9").put("note", "cloud")))

        val merged = LibraryMergeEngine.mergeGuestIntoAccount(guest, account)

        assertEquals(setOf("m2", "m4"), ids(merged.optJSONArray("watchlist")))
        assertEquals(setOf("m1", "t3"), ids(merged.optJSONArray("watched")))
        val ratings = merged.optJSONObject("ratings")!!
        assertEquals(5, ratings.optInt("m1"))
        assertEquals(4, ratings.optInt("m2"))
        assertEquals(3, ratings.optInt("t9"))
        assertEquals(setOf("guest-event", "account-event"), objects(merged.optJSONArray("diary")).keys)
    }

    @Test fun mergesSetAdditionsAndRemovalsWithCloudOnlyChanges() {
        val base = JSONObject()
            .put("watchlist", JSONArray(listOf("m1")))
            .put("watched", JSONArray(listOf("m2")))
            .put("favorites", JSONArray())
        val local = JSONObject()
            .put("watchlist", JSONArray())
            .put("watched", JSONArray(listOf("m2", "m1")))
            .put("favorites", JSONArray(listOf("t9")))
        val cloud = JSONObject()
            .put("watchlist", JSONArray(listOf("m1", "m3")))
            .put("watched", JSONArray(listOf("m2")))
            .put("favorites", JSONArray(listOf("t8")))

        val merged = LibraryMergeEngine.merge(local, cloud, base)

        assertEquals(setOf("m3"), ids(merged.optJSONArray("watchlist")))
        assertEquals(setOf("m1", "m2"), ids(merged.optJSONArray("watched")))
        assertEquals(setOf("t8", "t9"), ids(merged.optJSONArray("favorites")))
    }

    @Test fun localWinsSameKeyConflictsButCloudOnlyMapChangesSurvive() {
        val base = JSONObject().put("ratings",
            JSONObject().put("m1", 3).put("m2", 4))
        val local = JSONObject().put("ratings", JSONObject().put("m1", 5))
        val cloud = JSONObject().put("ratings",
            JSONObject().put("m1", 2).put("m2", 4).put("t3", 4))

        val merged = LibraryMergeEngine.merge(local, cloud, base)
        val ratings = merged.optJSONObject("ratings")!!

        assertEquals(5, ratings.optInt("m1"))
        assertFalse(ratings.has("m2"))
        assertEquals(4, ratings.optInt("t3"))
    }

    @Test fun mergesIndependentChangesInsideTheSameCustomList() {
        val base = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("name", "Watch later")
                .put("items", JSONArray(listOf("m1", "m2")))
                .put("tiers", JSONObject().put("m1", "S"))
        ))
        val local = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("name", "My list")
                .put("items", JSONArray(listOf("m2", "m1", "m3")))
                .put("tiers", JSONObject().put("m1", "A").put("m2", "B"))
        ))
        val cloud = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("name", "Watch later")
                .put("items", JSONArray(listOf("m1", "m2", "m4")))
                .put("tiers", JSONObject().put("m1", "S").put("m4", "C"))
        ))

        val merged = LibraryMergeEngine.merge(local, cloud, base)
        val list = merged.optJSONArray("lists")!!.optJSONObject(0)!!
        val items = list.optJSONArray("items")!!

        assertEquals("My list", list.optString("name"))
        assertEquals(listOf("m2", "m1", "m3", "m4"),
            (0 until items.length()).map { items.optString(it) })
        val tiers = list.optJSONObject("tiers")!!
        assertEquals("A", tiers.optString("m1"))
        assertEquals("B", tiers.optString("m2"))
        assertEquals("C", tiers.optString("m4"))
    }

    @Test fun localReorderingDoesNotResurrectAnItemRemovedInTheCloud() {
        val base = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m1", "m2", "m3")))
        ))
        val local = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m2", "m1", "m3")))
        ))
        val cloud = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m1", "m3")))
        ))

        val merged = LibraryMergeEngine.merge(local, cloud, base)
        val items = merged.optJSONArray("lists")!!.optJSONObject(0)!!.optJSONArray("items")!!
        assertEquals(listOf("m1", "m3"), (0 until items.length()).map { items.optString(it) })
    }

    @Test fun listMergeAppliesLocalRemovalWithoutDroppingCloudOnlyMembers() {
        val base = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m1", "m2", "m3")))
        ))
        val local = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m1", "m3")))
        ))
        val cloud = JSONObject().put("lists", JSONArray().put(
            JSONObject().put("id", "l1").put("items", JSONArray(listOf("m1", "m2", "m3", "m4")))
        ))

        val merged = LibraryMergeEngine.merge(local, cloud, base)
        val items = merged.optJSONArray("lists")!!.optJSONObject(0)!!.optJSONArray("items")!!
        assertEquals(listOf("m1", "m3", "m4"),
            (0 until items.length()).map { items.optString(it) })
    }

    @Test fun mergesDiaryAndCustomListsByIdIncludingDeletes() {
        val baseDiary = JSONArray()
            .put(JSONObject().put("id", "v1").put("k", "m1").put("note", "base"))
            .put(JSONObject().put("id", "v-delete").put("k", "m2").put("note", "old"))
        val localDiary = JSONArray()
            .put(JSONObject().put("id", "v1").put("k", "m1").put("note", "local edit"))
            .put(JSONObject().put("id", "v2").put("k", "m1").put("note", "local new"))
        val cloudDiary = JSONArray()
            .put(JSONObject().put("id", "v1").put("k", "m1").put("note", "cloud edit"))
            .put(JSONObject().put("id", "v-delete").put("k", "m2").put("note", "cloud edit"))
            .put(JSONObject().put("id", "v3").put("k", "t3").put("note", "cloud new"))

        val baseLists = JSONArray()
            .put(JSONObject().put("id", "l1").put("name", "base"))
        val localLists = JSONArray()
            .put(JSONObject().put("id", "l1").put("name", "local edit"))
            .put(JSONObject().put("id", "l2").put("name", "local new"))
        val cloudLists = JSONArray()
            .put(JSONObject().put("id", "l1").put("name", "cloud edit"))
            .put(JSONObject().put("id", "l3").put("name", "cloud new"))

        val merged = LibraryMergeEngine.merge(
            JSONObject().put("diary", localDiary).put("lists", localLists),
            JSONObject().put("diary", cloudDiary).put("lists", cloudLists),
            JSONObject().put("diary", baseDiary).put("lists", baseLists)
        )

        val diary = objects(merged.optJSONArray("diary"))
        assertEquals(setOf("v1", "v2", "v3"), diary.keys)
        assertEquals("local edit", diary["v1"]?.optString("note"))
        assertEquals("cloud new", diary["v3"]?.optString("note"))
        val lists = objects(merged.optJSONArray("lists"))
        assertEquals(setOf("l1", "l2", "l3"), lists.keys)
        assertEquals("local edit", lists["l1"]?.optString("name"))
        assertEquals("cloud new", lists["l3"]?.optString("name"))
    }

    @Test fun watchedStateAlwaysWinsOverPendingAfterMerge() {
        val merged = LibraryMergeEngine.merge(
            JSONObject().put("watched", JSONArray(listOf("m1"))).put("watchlist", JSONArray(listOf("m1", "m2"))),
            JSONObject().put("watched", JSONArray(listOf("m1"))).put("watchlist", JSONArray(listOf("m1", "m3"))),
            JSONObject().put("watched", JSONArray()).put("watchlist", JSONArray())
        )
        assertTrue("m1" in ids(merged.optJSONArray("watched")))
        assertFalse("m1" in ids(merged.optJSONArray("watchlist")))
        assertTrue("m3" in ids(merged.optJSONArray("watchlist")))
    }

    @Test fun mergesPreferencesPerKeyAndPreservesCloudOnlyPreferenceChanges() {
        val base = JSONObject().put("prefs",
            JSONObject().put("spoil", false).put("epPoll", true))
        val local = JSONObject().put("prefs",
            JSONObject().put("spoil", true).put("epPoll", true))
        val cloud = JSONObject().put("prefs",
            JSONObject().put("spoil", false).put("epPoll", false).put("other", "cloud"))

        val merged = LibraryMergeEngine.merge(local, cloud, base)
        val prefs = merged.optJSONObject("prefs")!!

        assertEquals(true, prefs.optBoolean("spoil"))
        assertEquals(false, prefs.optBoolean("epPoll"))
        assertEquals("cloud", prefs.optString("other"))
    }

    @Test fun homeLayoutIsAppliedOnlyWhenLocallyChangedFromBase() {
        val base = JSONArray()
            .put(JSONObject().put("id", "hero").put("on", true))
            .put(JSONObject().put("id", "series").put("on", false))
        val localChanged = JSONArray()
            .put(JSONObject().put("id", "series").put("on", true))
            .put(JSONObject().put("id", "hero").put("on", false))
        val cloudChanged = JSONArray()
            .put(JSONObject().put("id", "hero").put("on", true))
            .put(JSONObject().put("id", "movies").put("on", true))

        val localWins = LibraryMergeEngine.merge(
            JSONObject().put("home", localChanged),
            JSONObject().put("home", cloudChanged),
            JSONObject().put("home", base)
        )
        assertEquals(localChanged.toString(), localWins.optJSONArray("home")?.toString())

        val cloudWinsWhenLocalIsUnchanged = LibraryMergeEngine.merge(
            JSONObject().put("home", base),
            JSONObject().put("home", cloudChanged),
            JSONObject().put("home", base)
        )
        assertEquals(cloudChanged.toString(), cloudWinsWhenLocalIsUnchanged.optJSONArray("home")?.toString())
    }

    @Test fun combinesUniqueActivityEventsFromBothDevices() {
        val localEvent = JSONObject().put("k", "m1").put("verb", "watched").put("t", 10)
        val cloudEvent = JSONObject().put("k", "t2").put("verb", "fav").put("t", 20)
        val merged = LibraryMergeEngine.merge(
            JSONObject().put("activity", JSONArray().put(localEvent)),
            JSONObject().put("activity", JSONArray().put(cloudEvent)),
            JSONObject()
        )
        assertEquals(2, merged.optJSONArray("activity")?.length())
    }

    @Test fun mergedActivityRemainsNewestFirstAndDeduplicatesEvents() {
        val newest = JSONObject().put("k", "m4").put("verb", "watched").put("t", 40)
        val middleCloud = JSONObject().put("k", "t2").put("verb", "fav").put("t", 20)
        val middleLocal = JSONObject().put("k", "m3").put("verb", "ep").put("t", 30)
        val oldest = JSONObject().put("k", "m1").put("verb", "added").put("t", 10)

        val merged = LibraryMergeEngine.merge(
            JSONObject().put("activity", JSONArray().put(middleLocal).put(oldest)),
            JSONObject().put("activity", JSONArray().put(newest).put(middleCloud).put(newest)),
            JSONObject()
        )

        val rows = merged.optJSONArray("activity")!!
        assertEquals(4, rows.length())
        assertEquals(listOf(40L, 30L, 20L, 10L),
            (0 until rows.length()).map { rows.optJSONObject(it)!!.optLong("t") })
    }

    @Test fun rebasesEditsMadeDuringSyncWithoutDroppingCloudOnlyChanges() {
        val localBeforeSync = JSONObject()
            .put("watchlist", JSONArray(listOf("m1")))
            .put("ratings", JSONObject().put("m1", 3))
            .put("prefs", JSONObject().put("spoil", false))
        val localChangedDuringSync = JSONObject()
            .put("watchlist", JSONArray(listOf("m1", "m2")))
            .put("ratings", JSONObject().put("m1", 5))
            .put("prefs", JSONObject().put("spoil", true))
        val cloudSnapshotJustSaved = JSONObject()
            .put("watchlist", JSONArray(listOf("m1", "m3")))
            .put("ratings", JSONObject().put("m1", 3).put("t9", 4))
            .put("prefs", JSONObject().put("spoil", false).put("epPoll", false))

        val rebased = LibraryMergeEngine.merge(
            localChangedDuringSync, cloudSnapshotJustSaved, localBeforeSync
        )

        assertEquals(setOf("m1", "m2", "m3"), ids(rebased.optJSONArray("watchlist")))
        assertEquals(5, rebased.optJSONObject("ratings")?.optInt("m1"))
        assertEquals(4, rebased.optJSONObject("ratings")?.optInt("t9"))
        assertEquals(true, rebased.optJSONObject("prefs")?.optBoolean("spoil"))
        assertEquals(false, rebased.optJSONObject("prefs")?.optBoolean("epPoll"))
    }
}
