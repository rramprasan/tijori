package com.docvault.feature.security.domain

import java.util.concurrent.TimeUnit

/**
 * App lock settings (section 6).
 * @property lockEnabled ask for biometrics / the device screen lock on start and after [lockTimeout].
 * @property hideInRecents `FLAG_SECURE`: blank preview in recent apps, no screenshots.
 */
data class SecuritySettings(
    val lockEnabled: Boolean = false,
    val lockTimeout: LockTimeout = LockTimeout.DEFAULT,
    val hideInRecents: Boolean = false,
)

/** How long the app may stay in the background before it locks again. */
enum class LockTimeout(val millis: Long) {
    IMMEDIATELY(0),
    ONE_MINUTE(TimeUnit.MINUTES.toMillis(1)),
    FIVE_MINUTES(TimeUnit.MINUTES.toMillis(5)),
    FIFTEEN_MINUTES(TimeUnit.MINUTES.toMillis(15)),
    THIRTY_MINUTES(TimeUnit.MINUTES.toMillis(30)),
    ;

    companion object {
        val DEFAULT = ONE_MINUTE

        fun fromName(name: String?): LockTimeout = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
