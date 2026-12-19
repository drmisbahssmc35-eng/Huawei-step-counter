package com.progresspal.app.data

import java.time.LocalDate

/**
 * Punctuality tasks: the "Go for …" tasks (sleep within 12 AM, hospital within 8:30 AM, IBS Mugda,
 * Ibn Sina Savar on Friday …). A day's score = how many of the ones due that day were done.
 */
fun isPunctualityTask(title: String): Boolean {
    val t = title.trim().lowercase()
    return t.startsWith("go for") || t.startsWith("go to ") || t.contains(" go for ")
}

/** (done, due) on a day. Done = ticked in Progress Pal, or checked in (tracked) in Simple Time Tracker. */
fun punctualityOn(app: AppData, stt: SttCache, d: LocalDate): Pair<Int, Int> {
    val list = dailyTasksFor(app, d).filter { isPunctualityTask(it.task.title) }
    if (list.isEmpty()) return 0 to 0
    val names = stt.activities.associate { it.id to it.name }
    val tracked = stt.days[d.toString()].orEmpty().map { (names[it.activityId] ?: it.activityName ?: "").trim().lowercase() }.toSet() +
        if (d == LocalDate.now()) stt.running.mapNotNull { names[it.id]?.trim()?.lowercase() } else emptyList()
    val done = list.count { it.completed || it.task.title.trim().lowercase() in tracked }
    return done to list.size
}
