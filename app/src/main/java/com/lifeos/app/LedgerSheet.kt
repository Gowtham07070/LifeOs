@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.lifeos.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.lifeos.core.EntryKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal val IncomeCategories = listOf("Salary", "Freelance", "Gift", "Other")
internal val ExpenseCategories = listOf("Food", "Transport", "Shopping", "Rent", "Bills", "Health", "Education", "Other")
internal fun categoriesFor(kind: EntryKind) = if (kind == EntryKind.INCOME) IncomeCategories else ExpenseCategories

/** Signed amount for a ledger row: "+₹85,000" for income, "−₹486" for spending. */
internal fun Expense.signedAmount(): String = (if (kind == "INCOME") "+" else "−") + Inr.format(amountPaise)

/**
 * Add or edit one ledger entry in a bottom sheet. Tapping a row opens it; delete lives here,
 * behind a confirmation, instead of on every row.
 */
@Composable internal fun LedgerSheet(repo: LifeRepository, accounts: List<Account>, editing: Expense?, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var kind by remember(editing) { mutableStateOf(editing?.let { runCatching { EntryKind.valueOf(it.kind) }.getOrNull() } ?: EntryKind.EXPENSE) }
    var title by remember(editing) { mutableStateOf(editing?.title.orEmpty()) }
    var amount by remember(editing) { mutableStateOf(editing?.let { java.math.BigDecimal.valueOf(it.amountPaise, 2).stripTrailingZeros().toPlainString() }.orEmpty()) }
    var category by remember(editing) { mutableStateOf(editing?.category ?: "Other") }
    var accountId by remember(editing) { mutableStateOf(editing?.accountId) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }

    fun close() { scope.launch { sheet.hide() }.invokeOnCompletion { if (!sheet.isVisible) onDismiss() } }
    fun perform(failure: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true; error = ""
        scope.launch {
            try { block(); sheet.hide(); onDismiss() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = failure }
            finally { busy = false }
        }
    }

    if (confirmDelete && editing != null) {
        AlertDialog(onDismissRequest = { if (!busy) confirmDelete = false },
            title = { Text("Delete this entry?") },
            text = { Text(editing.title + ", " + editing.signedAmount() + ". This removes it from your ledger only, not from your bank.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = { confirmDelete = false; perform("Unable to delete. It may have changed; reopen it and try again.") { repo.removeEntry(editing) } }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { confirmDelete = false }) { Text("Keep it") } })
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheet, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(if (editing == null) "Add money" else "Edit entry", style = MaterialTheme.typography.headlineMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(EntryKind.EXPENSE to "Spent", EntryKind.INCOME to "Came in").forEach { (option, label) ->
                    StudioChip(selected = kind == option, enabled = !busy, label = { Text(label) }, onClick = {
                        if (kind != option) { kind = option; if (category !in categoriesFor(option)) category = "Other" }
                    })
                }
            }
            OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(13) }, label = { Text("Amount (₹)") },
                textStyle = MoneyText, singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next))
            OutlinedTextField(title, { title = it.take(200) }, label = { Text("What was it for?") }, singleLine = true, enabled = !busy,
                modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
            Text("Category", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                (categoriesFor(kind) + listOfNotNull(category.takeIf { it !in categoriesFor(kind) })).forEach { option ->
                    StudioChip(selected = category == option, enabled = !busy, onClick = { category = option }, label = { Text(option) })
                }
            }
            AccountPicker("Account", accounts, accountId, allowUnassigned = true, enabled = !busy) { accountId = it }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            StudioButton(onClick = { perform("Unable to save. Check the amount and try again.") { repo.saveEntry(editing, title, amount, kind, category, accountId) } },
                enabled = !busy && title.isNotBlank() && amount.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Text(if (editing == null) "Save" else "Save changes")
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !busy, onClick = { close() }) { Text("Cancel") }
                Spacer(Modifier.weight(1f))
                if (editing != null) TextButton(enabled = !busy, onClick = { confirmDelete = true }) {
                    Text("Delete entry", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}
