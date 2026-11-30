package com.progresspal.app.ppt

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Calendar

private fun pickDateTime(ctx: Context, initialMs: Long, onPicked: (Long) -> Unit) {
    val c = Calendar.getInstance().apply { timeInMillis = initialMs }
    DatePickerDialog(
        ctx,
        { _, y, m, d ->
            TimePickerDialog(
                ctx,
                { _, h, min ->
                    val picked = Calendar.getInstance().apply {
                        set(y, m, d, h, min, 0)
                        set(Calendar.MILLISECOND, 0)
                    }
                    onPicked(picked.timeInMillis)
                },
                c.get(Calendar.HOUR_OF_DAY),
                c.get(Calendar.MINUTE),
                false
            ).show()
        },
        c.get(Calendar.YEAR),
        c.get(Calendar.MONTH),
        c.get(Calendar.DAY_OF_MONTH)
    ).show()
}

private const val CUSTOM = -1
private const val MANUAL = -2

/**
 * Same form for every level. [depth] = depth of the item being created
 * (0 project, 1 task, 2+ subtasks) and decides which end-date presets are offered.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddSheet(
    depth: Int,
    onDismiss: () -> Unit,
    onSave: (title: String, startMs: Long, endMs: Long) -> Unit
) {
    val ctx = LocalContext.current
    val presets = remember(depth) { presetsFor(depth) }
    val units = if (depth <= 1) customUnits.takeLast(1) else customUnits // projects/tasks: days only

    var title by remember { mutableStateOf("") }
    var startMs by remember { mutableLongStateOf(System.currentTimeMillis()) } // default: now
    var choice by remember { mutableIntStateOf(0) }                           // preset index, CUSTOM or MANUAL
    var customAmount by remember { mutableStateOf("") }
    var unitIdx by remember { mutableIntStateOf(units.lastIndex) }            // default unit: days
    var manualEnd by remember { mutableLongStateOf(System.currentTimeMillis() + 86_400_000L) }

    val endMs = when {
        choice >= 0 -> addTo(startMs, presets[choice].field, presets[choice].amount)
        choice == CUSTOM -> addTo(startMs, units[unitIdx].second, customAmount.toIntOrNull() ?: 0)
        else -> manualEnd
    }
    val valid = title.isNotBlank() && endMs > startMs

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text("Add ${levelNames[depth]}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(16.dp))
            Text("Starts", style = MaterialTheme.typography.labelLarge)
            OutlinedButton(
                onClick = { pickDateTime(ctx, startMs) { startMs = it } },
                modifier = Modifier.fillMaxWidth()
            ) { Text(formatDateTime(startMs)) }

            Spacer(Modifier.height(16.dp))
            Text("Ends in", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                presets.forEachIndexed { i, p ->
                    FilterChip(selected = choice == i, onClick = { choice = i }, label = { Text(p.label) })
                }
                FilterChip(selected = choice == CUSTOM, onClick = { choice = CUSTOM }, label = { Text("Custom") })
            }

            if (choice == CUSTOM) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customAmount,
                    onValueChange = { v -> customAmount = v.filter { it.isDigit() }.take(6) },
                    label = { Text(if (units.size == 1) "Number of days" else "Amount") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (units.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        units.forEachIndexed { i, u ->
                            FilterChip(selected = unitIdx == i, onClick = { unitIdx = i }, label = { Text(u.first) })
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    pickDateTime(ctx, endMs) {
                        manualEnd = it
                        choice = MANUAL
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Ends: ${formatDateTime(endMs)}  (tap to pick exact)") }

            if (endMs <= startMs) {
                Text(
                    "End must be after the start.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = { onSave(title.trim(), startMs, endMs) },
                enabled = valid,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Save") }
        }
    }
}
