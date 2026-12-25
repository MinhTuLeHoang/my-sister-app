package com.minhtu.mysisterapp.bill

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class BillDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "my_sister_app.db"
        private const val DB_VERSION = 1

        private const val TABLE_BILLS = "bills"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_DATE_MILLIS = "date_millis"
        private const val COL_TOTAL_AMOUNT = "total_amount"
        private const val COL_RULE = "rule"
        private const val COL_MEMBERS_JSON = "members_json"
        private const val COL_TAGS_JSON = "tags_json"
        private const val COL_IMAGES_JSON = "images_json"
        private const val COL_NOTE = "note"
        private const val COL_UPDATED_AT = "updated_at"

        @Volatile
        private var instance: BillDbHelper? = null

        fun getInstance(context: Context): BillDbHelper {
            return instance ?: synchronized(this) {
                instance ?: BillDbHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_BILLS (
                $COL_ID TEXT PRIMARY KEY,
                $COL_TITLE TEXT NOT NULL,
                $COL_DATE_MILLIS INTEGER NOT NULL,
                $COL_TOTAL_AMOUNT INTEGER NOT NULL,
                $COL_RULE TEXT NOT NULL,
                $COL_MEMBERS_JSON TEXT NOT NULL,
                $COL_TAGS_JSON TEXT NOT NULL,
                $COL_IMAGES_JSON TEXT NOT NULL,
                $COL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations go here
    }

    fun upsertBill(bill: BillSplitRecord) {
        val values = ContentValues().apply {
            put(COL_ID, bill.id)
            put(COL_TITLE, bill.title)
            put(COL_DATE_MILLIS, bill.dateMillis)
            put(COL_TOTAL_AMOUNT, bill.totalAmount)
            put(COL_RULE, bill.rule.name)
            put(COL_MEMBERS_JSON, bill.membersToJsonString())
            put(COL_TAGS_JSON, bill.tagsToJsonString())
            put(COL_IMAGES_JSON, bill.imagesToJsonString())
            put(COL_NOTE, bill.note)
            put(COL_UPDATED_AT, System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict(
            TABLE_BILLS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getAllBills(): List<BillSplitRecord> {
        val result = mutableListOf<BillSplitRecord>()
        readableDatabase.query(
            TABLE_BILLS,
            null,
            null,
            null,
            null,
            null,
            "$COL_DATE_MILLIS DESC, $COL_UPDATED_AT DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(cursorToBill(cursor))
            }
        }
        return result
    }

    fun getBillById(id: String): BillSplitRecord? {
        readableDatabase.query(
            TABLE_BILLS,
            null,
            "$COL_ID = ?",
            arrayOf(id),
            null,
            null,
            null
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursorToBill(cursor) else null
        }
    }

    fun deleteBill(id: String): Boolean {
        val deleted = writableDatabase.delete(TABLE_BILLS, "$COL_ID = ?", arrayOf(id))
        return deleted > 0
    }

    private fun cursorToBill(cursor: android.database.Cursor): BillSplitRecord {
        return BillSplitRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow(COL_ID)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            dateMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DATE_MILLIS)),
            totalAmount = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TOTAL_AMOUNT)),
            rule = SplitRule.fromName(cursor.getString(cursor.getColumnIndexOrThrow(COL_RULE))),
            members = BillSplitRecord.parseMembers(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_MEMBERS_JSON))
            ),
            tags = BillSplitRecord.parseStringList(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_TAGS_JSON))
            ),
            imagePaths = BillSplitRecord.parseStringList(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGES_JSON))
            ),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOTE)),
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT))
        )
    }
}
