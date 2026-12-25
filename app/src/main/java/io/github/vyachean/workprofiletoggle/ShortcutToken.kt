package io.github.vyachean.workprofiletoggle

import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

private const val PREF_SHORTCUT_TOKEN = "shortcut_token"
private const val ALGORITHM = "HmacSHA256"

/**
 * Signs the shortcuts this app creates. The shortcut activity is exported for automation
 * apps, so without it any installed app could pause or resume the work profile. A token is
 * valid for one action on one profile only, because the shortcut picker hands it to the
 * app that asked for the shortcut.
 */
internal class ShortcutToken(
    private val keyValueStore: KeyValueStore,
) {
    fun value(action: QuietModeAction, serialNumber: Long): String {
        val mac = Mac.getInstance(ALGORITHM)
        mac.init(SecretKeySpec(secret().toByteArray(), ALGORITHM))
        return mac.doFinal("${action.name}:$serialNumber".toByteArray())
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    fun matches(action: QuietModeAction, serialNumber: Long, candidate: String?): Boolean {
        if (candidate == null) return false
        return MessageDigest.isEqual(
            candidate.toByteArray(),
            value(action, serialNumber).toByteArray(),
        )
    }

    private fun secret(): String = synchronized(lock) {
        keyValueStore.getString(PREF_SHORTCUT_TOKEN) ?: UUID.randomUUID().toString().also { secret ->
            keyValueStore.edit { putString(PREF_SHORTCUT_TOKEN, secret) }
        }
    }

    private companion object {
        val lock = Any()
    }
}
