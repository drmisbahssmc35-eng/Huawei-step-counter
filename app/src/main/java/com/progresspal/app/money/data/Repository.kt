package com.progresspal.app.money.data

import androidx.room.withTransaction
import java.util.UUID

data class WalletSetting(val exclude: Boolean, val rate: Double)

class Repository(private val db: AppDatabase) {
    val dao = db.dao()
    val wallets = dao.wallets()
    val categories = dao.categories()
    val txns = dao.txns()
    val budgets = dao.budgets()

    suspend fun seedIfEmpty() {
        db.withTransaction {
            if (dao.allCategories().isEmpty()) dao.insertCategories(Defaults.categories())
            if (dao.allWallets().isEmpty()) dao.upsertWallet(Wallet(name = "Cash", icon = "💵"))
        }
    }

    suspend fun txn(id: Long) = dao.txn(id)
    suspend fun group(g: String) = dao.txnsInGroup(g)

    suspend fun saveTxn(t: Txn) = dao.upsertTxn(t)

    suspend fun deleteTxn(t: Txn) {
        val g = t.transferGroup
        if (g != null) dao.deleteGroup(g) else dao.deleteTxn(t.id)
    }

    private suspend fun systemCategory(type: Int, group: Int, name: String, icon: String): Long {
        val found = dao.allCategories().firstOrNull { it.groupKind == group && it.type == type }
        return found?.id ?: dao.upsertCategory(Category(name = name, icon = icon, type = type, groupKind = group))
    }

    suspend fun saveTransfer(
        fromId: Long, toId: Long, amount: Double, received: Double,
        date: Long, note: String, oldGroup: String?
    ) = db.withTransaction {
        if (oldGroup != null) dao.deleteGroup(oldGroup)
        val outCat = systemCategory(TxType.EXPENSE, CatGroup.TRANSFER, "Outgoing transfer", "⬆️")
        val inCat = systemCategory(TxType.INCOME, CatGroup.TRANSFER, "Incoming transfer", "⬇️")
        val g = UUID.randomUUID().toString()
        dao.upsertTxn(Txn(amount = amount, type = TxType.EXPENSE, categoryId = outCat, walletId = fromId, date = date, note = note, transferGroup = g))
        dao.upsertTxn(Txn(amount = received, type = TxType.INCOME, categoryId = inCat, walletId = toId, date = date, note = note, transferGroup = g))
    }

    /**
     * Wallet menu → Transfer money: [amount] leaves [fromId] and arrives in [toId]; both sides can be
     * left out of reports, and an optional [fee] is charged to the sending wallet as "Transfer fee".
     */
    suspend fun transferMoney(fromId: Long, toId: Long, amount: Double, date: Long, note: String, exclude: Boolean, fee: Double) = db.withTransaction {
        val outCat = systemCategory(TxType.EXPENSE, CatGroup.TRANSFER, "Outgoing transfer", "⬆️")
        val inCat = systemCategory(TxType.INCOME, CatGroup.TRANSFER, "Incoming transfer", "⬇️")
        val g = UUID.randomUUID().toString()
        dao.upsertTxn(Txn(amount = amount, type = TxType.EXPENSE, categoryId = outCat, walletId = fromId, date = date, note = note, transferGroup = g, excludeFromReport = exclude))
        dao.upsertTxn(Txn(amount = amount, type = TxType.INCOME, categoryId = inCat, walletId = toId, date = date, note = note, transferGroup = g, excludeFromReport = exclude))
        if (fee > 0) {
            val feeCat = dao.allCategories().firstOrNull { it.type == TxType.EXPENSE && it.name.equals("Transfer fee", true) }?.id
                ?: dao.upsertCategory(Category(name = "Transfer fee", icon = "💸", type = TxType.EXPENSE))
            dao.upsertTxn(Txn(amount = fee, type = TxType.EXPENSE, categoryId = feeCat, walletId = fromId, date = date, note = "Transfer fee" + if (note.isNotBlank()) " · $note" else ""))
        }
    }

