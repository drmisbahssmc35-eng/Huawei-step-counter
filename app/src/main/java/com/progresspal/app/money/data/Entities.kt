package com.progresspal.app.money.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object TxType {
    const val EXPENSE = 0
    const val INCOME = 1
}

/** Category group: normal income/expense, debt & loan, or wallet transfer. */
object CatGroup {
    const val NORMAL = 0
    const val DEBT_LOAN = 1
    const val TRANSFER = 2
}

@Entity(tableName = "wallets")
data class Wallet(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String = "👛",
    val currency: String = "BDT",
    /** How many base-currency units one unit of this wallet's currency is worth. */
    val rateToBase: Double = 1.0,
    val initialBalance: Double = 0.0,
    val excludeFromTotal: Boolean = false,
    val archived: Boolean = false,
)

@Entity(tableName = "categories")
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
    val type: Int,
    val groupKind: Int = CatGroup.NORMAL,
    val parentId: Long = 0,
    /** Transactions in this category still change wallet balances but are left out of income/expense reports. */
    @ColumnInfo(defaultValue = "0") val excludeFromReport: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [Index("walletId"), Index("categoryId"), Index("date")]
)
data class Txn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Always positive; [type] gives the direction. */
    val amount: Double,
    val type: Int,
    val categoryId: Long,
    val walletId: Long,
    /** LocalDate.toEpochDay() */
    val date: Long,
    val note: String = "",
    val excludeFromReport: Boolean = false,
    val transferGroup: String? = null,
)

@Entity(tableName = "budgets")
data class Budget(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** 0 = all expenses */
    val categoryId: Long = 0,
    /** 0 = all wallets included in total */
    val walletId: Long = 0,
    val amount: Double,
)
