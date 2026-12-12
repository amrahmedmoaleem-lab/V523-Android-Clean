package com.v523.mobile

import android.os.Bundle
import android.hardware.usb.UsbManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.v523.mobile.auth.AppUser
import com.v523.mobile.auth.AuthRepository
import com.v523.mobile.data.LocalDb
import com.v523.mobile.data.RecordRepository
import com.v523.mobile.ui.TransactionsScreen
import com.v523.mobile.ui.PassportsScreen
import com.v523.mobile.ui.AgentScreen
import com.v523.mobile.sync.MtpSyncBundle
import com.v523.mobile.sync.LanSyncRepository
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LocalDb(this).writableDatabase
        setContent { V523App(AuthRepository(this), RecordRepository(this)) }
    }
}

private enum class Section(val title: String) {
    HOME("لوحة الأنظمة"), TRANSACTIONS("إدارة المعاملات"), PASSPORTS("إدارة الجوازات"), AGENTS("الوكلاء"),
    USERS("المستخدمون والصلاحيات"), SYNC("مزامنة USB"), ABOUT("معلومات التطبيق")
}

@Composable
private fun V523App(auth: AuthRepository, records: RecordRepository) {
    var user by remember { mutableStateOf<AppUser?>(null) }
    var current by remember { mutableStateOf(Section.HOME) }
    MaterialTheme {
        if (user == null) {
            if (auth.hasUsers()) LoginScreen(auth) { user = it }
            else FirstAdminScreen(auth) { user = it }
        } else {
            Scaffold(topBar = { CenterAlignedTopAppBar(title = { Text("نظام إدارة V5.2.3", fontWeight = FontWeight.Bold) }, actions = {
                TextButton(onClick = { user = null; current = Section.HOME }) { Text("خروج") }
            }) }) { padding ->
                Row(Modifier.fillMaxSize().padding(padding)) {
                    NavigationRail {
                        listOf(Section.HOME, Section.TRANSACTIONS, Section.PASSPORTS, Section.AGENTS, Section.USERS, Section.SYNC, Section.ABOUT)
                            .filter { allowed(user!!, it) }.forEach { section ->
                                NavigationRailItem(selected = current == section, onClick = { current = section },
                                    icon = { Text(sectionIcon(section)) }, label = { Text(section.title, maxLines = 1) })
                            }
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                        when (current) {
                            Section.HOME -> HomeScreen(user!!, records, { current = it })
                            Section.TRANSACTIONS -> TransactionsScreen(records)
                            Section.PASSPORTS -> PassportsScreen(records)
                            Section.AGENTS -> AgentScreen(records)
                            Section.USERS -> if (user!!.role == "admin") UserManagementScreen(auth) else PlaceholderScreen("المستخدمون", "هذه الصفحة متاحة للمدير فقط.")
                            Section.SYNC -> UsbReadinessScreen(records)
                            Section.ABOUT -> PlaceholderScreen("معلومات التطبيق", "نسخة Android مستقلة عن ملفات تثبيت Windows الأصلية.")
                        }
                    }
                }
            }
        }
    }
}

private fun allowed(user: AppUser, section: Section): Boolean = when(section) {
    Section.USERS -> user.role == "admin"
    Section.TRANSACTIONS -> user.role == "admin" || user.allowTransactions
    Section.PASSPORTS -> user.role == "admin" || user.allowPassports
    Section.AGENTS -> user.role == "admin" || user.allowTransactions
    else -> true
}
private fun sectionIcon(s: Section) = when(s) { Section.HOME -> "⌂"; Section.TRANSACTIONS -> "▤"; Section.PASSPORTS -> "▣"; Section.AGENTS -> "♧"; Section.USERS -> "♙"; Section.SYNC -> "↔"; Section.ABOUT -> "ⓘ" }

