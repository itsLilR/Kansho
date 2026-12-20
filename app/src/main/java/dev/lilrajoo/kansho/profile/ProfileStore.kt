package dev.lilrajoo.kansho.profile

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// KANSHO -->
@Serializable
data class Profile(val id: String, val name: String, val avatar: String)

/**
 * Profiles are separate database files chosen when the process starts, so switching saves the new
 * active id and restarts the app. The default profile keeps the original database file untouched.
 * Plain SharedPreferences are used on purpose: the database name is needed before DI is up.
 */
class ProfileStore(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences("kansho_profiles", Context.MODE_PRIVATE),
    )

    fun profiles(): List<Profile> {
        val raw = prefs.getString(KEY_LIST, null)
        val parsed = raw?.let { runCatching { Json.decodeFromString<List<Profile>>(it) }.getOrNull() }.orEmpty()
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
    fun delete(id: String, deleteDatabase: (String) -> Unit) {
        if (id == DEFAULT_ID || id == activeId) return
        save(profiles().filterNot { it.id == id })
        listOf("tachiyomi.animedb", "tachiyomiEncrypted.animedb").forEach {
            deleteDatabase(it.replace(".animedb", "_$id.animedb"))
        }
    }

    /** Removes the files a deleted profile left behind: custom covers/backgrounds and its edits file. */
    fun deleteFiles(context: Context, id: String) {
        if (id == DEFAULT_ID || id == activeId) return
        listOf("covers/custom_$id", "backgrounds/custom_$id").forEach { dir ->
            runCatching { context.getExternalFilesDir(dir)?.deleteRecursively() }
            runCatching { java.io.File(context.filesDir, dir).deleteRecursively() }
        }
        runCatching { java.io.File(context.getExternalFilesDir(null), "edits_$id.json").delete() }
    }

    /** Saves the active id; returns false if [id] is unknown or already active. */
    fun setActive(id: String): Boolean {
        if (id == activeId || profiles().none { it.id == id }) return false
        prefs.edit().putString(KEY_ACTIVE, id).commit()
        return true
    }

    /** Makes [id] active and restarts the app so the matching database is opened. */
    fun switchTo(context: Context, id: String) {
        if (!setActive(id)) return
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
        prefs.edit().putString(KEY_LIST, Json.encodeToString(list)).apply()
    }

    companion object {
        const val DEFAULT_ID = "default"
        private const val KEY_LIST = "profiles"
        private const val KEY_ACTIVE = "active"
        val AVATARS = listOf("🙂", "😎", "🦊", "🐼", "🐱", "🚀", "🎬", "🌸")
    }
}
// <-- KANSHO
