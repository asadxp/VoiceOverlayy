package com.example.voiceoverlay

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

data class Track(val name: String, val uri: Uri)

object Store {
    private const val PREF = "tracks"

    fun load(ctx: Context): MutableList<Track> {
        val s = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString("list", "[]") ?: "[]"
        val arr = JSONArray(s)
        val out = mutableListOf<Track>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out.add(Track(o.getString("n"), Uri.parse(o.getString("u"))))
        }
        return out
    }

    fun save(ctx: Context, list: List<Track>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("n", it.name).put("u", it.uri.toString())) }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().putString("list", arr.toString()).apply()
    }
}
