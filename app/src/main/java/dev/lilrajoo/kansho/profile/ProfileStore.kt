package dev.lilrajoo.kansho.profile

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

// KANSHO -->
data class Profile(val id: String, val name: String, val avatar: String)

/**
 * Profiles are separate database files chosen when the process starts, so switching saves the new
 * active id and restarts the app. The default profile keeps the original database file untouched.
 * Plain SharedPreferences are used on purpose: the database name is needed before DI is up.
 */
class ProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("kansho_profiles", Context.MODE_PRIVATE)

    fun profiles(): List<Profile> {
        val raw = prefs.getString(KEY_LIST, null)
        val parsed = raw?.let {
            runCatching {
                JSONArray(it).let { arr ->
                    (0 until arr.length()).map { i ->
                        arr.getJSONObject(i).let { o -> Profile(o.getString("id"), o.getString("name"), o.getString("avatar")) }
                    }
                }
            }.getOrNull()
        }.orEmpty()
        return if (parsed.any { it.id == DEFAULT_ID }) parsed else listOf(Profile(DEFAULT_ID, "Me", "🙂")) + parsed
    }

    val activeId: String get() = prefs.getString(KEY_ACTIVE, DEFAULT_ID)!!.takeIf { id -> profiles().any { it.id == id } } ?: DEFAULT_ID

    val active: Profile get() = profiles().first { it.id == activeId }

    /** Suffix for per-profile folders; empty for the default profile. */
    val suffix: String get() = if (activeId == DEFAULT_ID) "" else "_$activeId"

    fun databaseName(base: String): String =
        if (activeId == DEFAULT_ID) base else base.replace(".animedb", "_$activeId.animedb")

    fun add(name: String, avatar: String): Profile {
        val profile = Profile(java.util.UUID.randomUUID().toString().take(8), name.trim().ifEmpty { "Profile" }, avatar)
        save(profiles() + profile)
        return profile
    }

    fun update(id: String, name: String, avatar: String) =
        save(profiles().map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }, avatar = avatar) else it })

    /** Removes a non-default, non-active profile and its database files. */
    fun delete(context: Context, id: String) {
        if (id == DEFAULT_ID || id == activeId) return
        save(profiles().filterNot { it.id == id })
        listOf("tachiyomi.animedb", "tachiyomiEncrypted.animedb").forEach {
            context.deleteDatabase(it.replace(".animedb", "_$id.animedb"))
        }
    }

    /** Makes [id] active and restarts the app so the matching database is opened. */
    fun switchTo(context: Context, id: String) {
        if (id == activeId || profiles().none { it.id == id }) return
        prefs.edit().putString(KEY_ACTIVE, id).commit()
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val pending = PendingIntent.getActivity(
            context,
            0,
            launch,
            PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .set(AlarmManager.RTC, System.currentTimeMillis() + 300, pending)
        Runtime.getRuntime().exit(0)
    }

    private fun save(list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("id", it.id).put("name", it.name).put("avatar", it.avatar)) }
        prefs.edit().putString(KEY_LIST, arr.toString()).apply()
    }

    companion object {
        const val DEFAULT_ID = "default"
        private const val KEY_LIST = "profiles"
        private const val KEY_ACTIVE = "active"
        val AVATARS = listOf("🙂", "😎", "🦊", "🐼", "🐱", "🚀", "🎬", "🌸")
    }
}
// <-- KANSHO
