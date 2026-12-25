package com.minhtu.mysisterapp.bill

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SplitRule(val label: String) {
    EVEN("Chia đều"),
    PERCENT("Theo %");

    companion object {
        fun fromName(name: String?): SplitRule {
            return entries.firstOrNull { it.name == name } ?: EVEN
        }
    }
}

data class BillMember(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isSponsor: Boolean = false,
    val sponsorAmount: Long = 0L,
    val percent: Double = 0.0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("isSponsor", isSponsor)
        put("sponsorAmount", sponsorAmount)
        put("percent", percent)
    }

    companion object {
        fun fromJson(obj: JSONObject): BillMember = BillMember(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", ""),
            isSponsor = obj.optBoolean("isSponsor", false),
            sponsorAmount = obj.optLong("sponsorAmount", 0L),
            percent = obj.optDouble("percent", 0.0)
        )
    }
}

data class BillSplitRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dateMillis: Long = System.currentTimeMillis(),
    val totalAmount: Long,
    val rule: SplitRule,
    val members: List<BillMember>,
    val tags: List<String>,
    val imagePaths: List<String>,
    val note: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun membersToJsonString(): String {
        val arr = JSONArray()
        members.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    fun tagsToJsonString(): String {
        val arr = JSONArray()
        tags.forEach { arr.put(it) }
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
    val effectivePercent: Double,
    val note: String
)

data class BillCalculationResult(
    val totalAmount: Long,
    val totalSponsored: Long,
    val remainingToSplit: Long,
    val shares: List<MemberShareResult>,
    val percentSum: Double,
    val validationError: String? = null
) {
    val isValid: Boolean get() = validationError == null
}
