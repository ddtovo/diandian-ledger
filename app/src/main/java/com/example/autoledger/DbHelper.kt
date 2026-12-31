package com.example.autoledger

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class RecordItem(
    val id: Long, val amountCents: Long, val direction: String,
    val merchant: String, val note: String, val source: String,
    val category: String, val tag: String, val ledger: String,
    val accountId: Long, val createdAt: Long, val dedupKey: String
)
data class AccountItem(val id: Long, val name: String, val subtitle: String, val balanceCents: Long, val isDefault: Boolean)
data class SubscriptionItem(val id: Long, val name: String, val amountCents: Long, val cycleDays: Int, val nextDateMs: Long, val note: String)
data class MonthSummary(val totalExpense: Long, val totalIncome: Long)
data class CategoryStat(val category: String, val amountCents: Long)
data class DailyStat(val day: Int, val amountCents: Long)
data class MerchantStat(val merchant: String, val amountCents: Long, val count: Int)

class DbHelper(context: Context) : SQLiteOpenHelper(context, "ledger.db", null, 5) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, amount_cents INTEGER NOT NULL, direction TEXT DEFAULT 'expense', merchant TEXT, note TEXT DEFAULT '', source TEXT, category TEXT DEFAULT '其他', tag TEXT DEFAULT '', ledger TEXT DEFAULT '日常账本', account_id INTEGER DEFAULT 1, dedup_key TEXT DEFAULT '', created_at INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, subtitle TEXT DEFAULT '', balance_cents INTEGER DEFAULT 0, is_default INTEGER DEFAULT 0)")
        db.execSQL("CREATE TABLE subscriptions (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, amount_cents INTEGER DEFAULT 0, cycle_days INTEGER DEFAULT 30, next_date_ms INTEGER DEFAULT 0, note TEXT DEFAULT '')")
        db.execSQL("CREATE TABLE custom_categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, direction TEXT DEFAULT 'expense')")
        initDefaultAccounts(db)
        initDefaultSubscriptions(db)
    }

    private fun initDefaultAccounts(db: SQLiteDatabase) {
        val list = listOf(
            Triple("微信", "微信余额", 80941L),
            Triple("招商银行储蓄卡 (0943)", "储蓄卡余额", 3452L),
            Triple("交通银行储蓄卡 (9085)", "储蓄卡余额", 179L),
            Triple("工商银行储蓄卡 (2379)", "储蓄卡余额", 21L),
            Triple("支付宝", "支付宝余额", 0L)
        )
        for ((i, item) in list.withIndex()) {
            db.insert("accounts", null, ContentValues().apply {
                put("name", item.first); put("subtitle", item.second)
                put("balance_cents", item.third); put("is_default", if (i == 0) 1 else 0)
            })
        }
    }

    private fun initDefaultSubscriptions(db: SQLiteDatabase) {
        val now = System.currentTimeMillis()
        val list = listOf(
            SubscriptionItem(0, "视频会员", 2500, 30, now + 86400000L * 10, "月度订阅"),
            SubscriptionItem(0, "云盘会员", 1500, 30, now + 86400000L * 20, "自动续费")
        )
        for (s in list) {
            db.insert("subscriptions", null, ContentValues().apply {
                put("name", s.name); put("amount_cents", s.amountCents)
                put("cycle_days", s.cycleDays); put("next_date_ms", s.nextDateMs); put("note", s.note)
            })
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) try { db.execSQL("ALTER TABLE transactions ADD COLUMN category TEXT DEFAULT '其他'") } catch (_: Exception) {}
        if (oldVersion < 3) {
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN direction TEXT DEFAULT 'expense'") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN note TEXT DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN dedup_key TEXT DEFAULT ''") } catch (_: Exception) {}
        }
        if (oldVersion < 4) {
            try {
                db.execSQL("CREATE TABLE IF NOT EXISTS accounts (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, subtitle TEXT DEFAULT '', balance_cents INTEGER DEFAULT 0, is_default INTEGER DEFAULT 0)")
                initDefaultAccounts(db)
            } catch (_: Exception) {}
        }
        if (oldVersion < 5) {
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN tag TEXT DEFAULT ''") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN ledger TEXT DEFAULT '日常账本'") } catch (_: Exception) {}
            try { db.execSQL("ALTER TABLE transactions ADD COLUMN account_id INTEGER DEFAULT 1") } catch (_: Exception) {}
            try {
                db.execSQL("CREATE TABLE IF NOT EXISTS subscriptions (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, amount_cents INTEGER DEFAULT 0, cycle_days INTEGER DEFAULT 30, next_date_ms INTEGER DEFAULT 0, note TEXT DEFAULT '')")
                db.execSQL("CREATE TABLE IF NOT EXISTS custom_categories (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, direction TEXT DEFAULT 'expense')")
                initDefaultSubscriptions(db)
            } catch (_: Exception) {}
        }
    }

    fun insert(amountCents: Long, direction: String, merchant: String, note: String, source: String, category: String, tag: String = "", ledger: String = "日常账本", accountId: Long = 1, createdAt: Long = System.currentTimeMillis(), dedupKey: String = ""): Boolean {
        if (dedupKey.isNotEmpty()) {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM transactions WHERE dedup_key = ?", arrayOf(dedupKey)).use { c ->
                if (c.moveToFirst() && c.getInt(0) > 0) return false
            }
        }
        writableDatabase.insert("transactions", null, ContentValues().apply {
            put("amount_cents", amountCents); put("direction", direction); put("merchant", merchant)
            put("note", note); put("source", source); put("category", category); put("tag", tag)
            put("ledger", ledger); put("account_id", accountId); put("dedup_key", dedupKey); put("created_at", createdAt)
        })
        return true
    }

    fun listByRange(startMs: Long, endMs: Long, ledger: String? = null): List<RecordItem> {
        val list = mutableListOf<RecordItem>()
        val sql = if (ledger.isNullOrBlank())
            "SELECT id, amount_cents, direction, merchant, note, source, category, tag, ledger, account_id, created_at, dedup_key FROM transactions WHERE created_at >= ? AND created_at < ? ORDER BY created_at DESC"
        else
            "SELECT id, amount_cents, direction, merchant, note, source, category, tag, ledger, account_id, created_at, dedup_key FROM transactions WHERE created_at >= ? AND created_at < ? AND ledger = ? ORDER BY created_at DESC"
        val args = if (ledger.isNullOrBlank()) arrayOf(startMs.toString(), endMs.toString()) else arrayOf(startMs.toString(), endMs.toString(), ledger)
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                list.add(RecordItem(c.getLong(0), c.getLong(1), c.getString(2) ?: "expense", c.getString(3) ?: "未知商户", c.getString(4) ?: "", c.getString(5) ?: "", c.getString(6) ?: "其他", c.getString(7) ?: "", c.getString(8) ?: "日常账本", c.getLong(9), c.getLong(10), c.getString(11) ?: ""))
            }
        }
        return list
    }

    fun listAll(): List<RecordItem> = listByRange(0, Long.MAX_VALUE, null)

    fun monthSummary(startMs: Long, endMs: Long, ledger: String? = null): MonthSummary {
        var expense = 0L; var income = 0L
        val sql = if (ledger.isNullOrBlank()) "SELECT direction, SUM(amount_cents) FROM transactions WHERE created_at >= ? AND created_at < ? GROUP BY direction" else "SELECT direction, SUM(amount_cents) FROM transactions WHERE created_at >= ? AND created_at < ? AND ledger = ? GROUP BY direction"
        val args = if (ledger.isNullOrBlank()) arrayOf(startMs.toString(), endMs.toString()) else arrayOf(startMs.toString(), endMs.toString(), ledger)
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                if ((c.getString(0) ?: "expense") == "income") income += c.getLong(1) else expense += c.getLong(1)
            }
        }
        return MonthSummary(expense, income)
    }

    fun categoryStats(startMs: Long, endMs: Long, direction: String = "expense", ledger: String? = null): List<CategoryStat> {
        val list = mutableListOf<CategoryStat>()
        val sql = if (ledger.isNullOrBlank()) "SELECT category, SUM(amount_cents) FROM transactions WHERE direction = ? AND created_at >= ? AND created_at < ? GROUP BY category ORDER BY SUM(amount_cents) DESC" else "SELECT category, SUM(amount_cents) FROM transactions WHERE direction = ? AND created_at >= ? AND created_at < ? AND ledger = ? GROUP BY category ORDER BY SUM(amount_cents) DESC"
        val args = if (ledger.isNullOrBlank()) arrayOf(direction, startMs.toString(), endMs.toString()) else arrayOf(direction, startMs.toString(), endMs.toString(), ledger)
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) list.add(CategoryStat(c.getString(0) ?: "其他", c.getLong(1))) }
        return list
    }

    fun dailyStats(startMs: Long, endMs: Long, direction: String = "expense", ledger: String? = null): List<DailyStat> {
        val result = mutableListOf<DailyStat>()
        val sql = if (ledger.isNullOrBlank()) "SELECT strftime('%d', created_at/1000, 'unixepoch', 'localtime') AS d, SUM(amount_cents) FROM transactions WHERE direction = ? AND created_at >= ? AND created_at < ? GROUP BY d ORDER BY d" else "SELECT strftime('%d', created_at/1000, 'unixepoch', 'localtime') AS d, SUM(amount_cents) FROM transactions WHERE direction = ? AND created_at >= ? AND created_at < ? AND ledger = ? GROUP BY d ORDER BY d"
        val args = if (ledger.isNullOrBlank()) arrayOf(direction, startMs.toString(), endMs.toString()) else arrayOf(direction, startMs.toString(), endMs.toString(), ledger)
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) result.add(DailyStat(c.getString(0)?.toIntOrNull() ?: 1, c.getLong(1))) }
        return result
    }

    fun merchantStats(startMs: Long, endMs: Long, ledger: String? = null): List<MerchantStat> {
        val list = mutableListOf<MerchantStat>()
        val sql = if (ledger.isNullOrBlank()) "SELECT merchant, SUM(amount_cents), COUNT(*) FROM transactions WHERE direction = 'expense' AND created_at >= ? AND created_at < ? GROUP BY merchant ORDER BY SUM(amount_cents) DESC LIMIT 10" else "SELECT merchant, SUM(amount_cents), COUNT(*) FROM transactions WHERE direction = 'expense' AND created_at >= ? AND created_at < ? AND ledger = ? GROUP BY merchant ORDER BY SUM(amount_cents) DESC LIMIT 10"
        val args = if (ledger.isNullOrBlank()) arrayOf(startMs.toString(), endMs.toString()) else arrayOf(startMs.toString(), endMs.toString(), ledger)
        readableDatabase.rawQuery(sql, args).use { c -> while (c.moveToNext()) list.add(MerchantStat(c.getString(0) ?: "未知", c.getLong(1), c.getInt(2))) }
        return list
    }

    fun listAccounts(): List<AccountItem> {
        val list = mutableListOf<AccountItem>()
        readableDatabase.rawQuery("SELECT id, name, subtitle, balance_cents, is_default FROM accounts ORDER BY id", null).use { c ->
            while (c.moveToNext()) list.add(AccountItem(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "", c.getLong(3), c.getInt(4) == 1))
        }
        return list
    }

    fun addAccount(name: String, subtitle: String, balanceCents: Long) {
        writableDatabase.insert("accounts", null, ContentValues().apply { put("name", name); put("subtitle", subtitle); put("balance_cents", balanceCents); put("is_default", 0) })
    }

    fun updateAccountBalance(id: Long, balanceCents: Long) {
        writableDatabase.update("accounts", ContentValues().apply { put("balance_cents", balanceCents) }, "id = ?", arrayOf(id.toString()))
    }

    fun deleteAccount(id: Long) { writableDatabase.delete("accounts", "id = ?", arrayOf(id.toString())) }

    fun listSubscriptions(): List<SubscriptionItem> {
        val list = mutableListOf<SubscriptionItem>()
        readableDatabase.rawQuery("SELECT id, name, amount_cents, cycle_days, next_date_ms, note FROM subscriptions ORDER BY id", null).use { c ->
            while (c.moveToNext()) list.add(SubscriptionItem(c.getLong(0), c.getString(1) ?: "", c.getLong(2), c.getInt(3), c.getLong(4), c.getString(5) ?: ""))
        }
        return list
    }

    fun addSubscription(name: String, amountCents: Long, cycleDays: Int, nextDateMs: Long, note: String) {
        writableDatabase.insert("subscriptions", null, ContentValues().apply { put("name", name); put("amount_cents", amountCents); put("cycle_days", cycleDays); put("next_date_ms", nextDateMs); put("note", note) })
    }

    fun deleteSubscription(id: Long) { writableDatabase.delete("subscriptions", "id = ?", arrayOf(id.toString())) }

    fun listCustomCategories(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT name FROM custom_categories ORDER BY id", null).use { c -> while (c.moveToNext()) c.getString(0)?.let { list.add(it) } }
        return list
    }

    fun addCustomCategory(name: String, direction: String = "expense") {
        writableDatabase.insert("custom_categories", null, ContentValues().apply { put("name", name); put("direction", direction) })
    }

    fun totalAllExpense(): Long {
        readableDatabase.rawQuery("SELECT SUM(amount_cents) FROM transactions WHERE direction = 'expense'", null).use { c -> if (c.moveToFirst()) return c.getLong(0) }
        return 0L
    }

    fun totalCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM transactions", null).use { c -> if (c.moveToFirst()) return c.getInt(0) }
        return 0
    }

    fun delete(id: Long) { writableDatabase.delete("transactions", "id = ?", arrayOf(id.toString())) }
    fun clearAll() { writableDatabase.delete("transactions", null, null) }
}
