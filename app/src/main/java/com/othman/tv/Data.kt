package com.othman.tv

import android.app.*
import android.content.*
import androidx.core.app.NotificationCompat
import org.json.*
import java.net.URL

data class Channel(
    val id: String,
    val name: String,
    val url: String,
    val cat: String,
    val logo: String = ""
)

data class Match(
    val id: String,
    val home: String,
    val away: String,
    val league: String,
    val start: Long,
    val hs: Int?,
    val aw: Int?,
    val stream: String?,
    val homeLogo: String = "",
    val awayLogo: String = "",
    val channel: String = ""
) {
    // 0 = LIVE, 1 = قادمة, 2 = انتهت
    val status get() = System.currentTimeMillis().let { if (it < start) 1 else if (it < start + 110 * 60000) 0 else 2 }
}

object Repo {
    /** ضع هنا رابط JSON خاص بك بنفس تنسيق data.json لتحديث المباريات والقنوات دون تحديث التطبيق */
    const val REMOTE_URL = ""
    lateinit var sp: SharedPreferences
    fun init(c: Context) { sp = c.getSharedPreferences("othman", 0) }

    fun favs(): Set<String> = sp.getStringSet("fav", emptySet())!!.toSet()
    fun saveFavs(s: Set<String>) = sp.edit().putStringSet("fav", s).apply()

    fun addChannel(name: String, url: String) {
        val a = JSONArray(sp.getString("custom", "[]"))
        a.put(JSONObject().put("id", "u" + System.nanoTime()).put("name", name).put("url", url).put("cat", "مضافة").put("logo", ""))
        sp.edit().putString("custom", a.toString()).apply()
    }

    fun load(c: Context): Pair<List<Channel>, List<Match>> {
        val txt = try { if (REMOTE_URL.isNotEmpty()) URL(REMOTE_URL).readText() else null } catch (e: Exception) { null }
            ?: c.assets.open("data.json").bufferedReader().readText()
        val j = JSONObject(txt); val now = System.currentTimeMillis()
        val ch = ArrayList<Channel>()
        fun readCh(a: JSONArray) {
            for (i in 0 until a.length()) a.getJSONObject(i).let {
                ch += Channel(
                    it.getString("id"),
                    it.getString("name"),
                    it.getString("url"),
                    it.optString("cat"),
                    it.optString("logo", "")
                )
            }
        }
        readCh(j.getJSONArray("channels")); readCh(JSONArray(sp.getString("custom", "[]")))
        val ms = j.getJSONArray("matches").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map {
            Match(
                it.getString("id"),
                it.getString("home"),
                it.getString("away"),
                it.optString("league"),
                if (it.has("startMs")) it.getLong("startMs") else now + it.getLong("offsetMin") * 60000,
                if (it.has("hs")) it.getInt("hs") else null,
                if (it.has("as")) it.getInt("as") else null,
                it.optString("stream").ifEmpty { null },
                it.optString("homeLogo", ""),
                it.optString("awayLogo", ""),
                it.optString("channel", "")
            )
        }.sortedBy { it.start }
        return ch to ms
    }

    fun remind(c: Context, m: Match): Boolean {
        val t = m.start - 10 * 60000
        if (t < System.currentTimeMillis() || !sp.getBoolean("notif", true)) return false
        val pi = PendingIntent.getBroadcast(c, m.id.hashCode(),
            Intent(c, Rem::class.java).putExtra("t", "${m.home} × ${m.away}").putExtra("id", m.id.hashCode()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        return true
    }
}

class Rem : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(NotificationChannel("m", "المباريات", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(i.getIntExtra("id", 0), NotificationCompat.Builder(c, "m")
            .setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("OTHMAN TV")
            .setContentText("تبدأ المباراة بعد 10 دقائق: " + i.getStringExtra("t"))
            .setContentIntent(open).setAutoCancel(true).build())
    }
}