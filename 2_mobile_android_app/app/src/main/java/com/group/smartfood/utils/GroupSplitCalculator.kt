package com.group.smartfood.utils

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.json.JSONObject

enum class SplitMode {
    BY_ITEM,
    SPLIT_EQUAL
}

data class GroupMemberLine(
    val memberName: String,
    val itemName: String,
    val amount: Long,
    val quantity: Int = 1
)

data class MemberBillShare(
    val memberName: String,
    val itemsSubtotal: Long,
    val shippingShare: Long,
    val discountShare: Long,
    val finalPayable: Long,
    val isPaid: Boolean = false
)

data class GroupSplitSummary(
    val mode: SplitMode,
    val itemsSubtotal: Long,
    val shippingFee: Long,
    val discountAmount: Long,
    val grandTotal: Long,
    val memberShares: List<MemberBillShare>,
    val roomCode: String? = null
) {
    fun toGroupBillSplitJsonString(): String {
        val root = JsonObject().apply {
            addProperty("mode", mode.name)
            if (!roomCode.isNullOrBlank()) {
                addProperty("room_code", roomCode)
            }
            addProperty("subtotal", itemsSubtotal)
            addProperty("shipping_fee", shippingFee)
            addProperty("discount_amount", discountAmount)
            addProperty("grand_total", grandTotal)
            val membersArr = JsonArray()
            memberShares.forEach { share ->
                val obj = JsonObject().apply {
                    addProperty("name", share.memberName)
                    addProperty("items_subtotal", share.itemsSubtotal)
                    addProperty("shipping_share", share.shippingShare)
                    addProperty("discount_share", share.discountShare)
                    addProperty("amount_due", share.finalPayable)
                    addProperty("is_paid", share.isPaid)
                }
                membersArr.add(obj)
            }
            add("members", membersArr)
        }
        return root.toString()
    }

    /**
     * Returns an org.json.JSONObject ready for POST /api/orders `group_bill_split` (must be JSON object).
     */
    fun toGroupBillSplitJson(): JSONObject = JSONObject(toGroupBillSplitJsonString())
}

/**
 * Exact group bill splitter supporting BY_ITEM and SPLIT_EQUAL modes with shipping, voucher discount,
 * and deterministic rounding remainder reconciliation so sum(finalPayable) == grandTotal always holds.
 */
object GroupSplitCalculator {

    fun calculate(
        lines: List<GroupMemberLine>,
        allMemberNames: List<String> = emptyList(),
        shippingFee: Long = 15000L,
        discountAmount: Long = 0L,
        mode: SplitMode = SplitMode.BY_ITEM,
        paidMembers: Set<String> = emptySet(),
        roomCode: String? = null
    ): GroupSplitSummary {
        val safeShipping = shippingFee.coerceAtLeast(0L)
        val safeDiscount = discountAmount.coerceAtLeast(0L)

        val orderedMembers = LinkedHashSet<String>()
        allMemberNames.forEach { name ->
            val clean = name.trim()
            if (clean.isNotEmpty()) orderedMembers.add(clean)
        }
        val subtotalByMember = LinkedHashMap<String, Long>()
        lines.forEach { line ->
            val member = line.memberName.trim().ifEmpty { "Thành viên" }
            orderedMembers.add(member)
            val lineAmt = line.amount.coerceAtLeast(0L)
            subtotalByMember[member] = (subtotalByMember[member] ?: 0L) + lineAmt
        }

        val members = orderedMembers.toList()
        val totalItemsSubtotal = subtotalByMember.values.sum()
        val effectiveDiscount = safeDiscount.coerceAtMost(totalItemsSubtotal + safeShipping)
        val grandTotal = (totalItemsSubtotal + safeShipping - effectiveDiscount).coerceAtLeast(0L)

        if (members.isEmpty()) {
            return GroupSplitSummary(
                mode = mode,
                itemsSubtotal = totalItemsSubtotal,
                shippingFee = safeShipping,
                discountAmount = effectiveDiscount,
                grandTotal = grandTotal,
                memberShares = emptyList(),
                roomCode = roomCode
            )
        }

        val shares = when (mode) {
            SplitMode.SPLIT_EQUAL -> computeSplitEqual(
                members = members,
                subtotalByMember = subtotalByMember,
                shippingFee = safeShipping,
                effectiveDiscount = effectiveDiscount,
                grandTotal = grandTotal,
                paidMembers = paidMembers
            )
            SplitMode.BY_ITEM -> computeByItem(
                members = members,
                subtotalByMember = subtotalByMember,
                shippingFee = safeShipping,
                effectiveDiscount = effectiveDiscount,
                grandTotal = grandTotal,
                paidMembers = paidMembers
            )
        }

        return GroupSplitSummary(
            mode = mode,
            itemsSubtotal = totalItemsSubtotal,
            shippingFee = safeShipping,
            discountAmount = effectiveDiscount,
            grandTotal = grandTotal,
            memberShares = shares,
            roomCode = roomCode
        )
    }