    /** Wallet menu → Adjust Balance: adds the difference as an "Adjust Balance" transaction (left out of reports). */
    suspend fun adjustBalance(walletId: Long, current: Double, target: Double) {
        val diff = target - current
        if (kotlin.math.abs(diff) < 0.005) return
        val type = if (diff > 0) TxType.INCOME else TxType.EXPENSE
        val cat = dao.allCategories().firstOrNull { it.type == type && it.name.equals("Adjust Balance", true) }?.id
            ?: dao.upsertCategory(Category(name = "Adjust Balance", icon = "⚖️", type = type))
        dao.upsertTxn(Txn(amount = kotlin.math.abs(diff), type = type, categoryId = cat, walletId = walletId,
            date = java.time.LocalDate.now().toEpochDay(), note = "Balance adjusted", excludeFromReport = true))
    }

    /** Wallet menu → Delete transactions. */
    suspend fun deleteTxns(list: List<Txn>) = db.withTransaction { list.forEach { deleteTxn(it) } }

    /** Saves a wallet; when [currentBalance] is given, the opening balance is set so the wallet shows that balance. */
    suspend fun saveWallet(w: Wallet, currentBalance: Double?): Long {
        val initial = when {
            currentBalance == null -> w.initialBalance
            w.id == 0L -> currentBalance
            else -> currentBalance - dao.walletTxnSum(w.id)
        }
        return dao.upsertWallet(w.copy(initialBalance = initial))
    }

    suspend fun setExcluded(w: Wallet, exclude: Boolean) = dao.upsertWallet(w.copy(excludeFromTotal = exclude))

    suspend fun deleteWallet(id: Long) = db.withTransaction {
        dao.deleteTxnsOfWallet(id)
        dao.deleteBudgetsOfWallet(id)
        dao.deleteWallet(id)
    }

    suspend fun saveCategory(c: Category, oldType: Int?): Long = db.withTransaction {
        val id = dao.upsertCategory(c)
        if (c.id != 0L && oldType != null && oldType != c.type) dao.setTypeForCategory(c.id, c.type)
        id
    }

    suspend fun countForCategory(id: Long) = dao.countForCategory(id)

    suspend fun deleteCategory(id: Long) = db.withTransaction {
        dao.detachChildren(id)
        dao.deleteBudgetsOfCategory(id)
        dao.deleteCategory(id)
    }

    suspend fun mergeCategory(from: Long, to: Category) = db.withTransaction {
        dao.moveCategory(from, to.id, to.type)
        dao.detachChildren(from)
        dao.deleteBudgetsOfCategory(from)
        dao.deleteCategory(from)
    }

    suspend fun saveBudget(b: Budget) = dao.upsertBudget(b)
    suspend fun deleteBudget(id: Long) = dao.deleteBudget(id)

    suspend fun clearAll() = db.withTransaction {
        dao.clearTxns(); dao.clearBudgets(); dao.clearCategories(); dao.clearWallets()
    }

    suspend fun eraseAndReseed() {
        clearAll()
        seedIfEmpty()
    }

    suspend fun snapshot() = Backup.Data(dao.allWallets(), dao.allCategories(), dao.allTxns(), dao.allBudgets())

    suspend fun restore(d: Backup.Data) = db.withTransaction {
        dao.clearTxns(); dao.clearBudgets(); dao.clearCategories(); dao.clearWallets()
        dao.insertWallets(d.wallets)
        dao.insertCategories(d.categories)
        dao.insertTxns(d.txns)
        dao.insertBudgets(d.budgets)
    }

