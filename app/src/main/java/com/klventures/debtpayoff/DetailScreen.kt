package com.klventures.debtpayoff

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(state: AppState, debt: Debt, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showEdit by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(debt.name) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                },
                actions = {
                    IconButton(onClick = { showEdit = true }) { Icon(Icons.Default.Edit, contentDescription = "Edit debt") }
                },
            )
        },
        bottomBar = {
          Column {
            NavigationBar(modifier = Modifier.height(64.dp), windowInsets = WindowInsets(0)) {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("Tracker") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.Build, contentDescription = null) },
                    label = { Text("What-If") },
                )
            }
            AdBanner(Modifier.navigationBarsPadding())
          }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        if (tab == 0) {
            TrackerTab(
                debt = debt,
                pad = pad,
                onAddEvent = { state.addEvent(debt.id, it) },
                onDeleteEvent = { e ->
                    state.removeEvent(debt.id, e.id)
                    scope.launch {
                        snackbar.currentSnackbarData?.dismiss()
                        val r = snackbar.showSnackbar("Entry deleted", actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
                        if (r == SnackbarResult.ActionPerformed) state.addEvent(debt.id, e)
                    }
                },
            )
        } else {
            WhatIfTab(debt = debt, pad = pad)
        }
    }

    if (showEdit) {
        var confirmDelete by remember { mutableStateOf(false) }
        DebtDialog(
            initial = debt,
            onDismiss = { showEdit = false },
            onSave = { state.upsert(it); showEdit = false },
            onDelete = { confirmDelete = true },
        )
        if (confirmDelete) {
            SimpleConfirm(
                title = "Delete \"${debt.name}\"?",
                body = "It moves to Recently deleted on the main screen, where you can restore it.",
                confirmLabel = "Delete",
                onConfirm = { state.moveToTrash(debt.id); showEdit = false; confirmDelete = false; onBack() },
                onDismiss = { confirmDelete = false },
            )
        }
    }
}

@Composable
fun DebtDialog(initial: Debt?, onDismiss: () -> Unit, onSave: (Debt) -> Unit, onDelete: (() -> Unit)?) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var bal by remember { mutableStateOf(initial?.let { fmtNum(it.startBalance) } ?: "") }
    var apr by remember { mutableStateOf(initial?.let { fmtNum(it.apr) } ?: "") }
    var pay by remember { mutableStateOf(initial?.let { fmtNum(it.usualPayment) } ?: "") }
    var start by remember { mutableStateOf(initial?.startDate ?: LocalDate.now()) }

    val b = bal.num()
    val a = apr.num()
    val p = pay.num() ?: 0.0
    val valid = b != null && b >= 0 && a != null && a in 0.0..200.0 && p >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add debt" else "Edit debt") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name (e.g. Chase card)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                NumField("Starting balance", bal, { bal = it }, Modifier.fillMaxWidth(), prefix = "$")
                DateField("Balance as of", start) { start = it }
                NumField("Interest rate (APR)", apr, { apr = it }, Modifier.fillMaxWidth(), suffix = "%")
                NumField("Usual monthly payment", pay, { pay = it }, Modifier.fillMaxWidth(), prefix = "$")
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete this debt") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onSave(
                        Debt(
                            id = initial?.id ?: newId(),
                            name = name.trim().ifEmpty { "Credit card" },
                            startBalance = b ?: 0.0,
                            startDate = start,
                            apr = a ?: 0.0,
                            usualPayment = p,
                            events = initial?.events ?: emptyList(),
                        )
                    )
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
