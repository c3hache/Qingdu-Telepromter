package cn.qingdu.prompt

import android.content.Context
import androidx.compose.runtime.*
import org.json.JSONObject
import java.util.UUID
import java.util.Locale
import kotlin.math.*

data class Script(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val body: String = "",
    val updated: Long = System.currentTimeMillis(),
    val star: Boolean = false,
    val art: Int = 0,
    val cover: String = ""
) {
    fun name(context:Context) = title.trim().ifEmpty { body.trim().lineSequence().first().take(18).ifEmpty { context.getString(R.string.untitled) } }
    val count by lazy { body.count { !it.isWhitespace() } }
    fun meta(context:Context,speed: Int) = context.getString(R.string.meta, count,clock(ceil(count * 60f / speed)))
}

fun clock(s: Float): String {
    val n = s.toInt().coerceAtLeast(0)
    return String.format(Locale.ROOT, "%02d:%02d", n / 60, n % 60)
}

// Coordinates are fractions of the available reading surface.
data class Frame(val l: Float = 0f, val t: Float = 0f, val r: Float = 1f, val b: Float = 1f) {
    val width get() = r - l
    val height get() = b - t
    fun shift(dx: Float, dy: Float): Frame {
        val x = dx.coerceIn(-l, 1f-r)
        val y = dy.coerceIn(-t, 1f-b)
        return Frame(l+x, t+y, r+x, b+y)
    }
}
data class Prefs(
    val speed: Int = 220, val font: Int = 32, val spacing: Int = 145,
    val delay: Int = 3, val theme: Int = 0, val focus: Int = 34,
    val highlight: Boolean = true, val bold: Boolean = false,
    val flipX: Boolean = false, val flipY: Boolean = false, val loop: Boolean = false,
    val center: Boolean = false, val opacity: Int = 82,
    val portrait: Frame = Frame(), val landscape: Frame = Frame()
)

class Store(context: Context) {
    private val db = context.getSharedPreferences("qingdu", Context.MODE_PRIVATE)
    val covers = Covers(context.applicationContext)
    val scripts = mutableStateListOf<Script>()
    var recent by mutableStateOf(db.getString("recent", ""))
        private set
    var prefs by mutableStateOf(readPrefs())
        private set

    init {
        if (!db.contains("init")) {
            val now = System.currentTimeMillis()
            val samples=listOf(
                R.string.sample1_title to R.string.sample1_body,
                R.string.sample2_title to R.string.sample2_body,
                R.string.sample3_title to R.string.sample3_body,
                R.string.sample4_title to R.string.sample4_body
            )
            samples.forEachIndexed { i, (title, body) ->
                put(Script(title = context.getString(title), body = context.getString(body), updated = now - i * 60000, art = i))
            }
            db.edit().putBoolean("init", true).apply()
        } else {
            db.all.filterKeys { it.startsWith("doc_") }.forEach { (key, value) ->
                val j = JSONObject(value as String)
                scripts.add(Script(key.drop(4), j.getString("title"), j.getString("body"),
                    j.getLong("time"), j.getBoolean("star"), j.getInt("art"), j.optString("cover","")))
            }
        }
        scripts.sortByDescending { it.updated }
    }
    private fun record(s: Script, editor: android.content.SharedPreferences.Editor) {
        val index = scripts.indexOfFirst { it.id == s.id }
        if (index < 0) scripts.add(s) else scripts[index] = s
        editor.putString("doc_" + s.id, JSONObject().apply {
            put("title", s.title); put("body", s.body); put("time", s.updated)
            put("star", s.star); put("art", s.art); put("cover",s.cover)
        }.toString())
    }
    fun put(s:Script) {
        val editor=db.edit()
        record(s,editor)
        editor.apply()
    }
    fun favorite(ids:Set<String>,value:Boolean) {
        val editor=db.edit()
        scripts.filter { it.id in ids && it.star!=value }.forEach { record(it.copy(star=value),editor) }
        editor.apply()
    }
    private fun releaseCover(key:String) {
        // A duplicate may still refer to the same immutable cover.
        if(key.isNotEmpty() && scripts.none { it.cover==key }) covers.remove(key)
    }
    fun changeCover(id:String, key:String="", art:Int?=null) {
        val s=scripts.find { it.id==id }
        if(s==null) { releaseCover(key); return }
        put(s.copy(cover=key,art=art?:s.art))
        releaseCover(s.cover)
    }
    fun remove(ids:Set<String>) {
        val keys=scripts.filter { it.id in ids }.map { it.cover }.toSet()
        scripts.removeAll { it.id in ids }
        val editor=db.edit()
        ids.forEach { editor.remove("doc_$it").remove("pos_$it") }
        if(recent in ids) { recent="";editor.remove("recent") }
        editor.apply()
        keys.forEach(::releaseCover)
    }
    fun progress(id: String) = db.getFloat("pos_$id", 0f)
    fun refreshPrefs() { prefs=readPrefs() }
    fun mark(id: String, p: Float) {
        recent = id
        db.edit().putString("recent", id).putFloat("pos_$id", p).apply()
    }
    private fun frame(key: String) = Frame(db.getFloat(key+"l",0f), db.getFloat(key+"t",0f),
        db.getFloat(key+"r",1f), db.getFloat(key+"b",1f))
    private fun readPrefs() = Prefs(
        db.getInt("speed",220),db.getInt("font",32),db.getInt("spacing",145),
        db.getInt("delay",3),db.getInt("theme",0),db.getInt("focus",34),
        db.getBoolean("highlight",true),db.getBoolean("bold",false),
        db.getBoolean("flipX",false),db.getBoolean("flipY",false),db.getBoolean("loop",false),
        db.getBoolean("center",false),db.getInt("opacity",82),frame("p"),frame("w")
    )
    fun change(p: Prefs) {
        prefs = p
        val e = db.edit().putInt("speed",p.speed).putInt("font",p.font).putInt("spacing",p.spacing)
            .putInt("delay",p.delay).putInt("theme",p.theme).putInt("focus",p.focus)
            .putBoolean("highlight",p.highlight).putBoolean("bold",p.bold)
            .putBoolean("flipX",p.flipX).putBoolean("flipY",p.flipY).putBoolean("loop",p.loop)
            .putBoolean("center",p.center).putInt("opacity",p.opacity)
        for ((key,f) in listOf("p" to p.portrait, "w" to p.landscape)) {
            e.putFloat(key+"l",f.l).putFloat(key+"t",f.t).putFloat(key+"r",f.r).putFloat(key+"b",f.b)
        }
        e.apply()
    }
}
