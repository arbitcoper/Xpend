package com.xpend.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.TransactionType
import com.xpend.app.data.prefs.ThemeMode
import com.xpend.app.export.BackupManager
import com.xpend.app.export.ExportFormat
import com.xpend.app.export.ExportManager
import com.xpend.app.export.RestoreMode
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.CustomDateRangeRow
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.components.localDayBoundaryMillis
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlinx.coroutines.launch

@Composable
fun MoreHubScreen(
    vm: XpendViewModel,
    onNavigate: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("XPEND · ALL FEATURES FREE", fontSize = 11.sp, letterSpacing = 1.2.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
            Text("More", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
        }

        item { HubItem("⭐", Color(0xFFEAB308), "Starred Transactions", "Quick access to your favorite / pinned transactions") { onNavigate("starred") } }
        item { HubItem("🤝", Color(0xFFF43F5E), "People & Split Debts", "Lend, borrow, split bills & track repayments") { onNavigate("people") } }
        item { HubItem("🔄", Color(0xFF6366F1), "Recurring & Subscriptions", "Rent, salary, EMIs & renewal reminders") { onNavigate("recurring") } }
        item { HubItem("🎯", Color(0xFF10B981), "Savings Goals", "Track progress toward personal milestones") { onNavigate("goals") } }
        item { HubItem("🏷️", Color(0xFFF97316), "Merchant Rules & Categories", "Auto-tidy merchant names & custom categories") { onNavigate("rules") } }
        item { HubItem("📄", Color(0xFF06B6D4), "Export Data (CSV, Excel, PDF)", "Save or share printable statements anytime") { onNavigate("export") } }
        item { HubItem("☁️", Color(0xFF3B82F6), "Google Drive & Local Backup", "Save .xpend backup, restore via Drive link (Merge/Overwrite)") { onNavigate("backup") } }
        item { HubItem("🗑️", Color(0xFFEF4444), "Trash (30-Day Recovery)", "Restore deleted transactions & splits or remove forever") { onNavigate("trash") } }
        item { HubItem("⚙️", Color(0xFFA855F7), "Auto-Detect, Reports & Theme", "SMS, notifications, scheduled reports & biometric lock") { onNavigate("settings") } }
        item { HubItem("🛡️", Color(0xFF22C55E), "Privacy by Design", "100% offline local ledger · Zero cloud · Zero ads") { onNavigate("privacy") } }
    }
}

