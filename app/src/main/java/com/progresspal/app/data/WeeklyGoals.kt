package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.UUID

@Serializable
enum class GoalKind { MINUTES, COUNT }

@Serializable
enum class GoalTarget { PROJECT, TASK, SUBTASK, ACTIVITY, PPT }

/** How a goal's target is named on screen. */
fun GoalTarget.label(): String = if (this == GoalTarget.PPT) "PROJECT PROGRESS" else name

/** A weekly goal on a project, a task or a subtask: e.g. Exercise 15 min a day = 105 min a week, or Fajr 1 a day = 7 a week. */
@Serializable
data class WeeklyGoal(
    val id: String = UUID.randomUUID().toString(),
    val target: GoalTarget,
    val targetId: String,
    val title: String,
    val kind: GoalKind,
    val perDay: Int,
    val perWeek: Int,
    /** Simple Time Tracker activity counted for this goal (null = found by the task's name). */
    val activityId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** An AI comment, kept so it isn't asked again every time the screen opens. */
@Serializable
data class GoalNote(val text: String, val at: Long)

@Serializable
data class WeeklyGoalData(
    val goals: List<WeeklyGoal> = emptyList(),
    /** Manual additions (or corrections, may be negative), key "goalId:yyyy-MM-dd". */
    val manual: Map<String, Int> = emptyMap(),
    /** AI comments, key "week:<weekStart>" or "<goalId>:<weekStart>". */
    val notes: Map<String, GoalNote> = emptyMap(),
)

/**
 * Weekly goals. A week runs from Saturday 12:00 am to Friday 11:59:59 pm. Progress fills itself from
 * the app: ticked tasks (recurring ones per day), ticked subtasks, and time tracked in Simple Time
 * Tracker on the matching activity; anything else can be added by hand.
 */
object WeeklyGoals {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private val _data = MutableStateFlow(WeeklyGoalData())
    val data: StateFlow<WeeklyGoalData> = _data

    /** Items of the Project Progress tracker (projects, tasks, subtasks), re-read when Weekly Goals opens. */
    private val _ppt = MutableStateFlow<List<com.progresspal.app.ppt.Node>>(emptyList())
    val ppt: StateFlow<List<com.progresspal.app.ppt.Node>> = _ppt
    fun refreshPpt(c: Context) { runCatching { com.progresspal.app.ppt.loadPptNodes(c) }.onSuccess { _ppt.value = it } }

    fun init(c: Context) {
        refreshPpt(c)
        if (::file.isInitialized) return
        file = File(c.applicationContext.filesDir, "weekly_goals.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<WeeklyGoalData>(file.readText()) }
    }

    @Synchronized
    private fun update(f: (WeeklyGoalData) -> WeeklyGoalData) {
        val next = f(_data.value); _data.value = next
        if (::file.isInitialized) runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun add(g: WeeklyGoal) = update { it.copy(goals = it.goals + g) }
    fun edit(g: WeeklyGoal) = update { d -> d.copy(goals = d.goals.map { if (it.id == g.id) g else it }) }
    fun delete(id: String) = update { d ->
        d.copy(goals = d.goals.filterNot { it.id == id }, manual = d.manual.filterKeys { !it.startsWith("$id:") }, notes = d.notes.filterKeys { !it.startsWith("$id:") })
    }
    fun addManual(goalId: String, date: LocalDate, delta: Int) = update { d ->
        val k = "$goalId:$date"
        val v = (d.manual[k] ?: 0) + delta
        d.copy(manual = if (v == 0) d.manual - k else d.manual + (k to v))
    }
    fun saveNote(key: String, text: String) = update { it.copy(notes = it.notes + (key to GoalNote(text, System.currentTimeMillis()))) }

    // ---- weeks ----

    /** The Saturday that starts the week of [d]. */
    fun weekStart(d: LocalDate = LocalDate.now()): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.SATURDAY))
    fun days(weekStart: LocalDate): List<LocalDate> = (0..6).map { weekStart.plusDays(it.toLong()) }
    fun weekStartMs(weekStart: LocalDate): Long = weekStart.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun weekEndMs(weekStart: LocalDate): Long = weekStartMs(weekStart.plusDays(7)) - 1

    // ---- progress ----

    private fun taskDone(app: AppData, taskId: String, date: LocalDate): Boolean {
        val k = date.toString()
        if (app.dateCompletions["$taskId:$k"] == true) return true
        if (app.completions.any { it.taskId == taskId && it.date == k && it.completed }) return true
        // One-time overrides of a recurring task ("edit only for this day") count for it too.
        return app.projects.any { p -> p.tasks.any { t -> t.sourceTaskId == taskId && app.completions.any { it.taskId == t.id && it.date == k && it.completed } } }
    }

    private fun subtree(id: String, s: SubtaskData): List<SubTask> {
        val out = mutableListOf<SubTask>()
        var level = s.items.filter { it.parentId == id }
        while (level.isNotEmpty()) { out += level; val ids = level.map { it.id }.toSet(); level = s.items.filter { it.parentId in ids } }
        return out
    }

    private fun onDay(ms: Long?, date: LocalDate) =
        ms != null && java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate() == date

    /** The task ids a goal covers (a project → all its tasks). */
    private fun taskIds(g: WeeklyGoal, app: AppData): List<String> = when (g.target) {
        GoalTarget.PROJECT -> app.projects.firstOrNull { it.id == g.targetId }?.tasks?.filter { it.sourceTaskId == null }?.map { it.id }.orEmpty()
        GoalTarget.TASK -> listOf(g.targetId)
        GoalTarget.SUBTASK, GoalTarget.ACTIVITY, GoalTarget.PPT -> emptyList()
    }

    /** Simple Time Tracker activities counted for a goal. */
    fun activities(g: WeeklyGoal, app: AppData = AppStore.data.value, c: SttCache = SimpleTimeTracker.cache.value): List<SttActivity> {
        g.activityId?.let { id -> return listOfNotNull(c.activities.firstOrNull { it.id == id }) }
        val titles = when (g.target) {
            GoalTarget.SUBTASK, GoalTarget.PPT -> listOf(g.title)
            else -> taskIds(g, app).mapNotNull { id -> app.projects.flatMap { it.tasks }.firstOrNull { it.id == id }?.title }
        }
        val ids = taskIds(g, app).toSet()
        val linked = c.linkedTasks.filterValues { it in ids }.keys
        val names = titles.map { normName(it) }.toSet()
        return c.activities.filter { it.id in linked || normName(it.name) in names }.distinctBy { it.id }
    }

    /** Minutes if the activity's records usually last a few minutes or more (Exercise), a number if they are quick taps (Fajr). */
    fun looksTimed(activityId: Long, c: SttCache = SimpleTimeTracker.cache.value): Boolean {
        val recs = c.days.values.flatten().filter { it.activityId == activityId }
        if (recs.isEmpty()) return true
        return recs.sumOf { it.endedAt - it.startedAt } / recs.size >= 3 * 60_000L
    }

    /** Amount on one day: minutes or count, automatic + manual. */
    fun amount(g: WeeklyGoal, date: LocalDate, d: WeeklyGoalData = _data.value, app: AppData = AppStore.data.value,
               s: SubtaskData = Subtasks.data.value, c: SttCache = SimpleTimeTracker.cache.value): Int {
        if (date.isAfter(LocalDate.now())) return 0
        val auto = when (g.kind) {
            GoalKind.MINUTES -> (activities(g, app, c).sumOf { SimpleTimeTracker.trackedMs(it.id, date, c) } / 60_000L).toInt()
            GoalKind.COUNT -> when {
                g.activityId != null -> {
                    val recs = c.days[date.toString()].orEmpty().count { it.activityId == g.activityId } +
                        if (date == LocalDate.now() && c.running.any { it.id == g.activityId }) 1 else 0
                    // A task paired with the activity: ticking the task counts too (whichever is more that day).
                    maxOf(recs, taskIds(g, app).count { taskDone(app, it, date) })
                }
                g.target == GoalTarget.PPT -> {
                    // Items ticked that day: the item itself, or the subtasks under it (leaves only).
                    val nodes = _ppt.value
                    val id = g.targetId.toLongOrNull()
                    val out = mutableListOf<com.progresspal.app.ppt.Node>()
                    var level = nodes.filter { it.id == id }
                    while (level.isNotEmpty()) { out += level; val ids = level.map { it.id }.toSet(); level = nodes.filter { it.parentId in ids } }
                    val parents = nodes.mapNotNull { it.parentId }.toSet()
                    out.count { it.id !in parents && it.done && onDay(it.doneAt, date) }
                }
                g.target == GoalTarget.SUBTASK -> (subtree(g.targetId, s) + listOfNotNull(s.items.firstOrNull { it.id == g.targetId }))
                    .count { it.done && onDay(it.doneAt, date) }
                else -> taskIds(g, app).count { taskDone(app, it, date) }
            }
        }
        return (auto + (d.manual["${g.id}:$date"] ?: 0)).coerceAtLeast(0)
    }

    fun week(g: WeeklyGoal, weekStart: LocalDate): List<Int> = days(weekStart).map { amount(g, it) }

    /** Amount up to the same moment of the week (for a fair this-week vs last-week comparison). */
    fun sameTimeLastWeek(g: WeeklyGoal, weekStart: LocalDate): Int {
        val todayIdx = (java.time.temporal.ChronoUnit.DAYS.between(weekStart, LocalDate.now())).toInt().coerceIn(0, 6)
        return days(weekStart.minusWeeks(1)).take(todayIdx + 1).sumOf { amount(g, it) }
    }

    fun unit(g: WeeklyGoal, n: Int): String = if (g.kind == GoalKind.MINUTES) mins(n) else "$n"
    fun mins(n: Int): String = if (n >= 60) "${n / 60}h${if (n % 60 > 0) " ${n % 60}m" else ""}" else "${n}m"

    // ---- comments ----

    private fun bn(n: Number): String = n.toString().map { if (it in '0'..'9') "০১২৩৪৫৬৭৮৯"[it - '0'] else it }.joinToString("")

    private fun bnAmount(g: WeeklyGoal, n: Int) =
        if (g.kind == GoalKind.MINUTES) (if (n >= 60) "${bn(n / 60)} ঘণ্টা ${bn(n % 60)} মিনিট" else "${bn(n)} মিনিট") else "${bn(n)} বার"

    /** Short Bangla comment without AI: how this week compares with last week, with a tip. */
    fun localComment(g: WeeklyGoal, ws: LocalDate = weekStart()): String {
        val now = week(g, ws).sum()
        val last = week(g, ws.minusWeeks(1)).sum()
        val sameTime = sameTimeLastWeek(g, ws)
        val daysGone = (java.time.temporal.ChronoUnit.DAYS.between(ws, LocalDate.now()) + 1).toInt().coerceIn(1, 7)
        val expected = g.perWeek * daysGone / 7
        val pct = if (g.perWeek > 0) now * 100 / g.perWeek else 0
        val sb = StringBuilder()
        sb.append("এই সপ্তাহে ${bnAmount(g, now)} (লক্ষ্যের ${bn(pct)}%)। গত সপ্তাহে পুরো সপ্তাহে ছিল ${bnAmount(g, last)}, আর এই সময় পর্যন্ত ছিল ${bnAmount(g, sameTime)}। ")
        when {
            now >= g.perWeek -> sb.append("মাশাআল্লাহ! সাপ্তাহিক লক্ষ্য পূরণ হয়ে গেছে। এই ধারাটা ধরে রাখুন। 🌟")
            now > sameTime && now >= expected -> sb.append("গত সপ্তাহের চেয়ে ভালো যাচ্ছে, আর সময়ের সাথে তাল মিলিয়ে চলছেন। চমৎকার, চালিয়ে যান! 💪")
            now > sameTime -> sb.append("গত সপ্তাহের চেয়ে উন্নতি হয়েছে, তবে লক্ষ্যের হিসেবে এখন ${bnAmount(g, expected)} হওয়ার কথা। প্রতিদিন একটু করে বাড়ান।")
            else -> {
                val left = g.perWeek - now
                val daysLeft = 7 - daysGone + 1
                sb.append("গত সপ্তাহের চেয়ে পিছিয়ে আছেন। বাকি ${bn(daysLeft)} দিনে ${bnAmount(g, left)} করলে লক্ষ্য পূরণ হবে, অর্থাৎ দিনে প্রায় ${bnAmount(g, (left + daysLeft - 1) / daysLeft.coerceAtLeast(1))}। ")
                sb.append("একটা নির্দিষ্ট সময় ঠিক করুন (যেমন আগের কোনো অভ্যাসের ঠিক পরে), ফোনে রিমাইন্ডার দিন, আর ছোট করে শুরু করুন; শুরু করাটাই আসল।")
            }
        }
        return sb.toString()
    }

    /** The numbers sent to the AI for one goal (or all goals when [g] is null). */
    fun summaryJson(g: WeeklyGoal?, ws: LocalDate = weekStart()): String {
        val goals = if (g != null) listOf(g) else _data.value.goals
        val daysGone = (java.time.temporal.ChronoUnit.DAYS.between(ws, LocalDate.now()) + 1).toInt().coerceIn(1, 7)
        val names = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
        return buildString {
            append("{\"week\":\"${ws} (Sat) to ${ws.plusDays(6)} (Fri)\",\"days_passed_this_week\":$daysGone,\"goals\":[")
            goals.forEachIndexed { i, x ->
                if (i > 0) append(',')
                val tw = week(x, ws); val lw = week(x, ws.minusWeeks(1)); val pw = week(x, ws.minusWeeks(2))
                append("{\"name\":${Json.encodeToString(x.title)},\"unit\":\"${if (x.kind == GoalKind.MINUTES) "minutes" else "times"}\",")
                append("\"goal_per_day\":${x.perDay},\"goal_per_week\":${x.perWeek},")
                append("\"this_week_by_day\":{${names.indices.take(daysGone).joinToString(",") { "\"${names[it]}\":${tw[it]}" }}},")
                append("\"this_week_total\":${tw.sum()},\"last_week_same_days\":${lw.take(daysGone).sum()},")
                append("\"last_week_by_day\":{${names.indices.joinToString(",") { "\"${names[it]}\":${lw[it]}" }}},")
                append("\"last_week_total\":${lw.sum()},\"two_weeks_ago_total\":${pw.sum()}}")
            }
            append("]}")
        }
    }
}
