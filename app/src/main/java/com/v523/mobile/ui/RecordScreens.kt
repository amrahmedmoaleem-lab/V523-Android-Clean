package com.v523.mobile.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.v523.mobile.data.RecordRepository
import java.util.Locale

@Composable
fun TransactionsScreen(repo: RecordRepository) {
    var name by remember { mutableStateOf("") }; var passport by remember { mutableStateOf("") }; var agent by remember { mutableStateOf("") }
    var receivedDate by remember { mutableStateOf("") }; var officeDate by remember { mutableStateOf("") }; var embassyDate by remember { mutableStateOf("") }
    var agreed by remember { mutableStateOf("") }; var paid by remember { mutableStateOf("0") }; var search by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }; var refresh by remember { mutableIntStateOf(0) }
    val rows = remember(search, refresh) { repo.transactions(search) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("إضافة معاملة", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(name,{name=it},label={Text("اسم العميل *")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(passport,{passport=it},label={Text("رقم الجواز")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(agent,{agent=it},label={Text("اسم الوكيل")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(receivedDate,{receivedDate=it},label={Text("تاريخ الاستلام (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(officeDate,{officeDate=it},label={Text("تاريخ دخول المكتب (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(embassyDate,{embassyDate=it},label={Text("تاريخ دخول السفارة (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(agreed,{agreed=it},label={Text("المبلغ المتفق عليه")},modifier=Modifier.weight(1f),singleLine=true)
            OutlinedTextField(paid,{paid=it},label={Text("المدفوع")},modifier=Modifier.weight(1f),singleLine=true)
        }
        Button(onClick={ try { repo.addTransaction(name,passport,agent,receivedDate,officeDate,embassyDate,agreed.toDouble(),paid.toDouble()); name="";passport="";agent="";receivedDate="";officeDate="";embassyDate="";agreed="";paid="0";message="تم حفظ المعاملة وحساب المتبقي";refresh++ } catch(e:Exception) { message=e.message ?: "تحقق من البيانات والمبالغ" } }, modifier=Modifier.fillMaxWidth()) { Text("حفظ المعاملة") }
        if(message.isNotBlank()) Text(message, color=MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        OutlinedTextField(search,{search=it},label={Text("بحث بالاسم أو الجواز أو الوكيل")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Text("السجلات: ${rows.size}", style=MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(6.dp)) { items(rows, key={it.id}) { r ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                Text(r.name, style=MaterialTheme.typography.titleMedium); Text("الجواز: ${r.passport}   الوكيل: ${r.agent}")
                Text("الاستلام: ${r.receivedDate.ifBlank { "—" }}   دخول المكتب: ${r.officeDate.ifBlank { "—" }}")
                Text("دخول السفارة: ${r.embassyDate.ifBlank { "—" }}")
                Text("المتفق: ${money(r.agreed)}   المدفوع: ${money(r.paid)}   الباقي: ${money(r.remaining)}")
                var payment by remember(r.id) { mutableStateOf("") }; var err by remember(r.id) { mutableStateOf("") }
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { OutlinedTextField(payment,{payment=it},label={Text("دفعة جديدة")},modifier=Modifier.weight(1f),singleLine=true); Button(onClick={try{repo.addTransactionPayment(r.id,payment.toDouble());payment="";err="تم تحديث الدفعة";refresh++}catch(e:Exception){err=e.message?:"مبلغ غير صحيح"}}){Text("إضافة") } }
                if(err.isNotBlank()) Text(err,style=MaterialTheme.typography.bodySmall)
            } }
        } }
    }
}

@Composable
fun PassportsScreen(repo: RecordRepository) {
    var citizen by remember { mutableStateOf("") }; var agent by remember { mutableStateOf("") }
    var tripDate by remember { mutableStateOf("") }; var destination by remember { mutableStateOf("") }
    var card by remember { mutableStateOf("") }; var passport by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }; var office by remember { mutableStateOf("") }
    var delivered by remember { mutableStateOf("") }; var status by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }; var agreed by remember { mutableStateOf("") }
    var received by remember { mutableStateOf("0") }; var search by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }; var refresh by remember { mutableIntStateOf(0) }
    val rows = remember(search, refresh) { repo.passports(search) }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("إضافة سجل جواز", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(citizen,{citizen=it},label={Text("اسم المواطن *")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(agent,{agent=it},label={Text("اسم الوكيل")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(tripDate,{tripDate=it},label={Text("تاريخ السفر (YYYY-MM-DD)")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(destination,{destination=it},label={Text("جهة السفر")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(card,{card=it},label={Text("رقم البطاقة")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(passport,{passport=it},label={Text("رقم الجواز")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(location,{location=it},label={Text("موقع / عنوان المعاملة")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(office,{office=it},label={Text("المكتب")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(delivered,{delivered=it},label={Text("تاريخ التسليم")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(status,{status=it},label={Text("حالة الجواز")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        OutlinedTextField(notes,{notes=it},label={Text("ملاحظات")},modifier=Modifier.fillMaxWidth(),minLines=2)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(agreed,{agreed=it},label={Text("المتفق عليه")},modifier=Modifier.weight(1f),singleLine=true)
            OutlinedTextField(received,{received=it},label={Text("المستلم")},modifier=Modifier.weight(1f),singleLine=true)
        }
        Button(onClick={try{
            repo.addPassport(citizen,agent,tripDate,destination,card,passport,location,office,delivered,status,notes,agreed.toDouble(),received.toDouble())
            citizen="";agent="";tripDate="";destination="";card="";passport="";location="";office="";delivered="";status="";notes="";agreed="";received="0"
            message="تم حفظ سجل الجواز وحساب المتبقي";refresh++
        }catch(e:Exception){message=e.message?:"تحقق من البيانات والمبالغ"}},modifier=Modifier.fillMaxWidth()){Text("حفظ سجل الجواز")}
        if(message.isNotBlank()) Text(message,color=MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        OutlinedTextField(search,{search=it},label={Text("بحث بالاسم أو الوكيل أو الجواز أو البطاقة أو الحالة")},modifier=Modifier.fillMaxWidth(),singleLine=true)
        Text("السجلات: ${rows.size}",style=MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){items(rows,key={it.id}){r->
            ElevatedCard(Modifier.fillMaxWidth()){Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                Text(r.citizen,style=MaterialTheme.typography.titleMedium)
                Text("الوكيل: ${r.agent}   الوجهة: ${r.destination}")
                Text("تاريخ السفر: ${r.tripDate.ifBlank { "—" }}   البطاقة: ${r.card.ifBlank { "—" }}")
                Text("الجواز: ${r.passport.ifBlank { "—" }}   الموقع: ${r.location.ifBlank { "—" }}")
                Text("المكتب: ${r.office.ifBlank { "—" }}   التسليم: ${r.delivered.ifBlank { "—" }}")
                Text("الحالة: ${r.status.ifBlank { "—" }}")
                if(r.notes.isNotBlank()) Text("ملاحظات: ${r.notes}")
                Text("المتفق: ${money(r.agreed)}   المستلم: ${money(r.received)}   الباقي: ${money(r.remaining)}")
                var payment by remember(r.id){mutableStateOf("")};var err by remember(r.id){mutableStateOf("")}
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    OutlinedTextField(payment,{payment=it},label={Text("دفعة جديدة")},modifier=Modifier.weight(1f),singleLine=true)
                    Button(onClick={try{repo.addPassportPayment(r.id,payment.toDouble());payment="";err="تم تحديث الدفعة";refresh++}catch(e:Exception){err=e.message?:"مبلغ غير صحيح"}}){Text("إضافة")}
                }
                if(err.isNotBlank())Text(err,style=MaterialTheme.typography.bodySmall)
            }}
        }}
    }
}

private fun money(v:Double)=String.format(Locale.US,"%.2f",v)