@Composable
private fun LoginScreen(auth: AuthRepository, onLogin: (AppUser) -> Unit) {
    var username by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }
    AuthPanel("تسجيل الدخول", "أدخل بيانات حسابك") {
        OutlinedTextField(username, { username = it; error = "" }, label = { Text("اسم المستخدم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it; error = "" }, label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = { val found = auth.login(username, password.toCharArray()); if (found == null) error = "بيانات الدخول غير صحيحة أو الحساب غير نشط" else onLogin(found) }, modifier = Modifier.fillMaxWidth()) { Text("دخول") }
    }
}

@Composable
private fun FirstAdminScreen(auth: AuthRepository, onCreated: (AppUser) -> Unit) {
    var username by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var confirm by remember { mutableStateOf("") }; var error by remember { mutableStateOf("") }
    AuthPanel("إنشاء حساب المدير الأول", "هذه الخطوة تظهر مرة واحدة على هذا الهاتف. اختر كلمة مرور قوية لا تقل عن 8 أحرف.") {
        OutlinedTextField(username, { username = it }, label = { Text("اسم المستخدم") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text("اسم المدير") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(confirm, { confirm = it }, label = { Text("تأكيد كلمة المرور") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        Button(onClick = {
            when { password != confirm -> error = "كلمتا المرور غير متطابقتين"; password.length < 8 -> error = "كلمة المرور يجب ألا تقل عن 8 أحرف"; else -> {
                if (auth.createFirstAdmin(username, name, password.toCharArray())) onCreated(auth.login(username, password.toCharArray())!!) else error = "تعذر إنشاء الحساب. تحقق من البيانات."
            } }
        }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء حساب المدير") }
    }
}

@Composable
private fun AuthPanel(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Card(Modifier.fillMaxWidth().widthIn(max = 480.dp)) {
            Column(Modifier.padding(22.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp), content = {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                content()
            })
        }
    }
}

@Composable
private fun UserManagementScreen(auth: AuthRepository) {
    var username by remember { mutableStateOf("") }; var name by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }
    var transactions by remember { mutableStateOf(true) }; var passports by remember { mutableStateOf(true) }; var message by remember { mutableStateOf("") }; var refresh by remember { mutableIntStateOf(0) }
    val users = remember(refresh) { auth.listUsers() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("إدارة حسابات الموظفين", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(username, { username = it }, label = { Text("اسم المستخدم") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(name, { name = it }, label = { Text("اسم الموظف") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(password, { password = it }, label = { Text("كلمة المرور (8 أحرف على الأقل)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(transactions, { transactions = it }); Text("صلاحية نظام المعاملات") }
        Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(passports, { passports = it }); Text("صلاحية نظام الجوازات") }
        Button(onClick = {
            val ok = auth.createEmployee(username, name, password.toCharArray(), transactions, passports)
            message = if (ok) "تم إنشاء حساب الموظف" else "تعذر الإنشاء؛ تحقق من الاسم وكلمة المرور وعدم تكرار المستخدم"
            if (ok) { username = ""; name = ""; password = ""; refresh++ }
        }) { Text("إضافة موظف") }
        if (message.isNotBlank()) Text(message)
        Divider()
        Text("الحسابات المسجلة", fontWeight = FontWeight.Bold)
        users.forEach { Text("${it.displayName} (${it.username}) — ${if (it.role == "admin") "مدير" else "موظف"} — ${if (it.allowTransactions) "المعاملات" else "بدون معاملات"} — ${if (it.allowPassports) "الجوازات" else "بدون جوازات"}") }
    }
}

@Composable
private fun HomeScreen(user: AppUser, records: RecordRepository, onSelect: (Section) -> Unit) {
    val summary = remember { records.dashboardSummary() }
    val agents = remember { records.agentNames() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مرحباً ${user.displayName}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("ملخص البيانات المحفوظة على هذا الهاتف")
        if (allowed(user, Section.TRANSACTIONS)) {
            Text("إدارة المعاملات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            SummaryLine("عدد المعاملات", summary.transactionCount.toString())
            SummaryLine("إجمالي المتفق عليه", summary.transactionAgreed.toString())
            SummaryLine("إجمالي المدفوع", summary.transactionPaid.toString())
            SummaryLine("إجمالي المتبقي", summary.transactionRemaining.toString())
            Divider()
            Text("الوكلاء المسجلون (${agents.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (agents.isEmpty()) Text("لا توجد أسماء وكلاء مسجلة بعد") else agents.forEach { Text("• $it") }
            Divider()
        }
        if (allowed(user, Section.PASSPORTS)) {
            Text("إدارة الجوازات", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            SummaryLine("عدد سجلات الجوازات", summary.passportCount.toString())
            SummaryLine("إجمالي المتفق عليه", summary.passportAgreed.toString())
            SummaryLine("إجمالي المستلم", summary.passportReceived.toString())
            SummaryLine("إجمالي المتبقي", summary.passportRemaining.toString())
            Divider()
        }
        Text("التطبيق يعمل محلياً دون الحاجة إلى الإنترنت.")
        listOf(Section.TRANSACTIONS, Section.PASSPORTS, Section.AGENTS, Section.USERS, Section.SYNC).filter { allowed(user, it) }.forEach { item ->
            ElevatedCard(onClick = { onSelect(item) }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) { Text(item.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text("فتح  ›") }
            }
        }
        Text("هذه نسخة تطوير؛ لم تكتمل بعد مطابقة جميع وظائف نظام الكمبيوتر.", color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PlaceholderScreen(title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(description)
        AssistChip(onClick = {}, label = { Text("قيد التطوير") })
    }
}


@Composable
private fun UsbReadinessScreen(records: RecordRepository) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var message by remember { mutableStateOf("لم يتم نقل أي بيانات بعد.") }
    var preview by remember { mutableStateOf<MtpSyncBundle.Preview?>(null) }
    var lanAddress by remember { mutableStateOf("http://192.168.1.10:8765") }
    var pairingToken by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(MtpSyncBundle.exportJson(records))
                } ?: error("تعذر فتح ملف الحفظ")
            }.onSuccess { message = "تم إنشاء حزمة بيانات النظام. انقلها عبر MTP إلى مجلد المزامنة في الكمبيوتر." }
             .onFailure { message = "تعذر التصدير: ${it.message ?: "خطأ غير معروف"}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("تعذر قراءة الملف")
                MtpSyncBundle.validate(text)
            }.onSuccess {
                preview = it
                message = "الحزمة سليمة. هذه معاينة فقط؛ لم تُضف أو تُعدّل أي سجلات."
            }.onFailure {
                preview = null
                message = "رُفضت الحزمة: ${it.message ?: "ملف غير صالح"}"
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مزامنة USB عبر MTP", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("تبادل حزم بيانات نظام V5.2.3 فقط. لا يطلب التطبيق صلاحية تصفح الصور أو الملفات الشخصية.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1 — تصدير بيانات الهاتف", fontWeight = FontWeight.Bold)
                Text("ينشئ ملف JSON يحتوي سجلات المعاملات والجوازات المعروضة في النظام، ولا يحتوي حسابات المستخدمين أو كلمات المرور.")
                Button(onClick = { exportLauncher.launch("V523_sync_export.json") }, modifier = Modifier.fillMaxWidth()) { Text("إنشاء حزمة تصدير") }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2 — فحص حزمة واردة", fontWeight = FontWeight.Bold)
                Text("اختر حزمة JSON من الكمبيوتر لفحص نوعها وبصمتها وعدد سجلاتها. هذه المرحلة لا تدمج البيانات.")
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, modifier = Modifier.fillMaxWidth()) { Text("اختيار حزمة للفحص") }
                preview?.let {
                    SummaryLine("سجلات المعاملات", it.transactionCount.toString())
                    SummaryLine("سجلات الجوازات", it.passportCount.toString())
                    SummaryLine("تاريخ إنشاء الحزمة", it.createdAt)
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("3 — مزامنة مع بوابة Windows عبر الشبكة المحلية", fontWeight = FontWeight.Bold)
                Text("شغّل خدمة المزامنة على الكمبيوتر وتأكد أن الهاتف والكمبيوتر على نفس الشبكة.")
                OutlinedTextField(lanAddress, { lanAddress = it }, label = { Text("عنوان خدمة الكمبيوتر") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pairingToken, { pairingToken = it }, label = { Text("رمز الربط") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Button(enabled = !syncing, onClick = {
                    syncing = true
                    message = "جارٍ الاتصال ببوابة Windows..."
                    Thread({
                        try {
                            val deviceId = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID)
                                ?: "android-${UUID.randomUUID()}"
                            val result = LanSyncRepository(context).synchronize(lanAddress, pairingToken, deviceId)
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                message = result.message
                                syncing = false
                            }
                        } catch (e: Exception) {
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                message = "تعذر ربط المزامنة: ${e.message ?: "خطأ غير معروف"}"
                                syncing = false
                            }
                        }
                    }).start()
                }, modifier = Modifier.fillMaxWidth()) { Text(if (syncing) "جارٍ المزامنة..." else "مزامنة الآن") }
            }
        }
        Divider()
        Text("حالة العملية", fontWeight = FontWeight.Bold)
        Text(message)
        Text("تنبيه: نقل الملف يتم عبر مستكشف Windows باستخدام MTP. لم يتم بعد إنشاء وسيط Windows أو تفعيل الدمج التلقائي. لا تستبدل قاعدة بيانات الهاتف أو الكمبيوتر بهذه الحزمة.", color = MaterialTheme.colorScheme.error)
    }
}
