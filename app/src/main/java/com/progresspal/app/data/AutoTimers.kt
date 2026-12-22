package com.progresspal.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * On/off switch per Progress Pal feature: whether opening / using it starts its Simple Time Tracker
 * activity (and Progress Pal's task of the same name) and stops it afterwards. All are on by default.
 */
object AutoTimers {
    data class Feature(val key: String, val title: String, val activity: String, val emoji: String)

    val FEATURES = listOf(
        Feature("quran", "Listening Quran", "Listening Quran", "🎧"),
        Feature("quranlearn", "Quran learning (Rihlatul Arabiyya)", "Learning Quran Course By Rihlatul Arabia", "📖"),
        Feature("lectures", "Islamic Lectures", "Islamic lecture activity", "🎓"),
        Feature("hadith", "Hadith Reading Tracker", "Al Hadith", "📗"),
        Feature("islamic", "Islamic Book Reading Tracker", "Islamic books", "📙"),
        Feature("reading", "Reading Tracker", "Motivational books", "📘"),
        Feature("zikir", "Zikir Tracker", "Zikir / Tasbih", "📿"),
        Feature("ortho", "Orthopaedic Genius", "Study with Orthopaedic Genius", "🦴"),
        Feature("approach", "Ortho Approach Guru", "Approach", "🩻"),
        Feature("arthro", "Arthroscopy Master", "Arthroscopy", "🔬"),
        Feature("watch", "Vinay Watch Tracker", "Dr. Vinay Sing Video", "🎬"),
        Feature("sleep", "Sleep alarm (\"I'm awake\")", "Sleep (stops it)", "😴"),
    )

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val state: StateFlow<Map<String, Boolean>> = _state

    fun init(c: Context) {
        if (prefs != null) return
        val p = c.applicationContext.getSharedPreferences("auto_timers", Context.MODE_PRIVATE)
        prefs = p
        _state.value = FEATURES.associate { it.key to p.getBoolean(it.key, true) }
    }

    /** True when [key]'s feature should start and stop its timer by itself. */
    fun on(key: String): Boolean = _state.value[key] ?: true

    fun set(key: String, on: Boolean) {
        prefs?.edit()?.putBoolean(key, on)?.apply()
        _state.value = _state.value + (key to on)
    }

    fun setAll(on: Boolean) = FEATURES.forEach { set(it.key, on) }
}
