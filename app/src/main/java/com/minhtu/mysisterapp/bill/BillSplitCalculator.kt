package com.minhtu.mysisterapp.bill

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

object BillSplitCalculator {

    private val vndFormat: DecimalFormat by lazy {
        val symbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
            groupingSeparator = '.'
            decimalSeparator = ','
        }
        DecimalFormat("#,###", symbols)
    }

    private val dateFormat: SimpleDateFormat by lazy {
        SimpleDateFormat("dd/MM/yyyy", Locale("vi", "VN"))
    }

    fun formatCurrency(amount: Long): String = "${vndFormat.format(amount)}đ"

    fun formatNumberInput(amount: Long): String = if (amount > 0L) vndFormat.format(amount) else ""

    fun parseCurrency(text: String?): Long {
        if (text.isNullOrBlank()) return 0L
        val digits = text.filter { it.isDigit() }
        return digits.toLongOrNull() ?: 0L
    }

    fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

    fun normalizeSearch(text: String): String {
        val lowered = text.lowercase(Locale.ROOT)
        return Normalizer.normalize(lowered, Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .replace("đ", "d")
    }

    fun calculate(
        totalAmount: Long,
        rule: SplitRule,
        members: List<BillMember>
    ): BillCalculationResult {
        if (members.isEmpty()) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = 0L,
                remainingToSplit = totalAmount,
                shares = emptyList(),
                percentSum = 0.0,
                validationError = "Hãy thêm ít nhất 1 thành viên để chia tiền."
            )
        }

        val sponsors = members.filter { it.isSponsor }
        val nonSponsors = members.filter { !it.isSponsor }
        val totalSponsored = sponsors.sumOf { it.sponsorAmount.coerceAtLeast(0L) }
        val remaining = totalAmount - totalSponsored

        if (totalAmount <= 0L) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                remainingToSplit = remaining,
                shares = members.map { m ->
                    MemberShareResult(
                        member = m,
                        amountToPay = if (m.isSponsor) m.sponsorAmount else 0L,
                        effectivePercent = 0.0,
                        note = if (m.isSponsor) "Tài trợ" else ""
                    )
                },
                percentSum = nonSponsors.sumOf { it.percent },
                validationError = "Hãy nhập tổng số tiền lớn hơn 0."
            )
        }

        if (totalSponsored > totalAmount) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                remainingToSplit = remaining,
                shares = members.map { m ->
                    MemberShareResult(
                        member = m,
                        amountToPay = if (m.isSponsor) m.sponsorAmount else 0L,
                        effectivePercent = (m.sponsorAmount.toDouble() / totalAmount) * 100.0,
                        note = if (m.isSponsor) "Tài trợ" else ""
                    )
                },
                percentSum = nonSponsors.sumOf { it.percent },
                validationError = "Tổng tiền tài trợ (${formatCurrency(totalSponsored)}) vượt quá tổng hóa đơn (${formatCurrency(totalAmount)})."
            )
        }

        if (nonSponsors.isEmpty() && remaining > 0L) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                remainingToSplit = remaining,
                shares = members.map { m ->
                    MemberShareResult(
                        member = m,
                        amountToPay = m.sponsorAmount,
                        effectivePercent = if (totalAmount > 0) (m.sponsorAmount.toDouble() / totalAmount) * 100.0 else 0.0,
                        note = "Tài trợ"
                    )
                },
                percentSum = 0.0,
                validationError = "Còn ${formatCurrency(remaining)} chưa có ai chia. Hãy thêm người không tài trợ hoặc tăng phần tài trợ."
            )
        }

        val percentSum = nonSponsors.sumOf { it.percent.coerceAtLeast(0.0) }
        val nonSponsorShareMap = mutableMapOf<String, Long>()
        val nonSponsorPctMap = mutableMapOf<String, Double>()
        var validationError: String? = null

        when (rule) {
            SplitRule.EVEN -> {
                if (nonSponsors.isNotEmpty() && remaining > 0L) {
                    val baseShare = remaining / nonSponsors.size
                    val remainder = remaining % nonSponsors.size
                    val equalPct = 100.0 / nonSponsors.size
                    nonSponsors.forEachIndexed { idx, member ->
                        val extra = if (idx < remainder) 1L else 0L
                        nonSponsorShareMap[member.id] = baseShare + extra
                        nonSponsorPctMap[member.id] = equalPct
                    }
                } else {
                    nonSponsors.forEach { member ->
                        nonSponsorShareMap[member.id] = 0L
                        nonSponsorPctMap[member.id] = 0.0
                    }
                }
            }

            SplitRule.PERCENT -> {
                if (nonSponsors.isNotEmpty() && remaining > 0L) {
                    if (abs(percentSum - 100.0) > 0.01) {
                        validationError = String.format(
                            Locale.US,
                            "Tổng %% của người chia hiện là %.1f%% (cần đúng 100%%).",
                            percentSum
                        )
                    }
                    // Largest remainder method so integer VND sums match `remaining` exactly
                    val rawShares = nonSponsors.map { member ->
                        val pct = member.percent.coerceAtLeast(0.0)
                        val exact = remaining.toDouble() * (pct / 100.0)
                        val floored = floor(exact).toLong()
                        Triple(member.id, floored, exact - floored)
                    }
                    val flooredSum = rawShares.sumOf { it.second }
                    var diff = remaining - flooredSum

                    val orderedByFraction = if (validationError == null) {
                        rawShares.sortedByDescending { it.third }
                    } else {
                        rawShares
                    }

                    val adjusted = rawShares.associate { it.first to it.second }.toMutableMap()
                    if (validationError == null && diff > 0L) {
                        var i = 0
                        while (diff > 0L && i < orderedByFraction.size) {
                            val id = orderedByFraction[i].first
                            adjusted[id] = (adjusted[id] ?: 0L) + 1L
                            diff--
                            i++
                        }
                    }

                    nonSponsors.forEach { member ->
                        nonSponsorShareMap[member.id] = adjusted[member.id] ?: 0L
                        nonSponsorPctMap[member.id] = member.percent.coerceAtLeast(0.0)
                    }
                } else {
                    nonSponsors.forEach { member ->
                        nonSponsorShareMap[member.id] = 0L
                        nonSponsorPctMap[member.id] = member.percent.coerceAtLeast(0.0)
                    }
                }
            }
        }

        val shareResults = members.map { member ->
            if (member.isSponsor) {
                val sponsorAmt = member.sponsorAmount.coerceAtLeast(0L)
                MemberShareResult(
                    member = member,
                    amountToPay = sponsorAmt,
                    effectivePercent = if (totalAmount > 0) (sponsorAmt.toDouble() / totalAmount) * 100.0 else 0.0,
                    note = "Tài trợ (không chia phần dư)"
                )
            } else {
                val toPay = nonSponsorShareMap[member.id] ?: 0L
                val pct = nonSponsorPctMap[member.id] ?: 0.0
                val ruleNote = when {
                    remaining <= 0L -> "Đã được tài trợ đủ"
                    rule == SplitRule.PERCENT -> String.format(Locale.US, "Chia %.1f%% phần còn lại", pct)
                    else -> "Chia đều phần còn lại"
                }
                MemberShareResult(
                    member = member,
                    amountToPay = toPay,
                    effectivePercent = pct,
                    note = ruleNote
                )
            }
        }

        return BillCalculationResult(
            totalAmount = totalAmount,
            totalSponsored = totalSponsored,
            remainingToSplit = remaining.coerceAtLeast(0L),
            shares = shareResults,
            percentSum = percentSum,
            validationError = validationError
        )
    }
}