    /** Imports parsed CSV rows. Wallets and categories are matched by name or created. */
    suspend fun importRows(
        rows: List<CsvRow>, replace: Boolean, baseCurrency: String,
        settings: Map<String, WalletSetting> = emptyMap(),
    ): Int = db.withTransaction {
        // wallet settings from before a replace, so a re-import keeps them
        val previous = dao.allWallets().associateBy { it.name.trim().lowercase() }
        if (replace) {
            dao.clearTxns(); dao.clearBudgets(); dao.clearCategories(); dao.clearWallets()
            dao.insertCategories(Defaults.systemCategories())
        }
        val wallets = dao.allWallets().associateBy { it.name.trim().lowercase() }.toMutableMap()
        val cats = dao.allCategories().associateBy { it.name.trim().lowercase() to it.type }.toMutableMap()
        val out = ArrayList<Txn>(rows.size)
        for (r in rows) {
            val wName = r.wallet.trim().ifBlank { "Imported" }
            val wallet = wallets.getOrPut(wName.lowercase()) {
                val key = wName.lowercase()
                val old = previous[key]
                val st = settings[key]
                val w = Wallet(
                    name = wName,
                    icon = old?.icon ?: guessWalletIcon(wName),
                    currency = r.currency.ifBlank { old?.currency ?: baseCurrency },
                    rateToBase = st?.rate ?: old?.rateToBase ?: 1.0,
                    excludeFromTotal = st?.exclude ?: old?.excludeFromTotal ?: false,
                    archived = old?.archived ?: false,
                )
                w.copy(id = dao.upsertWallet(w))
            }
            val cName = r.category.trim().ifBlank { if (r.type == TxType.INCOME) "Other Income" else "Other Expense" }
            val cat = cats.getOrPut(cName.lowercase() to r.type) {
                val c = Category(
                    name = cName, icon = Defaults.guessIcon(cName, r.type), type = r.type,
                    groupKind = Defaults.groupFor(cName)
                )
                c.copy(id = dao.upsertCategory(c))
            }
            out += Txn(
                amount = r.amount, type = r.type, categoryId = cat.id, walletId = wallet.id,
                date = r.date.toEpochDay(), note = r.note.trim(), excludeFromReport = r.exclude
            )
        }
        dao.insertTxns(out)
        out.size
    }

    /**
     * Money Lover sync: imports only the rows of a fresh Money Lover CSV export that are not here yet
     * (same date, amount, direction, wallet, category and note). Returns how many were added.
     */
    suspend fun syncRows(rows: List<CsvRow>, baseCurrency: String): Int {
        val wallets = dao.allWallets().associate { it.id to it.name.trim().lowercase() }
        val cats = dao.allCategories().associate { it.id to it.name.trim().lowercase() }
        fun key(date: Long, amount: Double, type: Int, wallet: String, cat: String, note: String) =
            listOf(date, Math.round(amount * 100), type, wallet.trim().lowercase(), cat.trim().lowercase(), note.trim().lowercase()).joinToString("|")
        val have = HashMap<String, Int>()
        dao.allTxns().forEach { t ->
            val k = key(t.date, t.amount, t.type, wallets[t.walletId].orEmpty(), cats[t.categoryId].orEmpty(), t.note)
            have[k] = (have[k] ?: 0) + 1
        }
        val fresh = rows.filter { r ->
            val wName = r.wallet.trim().ifBlank { "Imported" }
            val cName = r.category.trim().ifBlank { if (r.type == TxType.INCOME) "Other Income" else "Other Expense" }
            val k = key(r.date.toEpochDay(), r.amount, r.type, wName, cName, r.note)
            val n = have[k] ?: 0
            if (n > 0) { have[k] = n - 1; false } else true
        }
        return if (fresh.isEmpty()) 0 else importRows(fresh, replace = false, baseCurrency = baseCurrency)
    }

    private fun guessWalletIcon(name: String): String {
        val n = name.lowercase()
        return when {
            n.contains("bank") || n.contains("ibbl") -> "🏦"
            n.contains("bkash") || n.contains("nagad") || n.contains("cell") || n.contains("mobile") -> "📱"
            n.contains("card") -> "💳"
            n.contains("sadkah") || n.contains("sadaqah") || n.contains("baitul") -> "❤️"
            n.contains("tour") || n.contains("travel") -> "✈️"
            n.contains("suitcase") -> "💼"
            else -> "👛"
        }
    }
}
