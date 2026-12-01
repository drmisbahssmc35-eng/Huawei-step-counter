package com.progresspal.app.money.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MoneyDao {
    @Query("SELECT * FROM wallets ORDER BY id")
    fun wallets(): Flow<List<Wallet>>

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun categories(): Flow<List<Category>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, id DESC")
    fun txns(): Flow<List<Txn>>

    @Query("SELECT * FROM budgets ORDER BY id")
    fun budgets(): Flow<List<Budget>>

    @Query("SELECT * FROM wallets") suspend fun allWallets(): List<Wallet>
    @Query("SELECT * FROM categories") suspend fun allCategories(): List<Category>
    @Query("SELECT * FROM transactions ORDER BY date, id") suspend fun allTxns(): List<Txn>
    @Query("SELECT * FROM budgets") suspend fun allBudgets(): List<Budget>

    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun txn(id: Long): Txn?
    @Query("SELECT * FROM transactions WHERE transferGroup = :g") suspend fun txnsInGroup(g: String): List<Txn>
    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :catId") suspend fun countForCategory(catId: Long): Int
    @Query("SELECT COALESCE(SUM(CASE WHEN type = 1 THEN amount ELSE -amount END), 0) FROM transactions WHERE walletId = :walletId")
    suspend fun walletTxnSum(walletId: Long): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertWallet(w: Wallet): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertCategory(c: Category): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertTxn(t: Txn): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertBudget(b: Budget): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertWallets(l: List<Wallet>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertCategories(l: List<Category>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertTxns(l: List<Txn>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertBudgets(l: List<Budget>)

    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTxn(id: Long)
    @Query("DELETE FROM transactions WHERE transferGroup = :g") suspend fun deleteGroup(g: String)
    @Query("DELETE FROM transactions WHERE walletId = :id") suspend fun deleteTxnsOfWallet(id: Long)
    @Query("DELETE FROM wallets WHERE id = :id") suspend fun deleteWallet(id: Long)
    @Query("DELETE FROM categories WHERE id = :id") suspend fun deleteCategory(id: Long)
    @Query("DELETE FROM budgets WHERE id = :id") suspend fun deleteBudget(id: Long)
    @Query("DELETE FROM budgets WHERE categoryId = :id") suspend fun deleteBudgetsOfCategory(id: Long)
    @Query("DELETE FROM budgets WHERE walletId = :id") suspend fun deleteBudgetsOfWallet(id: Long)
    @Query("UPDATE categories SET parentId = 0 WHERE parentId = :id") suspend fun detachChildren(id: Long)

    @Query("UPDATE transactions SET type = :type WHERE categoryId = :catId")
    suspend fun setTypeForCategory(catId: Long, type: Int)

    @Query("UPDATE transactions SET categoryId = :to, type = :type WHERE categoryId = :from")
    suspend fun moveCategory(from: Long, to: Long, type: Int)

    @Query("DELETE FROM transactions") suspend fun clearTxns()
    @Query("DELETE FROM wallets") suspend fun clearWallets()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
}
