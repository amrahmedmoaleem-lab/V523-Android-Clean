package com.v523.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.v523.mobile.data.RecordRepository
import java.util.Locale

@Composable
fun AgentScreen(records: RecordRepository) {
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    val rows = remember(query, refresh) { if (query.isBlank()) emptyList() else records.agentTransactions(query.trim()) }
    val summary = remember(query, refresh) { if (query.isBlank()) Triple(0, 0.0, 0.0) else records.agentTransactionSummary(query.trim()) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("صفحة الوكلاء", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("ابحث باسم الوكيل أو بتاريخ دخول المكتب")
        OutlinedTextField(query, { query = it }, label = { Text("اسم الوكيل أو تاريخ دخول المكتب") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryCard("عدد العملاء", summary.first.toString(), Modifier.weight(1f))
            SummaryCard("المتفق عليه", money(summary.second), Modifier.weight(1f))
            SummaryCard("المدفوع", money(summary.third), Modifier.weight(1f))
        }
        SummaryCard("المتبقي", money(summary.second - summary.third), Modifier.fillMaxWidth())
        Divider()
        Text("سجلات العملاء (${rows.size})", fontWeight = FontWeight.Bold)
        if (query.isBlank()) {
            Text("أدخل اسم الوكيل أو تاريخ دخول المكتب لعرض السجلات")
        } else if (rows.isEmpty()) {
            Text("لا توجد نتائج مطابقة")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows, key = { it.id }) { r ->
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(r.name, fontWeight = FontWeight.Bold)
                            Text("الجواز: ${r.passport.ifBlank { "—" }}")
                            Text("الوكيل: ${r.agent.ifBlank { "—" }}")
                            Text("تاريخ الاستلام: ${r.receivedDate.ifBlank { "—" }}")
                            Text("تاريخ دخول المكتب: ${r.officeDate.ifBlank { "—" }}")
                            Text("تاريخ دخول السفارة: ${r.embassyDate.ifBlank { "—" }}")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("المتفق: ${money(r.agreed)}")
                                Text("المدفوع: ${money(r.paid)}")
                                Text("الباقي: ${money(r.remaining)}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier) { Column(Modifier.padding(10.dp)) { Text(label, style = MaterialTheme.typography.labelMedium); Text(value, fontWeight = FontWeight.Bold) } }
}
private fun money(value: Double) = String.format(Locale.getDefault(), "%.2f", value)
