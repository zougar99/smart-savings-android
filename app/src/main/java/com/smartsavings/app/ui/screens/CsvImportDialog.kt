package com.smartsavings.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.util.CsvImporter
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.MoneyFormatter

@Composable
fun CsvImportDialog(
    raw: String,
    vm: SmartSavingsViewModel,
    currency: String,
    onDismiss: () -> Unit,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    var mapping by remember(raw) { mutableStateOf<CsvImporter.ColumnMapping?>(null) }
    var imported by remember(raw) { mutableStateOf(false) }
    val preview = remember(raw, mapping) { vm.previewCsv(raw, mapping) }
    val labels = preview.header.ifEmpty { (0 until preview.columnCount).map { "Col ${it + 1}" } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.csv_import_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.csv_import_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.csv_delimiter, preview.delimiter.toString()), style = MaterialTheme.typography.labelSmall)
                Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ColumnPicker(stringResource(R.string.csv_col_date), labels, preview.mapping.date, preview.columnCount) { idx -> mapping = preview.mapping.copy(date = idx) }
                    ColumnPicker(stringResource(R.string.csv_col_amount), labels, preview.mapping.amount, preview.columnCount) { idx -> mapping = preview.mapping.copy(amount = idx) }
                    ColumnPicker(stringResource(R.string.csv_col_category), labels, preview.mapping.category, preview.columnCount) { idx -> mapping = preview.mapping.copy(category = idx) }
                    ColumnPicker(stringResource(R.string.csv_col_note), labels, preview.mapping.note, preview.columnCount) { idx -> mapping = preview.mapping.copy(note = idx) }
                    ColumnPicker(stringResource(R.string.csv_col_source), labels, preview.mapping.source, preview.columnCount) { idx -> mapping = preview.mapping.copy(source = idx) }
                }
                Text(stringResource(R.string.csv_preview_rows, preview.rows.size), fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.csv_duplicates, preview.duplicateCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.csv_skipped, preview.skippedCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                preview.rows.take(6).forEach { row ->
                    Text(
                        "${DateUtils.prettyDate(row.date)} · ${row.category} · ${row.note.take(28)} · ${MoneyFormatter.format(row.amount, currency)}",
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                if (preview.rows.isEmpty()) {
                    Text(stringResource(R.string.csv_no_rows), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(4.dp))
            }
        },
        confirmButton = {
            if (!imported && preview.ready) {
                Button(onClick = {
                    vm.commitCsvImport(preview) { ids ->
                        imported = true
                        onStatus(context.getString(R.string.csv_imported, ids.size))
                    }
                }) { Text(stringResource(R.string.csv_import_confirm, preview.rows.size)) }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (imported) {
                    OutlinedButton(onClick = {
                        vm.undoCsvImport {
                            imported = false
                            onStatus(context.getString(R.string.transactions_undo))
                        }
                    }) { Text(stringResource(R.string.csv_undo)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    )
}

@Composable
private fun ColumnPicker(
    label: String,
    labels: List<String>,
    selected: Int,
    columnCount: Int,
    onSelect: (Int) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(110.dp))
        FilterChip(selected = selected < 0, onClick = { onSelect(-1) }, label = { Text(stringResource(R.string.csv_not_mapped)) })
        (0 until columnCount).forEach { idx ->
            FilterChip(selected = selected == idx, onClick = { onSelect(idx) }, label = { Text(labels.getOrNull(idx) ?: "Col ${idx + 1}") })
        }
    }
}
