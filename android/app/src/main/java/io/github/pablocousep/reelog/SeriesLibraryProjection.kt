package io.github.pablocousep.reelog
import org.json.JSONArray
import org.json.JSONObject
data class SeriesLibraryEntry(val key:String,val title:String,val poster:String?,val episodeCount:Int,val pending:Boolean,val watched:Boolean,val favorite:Boolean)
object SeriesLibraryProjection {
 fun entries(data:JSONObject):List<SeriesLibraryEntry>{
  val watchlist=data.optJSONArray("watchlist").stringValues()
  val watched=data.optJSONArray("watched").stringValues()
  val favorites=data.optJSONArray("favorites").stringValues()
  val episodes=data.optJSONObject("eps")?:JSONObject()
  val items=data.optJSONObject("items")?:JSONObject()
  val keys=(watchlist+watched+favorites+episodes.keys().asSequence().toList()).filter{it.matches(Regex("t[0-9]+"))}.distinct()
  return keys.map{key->
   val item=items.optJSONObject(key)?:JSONObject()
   SeriesLibraryEntry(key,item.optString("title").ifBlank{key},item.optString("poster").takeIf{it.isNotBlank()},episodes.optJSONObject(key)?.length()?:0,key in watchlist,key in watched,key in favorites)
  }.sortedWith(compareByDescending<SeriesLibraryEntry>{it.episodeCount}.thenBy{it.title.lowercase()})
 }
 private fun JSONArray?.stringValues():List<String> = if(this==null) emptyList() else (0 until length()).map{optString(it)}.filter{it.isNotBlank()}
}
