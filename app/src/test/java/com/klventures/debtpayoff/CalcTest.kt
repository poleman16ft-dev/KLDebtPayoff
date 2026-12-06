package com.klventures.debtpayoff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    private val d0 = LocalDate.of(2026, 1, 1)

    private fun debt(
        bal: Double, apr: Double, pay: Double = 0.0, events: List<DebtEvent> = emptyList(),
    ) = Debt("id", "Card", bal, d0, apr, pay, events)

    private fun ev(t: EventType, date: LocalDate, amt: Double, extra: Boolean = false) =
        DebtEvent(newId(), t, date, amt, "", extra)

    // ---------- projection ----------

    @Test fun zeroInterestPaysEvenly() {
        val p = Calc.project(1200.0, 0.0, 100.0, startDate = d0)
        assertEquals(12, p.months)
        assertEquals(0.0, p.totalInterest, 0.001)
        assertEquals(1200.0, p.totalPaid, 0.001)
        assertEquals(LocalDate.of(2027, 1, 1), p.payoffDate)
        assertEquals(0.0, p.rows.last().balance, 0.0)
    }

    @Test fun matchesStandardLoanFormula() {
        // $10,000 @ 12% APR over 12 months -> payment $888.49 (textbook), total interest about $661.9
        val p = Calc.project(10000.0, 12.0, 888.49, startDate = d0)
        assertEquals(12, p.months)
        assertEquals(661.9, p.totalInterest, 1.0)
        assertTrue(p.paysOff)
    }

    @Test fun paymentBelowInterestNeverPaysOff() {
        // $5,000 @ 24% => $100/mo interest; paying $50 can't win
        val p = Calc.project(5000.0, 24.0, 50.0, startDate = d0)
        assertFalse(p.paysOff)
        assertNull(p.payoffDate)
        assertTrue(p.rows.size < 10) // stops early instead of running 100 years
    }

    @Test fun paymentEqualToInterestNeverPaysOff() {
        val p = Calc.project(5000.0, 24.0, 100.0, startDate = d0)
        assertFalse(p.paysOff)
    }

    @Test fun zeroPaymentNeverPaysOff() {
        assertFalse(Calc.project(1000.0, 18.0, 0.0, startDate = d0).paysOff)
    }

    @Test fun extraPaymentsSaveTimeAndInterest() {
        val base = Calc.project(5000.0, 19.99, 150.0, startDate = d0)
        val more = Calc.project(5000.0, 19.99, 150.0, extraMonthly = 100.0, startDate = d0)
        assertTrue(base.paysOff && more.paysOff)
        assertTrue(more.months < base.months)
        assertTrue(more.totalInterest < base.totalInterest)
        // paid = original balance + interest, always
        assertEquals(5000.0 + more.totalInterest, more.totalPaid, 0.05)
        assertEquals(5000.0 + base.totalInterest, base.totalPaid, 0.05)
    }

    @Test fun lumpSumHelps() {
        val base = Calc.project(5000.0, 19.99, 150.0, startDate = d0)
        val lump = Calc.project(5000.0, 19.99, 150.0, lump = 1000.0, lumpMonth = 3, startDate = d0)
        assertTrue(lump.months < base.months)
        assertTrue(lump.totalInterest < base.totalInterest)
        assertEquals(150.0 + 1000.0, lump.rows[2].payment, 0.001)
    }

    @Test fun lumpSumRescuesUnpayableDebtLaterOn() {
        // payment alone never pays off, but a big lump later still doesn't make a payoff possible
        val p = Calc.project(5000.0, 24.0, 50.0, lump = 500.0, lumpMonth = 4, startDate = d0)
        assertFalse(p.paysOff)
    }

    @Test fun lumpSumThatClearsEverything() {
        val p = Calc.project(5000.0, 24.0, 50.0, lump = 6000.0, lumpMonth = 2, startDate = d0)
        assertTrue(p.paysOff)
        assertEquals(2, p.months)
    }

    @Test fun lastPaymentIsTrimmedToBalance() {
        val p = Calc.project(250.0, 0.0, 100.0, startDate = d0)
        assertEquals(3, p.months)
        assertEquals(50.0, p.rows.last().payment, 0.001)
    }

    @Test fun alreadyPaidOff() {
        val p = Calc.project(0.0, 20.0, 100.0, startDate = d0)
        assertEquals(0, p.months)
        assertTrue(p.paysOff)
    }

    @Test fun requiredPaymentActuallyWorks() {
        for ((bal, apr, n) in listOf(Triple(8000.0, 22.9, 24), Triple(1500.0, 0.0, 10), Triple(25000.0, 7.5, 60))) {
            val pay = Calc.requiredPayment(bal, apr, n)
            val ok = Calc.project(bal, apr, pay, startDate = d0)
            assertTrue("n=$n should finish in <= $n months, got ${ok.months}", ok.paysOff && ok.months <= n)
            val short = Calc.project(bal, apr, pay - 1.0, startDate = d0)
            assertTrue("a dollar less should take longer than $n", !short.paysOff || short.months > n)
        }
    }

    // ---------- live tracker ----------

    @Test fun noEventsNoInterestAtZeroApr() {
        val s = Calc.snapshot(debt(1000.0, 0.0), LocalDate.of(2026, 6, 1))
        assertEquals(1000.0, s.balance, 0.0)
        assertEquals(0.0, s.totalInterest, 0.0)
    }

    @Test fun dailyInterestAccrues() {
        // 36.5% APR => 0.1%/day; 10 days => 1000 * 1.001^10 = 1010.045
        val s = Calc.snapshot(debt(1000.0, 36.5), d0.plusDays(10))
        assertEquals(1010.05, s.balance, 0.011)
        assertEquals(10.05, s.totalInterest, 0.011)
        assertEquals(1.01, s.dailyInterest, 0.011)
    }

    @Test fun paymentsChargesAndExtrasTracked() {
        val events = listOf(
            ev(EventType.PAYMENT, d0.plusDays(1), 100.0),
            ev(EventType.PAYMENT, d0.plusDays(2), 50.0, extra = true),
            ev(EventType.CHARGE, d0.plusDays(3), 25.0),
        )
        val s = Calc.snapshot(debt(1000.0, 0.0, events = events), d0.plusDays(30))
        assertEquals(875.0, s.balance, 0.001)
        assertEquals(150.0, s.totalPaid, 0.001)
        assertEquals(50.0, s.extraPaid, 0.001)
        assertEquals(25.0, s.totalCharges, 0.001)
    }

    @Test fun futureEventsAreIgnoredUntilTheirDate() {
        val events = listOf(ev(EventType.PAYMENT, d0.plusDays(20), 500.0))
        assertEquals(1000.0, Calc.snapshot(debt(1000.0, 0.0, events = events), d0.plusDays(10)).balance, 0.001)
        assertEquals(500.0, Calc.snapshot(debt(1000.0, 0.0, events = events), d0.plusDays(20)).balance, 0.001)
    }

    @Test fun paymentLargerThanBalanceClampsToZero() {
        val events = listOf(ev(EventType.PAYMENT, d0.plusDays(1), 150.0))
        val s = Calc.snapshot(debt(100.0, 0.0, events = events), d0.plusDays(2))
        assertEquals(0.0, s.balance, 0.0)
        assertEquals(100.0, s.totalPaid, 0.001)
    }

    @Test fun statementBalanceOverridesComputedBalance() {
        val events = listOf(
            ev(EventType.PAYMENT, d0.plusDays(5), 100.0),
            ev(EventType.STATEMENT, d0.plusDays(10), 950.0),
        )
        val s = Calc.snapshot(debt(1000.0, 0.0, events = events), d0.plusDays(10))
        assertEquals(950.0, s.balance, 0.001)
        assertEquals(50.0, s.adjustments, 0.001) // we expected 900, statement says 950
    }

    @Test fun sameDayStatementComesAfterPayment() {
        val day = d0.plusDays(4)
        val events = listOf(
            ev(EventType.STATEMENT, day, 800.0),
            ev(EventType.PAYMENT, day, 200.0),
        )
        assertEquals(800.0, Calc.snapshot(debt(1000.0, 0.0, events = events), day).balance, 0.001)
    }

    @Test fun interestKeepsAccruingAfterPayments() {
        val events = listOf(ev(EventType.PAYMENT, d0.plusDays(5), 500.0))
        val s = Calc.snapshot(debt(1000.0, 36.5, events = events), d0.plusDays(10))
        val expected = (1000.0 * Math.pow(1.001, 5.0) - 500.0) * Math.pow(1.001, 5.0)
        assertEquals(expected, s.balance, 0.02)
    }

    // ---------- storage ----------

    @Test fun jsonRoundTrip() {
        val original = listOf(
            debt(1234.56, 24.99, 75.0, listOf(
                ev(EventType.PAYMENT, d0.plusDays(3), 75.0),
                ev(EventType.PAYMENT, d0.plusDays(9), 20.0, extra = true),
                ev(EventType.CHARGE, d0.plusDays(12), 9.99),
                ev(EventType.STATEMENT, d0.plusDays(15), 1100.0),
            )).copy(name = "Chase \"Sapphire\" card"),
            debt(0.0, 0.0),
        )
        val back = DebtJson.decode(DebtJson.encode(original))
        assertEquals(original, back)
    }
}
