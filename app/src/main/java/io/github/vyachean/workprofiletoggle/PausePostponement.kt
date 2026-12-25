package io.github.vyachean.workprofiletoggle

import java.time.Instant

private const val PREF_POSTPONEMENT_PAUSE_AT = "schedule_postponed_pause_at"
internal const val PREF_POSTPONEMENT_UNTIL = "schedule_postponed_until"
private const val PREF_POSTPONEMENT_SKIPPED = "schedule_postponed_skipped"

/**
 * One scheduled pause moved to a later time. The saved schedule stays as it is.
 *
 * @param pauseAt the pause as the schedule planned it
 * @param until when the profile is paused instead
 * @param skipped the user asked not to pause today, so [until] is the end of that day
 */
internal data class PausePostponement(
    val pauseAt: Instant,
    val until: Instant,
    val skipped: Boolean,
)

internal class PausePostponementStore(
    private val keyValueStore: KeyValueStore,
) {
    fun load(): PausePostponement? {
        val pauseAt = keyValueStore.getString(PREF_POSTPONEMENT_PAUSE_AT)?.toLongOrNull() ?: return null
        val until = keyValueStore.getString(PREF_POSTPONEMENT_UNTIL)?.toLongOrNull() ?: return null
        return PausePostponement(
            pauseAt = Instant.ofEpochMilli(pauseAt),
            until = Instant.ofEpochMilli(until),
            skipped = keyValueStore.getBoolean(PREF_POSTPONEMENT_SKIPPED, false),
        )
    }

    fun save(postponement: PausePostponement) {
        keyValueStore.edit {
            putString(PREF_POSTPONEMENT_PAUSE_AT, postponement.pauseAt.toEpochMilli().toString())
            putString(PREF_POSTPONEMENT_UNTIL, postponement.until.toEpochMilli().toString())
            putBoolean(PREF_POSTPONEMENT_SKIPPED, postponement.skipped)
        }
    }

    fun clear() {
        keyValueStore.edit {
            remove(PREF_POSTPONEMENT_PAUSE_AT)
            remove(PREF_POSTPONEMENT_UNTIL)
            remove(PREF_POSTPONEMENT_SKIPPED)
        }
    }
}
