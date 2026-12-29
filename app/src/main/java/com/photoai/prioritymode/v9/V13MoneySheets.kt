package com.photoai.prioritymode.v9

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photoai.prioritymode.MoneySupport

/**
 * Full Edit / Create ModalBottomSheet for Recurring EMIs, Bills & Subscriptions.
 * Lets users modify title, amount, due day (1-28), and category, or delete cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillEditorSheet(
    existing: RecurringBillItem?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (id: Long?, title: String, amount: Double, category: String, dayOfMonth: Int) -> Unit,
    onDelete: ((Long) -> Unit)? = null
) {
    val c = LocalPmColors.current
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty()) }
    var amountStr by remember(existing) {
        mutableStateOf(
            existing?.amount?.takeIf { it > 0.0 }?.let {
                if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString()
            }.orEmpty()
        )
    }
    var dayStr by remember(existing) { mutableStateOf((existing?.dayOfMonth ?: 5).toString()) }
    var category by remember(existing) { mutableStateOf(existing?.category ?: "Bills") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.surface,
        contentColor = c.text
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (existing == null) "Add Recurring EMI / Bill" else "Edit Recurring EMI / Bill",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = c.text
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Name (e.g. Home Rent, Car EMI, Netflix)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.border,
                    focusedTextColor = c.text,
                    unfocusedTextColor = c.text
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text
                    )
                )
                OutlinedTextField(
                    value = dayStr,
                    onValueChange = { dayStr = it },
                    label = { Text("Day (1–28)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.border,
                        focusedTextColor = c.text,
                        unfocusedTextColor = c.text
                    )
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MoneySupport.CATEGORIES.forEach { cat ->
                    val active = category.equals(cat, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (active) c.accent else c.surfaceSoft,
                        border = BorderStroke(1.dp, if (active) c.accent else c.border),
                        onClick = { category = cat }
                    ) {
                        Text(
                            cat,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) c.onAccent else c.text,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (existing != null && onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(existing.id); onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, c.high.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, "Delete", tint = c.high, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete", color = c.high, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        val cleaned = title.trim()
                        val amt = amountStr.replace(",", "").trim().toDoubleOrNull() ?: 0.0
                        val day = (dayStr.trim().toIntOrNull() ?: 5).coerceIn(1, 28)
                        if (cleaned.isNotBlank() && amt > 0.0) {
                            onSave(existing?.id, cleaned, amt, category, day)
                            onDismiss()
                        }
                    },
                    enabled = title.isNotBlank() && (amountStr.replace(",", "").toDoubleOrNull() ?: 0.0) > 0.0,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (existing == null) "Save EMI / Bill" else "Update", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
