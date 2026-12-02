package com.progresspal.app.money.ui

import android.app.Application
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.progresspal.app.money.data.AppDatabase
import com.progresspal.app.money.data.Backup
import com.progresspal.app.money.data.CsvIO
import com.progresspal.app.money.data.DateOrder
import com.progresspal.app.money.data.ImportPreview
import com.progresspal.app.money.data.Repository
import com.progresspal.app.money.data.WalletSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(AppDatabase.get(app))
    private val prefs = app.getSharedPreferences("money_settings", 0)

    val wallets = repo.wallets.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val categories = repo.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val txns = repo.txns.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val budgets = repo.budgets.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** null = Total (all wallets included in total) */
    var selectedWallet by mutableStateOf<Long?>(null)
    var selectedMonth by mutableStateOf(YearMonth.now())
    /** Wallet menu → Select time range: a custom from–to period instead of the month tabs (null = months). */
    var range by mutableStateOf<Pair<java.time.LocalDate, java.time.LocalDate>?>(null)
    /** Wallet menu → View by category (instead of by day). */
    var byCategory by mutableStateOf(false)

    var hideBalance by mutableStateOf(prefs.getBoolean("hide", false))
        private set
    var hideUnusedCategories by mutableStateOf(prefs.getBoolean("hideUnusedCats", false))
        private set
    var baseCurrency by mutableStateOf(prefs.getString("currency", "BDT") ?: "BDT")
        private set

    // import state
    var importText by mutableStateOf<String?>(null)
    var importFileName by mutableStateOf("")
    var importOrder by mutableStateOf(DateOrder.AUTO)
    var importPreview by mutableStateOf<ImportPreview?>(null)
    var busy by mutableStateOf(false)

    init {
        viewModelScope.launch { repo.seedIfEmpty() }
        // Cloud backup: a minute after any change, save everything to the Progress Pal account.
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(repo.wallets, repo.categories, repo.txns, repo.budgets) { a, b, c, d -> listOf(a.size, b.hashCode(), c.hashCode(), d.hashCode()) }
                .drop(1)
                .collect { cloudDirty = true; scheduleCloudBackup() }
        }
        viewModelScope.launch { autoRestoreIfEmpty() }
    }

    // ───── Cloud backup to the Progress Pal Google account ─────
    var cloudStatus by mutableStateOf(prefs.getString("cloud_status", null))
        private set
    private var cloudDirty = false
    private var cloudJob: kotlinx.coroutines.Job? = null

    private fun scheduleCloudBackup() {
        cloudJob?.cancel()
        cloudJob = viewModelScope.launch { kotlinx.coroutines.delay(60_000); backupToCloud(quiet = true) }
    }

    /** Saves wallets, categories, transactions, budgets and the credit card to the cloud. */
    fun backupToCloud(quiet: Boolean = false) = viewModelScope.launch {
        if (!com.progresspal.app.data.Cloud.signedIn) {
            if (!quiet) toast("Sign in to Progress Pal with Google first (Home → account) to back up to the cloud")
            saveCloudStatus("Not backed up — Progress Pal isn't signed in with Google"); return@launch
        }
        val ok = withContext(Dispatchers.IO) {
            val money = Backup.toJson(repo.snapshot())
            val card = runCatching { java.io.File(getApplication<Application>().filesDir, "credit_cards.json").takeIf { it.exists() }?.readText() }.getOrNull()
            com.progresspal.app.data.Cloud.putBackup("money", money) &&
                (card == null || com.progresspal.app.data.Cloud.putBackup("money_card", card))
        }
        val now = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a"))
        if (ok) { cloudDirty = false; saveCloudStatus("☁ Backed up $now") } else saveCloudStatus("Cloud backup failed $now — will retry")
        if (!quiet) toast(if (ok) "Backed up to the cloud" else "Cloud backup failed — check the internet")
        if (!ok) scheduleCloudBackup()
    }

    /** Replaces everything here with the cloud backup. */
    fun restoreFromCloud() = viewModelScope.launch {
        val b = withContext(Dispatchers.IO) { com.progresspal.app.data.Cloud.getBackup("money") }
        if (b == null) { toast("No cloud backup found for this account"); return@launch }
        try {
            val data = Backup.fromJson(b.first)
            repo.restore(data)
            withContext(Dispatchers.IO) {
                com.progresspal.app.data.Cloud.getBackup("money_card")?.let { (card, _) ->
                    java.io.File(getApplication<Application>().filesDir, "credit_cards.json").writeText(card)
                }
            }
            selectedWallet = null
            toast("Restored ${data.txns.size} transactions from the cloud" + " (credit card: reopen Progress Pal to load it)")
        } catch (e: Exception) { toast("Restore failed: ${e.message}") }
    }

    /** A new phone / reinstall: nothing here yet but a cloud backup exists → bring it back. */
    private suspend fun autoRestoreIfEmpty() {
        kotlinx.coroutines.delay(1500)
        if (!com.progresspal.app.data.Cloud.signedIn || prefs.getBoolean("cloud_restored_check", false)) return
        prefs.edit().putBoolean("cloud_restored_check", true).apply()
        val empty = withContext(Dispatchers.IO) { repo.snapshot().txns.isEmpty() }
        if (!empty) return
        val b = withContext(Dispatchers.IO) { com.progresspal.app.data.Cloud.getBackup("money") } ?: return
        runCatching { repo.restore(Backup.fromJson(b.first)) }.onSuccess { toast("Money data restored from your cloud backup") }
    }

    private fun saveCloudStatus(s: String) { cloudStatus = s; prefs.edit().putString("cloud_status", s).apply() }

    fun toggleHide() { hideBalance = !hideBalance; prefs.edit().putBoolean("hide", hideBalance).apply() }
    fun toggleHideUnused() { hideUnusedCategories = !hideUnusedCategories; prefs.edit().putBoolean("hideUnusedCats", hideUnusedCategories).apply() }
    fun setCurrency(c: String) { baseCurrency = c.trim().uppercase().ifBlank { "BDT" }; prefs.edit().putString("currency", baseCurrency).apply() }

    fun launch(block: suspend () -> Unit) = viewModelScope.launch { block() }

    fun toast(msg: String) = Toast.makeText(getApplication(), msg, Toast.LENGTH_LONG).show()

    private val resolver get() = getApplication<Application>().contentResolver

    fun loadCsv(uri: Uri, name: String) = viewModelScope.launch {
        busy = true
        try {
            val text = withContext(Dispatchers.IO) {
                CsvIO.decode(resolver.openInputStream(uri)!!.use { it.readBytes() })
            }
            importText = text
            importFileName = name
            rebuildPreview()
        } catch (e: Exception) {
            toast("Couldn't read file: ${e.message}")
        } finally { busy = false }
    }

    fun rebuildPreview() = viewModelScope.launch {
        val t = importText ?: return@launch
        val order = importOrder
        importPreview = withContext(Dispatchers.Default) { CsvIO.build(t, order) }
    }

    fun doImport(replace: Boolean, settings: Map<String, WalletSetting>, onDone: () -> Unit) = viewModelScope.launch {
        val p = importPreview ?: return@launch
        busy = true
        try {
            val n = repo.importRows(p.rows, replace, baseCurrency, settings)
            toast("Imported $n transactions")
            importText = null; importPreview = null
            selectedWallet = null
            onDone()
        } catch (e: Exception) {
            toast("Import failed: ${e.message}")
        } finally { busy = false }
    }

    fun exportCsv(uri: Uri) = viewModelScope.launch {
        try {
            val text = CsvIO.export(repo.snapshot())
            withContext(Dispatchers.IO) { resolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
            toast("Exported to CSV")
        } catch (e: Exception) { toast("Export failed: ${e.message}") }
    }

    fun backup(uri: Uri) = viewModelScope.launch {
        try {
            val text = Backup.toJson(repo.snapshot())
            withContext(Dispatchers.IO) { resolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
            toast("Backup saved")
        } catch (e: Exception) { toast("Backup failed: ${e.message}") }
    }

    fun restore(uri: Uri) = viewModelScope.launch {
        try {
            val text = withContext(Dispatchers.IO) { resolver.openInputStream(uri)!!.use { String(it.readBytes()) } }
            val data = Backup.fromJson(text)
            repo.restore(data)
            selectedWallet = null
            toast("Restored ${data.txns.size} transactions")
        } catch (e: Exception) { toast("Restore failed: ${e.message}") }
    }

    // ───── Money Lover sync (a Money Lover CSV export linked once, re-read whenever it changes) ─────
    var moneyLoverStatus by mutableStateOf(prefs.getString("ml_status", null))
        private set
    val moneyLoverLinked get() = prefs.getString("ml_uri", null) != null

    fun linkMoneyLover(uri: Uri) {
        runCatching { resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.edit().putString("ml_uri", uri.toString()).remove("ml_sig").apply()
        syncMoneyLover(force = true)
    }

    fun unlinkMoneyLover() {
        prefs.getString("ml_uri", null)?.let { u -> runCatching { resolver.releasePersistableUriPermission(Uri.parse(u), android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        prefs.edit().remove("ml_uri").remove("ml_sig").remove("ml_status").apply()
        moneyLoverStatus = null
    }

    /** Reads the linked export; adds transactions that are new since the last sync. */
    fun syncMoneyLover(force: Boolean = false) = viewModelScope.launch {
        val u = prefs.getString("ml_uri", null) ?: return@launch
        try {
            val bytes = withContext(Dispatchers.IO) { resolver.openInputStream(Uri.parse(u))!!.use { it.readBytes() } }
            val sig = bytes.size.toString() + ":" + bytes.contentHashCode()
            if (!force && sig == prefs.getString("ml_sig", null)) return@launch
            val preview = withContext(Dispatchers.Default) { CsvIO.build(CsvIO.decode(bytes), DateOrder.AUTO) }
            val n = repo.syncRows(preview.rows, baseCurrency)
            val now = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a"))
            val status = "Synced $now · ${if (n == 0) "no new transactions" else "$n new"} (${preview.rows.size} in the export)"
            prefs.edit().putString("ml_sig", sig).putString("ml_status", status).apply()
            moneyLoverStatus = status
            if (n > 0 || force) toast("Money Lover: " + if (n == 0) "already up to date" else "$n new transactions added")
        } catch (e: Exception) {
            moneyLoverStatus = "Couldn't read the Money Lover export: ${e.message}"
        }
    }

    fun eraseAll() = viewModelScope.launch {
        repo.eraseAndReseed(); selectedWallet = null; toast("All data deleted")
    }
}
