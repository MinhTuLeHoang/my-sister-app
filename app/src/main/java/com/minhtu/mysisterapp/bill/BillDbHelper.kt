package com.minhtu.mysisterapp.bill

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import java.util.Locale
import java.util.UUID

sealed class DeleteLabelResult {
    data class Deleted(val affectedBills: Int) : DeleteLabelResult()
    data object LastLabelBlocked : DeleteLabelResult()
    data object NotFound : DeleteLabelResult()
}

class BillDbHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "my_sister_app.db"
        private const val DB_VERSION = 3

        private const val TABLE_BILLS = "bills"
        private const val COL_ID = "id"
        private const val COL_TITLE = "title"
        private const val COL_DATE_MILLIS = "date_millis"
        private const val COL_TOTAL_AMOUNT = "total_amount"
        private const val COL_RULE = "rule"
        private const val COL_MEMBERS_JSON = "members_json"
        // Stores JSON array of label IDs (migrated from raw tag strings in DB v2)
        private const val COL_TAGS_JSON = "tags_json"
        private const val COL_IMAGES_JSON = "images_json"
        private const val COL_NOTE = "note"
        private const val COL_UPDATED_AT = "updated_at"
        private const val COL_PAYER_PERSON_ID = "payer_person_id"

        private const val TABLE_LABELS = "bill_labels"
        private const val COL_LABEL_ID = "id"
        private const val COL_LABEL_NAME = "name"
        private const val COL_LABEL_SORT_ORDER = "sort_order"
        private const val COL_LABEL_CREATED_AT = "created_at"

        private const val TABLE_PEOPLE = "bill_people"
        private const val COL_PERSON_ID = "id"
        private const val COL_PERSON_NAME = "name"
        private const val COL_PERSON_CREATED_AT = "created_at"

        private val DEFAULT_LABELS = listOf(
            BillLabel(id = "lbl_an_uong", name = "Ăn uống", sortOrder = 0),
            BillLabel(id = "lbl_cafe", name = "Cafe", sortOrder = 1),
            BillLabel(id = "lbl_du_lich", name = "Du lịch", sortOrder = 2),
            BillLabel(id = "lbl_mua_sam", name = "Mua sắm", sortOrder = 3),
            BillLabel(id = "lbl_tiec", name = "Tiệc", sortOrder = 4),
            BillLabel(id = "lbl_khac", name = "Khác", sortOrder = 5)
        )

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
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_PAYER_PERSON_ID TEXT
            )
            """.trimIndent()
        )
        createLabelsTable(db)
        createPeopleTable(db)
        seedDefaultLabelsIfEmpty(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createLabelsTable(db)
            seedDefaultLabelsIfEmpty(db)
            migrateBillsTagsToLabelIds(db)
        }
        if (oldVersion < 3) {
            createPeopleTable(db)
            addPayerColumnIfMissing(db)
            migrateMembersToPeople(db)
        }
    }

    private fun createPeopleTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PEOPLE (
                $COL_PERSON_ID TEXT PRIMARY KEY,
                $COL_PERSON_NAME TEXT NOT NULL,
                $COL_PERSON_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun addPayerColumnIfMissing(db: SQLiteDatabase) {
        var hasCol = false
        db.rawQuery("PRAGMA table_info($TABLE_BILLS)", null).use { cursor ->
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == COL_PAYER_PERSON_ID) {
                    hasCol = true
                    break
                }
            }
        }
        if (!hasCol) {
            db.execSQL("ALTER TABLE $TABLE_BILLS ADD COLUMN $COL_PAYER_PERSON_ID TEXT")
        }
    }

    private fun migrateMembersToPeople(db: SQLiteDatabase) {
        val nameToId = mutableMapOf<String, String>()
        db.query(TABLE_PEOPLE, arrayOf(COL_PERSON_ID, COL_PERSON_NAME), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                nameToId[normalizeKey(cursor.getString(1))] = cursor.getString(0)
            }
        }

        val updates = mutableListOf<Pair<String, String>>()
        db.query(TABLE_BILLS, arrayOf(COL_ID, COL_MEMBERS_JSON), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val billId = cursor.getString(0)
                val rawJson = cursor.getString(1)
                val members = BillSplitRecord.parseMembers(rawJson)
                var changed = false
                val updatedMembers = members.map { m ->
                    val trimmed = m.name.trim()
                    if (trimmed.isEmpty() || !m.personId.isNullOrBlank()) {
                        m
                    } else {
                        val key = normalizeKey(trimmed)
                        val personId = nameToId[key] ?: run {
                            val newId = "per_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                            val values = ContentValues().apply {
                                put(COL_PERSON_ID, newId)
                                put(COL_PERSON_NAME, trimmed)
                                put(COL_PERSON_CREATED_AT, System.currentTimeMillis())
                            }
                            db.insert(TABLE_PEOPLE, null, values)
                            nameToId[key] = newId
                            newId
                        }
                        changed = true
                        m.copy(personId = personId)
                    }
                }
                if (changed) {
                    val arr = JSONArray()
                    updatedMembers.forEach { arr.put(it.toJson()) }
                    updates.add(billId to arr.toString())
                }
            }
        }

        updates.forEach { (billId, newJson) ->
            val values = ContentValues().apply {
                put(COL_MEMBERS_JSON, newJson)
            }
            db.update(TABLE_BILLS, values, "$COL_ID = ?", arrayOf(billId))
        }
    }

    private fun createLabelsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_LABELS (
                $COL_LABEL_ID TEXT PRIMARY KEY,
                $COL_LABEL_NAME TEXT NOT NULL,
                $COL_LABEL_SORT_ORDER INTEGER NOT NULL DEFAULT 0,
                $COL_LABEL_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun seedDefaultLabelsIfEmpty(db: SQLiteDatabase) {
        val count = db.rawQuery("SELECT COUNT(*) FROM $TABLE_LABELS", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
        if (count > 0) return

        val now = System.currentTimeMillis()
        DEFAULT_LABELS.forEachIndexed { idx, label ->
            val values = ContentValues().apply {
                put(COL_LABEL_ID, label.id)
                put(COL_LABEL_NAME, label.name)
                put(COL_LABEL_SORT_ORDER, label.sortOrder)
                put(COL_LABEL_CREATED_AT, now + idx)
            }
            db.insertWithOnConflict(TABLE_LABELS, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    private fun migrateBillsTagsToLabelIds(db: SQLiteDatabase) {
        val labelNameToId = mutableMapOf<String, String>()
        var nextSortOrder = 0
        db.query(
            TABLE_LABELS,
            arrayOf(COL_LABEL_ID, COL_LABEL_NAME, COL_LABEL_SORT_ORDER),
            null,
            null,
            null,
            null,
            "$COL_LABEL_SORT_ORDER ASC, $COL_LABEL_CREATED_AT ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0)
                val name = cursor.getString(1)
                val order = cursor.getInt(2)
                labelNameToId[normalizeKey(name)] = id
                if (order >= nextSortOrder) nextSortOrder = order + 1
            }
        }

        val updates = mutableListOf<Pair<String, String>>()
        db.query(TABLE_BILLS, arrayOf(COL_ID, COL_TAGS_JSON), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val billId = cursor.getString(0)
                val rawTagsJson = cursor.getString(1)
                val rawTags = BillSplitRecord.parseStringList(rawTagsJson)
                val mappedIds = linkedSetOf<String>()

                rawTags.forEach { rawTag ->
                    val trimmed = rawTag.trim()
                    if (trimmed.isEmpty()) return@forEach
                    // If a value already matches an existing label ID, keep it as-is
                    val existingId = labelNameToId.values.firstOrNull { it == trimmed }
                        ?: labelNameToId[normalizeKey(trimmed)]
                    if (existingId != null) {
                        mappedIds.add(existingId)
                    } else {
                        val newId = "lbl_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                        val values = ContentValues().apply {
                            put(COL_LABEL_ID, newId)
                            put(COL_LABEL_NAME, trimmed)
                            put(COL_LABEL_SORT_ORDER, nextSortOrder++)
                            put(COL_LABEL_CREATED_AT, System.currentTimeMillis())
                        }
                        db.insert(TABLE_LABELS, null, values)
                        labelNameToId[normalizeKey(trimmed)] = newId
                        mappedIds.add(newId)
                    }
                }

                val arr = JSONArray()
                mappedIds.forEach { arr.put(it) }
                val newJson = arr.toString()
                if (newJson != rawTagsJson) {
                    updates.add(billId to newJson)
                }
            }
        }

        updates.forEach { (billId, newJson) ->
            val values = ContentValues().apply {
                put(COL_TAGS_JSON, newJson)
            }
            db.update(TABLE_BILLS, values, "$COL_ID = ?", arrayOf(billId))
        }
    }

    private fun normalizeKey(text: String): String =
        text.trim().lowercase(Locale.getDefault())

    // --- Label Store CRUD ---

    fun getAllLabels(): List<BillLabel> {
        val db = readableDatabase
        val result = mutableListOf<BillLabel>()
        db.query(
            TABLE_LABELS,
            null,
            null,
            null,
            null,
            null,
            "$COL_LABEL_SORT_ORDER ASC, $COL_LABEL_CREATED_AT ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    BillLabel(
                        id = cursor.getString(cursor.getColumnIndexOrThrow(COL_LABEL_ID)),
                        name = cursor.getString(cursor.getColumnIndexOrThrow(COL_LABEL_NAME)),
                        sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow(COL_LABEL_SORT_ORDER)),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_LABEL_CREATED_AT))
                    )
                )
            }
        }
        return result
    }

    fun getLabelNameMap(): Map<String, String> =
        getAllLabels().associate { it.id to it.name }

    fun getLabelCount(): Int {
        return readableDatabase.rawQuery("SELECT COUNT(*) FROM $TABLE_LABELS", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    fun findLabelByName(name: String, excludeId: String? = null): BillLabel? {
        val key = normalizeKey(name)
        if (key.isEmpty()) return null
        return getAllLabels().firstOrNull {
            it.id != excludeId && normalizeKey(it.name) == key
        }
    }

    fun countBillsUsingLabel(labelId: String): Int {
        var count = 0
        readableDatabase.query(TABLE_BILLS, arrayOf(COL_TAGS_JSON), null, null, null, null, null).use { cursor ->
            while (cursor.moveToNext()) {
                val ids = BillSplitRecord.parseStringList(cursor.getString(0))
                if (labelId in ids) count++
            }
        }
        return count
    }

    fun addLabel(rawName: String): BillLabel {
        val trimmed = rawName.trim()
        require(trimmed.isNotEmpty()) { "Tên nhãn không được để trống" }

        val existing = findLabelByName(trimmed)
        if (existing != null) return existing

        val maxOrder = readableDatabase.rawQuery(
            "SELECT COALESCE(MAX($COL_LABEL_SORT_ORDER), -1) FROM $TABLE_LABELS",
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else -1
        }
        val label = BillLabel(
            id = "lbl_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = trimmed,
            sortOrder = maxOrder + 1,
            createdAt = System.currentTimeMillis()
        )
        val values = ContentValues().apply {
            put(COL_LABEL_ID, label.id)
            put(COL_LABEL_NAME, label.name)
            put(COL_LABEL_SORT_ORDER, label.sortOrder)
            put(COL_LABEL_CREATED_AT, label.createdAt)
        }
        writableDatabase.insert(TABLE_LABELS, null, values)
        return label
    }

    fun updateLabelName(labelId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val values = ContentValues().apply {
            put(COL_LABEL_NAME, trimmed)
        }
        return writableDatabase.update(
            TABLE_LABELS,
            values,
            "$COL_LABEL_ID = ?",
            arrayOf(labelId)
        ) > 0
    }

    fun deleteLabelAndRemoveFromBills(labelId: String): DeleteLabelResult {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val totalLabels = db.rawQuery("SELECT COUNT(*) FROM $TABLE_LABELS", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
            if (totalLabels <= 1) {
                return DeleteLabelResult.LastLabelBlocked
            }

            val deleted = db.delete(TABLE_LABELS, "$COL_LABEL_ID = ?", arrayOf(labelId))
            if (deleted == 0) {
                return DeleteLabelResult.NotFound
            }

            val updates = mutableListOf<Pair<String, String>>()
            db.query(TABLE_BILLS, arrayOf(COL_ID, COL_TAGS_JSON), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val billId = cursor.getString(0)
                    val ids = BillSplitRecord.parseStringList(cursor.getString(1))
                    if (labelId in ids) {
                        val remaining = ids.filterNot { it == labelId }
                        val arr = JSONArray()
                        remaining.forEach { arr.put(it) }
                        updates.add(billId to arr.toString())
                    }
                }
            }

            updates.forEach { (billId, newJson) ->
                val values = ContentValues().apply {
                    put(COL_TAGS_JSON, newJson)
                }
                db.update(TABLE_BILLS, values, "$COL_ID = ?", arrayOf(billId))
            }

            db.setTransactionSuccessful()
            return DeleteLabelResult.Deleted(affectedBills = updates.size)
        } finally {
            db.endTransaction()
        }
    }

    // --- People Store CRUD ---

    fun getAllPeople(): List<BillPerson> {
        val result = mutableListOf<BillPerson>()
        readableDatabase.query(
            TABLE_PEOPLE,
            null,
            null,
            null,
            null,
            null,
            "$COL_PERSON_NAME COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    BillPerson(
                        id = cursor.getString(cursor.getColumnIndexOrThrow(COL_PERSON_ID)),
                        name = cursor.getString(cursor.getColumnIndexOrThrow(COL_PERSON_NAME)),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_PERSON_CREATED_AT))
                    )
                )
            }
        }
        return result
    }

    fun getPersonNameMap(): Map<String, String> =
        getAllPeople().associate { it.id to it.name }

    fun findPersonByName(name: String, excludeId: String? = null): BillPerson? {
        val key = normalizeKey(name)
        if (key.isEmpty()) return null
        return getAllPeople().firstOrNull {
            it.id != excludeId && normalizeKey(it.name) == key
        }
    }

    fun ensurePerson(rawName: String): BillPerson {
        val trimmed = rawName.trim()
        require(trimmed.isNotEmpty()) { "Tên thành viên không được để trống" }
        val existing = findPersonByName(trimmed)
        if (existing != null) return existing

        val person = BillPerson(
            id = "per_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            name = trimmed,
            createdAt = System.currentTimeMillis()
        )
        val values = ContentValues().apply {
            put(COL_PERSON_ID, person.id)
            put(COL_PERSON_NAME, person.name)
            put(COL_PERSON_CREATED_AT, person.createdAt)
        }
        writableDatabase.insert(TABLE_PEOPLE, null, values)
        return person
    }

    fun updatePersonName(personId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val values = ContentValues().apply {
            put(COL_PERSON_NAME, trimmed)
        }
        return writableDatabase.update(
            TABLE_PEOPLE,
            values,
            "$COL_PERSON_ID = ?",
            arrayOf(personId)
        ) > 0
    }

    // --- Bill CRUD ---

    fun upsertBill(bill: BillSplitRecord) {
        val values = ContentValues().apply {
            put(COL_ID, bill.id)
            put(COL_TITLE, bill.title)
            put(COL_DATE_MILLIS, bill.dateMillis)
            put(COL_TOTAL_AMOUNT, bill.totalAmount)
            put(COL_RULE, bill.rule.name)
            put(COL_MEMBERS_JSON, bill.membersToJsonString())
            put(COL_TAGS_JSON, bill.labelIdsToJsonString())
            put(COL_IMAGES_JSON, bill.imagesToJsonString())
            put(COL_NOTE, bill.note)
            put(COL_UPDATED_AT, System.currentTimeMillis())
            if (!bill.payerPersonId.isNullOrBlank()) {
                put(COL_PAYER_PERSON_ID, bill.payerPersonId)
            } else {
                putNull(COL_PAYER_PERSON_ID)
            }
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
        val payerIdx = cursor.getColumnIndex(COL_PAYER_PERSON_ID)
        val payerId = if (payerIdx >= 0 && !cursor.isNull(payerIdx)) {
            cursor.getString(payerIdx).takeIf { it.isNotBlank() }
        } else {
            null
        }
        return BillSplitRecord(
            id = cursor.getString(cursor.getColumnIndexOrThrow(COL_ID)),
            title = cursor.getString(cursor.getColumnIndexOrThrow(COL_TITLE)),
            dateMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DATE_MILLIS)),
            totalAmount = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TOTAL_AMOUNT)),
            rule = SplitRule.fromName(cursor.getString(cursor.getColumnIndexOrThrow(COL_RULE))),
            members = BillSplitRecord.parseMembers(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_MEMBERS_JSON))
            ),
            labelIds = BillSplitRecord.parseStringList(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_TAGS_JSON))
            ),
            imagePaths = BillSplitRecord.parseStringList(
                cursor.getString(cursor.getColumnIndexOrThrow(COL_IMAGES_JSON))
            ),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOTE)),
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_UPDATED_AT)),
            payerPersonId = payerId
        )
    }
}
