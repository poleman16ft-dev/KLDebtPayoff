package com.klventures.debtpayoff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime

enum class Kind(val label: String) {
    PAYMENT("Payment"), EXTRA("Extra payment"), CHARGE("New charge"), STATEMENT("Statement balance")
}

@Composable
fun TrackerTab(
    debt: Debt,
    pad: PaddingValues,
    onAddEvent: (DebtEvent) -> Unit,
    onDeleteEvent: (DebtEvent) -> Unit,
) {
    // "Live": re-check the clock every 30s so interest accrual and the timestamp stay current.
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = LocalDateTime.now()
        }
    }
    val today: LocalDate = now.toLocalDate()
    val snap = remember(debt, today) { Calc.snapshot(debt, today) }
    val proj = remember(snap.balance, debt.apr, debt.usualPayment, today) {
        Calc.project(snap.balance, debt.apr, debt.usualPayment, startDate = today)
    }
    var dialogKind by remember { mutableStateOf<Kind?>(null) }
    val history = remember(debt.events) {
        debt.events.sortedWith(compareByDescending<DebtEvent> { it.date }.thenByDescending { it.type.ordinal })
    }
    val owedSoFar = snap.totalPaid + snap.balance
    val progress = if (owedSoFar > 0) (snap.totalPaid / owedSoFar).toFloat().coerceIn(0f, 1f) else 0f

    LazyColumn(
        modifier = Modifier.padding(pad),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("LIVE BALANCE", style = MaterialTheme.typography.labelLarge)
                    Text(money(snap.balance), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text("Updated ${now.format(stampFmt)}", style = MaterialTheme.typography.bodySmall)
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    Text("${(progress * 100).toInt()}% of what you've owed so far is paid", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    StatRow("Started at", "${money(debt.startBalance)} (${debt.startDate.format(dateFmt)})")
                    StatRow("Total paid", money(snap.totalPaid))
                    StatRow("   of which extra", money(snap.extraPaid))
                    StatRow("Interest accrued", money(snap.totalInterest))
                    StatRow("Interest per day now", money(snap.dailyInterest))
                    if (snap.totalCharges > 0) StatRow("New charges added", money(snap.totalCharges))
                    if (snap.adjustments != 0.0) {
                        StatRow("Statement adjustments", (if (snap.adjustments > 0) "+" else "") + money(snap.adjustments))
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle("At your usual payment (${money(debt.usualPayment)}/mo)")
                    when {
                        snap.balance <= 0.0 -> Text("This debt is paid off.", style = MaterialTheme.typography.bodyMedium)
                        debt.usualPayment <= 0.0 -> Text(
                            "Set a usual monthly payment (pencil icon) to see a payoff date.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        !proj.paysOff -> Text(
                            "That payment doesn't cover the interest (about ${money(snap.balance * debt.apr / 100.0 / 12.0)}/mo), " +
                                "so the balance never goes down. Try a bigger payment on the What-If tab.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        else -> {
                            StatRow("Debt-free on", projDate(proj), bold = true)
                            StatRow("Time left", durationText(proj.months))
                            StatRow("Interest still to pay", money(proj.totalInterest))
                            StatRow("Total still to pay", money(proj.totalPaid))
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionTitle("Log something")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { dialogKind = Kind.PAYMENT }, modifier = Modifier.weight(1f)) { Text("Payment") }
                    Button(onClick = { dialogKind = Kind.EXTRA }, modifier = Modifier.weight(1f)) { Text("Extra payment") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { dialogKind = Kind.CHARGE }, modifier = Modifier.weight(1f)) { Text("New charge") }
                    OutlinedButton(onClick = { dialogKind = Kind.STATEMENT }, modifier = Modifier.weight(1f)) { Text("Statement balance") }
                }
                Text(
                    "Tip: the balance is estimated from your APR. When your real statement arrives, " +
                        "log its balance to line things up exactly.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item { SectionTitle("History") }
        if (history.isEmpty()) {
            item { Text("Nothing logged yet.", style = MaterialTheme.typography.bodyMedium) }
        }
        items(history, key = { it.id }) { e ->
            EventRow(e, scheduled = e.date.isAfter(today), onDelete = { onDeleteEvent(e) })
        }
    }

    dialogKind?.let { k ->
        EventDialog(
            initial = k,
            usualPayment = debt.usualPayment,
            onDismiss = { dialogKind = null },
            onSave = { onAddEvent(it); dialogKind = null },
        )
    }
}

@Composable
private fun EventRow(e: DebtEvent, scheduled: Boolean, onDelete: () -> Unit) {
    val label = when (e.type) {
        EventType.PAYMENT -> if (e.extra) "Extra payment" else "Payment"
        EventType.CHARGE -> "New charge"
        EventType.STATEMENT -> "Statement balance"
    }
    Card(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(label + if (scheduled) " (scheduled)" else "", fontWeight = FontWeight.SemiBold)
                Text(
                    e.date.format(dateFmt) + if (e.note.isNotBlank()) "  •  ${e.note}" else "",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                (if (e.type == EventType.PAYMENT) "-" else if (e.type == EventType.CHARGE) "+" else "= ") + money(e.amount),
                style = MaterialTheme.typography.titleMedium,
                color = when (e.type) {
                    EventType.PAYMENT -> MaterialTheme.colorScheme.primary
                    EventType.CHARGE -> MaterialTheme.colorScheme.error
                    EventType.STATEMENT -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(top = 8.dp),
            )
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Delete entry") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventDialog(initial: Kind, usualPayment: Double, onDismiss: () -> Unit, onSave: (DebtEvent) -> Unit) {
    var kind by remember { mutableStateOf(initial) }
    var amount by remember {
        mutableStateOf(if (initial == Kind.PAYMENT && usualPayment > 0) fmtNum(usualPayment) else "")
    }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var note by remember { mutableStateOf("") }
    val v = amount.num()
    val valid = v != null && (v > 0 || (kind == Kind.STATEMENT && v >= 0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add entry") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kind.values().forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                }
                NumField(
                    if (kind == Kind.STATEMENT) "Balance on statement" else "Amount",
                    amount, { amount = it }, Modifier.fillMaxWidth(), prefix = "$",
                )
                DateField("Date", date) { date = it }
                OutlinedTextField(
                    value = note, onValueChange = { note = it }, label = { Text("Note (optional)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        DebtEvent(
                            id = newId(),
                            type = when (kind) {
                                Kind.PAYMENT, Kind.EXTRA -> EventType.PAYMENT
                                Kind.CHARGE -> EventType.CHARGE
                                Kind.STATEMENT -> EventType.STATEMENT
                            },
                            date = date,
                            amount = v ?: 0.0,
                            note = note.trim(),
                            extra = kind == Kind.EXTRA,
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
