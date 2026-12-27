package com.klventures.debtpayoff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(state: AppState, onOpen: (String) -> Unit) {
    var showAdd by remember { mutableStateOf(false) }
    var showTrash by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val snaps = state.debts.map { it to Calc.snapshot(it, today) }

    Scaffold(
        topBar = {
            val activity = androidx.compose.ui.platform.LocalContext.current as android.app.Activity
            TopAppBar(title = { Text("KL Debt Payoff") }, actions = { TextButton(onClick = { UpdateCheck.showSettings(activity) }) { Text("Settings") } })
        },
        bottomBar = { AdBanner(Modifier.navigationBarsPadding()) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAdd = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Add debt") },
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (snaps.isEmpty()) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SectionTitle("Add your first debt")
                            Text(
                                "Enter the starting balance and the card's interest rate (APR). " +
                                    "Then log payments as you make them to watch the balance fall, " +
                                    "and use the What-If tab to try extra payments.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            } else {
                item {
                    val total = snaps.sumOf { it.second.balance }
                    val perDay = snaps.sumOf { it.second.dailyInterest }
                    val perMonth = snaps.sumOf { it.second.balance * it.first.apr / 100.0 / 12.0 }
                    Card(
                        Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Total owed", style = MaterialTheme.typography.labelLarge)
                            Text(money(total), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "Interest is costing about ${money(perDay)}/day (${money(perMonth)}/mo)",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                items(snaps, key = { it.first.id }) { (d, s) ->
                    DebtCard(d, s, onClick = { onOpen(d.id) })
                }
            }
            if (state.trash.isNotEmpty()) {
                item {
                    TextButton(onClick = { showTrash = true }) { Text("Recently deleted (${state.trash.size})") }
                }
            }
        }
    }

    if (showAdd) {
        DebtDialog(
            initial = null,
            onDismiss = { showAdd = false },
            onSave = { state.upsert(it); showAdd = false; onOpen(it.id) },
            onDelete = null,
        )
    }
    if (showTrash) {
        AlertDialog(
            onDismissRequest = { showTrash = false },
            title = { Text("Recently deleted") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.trash.isEmpty()) Text("Nothing here.")
                    state.trash.forEach { d ->
                        Column {
                            Text(d.name, fontWeight = FontWeight.SemiBold)
                            Text("Started at ${money(d.startBalance)}, ${d.events.size} entries", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton(onClick = { state.restore(d.id) }) { Text("Restore") }
                                TextButton(onClick = { state.deleteForever(d.id) }) { Text("Delete forever") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTrash = false }) { Text("Done") } },
        )
    }
}

@Composable
private fun DebtCard(d: Debt, s: Snapshot, onClick: () -> Unit) {
    val proj = remember(s.balance, d.apr, d.usualPayment) { Calc.project(s.balance, d.apr, d.usualPayment) }
    val denom = s.totalPaid + s.balance
    val progress = if (denom > 0) (s.totalPaid / denom).toFloat().coerceIn(0f, 1f) else 0f
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(d.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(money(s.balance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Text(
                "${fmtNum(d.apr)}% APR  •  usual payment ${money(d.usualPayment)}",
                style = MaterialTheme.typography.bodySmall,
            )
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Text(
                when {
                    s.balance <= 0.0 -> "Paid off"
                    proj.paysOff -> "Debt-free ${projDate(proj)} (${durationText(proj.months)})"
                    else -> "Usual payment doesn't cover the interest"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
