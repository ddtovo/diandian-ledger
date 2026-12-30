package com.example.autoledger

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DbHelper(context: Context) : SQLiteOpenHelper(context, "ledger.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY AUTOINCREMENT, amount_cents INTEGER NOT NULL, merchant TEXT, source TEXT, created_at INTEGER NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {}

    fun insert(amountCents: Long, merchant: String, source: String) {
        writableDatabase.insert("transactions", null, ContentValues().apply {
            put("amount_cents", amountCents); put("merchant", merchant)
            put("source", source); put("created_at", System.currentTimeMillis())
        })
    }

    fun list(): List<Triple<Long, String, Long>> {
        val r = mutableListOf<Triple<Long, String, Long>>()
        readableDatabase.rawQuery("SELECT amount_cents, merchant, created_at FROM transactions ORDER BY created_at DESC", null).use { c ->
            while (c.moveToNext()) r.add(Triple(c.getLong(0), c.getString(1) ?: "", c.getLong(2)))
        }
        return r
    }
}
