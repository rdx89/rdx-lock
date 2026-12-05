package com.rdx.lock.customer

import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rdx.lock.core.*
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Date

class MainActivity : ComponentActivity() {
    private val model by viewModels<ScreenModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val api = Api(this, getString(R.string.rdx_firebase_key), getString(R.string.rdx_endpoint),
            resources.getBoolean(R.bool.rdx_local_preview))
        setContent { RdxTheme { BrandLaunch("Customer") { Customer(api, model) } } }
    }
}

@Composable
private fun Customer(api: Api, model: ScreenModel) {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(DevicePolicyManager::class.java) }
    var owner by remember { mutableStateOf(manager.isDeviceOwnerApp(context.packageName)) }
    val admin = remember { ComponentName(context, AdminReceiver::class.java) }
    val managedRestrictions = remember {
        listOf(UserManager.DISALLOW_FACTORY_RESET, UserManager.DISALLOW_DEBUGGING_FEATURES)
    }
    fun settingsProtected() = owner && managedRestrictions.all { manager.getUserRestrictions(admin).getBoolean(it) }
    var settingsRestricted by remember { mutableStateOf(settingsProtected()) }
    var confirmProtection by remember { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf("Home") }
    var snapshot by remember { mutableStateOf(api.vault.get("last_statement")?.let(::JSONObject)) }
    var cached by remember { mutableStateOf(snapshot != null) }
    var confirmed by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var enrollmentComplete by rememberSaveable { mutableStateOf(false) }
    suspend fun sync() {
        cached = snapshot != null
        val pending = api.vault.get("enrollment")
        val firstStatement = snapshot == null && pending != null
        if (pending != null && (owner || api.localPreview)) {
            try {
                api.call("enroll", json("token" to pending, "brand" to Build.BRAND, "model" to Build.MODEL,
                    "android" to Build.VERSION.RELEASE, "version" to "0.1.2"))
            } catch (e: ApiException) {
                if (e.status != 409 || api.call("me").optString("role") != "customer") throw e
            }
            api.vault.set("enrollment", null)
        }
        if (api.vault.get("refresh") == null) return
        val current = api.call("detail")
        api.vault.set("last_statement", current.toString())
        snapshot = current
        if (firstStatement) enrollmentComplete = true
        cached = false
    }
    val selectQr = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (api.localPreview && uri != null) model.run {
            val token = readLocalEnrollmentQr(context.contentResolver, uri)
            api.vault.set("enrollment", token)
            sync()
        }
    }
    fun open(intent: Intent) {
        try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
            notice = "No compatible application is installed."
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            model.run { sync() }
            delay(60_000)
        }
    }
    if (confirmProtection) AlertDialog(
        onDismissRequest = { confirmProtection = false },
        title = { Text("Protect managed settings?") },
        text = { Text("This disables Factory reset in Settings and developer debugging, including USB debugging. Only enable this on an authorized, managed phone with the customer's consent.") },
        confirmButton = {
            Button({
                confirmProtection = false
                model.run {
                    sync()
                    check(owner && !api.localPreview && !cached && (snapshot?.optLong("balance") ?: 0L) > 0L) {
                        "A current, active enrollment is required"
                    }
                    val previous = manager.getUserRestrictions(admin)
                    try {
                        managedRestrictions.forEach { manager.addUserRestriction(admin, it) }
                        settingsRestricted = settingsProtected()
                        check(settingsRestricted) { "Android did not apply both restrictions" }
                    } catch (error: Exception) {
                        managedRestrictions.filterNot { previous.getBoolean(it) }.forEach {
                            manager.clearUserRestriction(admin, it)
                        }
                        settingsRestricted = settingsProtected()
                        throw error
                    }
                }
            }) { Text("Enable protection") }
        },
        dismissButton = { TextButton({ confirmProtection = false }) { Text("Cancel") } }
    )
    BackHandler(page == "Pay EMI") { page = "Home" }
    Scaffold(
        topBar = { BrandBar(if (api.localPreview) "Customer · Local" else "Customer") },
        bottomBar = {
            if (snapshot != null && !enrollmentComplete && page != "Pay EMI") {
                RdxNavigation(listOf("Home", "EMI Plan", "Payments", "Support"), page) { page = it }
            }
        }
    ) { insets ->
        val scroll = key(page, enrollmentComplete, snapshot == null) { rememberScrollState() }
        Box(Modifier.fillMaxSize().padding(insets).imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(
                screenMotion(page to enrollmentComplete).widthIn(max = 580.dp).fillMaxSize().verticalScroll(scroll).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Progress(model)
                if (notice.isNotBlank()) Panel { Text(notice) }
                val record = snapshot
                if (record == null) {
                    Header("Device enrollment", "RDX Lock Customer")
                    Panel {
                        if (api.localPreview) {
                            Section("Local enrollment", "Choose a screenshot of the Dealer QR from this phone.")
                            PrimaryAction("Select QR image", !model.busy) { selectQr.launch("image/*") }
                        } else if (owner) {
                            Section("Finish pairing", "Connect to the internet to load your EMI statement.")
                            PrimaryAction("Sync enrollment", !model.busy) { model.run { sync() } }
                        } else {
                            Section("Set up with your dealer", "Scan the dealer’s provisioning QR in Android Setup Wizard on a supported new or factory-reset phone.")
                        }
                    }
                    return@Column
                }

                val device = record.optJSONObject("device")
                val contact = record.getJSONObject("contact")
                val plan = record.getJSONObject("plan")
                val terms = record.getJSONObject("terms")
                val balance = record.getLong("balance")
                val overdue = record.getLong("overdue")
                val paid = record.getLong("paid")
                val total = plan.getLong("total")
                val next = if (record.isNull("next")) "Settled" else record.getString("next")
                val installments = record.getJSONArray("rows").objects()
                val due = installments.firstOrNull { it.getLong("remaining") > 0 }?.getLong("remaining") ?: 0L
                val upi = contact.optString("upi")
                val canPay = upi.isNotBlank() && due > 0L && !cached
                val dealer = contact.optString("shop").ifBlank { "Dealer" }
                val deviceName = device?.let { "${it.optString("brand")} ${it.optString("model")}".trim() }.orEmpty()
                val callDealer = { open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:+91${contact.getString("phone")}"))) }

                if (enrollmentComplete) {
                    Header("Enrollment complete", "Your statement is ready")
                    Panel {
                        StatusPill("Enrolled")
                        InfoRow("Customer", record.getString("name"))
                        if (deviceName.isNotBlank()) InfoRow("Device", deviceName)
                    }
                    PrimaryAction("Open dashboard") { enrollmentComplete = false }
                    return@Column
                }

                if (cached) Panel { Section("Saved statement", "Connect to the internet for an updated balance.") }
                when (page) {
                    "Home" -> {
                        Header(if (overdue > 0) "EMI overdue" else record.getString("name"),
                            if (overdue > 0) "${money(overdue)} overdue  /  ${record.getString("name")}" else deviceName.ifBlank { "Your EMI account" },
                            overdue > 0)
                        Panel {
                            BalanceGauge(balance, paid, total)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Metric("Paid", money(paid), Modifier.weight(1f))
                                Metric("Total payable", money(total), Modifier.weight(1f))
                            }
                        }
                        Panel {
                            Section(if (balance == 0L) "Finance complete" else "Next installment")
                            if (balance > 0L) {
                                InfoRow("Due date", next)
                                InfoRow("Amount due", money(due))
                                InfoRow("Installments remaining", installments.count { it.getLong("remaining") > 0 }.toString())
                                if (canPay) PrimaryAction("Pay EMI") { page = "Pay EMI" }
                                else if (upi.isBlank()) Text("Contact your dealer for payment details.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            OutlinedButton(callDealer, Modifier.fillMaxWidth()) { Text("Contact dealer") }
                            if (overdue > 0) {
                                TextButton({ page = "Support" }) { Text("Dispute a payment") }
                                TextButton({ open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) }) { Text("Emergency dialer") }
                            }
                        }
                    }
                    "EMI Plan" -> {
                        Section("EMI plan")
                        Panel {
                            InfoRow("Mobile price", money(terms.getLong("price")))
                            InfoRow("Financed", money(plan.getLong("financed")))
                            InfoRow("Interest", "${terms.getInt("rate") / 100.0}% per year")
                            InfoRow("Monthly EMI", money(plan.getLong("emi")))
                        }
                        installments.forEachIndexed { index, installment ->
                            Panel {
                                val remaining = installment.getLong("remaining")
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Installment ${index + 1}", fontWeight = FontWeight.Bold)
                                        Text(installment.getString("due"), style = MaterialTheme.typography.bodySmall)
                                    }
                                    StatusPill(if (remaining == 0L) "Paid" else "Pending")
                                }
                                InfoRow("Scheduled", money(installment.getLong("amount")))
                                if (remaining > 0L) InfoRow("Unpaid", money(remaining))
                            }
                        }
                    }
                    "Pay EMI" -> {
                        TextButton({ page = "Home" }) { Text("Back to dashboard") }
                        Header(money(due), "Installment payment")
                        Panel {
                            InfoRow("Recipient", dealer)
                            InfoRow("UPI ID", upi)
                            InfoRow("Due date", next)
                            Text("Your balance updates after the dealer verifies receipt.")
                            PrimaryAction("Open UPI app", canPay) {
                                val uri = Uri.Builder().scheme("upi").authority("pay")
                                    .appendQueryParameter("pa", upi)
                                    .appendQueryParameter("pn", dealer)
                                    .appendQueryParameter("am", java.math.BigDecimal.valueOf(due, 2).toPlainString())
                                    .appendQueryParameter("cu", "INR").build()
                                open(Intent(Intent.ACTION_VIEW, uri))
                            }
                        }
                    }
                    "Payments" -> {
                        Section("Payment history")
                        val payments = record.getJSONArray("payments").objects()
                        if (payments.isEmpty()) Panel { Section("No verified payments", "Receipts appear here after the dealer records them.") }
                        payments.forEach {
                            Panel {
                                InfoRow(it.getString("method"), money(it.getLong("amount")))
                                InfoRow("Recorded", it.getString("date"))
                                if (it.has("original")) StatusPill("Reversal")
                            }
                        }
                    }
                    "Support" -> {
                        Section("Support")
                        Panel {
                            Section(dealer, "+91 ${contact.getString("phone")}")
                            PrimaryAction("Call dealer", action = callDealer)
                            OutlinedButton({ open(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112"))) },
                                Modifier.fillMaxWidth()) { Text("Emergency dialer") }
                        }
                        Panel {
                            Section("Payment dispute")
                            Field("Describe the issue", note) { note = it }
                            PrimaryAction("Submit dispute", note.isNotBlank() && !model.busy) {
                                model.run {
                                    api.call("dispute", json("note" to note))
                                    note = ""
                                    notice = "Dispute submitted"
                                }
                            }
                        }
                        Panel {
                            Section("Device management")
                            InfoRow("Device Owner", if (owner) "Active" else "Inactive")
                            InfoRow("Enrollment ID", record.getString("customer"))
                            if (owner && !api.localPreview) {
                                InfoRow("Settings protection", if (settingsRestricted) "Active" else "Inactive")
                                if (balance > 0L && !settingsRestricted) {
                                    PrimaryAction("Protect managed settings", !cached && !model.busy) { confirmProtection = true }
                                }
                            }
                            if (owner && balance == 0L && !cached) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(confirmed, { confirmed = it })
                                    Text("Remove device management permanently")
                                }
                                PrimaryAction("Release management", confirmed && !model.busy) {
                                    model.run {
                                        sync()
                                        check(snapshot?.getLong("balance") == 0L && !cached)
                                        @Suppress("DEPRECATION")
                                        manager.clearDeviceOwnerApp(context.packageName)
                                        owner = manager.isDeviceOwnerApp(context.packageName)
                                        check(!owner) { "Management release was not completed" }
                                        settingsRestricted = false
                                    }
                                }
                            }
                        }
                    }
                }
                device?.let {
                    Text("Last sync ${java.text.DateFormat.getDateTimeInstance().format(Date(it.optLong("lastSync")))}",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton({ model.run { sync() } }, enabled = !model.busy) { Text("Sync now") }
            }
        }
    }
}