@Composable
private fun HubItem(emoji: String, accent: Color, title: String, subtitle: String, onClick: () -> Unit) {
    XpendCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 19.sp)
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun ExportScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val transactions by vm.transactions.collectAsState()
    val categories by vm.categories.collectAsState()
    val accounts by vm.accounts.collectAsState()

    val now = remember { System.currentTimeMillis() }
    var format by remember { mutableStateOf(ExportFormat.CSV) }
    var period by remember { mutableStateOf(ReportPeriod.THIS_MONTH) }
    var customStartMillis by remember { mutableStateOf(FormatUtils.startOfMonthMillis(now)) }
    var customEndMillis by remember { mutableStateOf(localDayBoundaryMillis(now, endOfDay = true)) }
    var includeTransfers by remember { mutableStateOf(true) }

    val filtered = remember(transactions, period, includeTransfers, customStartMillis, customEndMillis) {
        val (start, end) = resolveReportPeriodRange(period, now, customStartMillis, customEndMillis)
        transactions.filter {
            it.timestamp in start..end && (includeTransfers || it.type != TransactionType.TRANSFER)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text("📄 Export data", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            XpendPill(text = "FREE · UNLOCKED", containerColor = XpendColors.Positive.copy(alpha = 0.14f), contentColor = XpendColors.Positive)
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            XpendCard {
                Text(
                    "Exports are standard unencrypted files generated locally on your phone. For private copies, use Encrypted Backup.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            XpendCard {
                Text("File format", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExportFormat.entries.forEach { f ->
                        FilterChip(selected = format == f, onClick = { format = f }, label = { Text(f.name) })
                    }
                }
            }

            XpendCard {
                Text("Period", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportPeriod.entries.forEach { p ->
                        FilterChip(selected = period == p, onClick = { period = p }, label = { Text(p.label) })
                    }
                }
                if (period == ReportPeriod.CUSTOM) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CustomDateRangeRow(
                        startMillis = customStartMillis,
                        endMillis = customEndMillis,
                        onRangeChange = { s, e ->
                            customStartMillis = s
                            customEndMillis = e
                        }
                    )
                }
            }

            XpendCard {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Transfers between your accounts", fontSize = 14.sp)
                    Switch(checked = includeTransfers, onCheckedChange = { includeTransfers = it })
                }
            }

            Button(
                onClick = {
                    ExportManager.exportAndShare(
                        context = context,
                        format = format,
                        transactions = filtered,
                        categories = categories.associateBy { it.id },
                        accounts = accounts.associateBy { it.id },
                        periodLabel = formatReportPeriodLabel(period, customStartMillis, customEndMillis)
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp)
            ) {
                Text("Export ${filtered.size} Transaction(s) as ${format.name}", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun BackupScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }
    var driveLink by remember { mutableStateOf("") }
    var restoreMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var isBusy by remember { mutableStateOf(false) }

    val createBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            runCatching {
                val bytes = BackupManager.createBackupBytes(vm.database, password)
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                Toast.makeText(context, "Backup saved successfully", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Backup failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
            isBusy = false
        }
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            isBusy = true
            runCatching {
                BackupManager.restoreFromUri(context, vm.database, uri, password, restoreMode)
            }.onSuccess { count ->
                com.xpend.app.widget.XpendWidgetProvider.requestUpdate(context)
                Toast.makeText(context, "Restored $count transaction(s) (${restoreMode.name})", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Restore failed: ${it.message}", Toast.LENGTH_LONG).show()
            }
            isBusy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("☁️ Drive & Backup", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        XpendCard {
            Text("🔐 Encryption Password (Optional)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Used for AES-256-GCM encryption when creating or restoring .xpend backups. Leave blank for unencrypted JSON.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Backup Password (optional)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        XpendCard {
            Text("⬆️ Backup to Google Drive / Storage", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "Generates a uniquely timestamped file (e.g. ${BackupManager.defaultBackupFilename()}) so you can save it to any folder in Google Drive or local storage.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !isBusy,
                    onClick = {
                        scope.launch {
                            isBusy = true
                            runCatching {
                                BackupManager.shareBackupToDrive(context, vm.database, password)
                            }.onFailure {
                                Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) { com.xpend.app.ui.components.AutoShrinkText("Upload to Drive", initialFontSize = 13.sp) }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { createBackupLauncher.launch(BackupManager.defaultBackupFilename()) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) { com.xpend.app.ui.components.AutoShrinkText("Save File", initialFontSize = 13.sp) }
            }
        }

        XpendCard {
            Text("⬇️ Restore Mode", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = restoreMode == RestoreMode.MERGE,
                    onClick = { restoreMode = RestoreMode.MERGE },
                    label = { Text("🔀 Merge with current") }
                )
                FilterChip(
                    selected = restoreMode == RestoreMode.OVERWRITE,
                    onClick = { restoreMode = RestoreMode.OVERWRITE },
                    label = { Text("⚠️ Overwrite current") }
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = driveLink,
                onValueChange = { driveLink = it },
                label = { Text("Paste Google Drive .xpend file link") },
                placeholder = { Text("https://drive.google.com/file/d/.../view") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !isBusy && driveLink.isNotBlank(),
                    onClick = {
                        scope.launch {
                            isBusy = true
                            runCatching {
                                BackupManager.restoreFromDriveLink(vm.database, driveLink, password, restoreMode)
                            }.onSuccess { count ->
                                com.xpend.app.widget.XpendWidgetProvider.requestUpdate(context)
                                Toast.makeText(context, "Restored $count transaction(s) from Drive link!", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(context, "Drive restore failed: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                            isBusy = false
                        }
                    },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) { com.xpend.app.ui.components.AutoShrinkText("Restore Link", initialFontSize = 13.sp) }
                OutlinedButton(
                    enabled = !isBusy,
                    onClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                ) { com.xpend.app.ui.components.AutoShrinkText("Pick File / Drive", initialFontSize = 13.sp) }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun SettingsScreen(vm: XpendViewModel, onBack: () -> Unit, onOpenOnboarding: () -> Unit) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("⚙️ Settings", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                XpendCard {
                    Text("THEME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val emoji = when (mode) {
                                ThemeMode.DARK -> "🌙"
                                ThemeMode.LIGHT -> "☀️"
                                ThemeMode.SYSTEM -> "📱"
                            }
                            FilterChip(
                                selected = settings.themeMode == mode,
                                onClick = { vm.updateSettings { it.copy(themeMode = mode) } },
                                label = { Text("$emoji ${mode.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                            )
                        }
                    }
                }
            }
            item {
                XpendCard {
                    ToggleRow("💬 Auto-detect Bank SMS", settings.autoDetectSms) { v -> vm.updateSettings { it.copy(autoDetectSms = v) } }
                    ToggleRow("🔔 Auto-detect UPI Notifications", settings.autoDetectNotifications) { v -> vm.updateSettings { it.copy(autoDetectNotifications = v) } }
                    ToggleRow("✨ Post-Payment Quick Sheet", settings.showPostPaymentSheet) { v -> vm.updateSettings { it.copy(showPostPaymentSheet = v) } }
                    ToggleRow("🛡️ Always-On Background Monitor", settings.keepBackgroundMonitor) { v ->
                        vm.updateSettings { it.copy(keepBackgroundMonitor = v) }
                        if (v) com.xpend.app.detection.BackgroundMonitorService.start(context)
                        else com.xpend.app.detection.BackgroundMonitorService.stop(context)
                    }
                    ToggleRow("🔐 Biometric App Lock", settings.biometricLock) { v -> vm.updateSettings { it.copy(biometricLock = v) } }
                }
            }
            item {
                XpendCard {
                    Text("SCHEDULED REPORTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    ToggleRow("🌙 Daily Report (Evenings)", settings.dailyReportEnabled) { v -> vm.updateSettings { it.copy(dailyReportEnabled = v) } }
                    ToggleRow("📅 Weekly Report (Mondays)", settings.weeklyReportEnabled) { v -> vm.updateSettings { it.copy(weeklyReportEnabled = v) } }
                    ToggleRow("🗓️ Monthly Report (1st of month)", settings.monthlyReportEnabled) { v -> vm.updateSettings { it.copy(monthlyReportEnabled = v) } }
                }
            }
            item {
                val app = context.applicationContext as? com.xpend.app.XpendApplication
                var adaptCount by remember { mutableIntStateOf(app?.mlPersonalizer?.getFeedbackCount() ?: 0) }
                var showResetMlConfirm by remember { mutableStateOf(false) }
                XpendCard {
                    Text("🧠 ON-DEVICE ML ENGINE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = XpendColors.AccentViolet)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Offline classifier active (0 data leaves phone) · $adaptCount local adaptation(s) learned from your Confirm/Trash actions.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (adaptCount > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { showResetMlConfirm = true }) {
                            Text("Reset Local Adaptations")
                        }
                    }
                }
                if (showResetMlConfirm) {
                    AlertDialog(
                        onDismissRequest = { showResetMlConfirm = false },
                        title = { Text("Reset Local Adaptations?") },
                        text = {
                            Text("This will clear $adaptCount learned adjustment(s) from your Confirm/Trash actions and restore the default offline model weights.")
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                app?.mlPersonalizer?.reset()
                                adaptCount = 0
                                showResetMlConfirm = false
                            }) { Text("Reset", color = XpendColors.Danger, fontWeight = FontWeight.Bold) }
                        },
                        dismissButton = {
                            TextButton(onClick = { showResetMlConfirm = false }) { Text("Cancel") }
                        }
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(
                            android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            android.net.Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }.onFailure {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("🔋 Disable Battery Restrictions (MIUI / OEM)")
                }
            }
            item {
                OutlinedButton(onClick = onOpenOnboarding, modifier = Modifier.fillMaxWidth()) {
                    Text("Review Permissions Setup")
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("🛡️ Privacy", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            XpendCard {
                Text("Local-first, by design", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Xpend has no backend, no account, no cloud sync, and no ads. Your ledger never leaves your phone unless you export or back up a file yourself.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            XpendCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📱", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Everything is stored on this device", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Stored in private app storage; deleted automatically if you uninstall.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            XpendCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔔", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("SMS & notification text is read locally", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("Non-payment and non-bank alerts are ignored and never saved.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun StarredScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val starred by vm.starredTransactions.collectAsState()
    val categories by vm.categories.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val catMap = remember(categories) { categories.associateBy { it.id } }
    val accMap = remember(accounts) { accounts.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column {
                Text("XPEND · FAVORITES", fontSize = 10.sp, letterSpacing = 1.sp, color = Color(0xFFEAB308), fontWeight = FontWeight.Bold)
                Text("⭐ Starred (${starred.size})", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (starred.isEmpty()) {
            XpendCard {
                Text("No starred transactions yet", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Swipe right on any transaction in Activity to star it for quick access.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                items(starred.size, key = { starred[it].id }) { index ->
                    val tx = starred[index]
                    val cat = tx.categoryId?.let { catMap[it] }
                    val acc = accMap[tx.accountId]
                    XpendCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("⭐ ${tx.merchantName}", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    "${cat?.name ?: tx.type.name} · ${acc?.name ?: ""} · ${FormatUtils.formatDate(tx.timestamp)} ${FormatUtils.formatTime(tx.timestamp)}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val displayNote = listOf(tx.description, tx.note).filter { it.isNotBlank() }.joinToString(" · ")
                                if (displayNote.isNotBlank()) {
                                    Text(displayNote, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    FormatUtils.formatCurrency(tx.amountPaise),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                TextButton(onClick = { vm.toggleStar(tx) }) {
                                    Text("Unstar", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TrashScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val trashTx by vm.trashTransactions.collectAsState()
    val trashSplits by vm.trashSplitRecords.collectAsState()
    val people by vm.people.collectAsState()
    val peopleMap = remember(people) { people.associateBy { it.id } }
    var confirmPermanentTx by remember { mutableStateOf<com.xpend.app.data.db.TransactionEntity?>(null) }
    var confirmPermanentSplit by remember { mutableStateOf<com.xpend.app.data.db.SplitRecordEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Column {
                Text("XPEND · 30-DAY RECOVERY", fontSize = 10.sp, letterSpacing = 1.sp, color = XpendColors.Danger, fontWeight = FontWeight.Bold)
                Text("🗑️ Trash (${trashTx.size + trashSplits.size})", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (trashTx.isEmpty() && trashSplits.isEmpty()) {
            XpendCard {
                Text("Trash is empty", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Deleted transactions and split records stay here for 30 days so you can restore them anytime.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 32.dp)
            ) {
                items(trashTx.size, key = { "tx_${trashTx[it].id}" }) { index ->
                    val tx = trashTx[index]
                    val deletedAt = tx.deletedAt ?: System.currentTimeMillis()
                    val daysElapsed = ((System.currentTimeMillis() - deletedAt) / (24L * 60 * 60 * 1000)).toInt()
                    val daysLeft = (30 - daysElapsed).coerceIn(0, 30)
                    XpendCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(tx.merchantName, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                                Text(
                                    "${FormatUtils.formatDate(tx.timestamp)} · $daysLeft day(s) left",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                FormatUtils.formatCurrency(tx.amountPaise),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { confirmPermanentTx = tx },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Delete Forever", color = XpendColors.Danger, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { vm.restoreTransaction(tx) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Restore ↺", fontSize = 12.sp)
                            }
                        }
                    }
                }

                items(trashSplits.size, key = { "sp_${trashSplits[it].id}" }) { index ->
                    val rec = trashSplits[index]
                    val personName = peopleMap[rec.personId]?.name ?: "Person"
                    val deletedAt = rec.deletedAt ?: System.currentTimeMillis()
                    val daysElapsed = ((System.currentTimeMillis() - deletedAt) / (24L * 60 * 60 * 1000)).toInt()
                    val daysLeft = (30 - daysElapsed).coerceIn(0, 30)
                    XpendCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🤝 $personName · ${rec.direction.name.replace("_", " ")}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "${rec.description.ifBlank { FormatUtils.formatDate(rec.timestamp) }} · $daysLeft day(s) left",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(FormatUtils.formatCurrency(rec.amountPaise), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { confirmPermanentSplit = rec },
                                modifier = Modifier.weight(1f)
                            ) { Text("Delete Forever", color = XpendColors.Danger, fontSize = 12.sp) }
                            Button(
                                onClick = { vm.restoreSplitRecord(rec) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Restore ↺", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }

    confirmPermanentTx?.let { tx ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Forever?",
            message = "Permanently remove \"${tx.merchantName}\" (${FormatUtils.formatCurrency(tx.amountPaise)})? This cannot be undone.",
            confirmLabel = "Delete Forever",
            onDismiss = { confirmPermanentTx = null },
            onConfirm = { vm.permanentlyDeleteTransaction(tx) }
        )
    }

    confirmPermanentSplit?.let { rec ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Split Forever?",
            message = "Permanently remove ${FormatUtils.formatCurrency(rec.amountPaise)} split record? This cannot be undone.",
            confirmLabel = "Delete Forever",
            onDismiss = { confirmPermanentSplit = null },
            onConfirm = { vm.permanentlyDeleteSplitRecord(rec) }
        )
    }
}
