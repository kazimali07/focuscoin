package com.focuscoin.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking

/** The app's one DataStore: onboarding ([Prefs]) and the app PIN ([PinStore]). */
internal val Context.dataStore by preferencesDataStore(name = "focuscoin_prefs")

class Prefs(context: Context, scope: CoroutineScope) {
    private val store = context.applicationContext.dataStore
    private val onboardingKey = booleanPreferencesKey("onboardingComplete")

    /** Loaded synchronously at construction so the first read is never stale. */
    val onboardingComplete: StateFlow<Boolean> = store.data.map { it[onboardingKey] ?: false }
        .stateIn(scope, SharingStarted.Eagerly, runBlocking { store.data.first()[onboardingKey] ?: false })

    suspend fun setOnboardingComplete(value: Boolean) {
        store.edit { it[onboardingKey] = value }
    }
}
