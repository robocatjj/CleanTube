package com.cleantube.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("cleantube_prefs", Context.MODE_PRIVATE)

    var bgAudioEnabled: Boolean
        get() = prefs.getBoolean("bg_audio", true)
        set(value) = prefs.edit().putBoolean("bg_audio", value).apply()

    var pipEnabled: Boolean
        get() = prefs.getBoolean("pip_enabled", true)
        set(value) = prefs.edit().putBoolean("pip_enabled", value).apply()

    var hideShorts: Boolean
        get() = prefs.getBoolean("hide_shorts", true)
        set(value) = prefs.edit().putBoolean("hide_shorts", value).apply()

    var sponsorBlockEnabled: Boolean
        get() = prefs.getBoolean("sponsor_block", true)
        set(value) = prefs.edit().putBoolean("sponsor_block", value).apply()

    var defaultQuality: String
        get() = prefs.getString("default_quality", "1080p") ?: "1080p"
        set(value) = prefs.edit().putString("default_quality", value).apply()

    var themeMode: String
        get() = prefs.getString("theme_mode", "cream") ?: "cream"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    var lastUpdateCheckMs: Long
        get() = prefs.getLong("last_update_check_ms", 0L)
        set(value) = prefs.edit().putLong("last_update_check_ms", value).apply()

    var dismissedUpdateVersion: String
        get() = prefs.getString("dismissed_update_version", "") ?: ""
        set(value) = prefs.edit().putString("dismissed_update_version", value).apply()

    fun getRecentSearches(): List<String> {
        val raw = prefs.getString("recent_searches", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }

    fun addRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val updated = (listOf(clean) + getRecentSearches().filterNot { it.equals(clean, ignoreCase = true) }).take(8)
        val arr = JSONArray(updated)
        prefs.edit().putString("recent_searches", arr.toString()).apply()
    }

    fun getLocalHistory(): List<VideoItem> {
        val raw = prefs.getString("local_history", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                VideoItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    channelName = o.optString("channelName"),
                    channelId = o.optString("channelId"),
                    thumbnailUrl = o.optString("thumbnailUrl"),
                    durationText = o.optString("durationText"),
                    durationSec = o.optInt("durationSec"),
                    viewsText = o.optString("viewsText"),
                    dateText = o.optString("dateText"),
                    isLive = o.optBoolean("isLive"),
                    isShorts = o.optBoolean("isShorts"),
                    channelAvatarUrl = o.optString("channelAvatarUrl")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun addToLocalHistory(video: VideoItem) {
        if (video.id.isBlank()) return
        val updated = (listOf(video) + getLocalHistory().filterNot { it.id == video.id }).take(30)
        val arr = JSONArray()
        updated.forEach { v ->
            arr.put(JSONObject().apply {
                put("id", v.id)
                put("title", v.title)
                put("channelName", v.channelName)
                put("channelId", v.channelId)
                put("thumbnailUrl", v.thumbnailUrl)
                put("durationText", v.durationText)
                put("durationSec", v.durationSec)
                put("viewsText", v.viewsText)
                put("dateText", v.dateText)
                put("isLive", v.isLive)
                put("isShorts", v.isShorts)
                put("channelAvatarUrl", v.channelAvatarUrl)
            })
        }
        prefs.edit().putString("local_history", arr.toString()).apply()
    }

    fun savePlaybackPosition(videoId: String, positionMs: Long) {
        if (videoId.isBlank()) return
        val map = runCatching {
            JSONObject(prefs.getString("playback_positions", "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        map.put(videoId, positionMs)
        if (map.length() > 50) {
            val firstKey = map.keys().next()
            map.remove(firstKey)
        }
        prefs.edit().putString("playback_positions", map.toString()).apply()
    }

    fun getPlaybackPosition(videoId: String): Long {
        if (videoId.isBlank()) return 0L
        return runCatching {
            val map = JSONObject(prefs.getString("playback_positions", "{}") ?: "{}")
            map.optLong(videoId, 0L)
        }.getOrDefault(0L)
    }

    fun clearHistoryAndSearches() {
        prefs.edit()
            .remove("local_history")
            .remove("recent_searches")
            .remove("playback_positions")
            .apply()
    }

    fun saveChannelAvatar(key: String, url: String) {
        if (key.isBlank() || url.isBlank()) return
        val map = runCatching {
            JSONObject(prefs.getString("channel_avatars", "{}") ?: "{}")
        }.getOrDefault(JSONObject())
        map.put(key, url)
        if (map.length() > 200) {
            val firstKey = map.keys().next()
            map.remove(firstKey)
        }
        prefs.edit().putString("channel_avatars", map.toString()).apply()
    }

    fun getAllChannelAvatars(): Map<String, String> {
        val raw = prefs.getString("channel_avatars", null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = HashMap<String, String>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k)
                if (v.isNotBlank()) result[k] = v
            }
            result
        }.getOrDefault(emptyMap())
    }
}
