package com.progresspal.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth

@Serializable
data class AnTask(val title: String = "", val detail: String = "", val `when`: String = "")

@Serializable
data class AnSection(
    val score: Int = 0,
    val trend: String = "same",
    val trend_text: String = "",
    val strengths: List<String> = emptyList(),
    val weaknesses: List<String> = emptyList(),
    val fixes: List<String> = emptyList(),
    val tasks: List<AnTask> = emptyList(),
    val expert_view: String = "",
)

@Serializable
data class AnResult(
    val headline: String = "",
    val productivity: AnSection = AnSection(),
    val finance: AnSection = AnSection(),
    val closing: String = "",
)

@Serializable
data class AnalysisData(
    val result: AnResult? = null,
    val at: Long = 0,
    /** The numbers the last analysis was made from (sent as "previous" next time, for comparison). */
    val summary: String? = null,
    val error: String? = null,
    /** Tasks ticked off on the page ("p0", "f2", …), kept for the current analysis. */
    val done: List<String> = emptyList(),
)

/**
 * বিশ্লেষণ: every hour the app's numbers (time tracked, salat, tasks, plans, projects, study, zikir,
 * and money: income, spending, categories, wallets, budgets, credit card) are summarised and sent to
 * the Progress Pal cloud's AI (edge function bn-analysis), which writes a friendly Bengali analysis
 * from the view of well-known productivity and personal-finance experts.
 */
object Analysis {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private lateinit var file: File
    private lateinit var appContext: Context
    private val _data = MutableStateFlow(AnalysisData())
    val data: StateFlow<AnalysisData> = _data
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    fun init(context: Context) {
        if (::file.isInitialized) return
        appContext = context.applicationContext
        ClaudeAnalysis.init(appContext)
        file = File(appContext.filesDir, "analysis.json")
        if (file.exists()) runCatching { _data.value = json.decodeFromString<AnalysisData>(file.readText()) }
        runCatching { schedule() }
    }

    @Synchronized
    private fun update(f: (AnalysisData) -> AnalysisData) {
        val next = f(_data.value); _data.value = next
        runCatching { file.writeText(json.encodeToString(next)) }
    }

    fun toggleDone(key: String) = update { d -> d.copy(done = if (key in d.done) d.done - key else d.done + key) }

