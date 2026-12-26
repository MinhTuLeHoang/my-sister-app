package com.minhtu.mysisterapp.bill

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SplitRule(val label: String) {
    EVEN("Chia đều"),
    PERCENT("Theo tỷ lệ"),
    WEIGHT("Theo hệ số");

    companion object {
        fun fromName(name: String?): SplitRule {
            return entries.firstOrNull { it.name == name } ?: WEIGHT
        }
    }
}

data class BillPerson(
    val id: String = "per_${UUID.randomUUID().toString().replace("-", "").take(12)}",
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class BillMember(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isSponsor: Boolean = false,
    val sponsorAmount: Long = 0L,
    val isFixed: Boolean = false,
    val fixedAmount: Long = 0L,
    val weight: Double = 1.0,
    val note: String = "",
    // Kept only for backward compatibility when reading older saved records
    val percent: Double = 0.0,
    val personId: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("isSponsor", isSponsor)
        put("sponsorAmount", sponsorAmount)
        put("isFixed", isFixed)
        put("fixedAmount", fixedAmount)
        put("weight", weight)
        put("note", note)
        put("percent", percent)
        if (!personId.isNullOrBlank()) {
            put("personId", personId)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): BillMember {
            val rawPersonId = obj.optString("personId", "").takeIf { it.isNotBlank() }
            return BillMember(
                id = obj.optString("id", UUID.randomUUID().toString()),
                name = obj.optString("name", ""),
                isSponsor = obj.optBoolean("isSponsor", false),
                sponsorAmount = obj.optLong("sponsorAmount", 0L),
                isFixed = obj.optBoolean("isFixed", false),
                fixedAmount = obj.optLong("fixedAmount", 0L),
                weight = obj.optDouble("weight", 1.0).let { if (it.isNaN() || it <= 0.0) 1.0 else it },
                note = obj.optString("note", ""),
                percent = obj.optDouble("percent", 0.0),
                personId = rawPersonId
            )
        }
    }
}

data class BillLabel(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

data class BillSplitRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val totalAmount: Long,
    val rule: SplitRule,
    val members: List<BillMember>,
    val labelIds: List<String>,
    val imagePaths: List<String>,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
    val payerPersonId: String? = null
) {
    fun membersToJsonString(): String {
        val arr = JSONArray()
        members.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun labelIdsToJsonString(): String {
        val arr = JSONArray()
        labelIds.forEach { arr.put(it) }
        return arr.toString()
    }

    fun imagesToJsonString(): String {
        val arr = JSONArray()
        imagePaths.forEach { arr.put(it) }
        return arr.toString()
    }

    companion object {
        fun parseMembers(json: String): List<BillMember> = runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i -> BillMember.fromJson(arr.getJSONObject(i)) }
        }.getOrDefault(emptyList())

        fun parseStringList(json: String): List<String> = runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i -> arr.optString(i, "") }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }
}

data class MemberShareResult(
    val member: BillMember,
    val amountToPay: Long,
    val roleLabel: String,
    val note: String
)

data class BillCalculationResult(
    val totalAmount: Long,
    val totalSponsored: Long,
    val totalFixed: Long,
    val remainingToSplit: Long,
    val totalWeight: Double,
    val isAllWeightsEqual: Boolean,
    val shares: List<MemberShareResult>,
    val validationError: String? = null
) {
    val isValid: Boolean get() = validationError == null
}

data class ConsolidatedBillItem(
    val bill: BillSplitRecord,
    val calc: BillCalculationResult,
    val payerName: String?
)

data class PersonSettlement(
    val personKey: String,
    val name: String,
    val totalPaid: Long,
    val totalOwed: Long,
    val netBalance: Long
)

data class SettlementTransfer(
    val fromName: String,
    val toName: String,
    val amount: Long
)

data class ConsolidatedReportResult(
    val items: List<ConsolidatedBillItem>,
    val totalAmount: Long,
    val settlements: List<PersonSettlement>,
    val transfers: List<SettlementTransfer>,
    val missingPayerCount: Int
)