    private fun computeSplitEqual(
        members: List<String>,
        subtotalByMember: Map<String, Long>,
        shippingFee: Long,
        effectiveDiscount: Long,
        grandTotal: Long,
        paidMembers: Set<String>
    ): List<MemberBillShare> {
        val n = members.size
        val shippingShares = distributeEvenly(shippingFee, n)
        val discountShares = distributeEvenly(effectiveDiscount, n)
        val payableShares = distributeEvenly(grandTotal, n)

        return members.mapIndexed { idx, name ->
            MemberBillShare(
                memberName = name,
                itemsSubtotal = subtotalByMember[name] ?: 0L,
                shippingShare = shippingShares[idx],
                discountShare = discountShares[idx],
                finalPayable = payableShares[idx],
                isPaid = name in paidMembers
            )
        }
    }

    private fun computeByItem(
        members: List<String>,
        subtotalByMember: Map<String, Long>,
        shippingFee: Long,
        effectiveDiscount: Long,
        grandTotal: Long,
        paidMembers: Set<String>
    ): List<MemberBillShare> {
        val activeIndices = members.indices.filter { (subtotalByMember[members[it]] ?: 0L) > 0L }
            .ifEmpty { members.indices.toList() }

        val shippingPerMember = LongArray(members.size)
        val activeShipping = distributeEvenly(shippingFee, activeIndices.size)
        activeIndices.forEachIndexed { activePos, memberIdx ->
            shippingPerMember[memberIdx] = activeShipping[activePos]
        }

        // Gross per member before discount
        val grossPerMember = LongArray(members.size) { idx ->
            (subtotalByMember[members[idx]] ?: 0L) + shippingPerMember[idx]
        }

        // Distribute effectiveDiscount proportionally to item subtotals (fallback to gross if subtotals are 0),
        // capped at each member's gross so no member has negative payable.
        val weights = LongArray(members.size) { idx ->
            val itemSub = subtotalByMember[members[idx]] ?: 0L
            if (itemSub > 0L) itemSub else 0L
        }
        val useGrossWeights = weights.sum() == 0L
        val effectiveWeights = if (useGrossWeights) grossPerMember else weights

        val discountPerMember = distributeProportionallyCapped(
            totalToDistribute = effectiveDiscount,
            weights = effectiveWeights,
            caps = grossPerMember
        )

        val payablePerMember = LongArray(members.size) { idx ->
            (grossPerMember[idx] - discountPerMember[idx]).coerceAtLeast(0L)
        }

        // Final invariant guard (guaranteed exact, keeps safety net against any edge case)
        val diff = grandTotal - payablePerMember.sum()
        if (diff != 0L && activeIndices.isNotEmpty()) {
            val target = activeIndices.first()
            payablePerMember[target] = (payablePerMember[target] + diff).coerceAtLeast(0L)
        }

        return members.mapIndexed { idx, name ->
            MemberBillShare(
                memberName = name,
                itemsSubtotal = subtotalByMember[name] ?: 0L,
                shippingShare = shippingPerMember[idx],
                discountShare = discountPerMember[idx],
                finalPayable = payablePerMember[idx],
                isPaid = name in paidMembers
            )
        }
    }

    private fun distributeEvenly(total: Long, count: Int): LongArray {
        val result = LongArray(count)
        if (count <= 0 || total <= 0L) return result
        val base = total / count
        val remainder = (total % count).toInt()
        for (i in 0 until count) {
            result[i] = base + if (i < remainder) 1L else 0L
        }
        return result
    }

    private fun distributeProportionallyCapped(
        totalToDistribute: Long,
        weights: LongArray,
        caps: LongArray
    ): LongArray {
        val n = weights.size
        val allocated = LongArray(n)
        var remaining = totalToDistribute.coerceAtLeast(0L)
        if (n == 0 || remaining == 0L) return allocated

        // Iterative largest-remainder distribution respecting caps
        while (remaining > 0L) {
            val eligible = (0 until n).filter { allocated[it] < caps[it] && weights[it] > 0L }
                .ifEmpty { (0 until n).filter { allocated[it] < caps[it] } }
            if (eligible.isEmpty()) break

            val weightSum = eligible.sumOf { if (weights[it] > 0L) weights[it] else 1L }
            var addedThisRound = 0L

            data class Fraction(val index: Int, val numeratorRem: Long)
            val fractions = mutableListOf<Fraction>()

            for (idx in eligible) {
                val w = if (weights[idx] > 0L) weights[idx] else 1L
                val exactNum = remaining * w
                val floorPart = exactNum / weightSum
                val remNum = exactNum % weightSum
                val room = caps[idx] - allocated[idx]
                val take = minOf(floorPart, room)
                allocated[idx] += take
                addedThisRound += take
                if (allocated[idx] < caps[idx]) {
                    fractions.add(Fraction(idx, remNum))
                }
            }

            remaining -= addedThisRound
            if (remaining <= 0L) break

            if (addedThisRound == 0L || fractions.isNotEmpty()) {
                fractions.sortWith(compareByDescending<Fraction> { it.numeratorRem }.thenBy { it.index })
                var distributedRemainder = 0L
                for (f in fractions) {
                    if (remaining <= 0L) break
                    if (allocated[f.index] < caps[f.index]) {
                        allocated[f.index] += 1L
                        remaining -= 1L
                        distributedRemainder += 1L
                    }
                }
                if (addedThisRound == 0L && distributedRemainder == 0L) break
            }
        }
        return allocated
    }
}
