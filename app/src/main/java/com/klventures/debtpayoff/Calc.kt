package com.klventures.debtpayoff

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

enum class EventType { PAYMENT, CHARGE, STATEMENT }

/** One thing that happened to a debt: a payment (regular or extra), a new charge, or a statement balance sync. */
data class DebtEvent(
    val id: String,
    val type: EventType,
    val date: LocalDate,
    val amount: Double,
    val note: String = "",
    val extra: Boolean = false,
)

data class Debt(
    val id: String,
    val name: String,
    val startBalance: Double,
    val startDate: LocalDate,
    /** Annual percentage rate, e.g. 24.99 */
    val apr: Double,
    /** What the user normally pays each month */
    val usualPayment: Double,
    val events: List<DebtEvent> = emptyList(),
)

data class Snapshot(
    val balance: Double,
    val totalPaid: Double,
    val extraPaid: Double,
    val totalInterest: Double,
    val totalCharges: Double,
    /** Net change from "statement balance" syncs (positive = statement was higher than we computed) */
    val adjustments: Double,
    val dailyInterest: Double,
)

data class Row(
    val month: Int,
    val date: LocalDate,
    val payment: Double,
    val interest: Double,
    val principal: Double,
    val balance: Double,
)

data class Projection(
    val months: Int,
    val totalInterest: Double,
    val totalPaid: Double,
    val payoffDate: LocalDate?,
    val rows: List<Row>,
    val paysOff: Boolean,
)

fun round2(x: Double): Double = (x * 100.0).roundToLong() / 100.0

object Calc {
    const val MAX_MONTHS = 1200

    /**
     * Live balance as of [asOf]. Interest accrues daily at APR/365, compounding daily (how cards behave).
     * Events dated after [asOf] are ignored. Same-day order: charges, payments, then statement sync.
     */
    fun snapshot(debt: Debt, asOf: LocalDate): Snapshot {
        var bal = debt.startBalance
        var cursor = debt.startDate
        var paid = 0.0
        var extra = 0.0
        var interest = 0.0
        var charges = 0.0
        var adj = 0.0
        val daily = 1.0 + debt.apr / 100.0 / 365.0

        fun accrue(to: LocalDate) {
            if (to.isAfter(cursor)) {
                val days = ChronoUnit.DAYS.between(cursor, to).toDouble()
                val i = bal * (daily.pow(days) - 1.0)
                bal += i
                interest += i
                cursor = to
            }
        }

        val sorted = debt.events
            .filter { !it.date.isAfter(asOf) }
            .sortedWith(compareBy<DebtEvent>({ it.date }, { it.type.ordinal }))

        for (e in sorted) {
            accrue(e.date)
            bal = round2(bal)
            when (e.type) {
                EventType.PAYMENT -> {
                    val applied = min(e.amount, bal)
                    bal -= applied
                    paid += applied
                    if (e.extra) extra += applied
                }
                EventType.CHARGE -> {
                    bal += e.amount
                    charges += e.amount
                }
                EventType.STATEMENT -> {
                    adj += e.amount - bal
                    bal = e.amount
                }
            }
            bal = round2(bal)
        }
        accrue(asOf)
        bal = round2(bal)
        return Snapshot(
            balance = bal,
            totalPaid = round2(paid),
            extraPaid = round2(extra),
            totalInterest = round2(interest),
            totalCharges = round2(charges),
            adjustments = round2(adj),
            dailyInterest = round2(bal * debt.apr / 100.0 / 365.0),
        )
    }

    /**
     * Month-by-month payoff projection (interest = balance x APR/12 each month).
     * First payment lands one month after [startDate].
     * [lump] is a one-time extra payment made in month [lumpMonth] (1 = first payment).
     */
    fun project(
        balance: Double,
        apr: Double,
        payment: Double,
        extraMonthly: Double = 0.0,
        lump: Double = 0.0,
        lumpMonth: Int = 1,
        startDate: LocalDate = LocalDate.now(),
    ): Projection {
        var bal = round2(balance)
        if (bal <= 0.0) return Projection(0, 0.0, 0.0, startDate, emptyList(), true)
        val r = apr / 100.0 / 12.0
        val rows = ArrayList<Row>()
        var totInterest = 0.0
        var totPaid = 0.0
        var m = 0
        val lastSpecial = if (lump > 0.0) lumpMonth else 1
        var paysOff = true

        while (bal > 0.0) {
            if (m >= MAX_MONTHS) { paysOff = false; break }
            m++
            val prev = bal
            val interest = round2(bal * r)
            var pay = payment + extraMonthly + (if (m == lumpMonth) lump else 0.0)
            pay = min(pay, round2(bal + interest))
            if (pay < 0.0) pay = 0.0
            bal = round2(bal + interest - pay)
            totInterest += interest
            totPaid += pay
            rows.add(Row(m, startDate.plusMonths(m.toLong()), round2(pay), interest, round2(pay - interest), bal))
            // Once every special payment is behind us, a balance that isn't falling never will.
            if (m > lastSpecial && bal >= prev) { paysOff = false; break }
        }
        val months = rows.size
        return Projection(
            months = months,
            totalInterest = round2(totInterest),
            totalPaid = round2(totPaid),
            payoffDate = if (paysOff) startDate.plusMonths(months.toLong()) else null,
            rows = rows,
            paysOff = paysOff,
        )
    }

    /** Monthly payment (rounded up to the cent) that clears [balance] in [months] months. */
    fun requiredPayment(balance: Double, apr: Double, months: Int): Double {
        if (balance <= 0.0 || months <= 0) return 0.0
        val r = apr / 100.0 / 12.0
        val raw = if (r == 0.0) balance / months
        else balance * r / (1.0 - (1.0 + r).pow(-months.toDouble()))
        return ceil(raw * 100.0 - 1e-9) / 100.0
    }
}
