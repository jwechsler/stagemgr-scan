package org.theaterwit.stagemgrscan.pairing

import android.content.SharedPreferences

/** [KeyValueStorage] over app-private SharedPreferences. Writes are synchronous (`commit`). */
class SharedPreferencesStorage(private val prefs: SharedPreferences) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun getLong(key: String): Long? = if (prefs.contains(key)) prefs.getLong(key, 0L) else null

    override fun putAll(values: Map<String, Any?>) {
        val editor = prefs.edit()
        values.forEach { (key, value) ->
            when (value) {
                null -> editor.remove(key)
                is String -> editor.putString(key, value)
                is Long -> editor.putLong(key, value)
                else -> throw IllegalArgumentException("Unsupported preference type for $key")
            }
        }
        check(editor.commit()) { "Pairing could not be saved" }
    }

    override fun clear() {
        check(prefs.edit().clear().commit()) { "Pairing could not be cleared" }
    }
}
