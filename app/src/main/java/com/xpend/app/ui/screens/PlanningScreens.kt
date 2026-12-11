package com.xpend.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.*
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.CATEGORY_COLOR_POOL
import com.xpend.app.ui.components.CATEGORY_EMOJI_POOL
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.components.autoDetectCategoryEmoji
import com.xpend.app.ui.components.categoryEmoji
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringAndSubsScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val rules by vm.recurringRules.collectAsState()
    val subs by vm.subscriptions.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val categories by vm.categories.collectAsState()

    var showAddRule by remember { mutableStateOf(false) }
    var showAddSub by remember { mutableStateOf(false) }
    var pendingDeleteRule by remember { mutableStateOf<RecurringRuleEntity?>(null) }
    var pendingDeleteSub by remember { mutableStateOf<SubscriptionEntity?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("🔄 Recurring & Subscriptions", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("RECURRING BILLS & SALARY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = XpendColors.AccentViolet)
                    TextButton(onClick = { showAddRule = true }) { Text("+ Add Rule") }
                }
            }
            items(rules, key = { "r_${it.id}" }) { rule ->
                XpendCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(XpendColors.AccentViolet.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) { Text("📅", fontSize = 18.sp) }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("${rule.frequency.name} · Next: ${FormatUtils.formatDate(rule.nextDueMillis)} · ${if (rule.autoAdd) "Auto-adds" else "Reminder"}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(FormatUtils.formatCurrency(rule.amountPaise), fontWeight = FontWeight.Bold)
                        IconButton(onClick = { pendingDeleteRule = rule }) { Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp)) }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    XpendPill(text = "🔔 Notifies 2d before & on due day", containerColor = XpendColors.AccentViolet.copy(alpha = 0.14f), contentColor = XpendColors.AccentViolet)
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("SUBSCRIPTIONS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = XpendColors.AccentCyan)
                    TextButton(onClick = { showAddSub = true }) { Text("+ Add Subscription") }
                }
            }
            items(subs, key = { "s_${it.id}" }) { sub ->
                XpendCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(XpendColors.AccentCyan.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) { Text("🔁", fontSize = 18.sp) }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text("${sub.billingCycle.name} · Renews ${FormatUtils.formatDate(sub.nextRenewalMillis)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(FormatUtils.formatCurrency(sub.amountPaise), fontWeight = FontWeight.Bold)
                        IconButton(onClick = { pendingDeleteSub = sub }) { Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp)) }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    XpendPill(text = "🔔 Notifies ${sub.reminderDaysBefore}d before & on renewal day", containerColor = XpendColors.AccentCyan.copy(alpha = 0.14f), contentColor = XpendColors.AccentCyan)
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        com.xpend.app.worker.XpendScheduler.checkRecurringNow(context)
                        android.widget.Toast.makeText(context, "Checking upcoming bills & renewals...", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("🔔 Check Upcoming Alerts Now") }
            }
        }
    }

    if (showAddRule) {
        var title by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var freq by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
        var autoAdd by remember { mutableStateOf(true) }
        ModalBottomSheet(
            onDismissRequest = { showAddRule = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("📅 Add Recurring Rule", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title (e.g. Rent, EMI, Salary)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RecurrenceFrequency.entries.forEach { f ->
                        FilterChip(selected = freq == f, onClick = { freq = f }, label = { Text(f.name) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Auto-add on due date", fontSize = 14.sp)
                    Switch(checked = autoAdd, onCheckedChange = { autoAdd = it })
                }
                Button(
                    onClick = {
                        val paise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        val accId = accounts.firstOrNull()?.id ?: 1L
                        if (title.isNotBlank() && paise > 0L) {
                            vm.saveRecurringRule(
                                RecurringRuleEntity(
                                    title = title.trim(),
                                    amountPaise = paise,
                                    categoryId = categories.firstOrNull()?.id,
                                    accountId = accId,
                                    frequency = freq,
                                    nextDueMillis = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000,
                                    autoAdd = autoAdd
                                )
                            )
                        }
                        showAddRule = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Rule", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showAddSub) {
        var name by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var cycle by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
        var remindDays by remember { mutableIntStateOf(2) }
        ModalBottomSheet(
            onDismissRequest = { showAddSub = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().imePadding().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("🔁 Add Subscription", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service (e.g. Spotify, Netflix)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = amountText, onValueChange = { amountText = it }, label = { Text("Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(RecurrenceFrequency.MONTHLY, RecurrenceFrequency.YEARLY).forEach { f ->
                        FilterChip(selected = cycle == f, onClick = { cycle = f }, label = { Text(f.name) })
                    }
                }
                Text("ADVANCE REMINDER", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 3, 7).forEach { d ->
                        FilterChip(selected = remindDays == d, onClick = { remindDays = d }, label = { Text("${d}d before") })
                    }
                }
                Button(
                    onClick = {
                        val paise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        val accId = accounts.firstOrNull()?.id ?: 1L
                        if (name.isNotBlank() && paise > 0L) {
                            vm.saveSubscription(
                                SubscriptionEntity(
                                    name = name.trim(),
                                    amountPaise = paise,
                                    categoryId = categories.firstOrNull { it.name == "Subscriptions" }?.id,
                                    accountId = accId,
                                    billingCycle = cycle,
                                    nextRenewalMillis = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000,
                                    reminderDaysBefore = remindDays
                                )
                            )
                        }
                        showAddSub = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Subscription", fontWeight = FontWeight.Bold) }
            }
        }
    }

    pendingDeleteRule?.let { r ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Recurring Rule?",
            message = "Remove \"${r.title}\" (${FormatUtils.formatCurrency(r.amountPaise)})?",
            onDismiss = { pendingDeleteRule = null },
            onConfirm = { vm.deleteRecurringRule(r) }
        )
    }

    pendingDeleteSub?.let { s ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Subscription?",
            message = "Remove \"${s.name}\" (${FormatUtils.formatCurrency(s.amountPaise)})?",
            onDismiss = { pendingDeleteSub = null },
            onConfirm = { vm.deleteSubscription(s) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val goals by vm.savingsGoals.collectAsState()
    var showAdd by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text("🎯 Savings Goals", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, contentDescription = "Add Goal") }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(goals, key = { it.id }) { goal ->
                val pct = if (goal.targetPaise > 0) (goal.savedPaise.toFloat() / goal.targetPaise.toFloat()).coerceIn(0f, 1f) else 0f
                val animPct by animateFloatAsState(targetValue = pct, label = "goal_${goal.id}")
                XpendCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("🎯 ${goal.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { vm.saveGoal(goal.copy(savedPaise = goal.savedPaise + 1000_00L)) }) {
                                Text("+₹1,000", color = XpendColors.Positive, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = { vm.deleteGoal(goal) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { animPct },
                        color = XpendColors.Positive,
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("${FormatUtils.formatCurrency(goal.savedPaise)} of ${FormatUtils.formatCurrency(goal.targetPaise)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showAdd = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("🎯 New Savings Goal", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name (e.g. Emergency Fund)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetText, onValueChange = { targetText = it }, label = { Text("Target Amount (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        val paise = ((targetText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (name.isNotBlank() && paise > 0L) {
                            vm.saveGoal(SavingsGoalEntity(name = name.trim(), targetPaise = paise))
                        }
                        showAdd = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Goal", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MerchantRulesAndCategoriesScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val rules by vm.merchantRules.collectAsState()
    val categories by vm.categories.collectAsState()
    val catMap = remember(categories) { categories.associateBy { it.id } }

    var showAddRule by remember { mutableStateOf(false) }
    var showAddCategory by remember { mutableStateOf(false) }
    var deletingCategory by remember { mutableStateOf<CategoryEntity?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("🏷️ Rules & Categories", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("MERCHANT RULES", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = XpendColors.AccentViolet)
                    TextButton(onClick = { showAddRule = true }) { Text("+ Add Rule") }
                }
            }
            items(rules, key = { "mr_${it.id}" }) { rule ->
                XpendCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("\"${rule.matchPattern}\" → ${rule.cleanMerchantName}", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Category: ${catMap[rule.categoryId]?.name ?: "Other"} · Matched ${rule.matchCount}x", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { vm.deleteMerchantRule(rule) }) { Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp)) }
                    }
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("CATEGORIES (MOST USED FIRST)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = XpendColors.AccentCyan)
                    TextButton(onClick = { showAddCategory = true }) { Text("+ Add Category") }
                }
            }
            items(categories, key = { "cat_${it.id}" }) { cat ->
                val catColor = Color(cat.colorHex)
                XpendCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(catColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) { Text(categoryEmoji(cat.iconKey, cat.name), fontSize = 18.sp) }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${cat.kind.name} · Used ${cat.usageCount}x", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!cat.isDefault) {
                            IconButton(onClick = { deletingCategory = cat }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        } else {
                            XpendPill(text = "DEFAULT")
                        }
                    }
                }
            }
        }
    }

    if (showAddRule) {
        var pattern by remember { mutableStateOf("") }
        var cleanName by remember { mutableStateOf("") }
        var selectedCatId by remember { mutableStateOf(categories.firstOrNull()?.id ?: 1L) }
        ModalBottomSheet(
            onDismissRequest = { showAddRule = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("🏷️ New Merchant Rule", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = pattern, onValueChange = { pattern = it }, label = { Text("Contains text (e.g. SWIGGY)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = cleanName, onValueChange = { cleanName = it }, label = { Text("Tidy Merchant Name (e.g. Swiggy)") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { cat ->
                        FilterChip(selected = selectedCatId == cat.id, onClick = { selectedCatId = cat.id }, label = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") })
                    }
                }
                Button(
                    onClick = {
                        if (pattern.isNotBlank()) {
                            vm.saveMerchantRule(
                                MerchantRuleEntity(
                                    matchPattern = pattern.trim(),
                                    cleanMerchantName = cleanName.trim().ifBlank { pattern.trim() },
                                    categoryId = selectedCatId
                                )
                            )
                        }
                        showAddRule = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Rule", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showAddCategory) {
        var name by remember { mutableStateOf("") }
        var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
        var customEmoji by remember { mutableStateOf("📦") }
        var manuallyPickedEmoji by remember { mutableStateOf(false) }
        var selectedColorHex by remember { mutableStateOf(CATEGORY_COLOR_POOL.first()) }

        ModalBottomSheet(
            onDismissRequest = { showAddCategory = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("📦 Add Category", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customEmoji,
                        onValueChange = {
                            customEmoji = it.take(4)
                            manuallyPickedEmoji = it.isNotBlank()
                        },
                        label = { Text("Icon") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.width(78.dp)
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            if (!manuallyPickedEmoji) {
                                customEmoji = autoDetectCategoryEmoji(it)
                            }
                        },
                        label = { Text("Category Name (auto-detects icon)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("PICK EMOJI (OR TYPE ANY FROM KEYBOARD)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CATEGORY_EMOJI_POOL.forEach { emoji ->
                        val selected = customEmoji == emoji
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) Color(selectedColorHex).copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) Color(selectedColorHex) else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    customEmoji = emoji
                                    manuallyPickedEmoji = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }

                Text("COLOR ACCENT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CATEGORY_COLOR_POOL.forEach { hex ->
                        val selected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CategoryKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.name) })
                    }
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            vm.saveCategory(
                                CategoryEntity(
                                    name = name.trim(),
                                    iconKey = customEmoji.ifBlank { autoDetectCategoryEmoji(name) },
                                    colorHex = selectedColorHex,
                                    kind = kind
                                )
                            )
                        }
                        showAddCategory = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Category", fontWeight = FontWeight.Bold) }
            }
        }
    }

    deletingCategory?.let { cat ->
        val fallback = categories.firstOrNull { it.id != cat.id && it.name == "Other" }
            ?: categories.firstOrNull { it.id != cat.id }
        ModalBottomSheet(
            onDismissRequest = { deletingCategory = null },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Delete ${cat.name}?", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(
                    "Existing transactions in ${cat.name} will move to \"${fallback?.name ?: "Uncategorized"}\".",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = { deletingCategory = null }, modifier = Modifier.weight(1f)) { Text("Cancel") }
                    Button(
                        onClick = {
                            vm.deleteCategory(cat, fallback?.id)
                            deletingCategory = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = XpendColors.Danger, contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) { Text("Delete") }
                }
            }
        }
    }
}
