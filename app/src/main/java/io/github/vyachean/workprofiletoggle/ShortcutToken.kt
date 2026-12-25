package io.github.vyachean.workprofiletoggle

import java.util.UUID

private const val PREF_SHORTCUT_TOKEN = "shortcut_token"

/**
 * Secret carried by shortcuts this app creates. The shortcut activity is exported for
 * automation apps, so without it any installed app could pause or resume the work profile.
 */
internal class ShortcutToken(
    private val keyValueStore: KeyValueStore,
) {
    fun value(): String = synchronized(lock) {
        keyValueStore.getString(PREF_SHORTCUT_TOKEN) ?: UUID.randomUUID().toString().also { token ->
            keyValueStore.edit { putString(PREF_SHORTCUT_TOKEN, token) }
        }
    }

    fun matches(candidate: String?): Boolean = candidate != null && candidate == value()

    private companion object {
        val lock = Any()
    }
}
