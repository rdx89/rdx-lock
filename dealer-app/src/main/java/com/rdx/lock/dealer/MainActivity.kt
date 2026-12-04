package com.rdx.lock.dealer

import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.rdx.lock.core.*
import org.json.JSONObject
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val model by viewModels<ScreenModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.WHITE),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.WHITE)
        )
        val api = Api(this, getString(R.string.rdx_firebase_key), getString(R.string.rdx_endpoint),
            resources.getBoolean(R.bool.rdx_local_preview))
        setContent { DealerGlass { DealerLaunch { Dealer(api, model) } } }
    }
}

@Composable
private fun Dealer(api: Api, model: ScreenModel) {
    var profile by remember { mutableStateOf<JSONObject?>(null) }
    var customers by remember { mutableStateOf(emptyList<JSONObject>()) }
    var collections by remember { mutableStateOf(JSONObject()) }
    var selected by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var recovery by remember { mutableStateOf("") }
    var page by rememberSaveable { mutableStateOf("Home") }
    var phone by rememberSaveable { mutableStateOf("") }
    var restoring by rememberSaveable { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    suspend fun refresh() {
        collections = api.call("list")
        customers = collections.getJSONArray("customers").objects()
        if (selected.isNotEmpty()) detail = api.call("detail", json("customer" to selected))
    }
    LaunchedEffect(Unit) {
        if (api.vault.get("refresh") != null) model.run {
            profile = api.call("me")
            refresh()
        }
    }
    if (recovery.isNotEmpty()) AlertDialog(
        onDismissRequest = {},
        title = { Text("Save your recovery key") },
        text = { androidx.compose.foundation.text.selection.SelectionContainer { Text(recovery) } },
        confirmButton = { Button({ recovery = "" }) { Text("I saved it") } }
    )
    BackHandler(detail != null || page == "Add" || restoring) {
        if (detail != null) { selected = ""; detail = null }
        else if (page == "Add") page = "Home"
        else restoring = false
    }
    Box(Modifier.fillMaxSize()) {
        DealerBackdrop()
        Scaffold(
            containerColor = Color.Transparent,
            topBar = { DealerBrandBar(if (api.localPreview) "Dealer · Local" else "Dealer") },
            bottomBar = {
                if (profile != null && detail == null && page != "Add") {
                    RdxNavigation(listOf("Home", "Customers", "Payments", "Settings"), page) {
                        selected = ""; detail = null; page = it
                        model.run { refresh() }
                    }
                }
            }
        ) { insets ->
            val scroll = key(page, selected) { rememberScrollState() }
            Box(Modifier.fillMaxSize().padding(insets).imePadding(), contentAlignment = Alignment.TopCenter) {
                Column(screenMotion(page to selected).widthIn(max = 580.dp).fillMaxSize().verticalScroll(scroll).padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Progress(model)
                    if (profile == null) {
                        DealerHero("RDX Lock", "Dealer sign-in", "Smart Finance. Secure Devices.")
                        GlassPanel {
                            Section(if (restoring) "Account recovery" else "Set up your shop")
                            if (restoring) Field("Recovery key", recoveryInput) { recoveryInput = it }
                            else Field("+91 Mobile number", phone, KeyboardType.Phone) { phone = it.filter(Char::isDigit).take(10) }
                            PrimaryAction(if (restoring) "Restore account" else "Get started",
                                enabled = !model.busy && if (restoring) recoveryInput.isNotBlank() else phone.length == 10) {
                                model.run {
                                    val result = if (restoring) api.call("restore", json("key" to recoveryInput.trim()))
                                    else api.call("register", json("phone" to phone.trim()))
                                    recovery = result.getString("recovery")
                                    api.vault.set("recovery", recovery)
                                    recoveryInput = ""
                                    profile = api.call("me")
                                    refresh()
                                }
                            }
                            TextButton({ restoring = !restoring }) { Text(if (restoring) "Back" else "Restore an account") }
                            if (api.vault.get("refresh") != null) TextButton({
                                model.run { profile = api.call("me"); refresh() }
                            }) { Text("Resume session") }
                        }
                    } else if (detail != null) {
                        CustomerDetail(checkNotNull(detail), api, model, scroll, { refresh() }, {
                            selected = ""; detail = null
                        })
                    } else when (page) {
                        "Home" -> {
                            val shopName = profile?.optString("shop").orEmpty().ifBlank { "Dealer dashboard" }
                            val outstanding = money(customers.sumOf { it.optLong("balance") })
                            DealerHero(outstanding, shopName)
                            GlassPanel {
                                Section("Portfolio")
                                Row(Modifier.fillMaxWidth()) {
                                    Metric("Customers", customers.size.toString(), Modifier.weight(1f))
                                    Metric("Enrolled", customers.count { it.has("device") }.toString(), Modifier.weight(1f))
                                }
                                HorizontalDivider()
                                Row(Modifier.fillMaxWidth()) {
                                    Metric("Overdue", customers.count { it.optString("status") == "Overdue" }.toString(), Modifier.weight(1f))
                                    Metric("Completed", customers.count { it.optLong("balance") == 0L }.toString(), Modifier.weight(1f))
                                }
                            }
                            GlassPanel {
                                Section("Collections")
                                InfoRow("Today", money(collections.optLong("todayCollection")))
                                InfoRow("This month", money(collections.optLong("monthlyCollection")))
                                val next = customers.filterNot { it.isNull("next") }.minOfOrNull { it.getString("next") }
                                if (next != null) InfoRow("Next installment", next)
                            }
                            PrimaryAction("Add customer") { page = "Add" }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton({ page = "Customers" }, Modifier.weight(1f)) { Text("Customer list") }
                                OutlinedButton({ page = "Payments" }, Modifier.weight(1f)) { Text("Collect payment") }
                            }
                            TextButton({ model.run { refresh() } }) { Text("Refresh dashboard") }
                        }
                        "Add" -> {
                            TextButton({ page = "Home" }) { Text("Back to dashboard") }
                            AddCustomer(api, model, scroll) { id ->
                                selected = id
                                page = "Customers"
                                refresh()
                            }
                        }
                        "Customers", "Payments" -> {
                            var query by rememberSaveable { mutableStateOf("") }
                            Section(if (page == "Payments") "Collect payment" else "Customers",
                                if (page == "Payments") "Select a customer to open their payment form." else "${customers.size} customer records")
                            if (page == "Customers") Button({ page = "Add" }) { Text("Add customer") }
                            Field("Search name, mobile or IMEI", query) { query = it }
                            val filtered = customers.filter { record ->
                                listOf("name", "phone", "imei").any { record.optString(it).contains(query.trim(), ignoreCase = true) }
                            }
                            if (filtered.isEmpty()) GlassPanel { Section("No customers found", "New customer records will appear here.") }
                            filtered.forEach { record ->
                                Card(onClick = {
                                    model.run {
                                        val id = record.getString("customer")
                                        detail = api.call("detail", json("customer" to id))
                                        selected = id
                                    }
                                }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(shape = androidx.compose.foundation.shape.CircleShape,
                                                color = MaterialTheme.colorScheme.primaryContainer) {
                                                Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                                                    Text(record.getString("name").take(2).uppercase(), fontWeight = FontWeight.Bold)
                                                }
                                            }
                                            Column(Modifier.weight(1f)) {
                                                Text(record.getString("name"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text("+91 ${record.getString("phone")}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            StatusPill(record.optString("status"))
                                        }
                                        HorizontalDivider()
                                        InfoRow("Balance", money(record.getLong("balance")))
                                        InfoRow("Monthly EMI", money(record.getJSONObject("plan").getLong("emi")))
                                        record.optJSONObject("device")?.let { InfoRow("Device", it.optString("model")) }
                                        if (!record.isNull("next")) InfoRow("Next due", record.getString("next"))
                                    }
                                }
                            }
                        }
                        "Settings" -> {
                            val current = checkNotNull(profile)
                            var shop by remember(current) { mutableStateOf(current.optString("shop")) }
                            var upi by remember(current) { mutableStateOf(current.optString("upi")) }
                            Section("Settings", "Dealer profile and payment details")
                            GlassPanel {
                                InfoRow("Dealer ID", current.getString("dealer"))
                                InfoRow("Mobile", "+91 ${current.getString("phone")}")
                            }
                            GlassPanel {
                                Field("Shop name", shop) { shop = it }
                                Field("UPI ID", upi) { upi = it }
                                PrimaryAction("Save settings", !model.busy) { model.run {
                                    api.call("settings", json("shop" to shop.trim(), "upi" to upi.trim()))
                                    profile = api.call("me")
                                } }
                            }
                            if (api.vault.get("recovery") != null) TextButton({ recovery = api.vault.get("recovery").orEmpty() }) { Text("Recovery key") }
                            Text("RDX Lock · 0.1.2")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCustomer(api: Api, model: ScreenModel, scroll: ScrollState, created: suspend (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var imei by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    var down by rememberSaveable { mutableStateOf("0") }
    var rate by rememberSaveable { mutableStateOf("0") }
    var months by rememberSaveable { mutableStateOf("12") }
    var date by rememberSaveable { mutableStateOf("") }
    var grace by rememberSaveable { mutableStateOf("7") }
    var flat by rememberSaveable { mutableStateOf(true) }
    var consent by rememberSaveable { mutableStateOf(false) }
    var preview by remember { mutableStateOf<JSONObject?>(null) }
    val request = rememberSaveable { UUID.randomUUID().toString() }
    fun terms() = json(
        "price" to paise(price), "down" to paise(down), "rate" to paise(rate),
        "months" to months.toInt(), "first" to date, "grace" to grace.toInt(),
        "type" to if (flat) "flat" else "reducing"
    )
    LaunchedEffect(preview) { scroll.scrollTo(0) }
    if (preview == null) {
        Section("New customer", "Customer information and financing terms")
        GlassPanel {
            Section("Customer details")
            Field("Customer name", name) { name = it }
            Field("+91 Customer mobile", phone, KeyboardType.Phone) { phone = it.filter(Char::isDigit).take(10) }
            Field("15-digit IMEI", imei, KeyboardType.Number) { imei = it.filter(Char::isDigit).take(15) }
        }
        GlassPanel {
            Section("Finance details")
            Field("Mobile price (₹)", price, KeyboardType.Decimal) { price = it }
            Field("Down payment (₹)", down, KeyboardType.Decimal) { down = it }
            Field("Annual interest (%)", rate, KeyboardType.Decimal) { rate = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(flat, { flat = true }, { Text("Flat rate") })
                FilterChip(!flat, { flat = false }, { Text("Reducing balance") })
            }
            Field("Term in months", months, KeyboardType.Number) { months = it }
            Field("First EMI date (YYYY-MM-DD)", date) { date = it }
            Field("Grace period (days)", grace, KeyboardType.Number) { grace = it }
        }
        PrimaryAction("Calculate EMI", !model.busy && name.isNotBlank() && phone.length == 10 && imei.length == 15) {
            model.run { preview = api.call("preview", terms()).getJSONObject("plan") }
        }
    } else {
        val plan = checkNotNull(preview)
        TextButton({ preview = null; consent = false }) { Text("Edit financing terms") }
        Header(money(plan.getLong("emi")), "Monthly installment  /  $months months")
        GlassPanel {
            Section("EMI summary", name)
            InfoRow("Financed", money(plan.getLong("financed")))
            InfoRow("Interest", money(plan.getLong("interest")))
            InfoRow("Total payable", money(plan.getLong("total")))
        }
        GlassPanel {
            Section("Installment schedule")
            plan.getJSONArray("rows").objects().forEach { InfoRow(it.getString("due"), money(it.getLong("amount"))) }
        }
        GlassPanel {
            Section("Customer consent")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(consent, { consent = it })
                Text("The customer reviewed the schedule and agreed to the financing terms and optional Device Owner enrollment.")
            }
            PrimaryAction("Confirm customer", consent && !model.busy) {
                model.run {
                    val result = api.call("create", terms().put("name", name).put("phone", phone).put("imei", imei)
                        .put("request", request).put("consent", consent))
                    created(result.getString("customer"))
                }
            }
        }
    }
}

@Composable
private fun CustomerDetail(record: JSONObject, api: Api, model: ScreenModel, scroll: ScrollState, refresh: suspend () -> Unit, back: () -> Unit) {
    val context = LocalContext.current
    val id = record.getString("customer")
    var amount by rememberSaveable(id) { mutableStateOf("") }
    var method by rememberSaveable(id) { mutableStateOf("Cash") }
    var confirmed by rememberSaveable(id) { mutableStateOf(false) }
    var pending by rememberSaveable(id) { mutableStateOf("") }
    var qr by remember(id) { mutableStateOf<Bitmap?>(null) }
    var expires by remember(id) { mutableStateOf(0L) }
    LaunchedEffect(qr, record.has("device")) { scroll.scrollTo(0) }
    if (qr != null && !record.has("device")) {
        BackHandler { qr = null }
        TextButton({ qr = null }) { Text("Back to customer") }
        Section(if (api.localPreview) "Local enrollment QR" else "Enrollment QR", record.getString("name"))
        GlassPanel {
            qr?.let { image ->
                Surface(color = Color.White, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                    Image(image.asImageBitmap(), "Android Setup Wizard provisioning QR",
                        Modifier.fillMaxWidth().heightIn(max = 330.dp).aspectRatio(1f).padding(6.dp))
                }
            }
            InfoRow("Expires", java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(expires)))
        }
        if (api.localPreview) {
            GlassPanel {
                Section("Local preview", "Take a screenshot and select it in RDX Lock Customer on this phone.")
            }
        } else GlassPanel { Section("Scan in Android Setup Wizard", "Use a supported new or factory-reset phone to install and enroll RDX Lock Customer.") }
        PrimaryAction("Check enrollment", !model.busy) { model.run { refresh() } }
        return
    }
    TextButton(back) { Text("Back to customers") }
    Header(record.getString("name"), "+91 ${record.getString("phone")}", record.getLong("overdue") > 0)
    GlassPanel {
        val plan = record.getJSONObject("plan")
        StatusPill(record.getString("status"))
        BalanceGauge(record.getLong("balance"), record.getLong("paid"), plan.getLong("total"))
        InfoRow("Total paid", money(record.getLong("paid")))
        InfoRow("Monthly installment", money(plan.getLong("emi")))
    }
    GlassPanel {
        Section("Device")
        InfoRow("IMEI", record.getString("imei"))
        val device = record.optJSONObject("device")
        if (device != null) {
            InfoRow("Model", "${device.optString("brand")} ${device.optString("model")}")
            InfoRow("Android", device.optString("android"))
            InfoRow("Last sync", java.text.DateFormat.getDateTimeInstance().format(java.util.Date(device.optLong("lastSync"))))
        } else {
            PrimaryAction(if (api.localPreview) "Generate local QR" else "Generate enrollment QR", !model.busy) {
                model.run {
                    val result = api.call("qr", json("customer" to id))
                    val payload = result.getJSONObject("payload")
                    val qrText = if (api.localPreview) "rdx-local:" + payload.getJSONObject(
                        "android.app.extra.PROVISIONING_ADMIN_EXTRAS_BUNDLE").getString("token")
                    else payload.toString()
                    val matrix = QRCodeWriter().encode(qrText, BarcodeFormat.QR_CODE, 480, 480)
                    val pixels = IntArray(480 * 480) { if (matrix[it % 480, it / 480]) android.graphics.Color.BLACK else android.graphics.Color.WHITE }
                    qr = Bitmap.createBitmap(pixels, 480, 480, Bitmap.Config.ARGB_8888)
                    expires = result.getLong("expires")
                }
            }
        }
    }
    if (record.getLong("balance") > 0) {
        GlassPanel {
            Section("Collect payment")
            Field("Received amount (₹)", amount, KeyboardType.Decimal) { if (pending.isEmpty()) amount = it }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Cash", "UPI", "Bank Transfer").forEach { item ->
                    FilterChip(method == item, { if (pending.isEmpty()) method = item }, { Text(item) })
                }
            }
            Row { Checkbox(confirmed, { confirmed = it }); Text("I verified that funds were received") }
            PrimaryAction(if (pending.isEmpty()) "Record payment" else "Retry payment",
                confirmed && !model.busy && runCatching { paise(amount) > 0 }.getOrDefault(false)) {
                if (pending.isEmpty()) pending = UUID.randomUUID().toString()
                model.run {
                    try {
                        api.call("pay", json("customer" to id, "request" to pending, "amount" to paise(amount),
                            "method" to method, "confirmed" to confirmed))
                    } catch (e: ApiException) {
                        if (e.status == 400) pending = ""
                        throw e
                    }
                    pending = ""; amount = ""; confirmed = false
                    refresh()
                }
            }
        }
    }
    var showSchedule by rememberSaveable(id) { mutableStateOf(false) }
    GlassPanel {
        OutlinedButton({ showSchedule = !showSchedule }, Modifier.fillMaxWidth()) {
            Text(if (showSchedule) "Hide EMI schedule" else "View EMI schedule")
        }
        if (showSchedule) record.getJSONArray("rows").objects().forEach {
            InfoRow(it.getString("due"), "Due ${money(it.getLong("remaining"))}")
        }
    }
    val disputes = record.getJSONArray("disputes").objects()
    if (disputes.isNotEmpty()) {
        GlassPanel {
            Section("Payment disputes")
            disputes.forEach { Text(it.getString("note")) }
        }
    }
    Section("Payment history")
    val history = record.getJSONArray("payments").objects()
    var correction by remember(id) { mutableStateOf("") }
    var reason by remember(id) { mutableStateOf("") }
    if (correction.isNotEmpty()) AlertDialog(
        onDismissRequest = { if (!model.busy) correction = "" },
        title = { Text("Reverse recorded payment?") },
        text = { Field("Reason for correction", reason) { reason = it } },
        dismissButton = { TextButton({ correction = "" }, enabled = !model.busy) { Text("Cancel") } },
        confirmButton = { Button({
            model.run {
                api.call("reverse-payment", json("customer" to id, "payment" to correction, "reason" to reason))
                correction = ""; reason = ""
                refresh()
            }
        }, enabled = reason.trim().length >= 4 && !model.busy) { Text("Record reversal") } }
    )
    val reversed = history.map { it.optString("original") }.toSet()
    if (history.isEmpty()) GlassPanel { Text("No payments recorded") }
    history.forEach {
        GlassPanel {
            val receipt = "${it.getString("date")} · ${money(it.getLong("amount"))} · ${it.getString("method")}"
            Text(if (it.has("original")) "$receipt · Reversal" else receipt)
            if (it.optLong("amount") > 0 && it.getString("request") !in reversed) {
                TextButton({ correction = it.getString("request"); reason = "" }) { Text("Correct payment") }
            }
            TextButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    "RDX Lock receipt\n${record.getString("name")}\n$receipt\nReceipt ${it.getString("request")}")
                context.startActivity(Intent.createChooser(send, "Share receipt"))
            }) { Text("Share receipt") }
        }
    }
}
