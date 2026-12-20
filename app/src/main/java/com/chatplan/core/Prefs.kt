package com.chatplan.core

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

val Context.dataStore by preferencesDataStore("settings")

object Prefs {
    val ONBOARDED = booleanPreferencesKey("onboarded")
    val REMIND_MINUTES = intPreferencesKey("remind_minutes")
    val SUGGEST_TENTATIVE = booleanPreferencesKey("suggest_tentative")
    val SYNC_CALENDAR = booleanPreferencesKey("sync_calendar")

    suspend fun remind(ctx: Context) = ctx.dataStore.data.first()[REMIND_MINUTES] ?: 60
    suspend fun suggestTentative(ctx: Context) = ctx.dataStore.data.first()[SUGGEST_TENTATIVE] ?: true
    suspend fun syncCalendar(ctx: Context) = ctx.dataStore.data.first()[SYNC_CALENDAR] ?: false
    suspend fun <T> set(ctx: Context, key: Preferences.Key<T>, value: T) {
        ctx.dataStore.edit { it[key] = value }
    }
}
