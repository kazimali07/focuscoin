package com.focuscoin.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.focuscoin.app.domain.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The optional app PIN (SPEC 14.5 P1, P4; 14.6). Only a salted PBKDF2-HMAC-SHA256 hash, its salt and its
 * iteration count are stored, with the wrong-entry count and the end of the current wait, in [store]
 * (the app's DataStore). The PIN itself is never stored, logged or kept after a call returns.
 *
 * [iterations] is used for new hashes (100,000 in the app, lower in tests); a stored hash is checked with
 * the count it was made with.
 */
class PinStore(
    private val store: DataStore<Preferences>,
    private val clock: Clock,
    private val iterations: Int = APP_ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
) {
    sealed interface Result {
        data object Ok : Result
        data object Wrong : Result

        /** Too many wrong entries: no entry is checked before [untilMillis]. */
        data class Wait(val untilMillis: Long) : Result
    }

    private val mutex = Mutex()

    // Loaded eagerly so the first read at process start is never stale (P2).
    private val initial: Preferences = runBlocking { store.data.first() }
    private val _isSet = MutableStateFlow(initial[HASH] != null)
    private val _waitUntil = MutableStateFlow(initial[WAIT_UNTIL] ?: 0L)

    /** True while a PIN is set. Updated before [set], [replace] and [clear] return. */
    val isSet: StateFlow<Boolean> = _isSet.asStateFlow()

    /** The stored end of the current wait (0 when none), whether or not it has passed. */
    val waitUntil: StateFlow<Long> = _waitUntil.asStateFlow()

    /** The end of the wait still running now, or null. */
    fun waitingUntil(): Long? = _waitUntil.value.takeIf { isWaiting(it, clock.now()) }

    /** Sets the first PIN. Refused (false) when a PIN is already set or [pin] is not 4 digits. */
    suspend fun set(pin: String): Boolean = mutex.withLock {
        if (!isValid(pin) || store.data.first()[HASH] != null) return false
        write(pin)
        true
    }

    /**
     * Replaces the PIN with [newPin] and clears the wrong count and any wait. Only for callers that have
     * just verified the old PIN or accepted a registered coin (P5).
     */
    suspend fun replace(newPin: String): Boolean = mutex.withLock {
        if (!isValid(newPin)) return false
        write(newPin)
        true
    }

    /** Removes the PIN, the wrong count and any wait. Only after the PIN was just verified (or a debug reset). */
    suspend fun clear() = mutex.withLock {
        store.edit { it.removeAll(HASH, SALT, ITERATIONS, WRONG, WAIT_UNTIL) }
        _isSet.value = false
        _waitUntil.value = 0L
    }

    /**
     * Checks [pin] (P4). During a wait nothing is checked or counted. The right PIN clears the count; each
     * wrong entry adds one, and from the [FREE_ATTEMPTS] + 1st on it also starts a [WAIT_MS] wait.
     */
    suspend fun verify(pin: String): Result = mutex.withLock {
        val prefs = store.data.first()
        val now = clock.now()
        val until = prefs[WAIT_UNTIL] ?: 0L
        if (isWaiting(until, now)) return Result.Wait(until)
        val hash = prefs[HASH] ?: return Result.Wrong
        val salt = prefs[SALT] ?: return Result.Wrong
        val rounds = prefs[ITERATIONS] ?: iterations
        val matches = isValid(pin) && withContext(Dispatchers.Default) {
            MessageDigest.isEqual(derive(pin, decode(salt), rounds), decode(hash))
        }
        if (matches) {
            store.edit { it.removeAll(WRONG, WAIT_UNTIL) }
            _waitUntil.value = 0L
            return Result.Ok
        }
        val wrong = (prefs[WRONG] ?: 0) + 1
        if (wrong > FREE_ATTEMPTS) {
            val waitEnd = now + WAIT_MS
            store.edit {
                it[WRONG] = wrong
                it[WAIT_UNTIL] = waitEnd
            }
            _waitUntil.value = waitEnd
            return Result.Wait(waitEnd)
        }
        store.edit { it[WRONG] = wrong }
        Result.Wrong
    }

    /** Wrong entries in a row, as stored. */
    suspend fun wrongCount(): Int = store.data.first()[WRONG] ?: 0

    private suspend fun write(pin: String) {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = withContext(Dispatchers.Default) { derive(pin, salt, iterations) }
        store.edit {
            it[HASH] = encode(hash)
            it[SALT] = encode(salt)
            it[ITERATIONS] = iterations
            it.remove(WRONG)
            it.remove(WAIT_UNTIL)
        }
        _isSet.value = true
        _waitUntil.value = 0L
    }

    /** A wait counts only while it lies within [WAIT_MS] of now, so a clock set backwards cannot extend it. */
    private fun isWaiting(until: Long, now: Long) = until > now && until - now <= WAIT_MS

    private fun androidx.datastore.preferences.core.MutablePreferences.removeAll(vararg keys: Preferences.Key<*>) =
        keys.forEach { remove(it) }

    companion object {
        const val APP_ITERATIONS = 100_000
        const val PIN_LENGTH = 4

        /** Wrong entries in a row that cost nothing; the next one and every one after it starts a wait (P4). */
        const val FREE_ATTEMPTS = 4
        const val WAIT_MS = 30_000L

        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256

        private val HASH = stringPreferencesKey("pin_hash")
        private val SALT = stringPreferencesKey("pin_salt")
        private val ITERATIONS = intPreferencesKey("pin_iterations")
        private val WRONG = intPreferencesKey("pin_wrong_count")
        private val WAIT_UNTIL = longPreferencesKey("pin_wait_until")

        fun isValid(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

        private fun derive(pin: String, salt: ByteArray, rounds: Int): ByteArray {
            val chars = pin.toCharArray()
            val spec = PBEKeySpec(chars, salt, rounds, HASH_BITS)
            try {
                return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
                chars.fill('\u0000')
            }
        }

        private fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
        private fun decode(text: String): ByteArray = Base64.getDecoder().decode(text)
    }
}
