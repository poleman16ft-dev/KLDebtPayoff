package com.klventures.debtpayoff

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatIfTab(debt: Debt, pad: PaddingValues) {
    val today = LocalDate.now()
    val snap = remember(debt) { Calc.snapshot(debt, today) }

    var balStr by rememberSaveable(debt.id) { mutableStateOf(fmtNum(snap.balance)) }
    var aprStr by rememberSaveable(debt.id) { mutableStateOf(fmtNum(debt.apr)) }
    var payStr by rememberSaveable(debt.id) { mutableStateOf(fmtNum(debt.usualPayment)) }
    var extraStr by rememberSaveable(debt.id) { mutableStateOf("0") }
    var lumpStr by rememberSaveable(debt.id) { mutableStateOf("0") }
    var lumpMonthStr by rememberSaveable(debt.id) { mutableStateOf("1") }
    var goalStr by rememberSaveable(debt.id) { mutableStateOf("24") }
    var showSchedule by rememberSaveable(debt.id) { mutableStateOf(false) }

    val bal = balStr.num() ?: 0.0
    val apr = aprStr.num() ?: 0.0
    val pay = payStr.num() ?: 0.0
    val extra = extraStr.num() ?: 0.0
    val lump = lumpStr.num() ?: 0.0
    val lumpMonth = (lumpMonthStr.toIntOrNull() ?: 1).coerceAtLeast(1)
    val goalMonths = (goalStr.toIntOrNull() ?: 0).coerceIn(0, Calc.MAX_MONTHS)

    val base = remember(bal, apr, pay) { Calc.project(bal, apr, pay, startDate = today) }
    val scen = remember(bal, apr, pay, extra, lump, lumpMonth) {
        Calc.project(bal, apr, pay, extra, lump, lumpMonth, today)
    }
    val monthlyInterest = bal * apr / 100.0 / 12.0

    LazyColumn(
        modifier = Modifier.padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // ---- Inputs: your numbers ----
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Starting point")
                    Text(
                        "Pre-filled from your tracker. Change anything to play around - nothing here touches your real data.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    NumField("Balance", balStr, { balStr = it }, Modifier.fillMaxWidth(), prefix = "$")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("APR", aprStr, { aprStr = it }, Modifier.weight(1f), suffix = "%")
                        NumField("Monthly payment", payStr, { payStr = it }, Modifier.weight(1f), prefix = "$")
                    }
                    OutlinedButton(onClick = {
                        val s = Calc.snapshot(debt, LocalDate.now())
                        balStr = fmtNum(s.balance); aprStr = fmtNum(debt.apr); payStr = fmtNum(debt.usualPayment)
                        extraStr = "0"; lumpStr = "0"; lumpMonthStr = "1"
                    }) { Text("Reset to tracker values") }
                }
            }
        }

        // ---- Inputs: extras ----
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Try extra payments")
                    Text("Extra each month: ${money(extra)}", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = extra.coerceIn(0.0, 1000.0).toFloat(),
                        onValueChange = { extraStr = fmtNum((it / 5f).roundToInt() * 5.0) },
                        valueRange = 0f..1000f,
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(25, 50, 100, 250).forEach { inc ->
                            AssistChip(onClick = { extraStr = fmtNum(extra + inc) }, label = { Text("+\$$inc") })
                        }
                        AssistChip(onClick = { extraStr = "0" }, label = { Text("Clear") })
                    }
                    NumField("Extra per month (exact)", extraStr, { extraStr = it }, Modifier.fillMaxWidth(), prefix = "$")
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    Text("One-time lump sum (tax refund, bonus...)", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumField("Amount", lumpStr, { lumpStr = it }, Modifier.weight(1f), prefix = "$")
                        NumField("In month #", lumpMonthStr, { lumpMonthStr = it }, Modifier.weight(1f), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                    }
                }
            }
        }

        // ---- Results ----
        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp)) {
                    SectionTitle("Result")
                    if (bal <= 0.0) {
                        Text("Enter a balance above zero to see results.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text("", Modifier.weight(1f))
                            Text("Current plan", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                            Text("With extras", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                        }
                        HorizontalDivider()
                        CompareRow("Time to pay off", projText(base), projText(scen), boldB = true)
                        CompareRow("Debt-free on", projDate(base), projDate(scen))
                        CompareRow("Total interest", if (base.paysOff) money(base.totalInterest) else "-", if (scen.paysOff) money(scen.totalInterest) else "-")
                        CompareRow("Total paid", if (base.paysOff) money(base.totalPaid) else "-", if (scen.paysOff) money(scen.totalPaid) else "-")
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Text(
                            when {
                                base.paysOff && scen.paysOff -> {
                                    val saved = base.totalInterest - scen.totalInterest
                                    val mo = base.months - scen.months
                                    if (saved <= 0.005 && mo <= 0) "No change yet - add an extra payment above."
                                    else "You'd save ${money(saved)} in interest and finish ${durationText(mo)} sooner."
                                }
                                !base.paysOff && scen.paysOff ->
                                    "Your current payment never clears this debt (interest is about ${money(monthlyInterest)}/mo). " +
                                        "With the extras you'd be done in ${durationText(scen.months)}."
                                else ->
                                    "Payments of ${money(pay + extra)}/mo don't beat the interest (about ${money(monthlyInterest)}/mo). " +
                                        "You need more than that each month."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // ---- Chart ----
        if (bal > 0.0) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Balance over time")
                        BalanceChart(base, scen, bal)
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text("— Current plan", color = MaterialTheme.colorScheme.outline, style = MaterialTheme.typography.bodySmall)
                            Text("— With extras", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // ---- Quick compare ----
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        SectionTitle("Extra per month, side by side")
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text("Extra", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            Text("Time", Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                            Text("Interest saved", Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelLarge)
                        }
                        HorizontalDivider()
                        listOf(0, 25, 50, 100, 250, 500).forEach { x ->
                            val p = Calc.project(bal, apr, pay, x.toDouble(), startDate = today)
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text("+\$$x", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(projText(p), Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    if (p.paysOff && base.paysOff) money(base.totalInterest - p.totalInterest) else "-",
                                    Modifier.weight(1.3f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
            }

            // ---- Target date ----
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Pay it off by a target")
                        NumField("Months from now", goalStr, { goalStr = it }, Modifier.fillMaxWidth(), keyboard = androidx.compose.ui.text.input.KeyboardType.Number)
                        if (goalMonths > 0) {
                            val need = Calc.requiredPayment(bal, apr, goalMonths)
                            val p = Calc.project(bal, apr, need, startDate = today)
                            StatRow("Monthly payment needed", money(need), bold = true)
                            StatRow("Debt-free on", projDate(p))
                            StatRow("Total interest", money(p.totalInterest))
                            if (pay > 0) {
                                val diff = need - pay
                                StatRow(
                                    "Compared to your payment",
                                    if (diff > 0) "${money(diff)} more per month" else "${money(-diff)} less per month",
                                )
                            }
                        }
                    }
                }
            }

            // ---- Schedule ----
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SectionTitle("Payment schedule (with extras)")
                    Switch(checked = showSchedule, onCheckedChange = { showSchedule = it })
                }
            }
            if (showSchedule) {
                item {
                    Row(Modifier.fillMaxWidth()) {
                        Text("#", Modifier.weight(0.5f), style = MaterialTheme.typography.labelMedium)
                        Text("Date", Modifier.weight(1.4f), style = MaterialTheme.typography.labelMedium)
                        Text("Paid", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                        Text("Interest", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                        Text("Balance", Modifier.weight(1.2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                    }
                }
                items(scen.rows, key = { it.month }) { r ->
                    Row(Modifier.fillMaxWidth()) {
                        Text("${r.month}", Modifier.weight(0.5f), style = MaterialTheme.typography.bodySmall)
                        Text(r.date.format(dateFmt), Modifier.weight(1.4f), style = MaterialTheme.typography.bodySmall)
                        Text(money(r.payment), Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
                        Text(money(r.interest), Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
                        Text(money(r.balance), Modifier.weight(1.2f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text(
                    "Estimates use monthly interest of APR/12 on the balance, with the first payment one month from today.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun BalanceChart(a: Projection, b: Projection, start: Double) {
    val colA = MaterialTheme.colorScheme.outline
    val colB = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val maxM = max(1, max(a.months, b.months))
    Column {
        Canvas(Modifier.fillMaxWidth().height(180.dp)) {
            val w = size.width
            val h = size.height
            fun y(v: Double) = (h * (1.0 - (v / start).coerceIn(0.0, 1.0))).toFloat()
            fun x(m: Int) = w * m / maxM
            drawLine(grid, Offset(0f, h), Offset(w, h), strokeWidth = 2f)
            drawLine(grid, Offset(0f, h / 2), Offset(w, h / 2), strokeWidth = 1f)
            fun path(p: Projection): Path {
                val path = Path()
                path.moveTo(0f, y(start))
                p.rows.forEach { path.lineTo(x(it.month), y(it.balance)) }
                return path
            }
            drawPath(path(a), colA, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            drawPath(path(b), colB, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Today", style = MaterialTheme.typography.bodySmall)
            Text(durationText(maxM), style = MaterialTheme.typography.bodySmall)
        }
    }
}
