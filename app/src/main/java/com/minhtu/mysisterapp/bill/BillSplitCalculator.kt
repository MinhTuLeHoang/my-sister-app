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

    fun formatWeight(weight: Double): String {
        val rounded = Math.round(weight * 100.0) / 100.0
        return if (rounded == floor(rounded)) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatWeightRole(weight: Double): String {
        val rounded = Math.round(weight * 100.0) / 100.0
        return if (rounded == 1.0) "" else "x${formatWeight(rounded)}"
    }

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
        @Suppress("UNUSED_PARAMETER") rule: SplitRule,
        members: List<BillMember>
    ): BillCalculationResult {
        if (members.isEmpty()) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = 0L,
                totalFixed = 0L,
                remainingToSplit = totalAmount,
                totalWeight = 0.0,
                isAllWeightsEqual = true,
                shares = emptyList(),
                validationError = "Hãy thêm ít nhất 1 thành viên để chia tiền."
            )
        }

        val sponsors = members.filter { it.isSponsor }
        val fixedMembers = members.filter { !it.isSponsor && it.isFixed }
        val weightMembers = members.filter { !it.isSponsor && !it.isFixed }

        val totalSponsored = sponsors.sumOf { it.sponsorAmount.coerceAtLeast(0L) }
        val totalFixed = fixedMembers.sumOf { it.fixedAmount.coerceAtLeast(0L) }
        val deductedTotal = totalSponsored + totalFixed
        val remaining = totalAmount - deductedTotal
        val totalWeight = weightMembers.sumOf { it.weight.coerceAtLeast(0.0) }

        val isAllWeightsEqual = weightMembers.size <= 1 || run {
            val firstW = weightMembers.first().weight.coerceAtLeast(0.0)
            weightMembers.all { abs(it.weight.coerceAtLeast(0.0) - firstW) < 0.001 }
        }

        if (totalAmount <= 0L) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                totalFixed = totalFixed,
                remainingToSplit = 0L,
                totalWeight = totalWeight,
                isAllWeightsEqual = isAllWeightsEqual,
                shares = members.map { m ->
                    val role = when {
                        m.isSponsor -> "Tài trợ"
                        m.isFixed -> "Cố định"
                        isAllWeightsEqual -> "Chia đều"
                        else -> formatWeightRole(m.weight)
                    }
                    val amt = when {
                        m.isSponsor -> m.sponsorAmount.coerceAtLeast(0L)
                        m.isFixed -> m.fixedAmount.coerceAtLeast(0L)
                        else -> 0L
                    }
                    MemberShareResult(m, amt, role, m.note.trim())
                },
                validationError = "Hãy nhập tổng số tiền lớn hơn 0."
            )
        }

        if (deductedTotal > totalAmount) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                totalFixed = totalFixed,
                remainingToSplit = 0L,
                totalWeight = totalWeight,
                isAllWeightsEqual = isAllWeightsEqual,
                shares = members.map { m ->
                    val role = when {
                        m.isSponsor -> "Tài trợ"
                        m.isFixed -> "Cố định"
                        isAllWeightsEqual -> "Chia đều"
                        else -> formatWeightRole(m.weight)
                    }
                    val amt = when {
                        m.isSponsor -> m.sponsorAmount.coerceAtLeast(0L)
                        m.isFixed -> m.fixedAmount.coerceAtLeast(0L)
                        else -> 0L
                    }
                    MemberShareResult(m, amt, role, m.note.trim())
                },
                validationError = "Tổng tiền tài trợ + cố định (${formatCurrency(deductedTotal)}) vượt quá tổng hóa đơn (${formatCurrency(totalAmount)})."
            )
        }

        if (remaining > 0L && weightMembers.isEmpty()) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                totalFixed = totalFixed,
                remainingToSplit = remaining,
                totalWeight = 0.0,
                isAllWeightsEqual = true,
                shares = members.map { m ->
                    val role = if (m.isSponsor) "Tài trợ" else "Cố định"
                    val amt = if (m.isSponsor) m.sponsorAmount.coerceAtLeast(0L) else m.fixedAmount.coerceAtLeast(0L)
                    MemberShareResult(m, amt, role, m.note.trim())
                },
                validationError = "Còn ${formatCurrency(remaining)} chưa có ai chia. Hãy thêm thành viên chia theo hệ số."
            )
        }

        if (remaining > 0L && totalWeight <= 0.0) {
            return BillCalculationResult(
                totalAmount = totalAmount,
                totalSponsored = totalSponsored,
                totalFixed = totalFixed,
                remainingToSplit = remaining,
                totalWeight = 0.0,
                isAllWeightsEqual = isAllWeightsEqual,
                shares = members.map { m ->
                    val role = when {
                        m.isSponsor -> "Tài trợ"
                        m.isFixed -> "Cố định"
                        else -> formatWeightRole(m.weight)
                    }
                    val amt = when {
                        m.isSponsor -> m.sponsorAmount.coerceAtLeast(0L)
                        m.isFixed -> m.fixedAmount.coerceAtLeast(0L)
                        else -> 0L
                    }
                    MemberShareResult(m, amt, role, m.note.trim())
                },
                validationError = "Tổng hệ số phải lớn hơn 0."
            )
        }

        // Largest remainder method so integer VND shares match `remaining` exactly
        val weightShareMap = mutableMapOf<String, Long>()
        if (remaining > 0L && weightMembers.isNotEmpty() && totalWeight > 0.0) {
            val rawShares = weightMembers.map { m ->
                val w = m.weight.coerceAtLeast(0.0)
                val exact = remaining.toDouble() * (w / totalWeight)
                val floored = floor(exact).toLong()
                Triple(m.id, floored, exact - floored)
            }
            val flooredSum = rawShares.sumOf { it.second }
            var diff = remaining - flooredSum
            val adjusted = rawShares.associate { it.first to it.second }.toMutableMap()
            val byRemainder = rawShares.sortedByDescending { it.third }
            var idx = 0
            while (diff > 0L && idx < byRemainder.size) {
                val id = byRemainder[idx].first
                adjusted[id] = (adjusted[id] ?: 0L) + 1L
                diff--
                idx++
            }
            weightMembers.forEach { m ->
                weightShareMap[m.id] = adjusted[m.id] ?: 0L
            }
        }

        val shareResults = members.map { m ->
            when {
                m.isSponsor -> MemberShareResult(
                    member = m,
                    amountToPay = m.sponsorAmount.coerceAtLeast(0L),
                    roleLabel = "Tài trợ",
                    note = m.note.trim()
                )

                m.isFixed -> MemberShareResult(
                    member = m,
                    amountToPay = m.fixedAmount.coerceAtLeast(0L),
                    roleLabel = "Cố định",
                    note = m.note.trim()
                )

                else -> {
                    val toPay = weightShareMap[m.id] ?: 0L
                    val role = when {
                        remaining <= 0L -> "Đã đủ tiền"
                        isAllWeightsEqual -> "Chia đều"
                        else -> formatWeightRole(m.weight)
                    }
                    MemberShareResult(
                        member = m,
                        amountToPay = toPay,
                        roleLabel = role,
                        note = m.note.trim()
                    )
                }
            }
        }

        return BillCalculationResult(
            totalAmount = totalAmount,
            totalSponsored = totalSponsored,
            totalFixed = totalFixed,
            remainingToSplit = remaining.coerceAtLeast(0L),
            totalWeight = totalWeight,
            isAllWeightsEqual = isAllWeightsEqual,
            shares = shareResults,
            validationError = null
        )
    }

    /**
     * Aggregates multiple bills into a single settlement report:
     * - Calculates each bill's own split breakdown.
     * - Tracks totalPaid (from each bill's payerPersonId) and totalOwed per person.
     * - Simplifies net balances into at most (N - 1) transfers using greedy matching.
     */
    fun calculateConsolidatedReport(
        bills: List<BillSplitRecord>,
        personNameMap: Map<String, String>
    ): ConsolidatedReportResult {
        val sortedBills = bills.sortedBy { it.dateMillis }
        val namesByKey = linkedMapOf<String, String>()
        val paidByKey = mutableMapOf<String, Long>()
        val owedByKey = mutableMapOf<String, Long>()
        var missingPayerCount = 0

        val items = sortedBills.map { bill ->
            val resolvedMembers = bill.members.map { m ->
                val displayName = m.personId?.let { personNameMap[it] } ?: m.name
                m.copy(name = displayName)
            }
            val calc = calculate(bill.totalAmount, bill.rule, resolvedMembers)
            calc.shares.forEach { share ->
                val key = share.member.personId?.takeIf { it.isNotBlank() }
                    ?: "name:${normalizeSearch(share.member.name.trim())}"
                if (key !in namesByKey) {
                    namesByKey[key] = share.member.name.trim().ifBlank { "Không tên" }
                }
                owedByKey[key] = (owedByKey[key] ?: 0L) + share.amountToPay
            }

            val payerId = bill.payerPersonId?.takeIf { it.isNotBlank() }
            val payerName = if (payerId != null) {
                val resolved = personNameMap[payerId]
                    ?: bill.members.firstOrNull { it.personId == payerId }?.name
                if (!resolved.isNullOrBlank()) {
                    if (payerId !in namesByKey) {
                        namesByKey[payerId] = resolved
                    }
                    paidByKey[payerId] = (paidByKey[payerId] ?: 0L) + bill.totalAmount
                    resolved
                } else {
                    missingPayerCount++
                    null
                }
            } else {
                missingPayerCount++
                null
            }

            ConsolidatedBillItem(
                bill = bill.copy(members = resolvedMembers),
                calc = calc,
                payerName = payerName
            )
        }

        val settlements = namesByKey.entries.map { (key, name) ->
            val paid = paidByKey[key] ?: 0L
            val owed = owedByKey[key] ?: 0L
            PersonSettlement(
                personKey = key,
                name = name,
                totalPaid = paid,
                totalOwed = owed,
                netBalance = paid - owed
            )
        }.sortedWith(compareByDescending<PersonSettlement> { it.netBalance }.thenBy { it.name })

        // Greedy debt simplification (largest debtor pays largest creditor)
        val debtors = settlements.filter { it.netBalance < 0L }
            .map { it.name to (-it.netBalance) }
            .sortedByDescending { it.second }
            .toMutableList()
        val creditors = settlements.filter { it.netBalance > 0L }
            .map { it.name to it.netBalance }
            .sortedByDescending { it.second }
            .toMutableList()

        val transfers = mutableListOf<SettlementTransfer>()
        var di = 0
        var ci = 0
        while (di < debtors.size && ci < creditors.size) {
            val (debtorName, debtAmt) = debtors[di]
            val (creditorName, creditAmt) = creditors[ci]
            val transferAmt = minOf(debtAmt, creditAmt)
            if (transferAmt > 0L) {
                transfers.add(
                    SettlementTransfer(
                        fromName = debtorName,
                        toName = creditorName,
                        amount = transferAmt
                    )
                )
            }
            val remDebt = debtAmt - transferAmt
            val remCredit = creditAmt - transferAmt
            debtors[di] = debtorName to remDebt
            creditors[ci] = creditorName to remCredit
            if (remDebt <= 0L) di++
            if (remCredit <= 0L) ci++
        }

        return ConsolidatedReportResult(
            items = items,
            totalAmount = items.sumOf { it.bill.totalAmount },
            settlements = settlements,
            transfers = transfers,
            missingPayerCount = missingPayerCount
        )
    }
}
