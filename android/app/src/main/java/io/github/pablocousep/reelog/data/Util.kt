package io.github.pablocousep.reelog.data

import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/* ---------------- Fechas (mismo formato que la web: "2026-12-14" y "2026-12-14T21:30") ---------------- */

val ES: Locale = Locale.forLanguageTag("es-ES")
val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")
private val MES3 = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")
private val DIAS = listOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")

object Dates {
    fun iso(c: Calendar): String = "%04d-%02d-%02d".format(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    fun today(): String = iso(Calendar.getInstance())
    fun plusDays(n: Int): String = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, n) }.let(::iso)
    fun nowStamp(): String {
        val c = Calendar.getInstance()
        return iso(c) + "T%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }
    fun parse(s: String): Calendar? = try {
        val p = s.take(10).split("-")
        Calendar.getInstance().apply { clear(); set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 12, 0) }
    } catch (e: Exception) { null }

    fun stampDay(v: String?): String? = if (v != null && v.length >= 10) v.substring(0, 10) else null

    /** "14 dic 2026" */
    fun short(s: String?): String {
        val c = s?.let(::parse) ?: return ""
        return "${c.get(Calendar.DAY_OF_MONTH)} ${MES3[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}"
    }
    /** "14 dic" (con el año si no es el actual) */
    fun shortW(v: String?): String {
        val c = stampDay(v)?.let(::parse) ?: return ""
        val y = c.get(Calendar.YEAR)
        val s = "${c.get(Calendar.DAY_OF_MONTH)} ${MES3[c.get(Calendar.MONTH)]}"
        return if (y != Calendar.getInstance().get(Calendar.YEAR)) "$s $y" else s
    }
    fun dayNum(s: String): Int = parse(s)?.get(Calendar.DAY_OF_MONTH) ?: 0
    fun monShort(s: String): String = parse(s)?.let { MES3[it.get(Calendar.MONTH)] } ?: ""
    /** "Lun, 14 dic" */
    fun longDate(s: String): String {
        val c = parse(s) ?: return s
        return cap(DIAS[c.get(Calendar.DAY_OF_WEEK) - 1].take(3)) + ", ${c.get(Calendar.DAY_OF_MONTH)} ${MES3[c.get(Calendar.MONTH)]}"
    }
    fun full(s: String): String {
        val c = parse(s) ?: return s
        return "${c.get(Calendar.DAY_OF_MONTH)} de ${MESES[c.get(Calendar.MONTH)]} de ${c.get(Calendar.YEAR)}"
    }
    fun inDays(s: String): String {
        val a = parse(s) ?: return ""
        val b = parse(today())!!
        val n = Math.round((a.timeInMillis - b.timeInMillis) / 864e5).toInt()
        return when (n) { 0 -> "Hoy"; 1 -> "Mañana"; else -> "En $n días" }
    }
    fun hhmm(t: Long = System.currentTimeMillis()): String = SimpleDateFormat("HH:mm", ES).format(Date(t))
    fun isoOf(t: Long): String = iso(Calendar.getInstance().apply { timeInMillis = t })

    fun ago(t: Long): String {
        val x = (System.currentTimeMillis() - t) / 1000.0
        return when {
            x < 90 -> "ahora"
            x < 3600 -> "hace ${Math.round(x / 60)} min"
            x < 86400 -> "hace ${Math.round(x / 3600)} h"
            x < 172800 -> "ayer"
            else -> { val c = Calendar.getInstance().apply { timeInMillis = t }; "${c.get(Calendar.DAY_OF_MONTH)} ${MES3[c.get(Calendar.MONTH)]}" }
        }
    }
    fun dayLabel(t: Long): String {
        val d = isoOf(t)
        if (d == today()) return "Hoy"
        if (d == plusDays(-1)) return "Ayer"
        val c = Calendar.getInstance().apply { timeInMillis = t }
        return if (System.currentTimeMillis() - t < 6 * 864e5) cap(DIAS[c.get(Calendar.DAY_OF_WEEK) - 1])
        else "${c.get(Calendar.DAY_OF_MONTH)} de ${MESES[c.get(Calendar.MONTH)]}"
    }
    fun monthLabel(ym: String): String {
        if (ym.isEmpty()) return "Sin fecha"
        val p = ym.split("-")
        return cap(MESES[p[1].toInt() - 1]) + " de " + p[0]
    }
}

fun isoUtc(t: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(Date(t))

fun cap(s: String) =s.replaceFirstChar { it.uppercase() }

/* ---------------- JSON ---------------- */

fun JSONObject.str(k: String, def: String = ""): String = if (has(k) && !isNull(k)) optString(k, def) else def
fun JSONObject.strOrNull(k: String): String? = if (has(k) && !isNull(k)) optString(k).takeIf { it.isNotEmpty() } else null
fun JSONArray?.strings(): MutableList<String> {
    val out = mutableListOf<String>()
    if (this == null) return out
    for (i in 0 until length()) { val v = opt(i); if (v is String) out.add(v) }
    return out
}
fun JSONArray?.objects(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}
fun jarr(l: Iterable<Any?>): JSONArray = JSONArray().also { a -> l.forEach { a.put(it) } }

/** Copia profunda (JSONObject/JSONArray mutables) */
fun deepCopy(v: Any?): Any? = when (v) {
    is JSONObject -> JSONObject(v.toString())
    is JSONArray -> JSONArray(v.toString())
    else -> v
}

/** Igualdad por contenido (como comparar JSON.stringify en la web, pero sin depender del orden de las claves) */
fun jeq(a: Any?, b: Any?): Boolean {
    val x = if (a == JSONObject.NULL) null else a
    val y = if (b == JSONObject.NULL) null else b
    if (x == null || y == null) return x == null && y == null
    if (x is Number && y is Number) return x.toDouble() == y.toDouble()
    if (x is JSONObject && y is JSONObject) {
        if (x.length() != y.length()) return false
        val it = x.keys()
        while (it.hasNext()) { val k = it.next(); if (!y.has(k) || !jeq(x.opt(k), y.opt(k))) return false }
        return true
    }
    if (x is JSONArray && y is JSONArray) {
        if (x.length() != y.length()) return false
        for (i in 0 until x.length()) if (!jeq(x.opt(i), y.opt(i))) return false
        return true
    }
    return x == y
}

/* ---------------- Red ---------------- */

object Net {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()
}

class HttpError(val status: Int, msg: String, val code: String? = null) : Exception(msg)