    /** Hourly refresh in the background (needs internet and the Google sign-in). */
    fun schedule() {
        val req = androidx.work.PeriodicWorkRequestBuilder<AnalysisWorker>(1, java.util.concurrent.TimeUnit.HOURS)
            .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
            .build()
        androidx.work.WorkManager.getInstance(appContext).enqueueUniquePeriodicWork("bn-analysis", androidx.work.ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Makes a new analysis unless the last one is younger than [minAgeMs]. Returns an error text or null. */
    suspend fun refresh(minAgeMs: Long = 0): String? = withContext(Dispatchers.IO) {
        if (_busy.value) return@withContext null
        if (System.currentTimeMillis() - _data.value.at < minAgeMs) return@withContext null
        val useClaude = ClaudeAnalysis.hasKey
        if (!useClaude && !Cloud.signedIn) return@withContext "বিশ্লেষণের জন্য Progress Pal-এ Google দিয়ে সাইন ইন করুন".also { e -> update { it.copy(error = e) } }
        _busy.value = true
        try {
            val summary = summary()
            val body = buildJsonObject {
                put("summary", summary)
                _data.value.summary?.let { prev -> runCatching { put("previous", json.parseToJsonElement(prev)) } }
            }.toString()
            val text = if (useClaude) ClaudeAnalysis.analyse(body) else Cloud.callFunction("bn-analysis", body)
            val res = json.decodeFromString<AnResult>(text)
            update { it.copy(result = res, at = System.currentTimeMillis(), summary = summary.toString(), error = null, done = emptyList()) }
            null
        } catch (e: Exception) {
            val m = e.message.orEmpty()
            val msg = when {
                e is com.anthropic.errors.UnauthorizedException -> "Claude API key ঠিক নেই — 🔑 চেপে সঠিক key দিন"
                e is com.anthropic.errors.PermissionDeniedException -> "এই Claude API key দিয়ে Opus 5.5 ব্যবহারের অনুমতি নেই"
                e is com.anthropic.errors.RateLimitException -> "Claude এখন ব্যস্ত — একটু পরে আবার চেষ্টা হবে"
                e is com.anthropic.errors.BadRequestException && m.contains("credit", true) -> "Anthropic অ্যাকাউন্টে ব্যালান্স নেই — console.anthropic.com-এ ক্রেডিট যোগ করুন"
                e is com.anthropic.errors.AnthropicIoException -> "ইন্টারনেট সংযোগ নেই"
                m.contains("Gemini HTTP 503") || m.contains("Gemini HTTP 500") -> "Gemini এখন খুব ব্যস্ত — পরের ঘণ্টায় আবার চেষ্টা হবে (আগের বিশ্লেষণ নিচে দেখানো হলো)"
                m.contains("Gemini HTTP 429") -> "আজকের ফ্রি সীমা শেষ বা Gemini ব্যস্ত — একটু পরে আবার চেষ্টা হবে"
                m.contains("Gemini HTTP 400") && m.contains("API key", true) || m.contains("Gemini HTTP 403") -> "Gemini key ঠিক নেই — 🔑 চেপে সঠিক key দিন"
                m == "refusal" -> "Claude এবার উত্তর দেয়নি — একটু পরে আবার চেষ্টা করুন"
                m.contains("429") || m.contains("rate_limited") -> "AI এখন ব্যস্ত — একটু পরে আবার চেষ্টা হবে"
                m.contains("402") || m.contains("no_credits") -> "Lovable AI ক্রেডিট শেষ — Lovable-এ ক্রেডিট যোগ করুন"
                m.contains("Unable to resolve host", true) -> "ইন্টারনেট সংযোগ নেই"
                else -> "বিশ্লেষণ আনা যায়নি: $m"
            }
            update { it.copy(error = msg) }
            msg
        } finally { _busy.value = false }
    }

    private fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun r1(v: Double) = Math.round(v * 10) / 10.0

    /** The numbers behind the analysis: this week vs last week, today, and money this month vs last. */
    suspend fun summary(): JsonObject {
        val ctx = appContext
        AppStore.init(ctx); Planner.init(ctx); SimpleTimeTracker.init(ctx); Subtasks.init(ctx)
        Zikir.init(ctx); WatchTracker.init(ctx); OrthoExam.init(ctx)
        val today = LocalDate.now()
        val app = AppStore.data.value
        val planner = Planner.data.value
        val stt = SimpleTimeTracker.cache.value

        // Productivity points (salat / tasks / plans) per day, last 14 days.
        val levels = runCatching { productivityEvents(app, planner, stt).byDay() }.getOrDefault(emptyMap())
        fun week(off: Long) = (0..6).map { today.minusDays(it + off) }
        fun pts(ds: List<LocalDate>) = ds.sumOf { levels[it]?.total ?: 0 }
        fun salat(ds: List<LocalDate>) = ds.sumOf { levels[it]?.salat ?: 0 }
        fun tasks(ds: List<LocalDate>) = ds.sumOf { levels[it]?.tasks ?: 0 }
        val thisW = week(0); val lastW = week(7)

        // Time tracked per activity (hours).
        fun hours(ds: List<LocalDate>): Map<String, Double> {
            val names = stt.activities.associate { it.id to it.name }
            val out = HashMap<String, Double>()
            ds.forEach { d -> stt.days[d.toString()].orEmpty().forEach { r ->
                val n = r.activityName ?: names[r.activityId] ?: "Other"
                out[n] = (out[n] ?: 0.0) + (r.endedAt - r.startedAt) / 3_600_000.0
            } }
            return out
        }
        val hThis = hours(thisW); val hLast = hours(lastW)
        val plan = runCatching { planScoreBetween(planner, stt, thisW.last(), today) }.getOrNull()
        val planLast = runCatching { planScoreBetween(planner, stt, lastW.last(), lastW.first()) }.getOrNull()

        val sub = Subtasks.data.value
        val projects = app.projects.filter { it.completedAt == null }
        val now = System.currentTimeMillis()
        val overdue = app.projects.flatMap { it.tasks }.count { !it.completed && (it.deadline ?: Long.MAX_VALUE) < now }

        val z = Zikir.data.value
        val zHour = runCatching { Zikir.perHour(z, null) }.getOrDefault(emptyMap())
        val zThis = zHour.filterKeys { it.toLocalDate() in thisW }.values.sum()
        val zLast = zHour.filterKeys { it.toLocalDate() in lastW }.values.sum()
        val w = WatchTracker.data.value
        val wThis = w.sessions.filter { runCatching { LocalDate.parse(it.date) }.getOrNull() in thisW }.sumOf { it.seconds } / 60
        val wLast = w.sessions.filter { runCatching { LocalDate.parse(it.date) }.getOrNull() in lastW }.sumOf { it.seconds } / 60
        val ans = OrthoExam.answered()
        val aThis = ans.filter { day(it.answeredAt!!) in thisW }
        val aLast = ans.filter { day(it.answeredAt!!) in lastW }

        val productivity = buildJsonObject {
            put("today", today.toString())
            put("points_this_week", pts(thisW)); put("points_last_week", pts(lastW))
            put("points_by_day_last_14", buildJsonArray { (13 downTo 0).forEach { add(JsonPrimitive(levels[today.minusDays(it.toLong())]?.total ?: 0)) } })
            put("salat_done_this_week_of_35", salat(thisW)); put("salat_done_last_week_of_35", salat(lastW))
            put("salat_today_of_5", levels[today]?.salat ?: 0)
            put("tasks_done_this_week", tasks(thisW)); put("tasks_done_last_week", tasks(lastW))
            put("plan_score_this_week_pct", plan?.percent?.let { JsonPrimitive(it) } ?: JsonPrimitive("no plans"))
            put("plan_score_last_week_pct", planLast?.percent?.let { JsonPrimitive(it) } ?: JsonPrimitive("no plans"))
            put("planned_hours_this_week", r1((plan?.plannedMs ?: 0) / 3_600_000.0))
            put("tracked_hours_this_week", r1(hThis.values.sum())); put("tracked_hours_last_week", r1(hLast.values.sum()))
            put("top_activities_hours_this_week", buildJsonObject { hThis.entries.sortedByDescending { it.value }.take(12).forEach { put(it.key, r1(it.value)) } })
            put("top_activities_hours_last_week", buildJsonObject { hLast.entries.sortedByDescending { it.value }.take(12).forEach { put(it.key, r1(it.value)) } })
            put("ongoing_projects", projects.size)
            put("projects_progress_pct", buildJsonObject { projects.take(10).forEach { put(it.name, (it.deepProgress(sub) * 100).toInt()) } })
            put("overdue_tasks", overdue)
            put("zikir_this_week", zThis); put("zikir_last_week", zLast)
            put("video_study_minutes_this_week", wThis); put("video_study_minutes_last_week", wLast)
            put("ortho_mcq_this_week", aThis.size); put("ortho_mcq_correct_pct_this_week", if (aThis.isEmpty()) 0 else aThis.count { it.isCorrect == true } * 100 / aThis.size)
            put("ortho_mcq_last_week", aLast.size)
        }

        val finance = runCatching { financeSummary(ctx) }.getOrElse { buildJsonObject { put("note", "money data unavailable") } }
        return buildJsonObject { put("productivity", productivity); put("finance", finance) }
    }

    private suspend fun financeSummary(ctx: Context): JsonObject {
        val dao = com.progresspal.app.money.data.AppDatabase.get(ctx).dao()
        val txns = dao.allTxns(); val cats = dao.allCategories().associateBy { it.id }; val wallets = dao.allWallets(); val budgets = dao.allBudgets()
        val ym = YearMonth.now(); val prev = ym.minusMonths(1)
        fun inMonth(m: YearMonth) = txns.filter { LocalDate.ofEpochDay(it.date).let { d -> YearMonth.from(d) == m } }
            .filter { t -> !t.excludeFromReport && (cats[t.categoryId]?.let { it.groupKind == com.progresspal.app.money.data.CatGroup.NORMAL && !it.excludeFromReport } ?: true) }
        val cur = inMonth(ym); val last = inMonth(prev)
        val INC = com.progresspal.app.money.data.TxType.INCOME
        fun inc(l: List<com.progresspal.app.money.data.Txn>) = l.filter { it.type == INC }.sumOf { it.amount }
        fun exp(l: List<com.progresspal.app.money.data.Txn>) = l.filter { it.type != INC }.sumOf { it.amount }
        fun byCat(l: List<com.progresspal.app.money.data.Txn>) = l.filter { it.type != INC }.groupBy { cats[it.categoryId]?.name ?: "Other" }
            .mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.take(10)
        val bal = wallets.filter { !it.excludeFromTotal && !it.archived }.associate { w ->
            w.name to (w.initialBalance + txns.filter { it.walletId == w.id }.sumOf { if (it.type == INC) it.amount else -it.amount }) * w.rateToBase
        }
        val day = java.time.LocalDate.now().dayOfMonth
        val card = runCatching {
            com.progresspal.app.money.cards.CreditCards.init(ctx)
            val d = com.progresspal.app.money.cards.CreditCards.data.value
            val st = com.progresspal.app.money.cards.CreditCards.latestStatement(d)
            buildJsonObject {
                com.progresspal.app.money.cards.CreditCards.usedLimit(d)?.let { put("loan_limit_in_use", it.toLong()) }
                d.creditLimit?.let { put("credit_limit", it.toLong()) }
                st?.let { put("total_due", it.totalDue.toLong()); put("min_due", it.minDue.toLong()); put("due_date", it.dueDate) }
            }
        }.getOrNull()
        return buildJsonObject {
            put("currency", "BDT")
            put("day_of_month", day); put("days_in_month", ym.lengthOfMonth())
            put("income_this_month", inc(cur).toLong()); put("spending_this_month", exp(cur).toLong())
            put("income_last_month", inc(last).toLong()); put("spending_last_month", exp(last).toLong())
            put("spending_by_category_this_month", buildJsonObject { byCat(cur).forEach { put(it.key, it.value.toLong()) } })
            put("spending_by_category_last_month", buildJsonObject { byCat(last).forEach { put(it.key, it.value.toLong()) } })
            put("wallet_balances", buildJsonObject { bal.forEach { put(it.key, it.value.toLong()) } })
            put("total_balance", bal.values.sum().toLong())
            put("budgets", buildJsonArray {
                budgets.forEach { b ->
                    val spent = cur.filter { it.type != INC && (b.categoryId == 0L || it.categoryId == b.categoryId || cats[it.categoryId]?.parentId == b.categoryId) && (b.walletId == 0L || it.walletId == b.walletId) }.sumOf { it.amount }
                    add(buildJsonObject { put("category", if (b.categoryId == 0L) "All expenses" else cats[b.categoryId]?.name ?: "?"); put("limit", b.amount.toLong()); put("spent", spent.toLong()) })
                }
            })
            put("transactions_this_month", cur.size)
            card?.let { put("credit_card", it) }
        }
    }
}

/** Hourly: a fresh Bengali analysis. */
class AnalysisWorker(ctx: Context, params: androidx.work.WorkerParameters) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        Cloud.ensureInit(applicationContext); Analysis.init(applicationContext)
        Analysis.refresh(minAgeMs = 50 * 60_000L)
        return Result.success()
    }
}
