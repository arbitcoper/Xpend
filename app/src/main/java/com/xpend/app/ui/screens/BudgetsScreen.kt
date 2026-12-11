package com.xpend.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import com.xpend.app.data.db.BudgetEntity
import com.xpend.app.data.db.BudgetPeriod
import com.xpend.app.data.db.CategoryEntity
import com.xpend.app.data.db.TransactionType
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.components.categoryEmoji
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import java.util.Calendar
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object BudgetPaceCalculator {
    data class PaceStats(
        val spentPaise: Long,
        val limitPaise: Long,
        val remainingPaise: Long,
        val percentUsed: Int,
        val daysLeft: Int,
        val dailyAllowancePaise: Long,
        val projectedEndPaise: Long,
        val statusLabel: String
    )

    fun compute(
        spentPaise: Long,
        limitPaise: Long,
        daysElapsed: Int,
        totalDaysInPeriod: Int,
        alertThresholdPercent: Int
    ): PaceStats {
        val safeElapsed = daysElapsed.coerceAtLeast(1)
        val safeTotal = totalDaysInPeriod.coerceAtLeast(safeElapsed)
        val daysLeft = (safeTotal - safeElapsed).coerceAtLeast(1)
        val remaining = (limitPaise - spentPaise).coerceAtLeast(0L)
        val pct = if (limitPaise > 0L) ((spentPaise * 100.0) / limitPaise).roundToInt() else 0
        val dailyAllowance = remaining / daysLeft
        val projected = ((spentPaise.toDouble() / safeElapsed) * safeTotal).roundToLong()

        val status = when {
            spentPaise > limitPaise -> "Over limit"
            pct >= alertThresholdPercent || projected > limitPaise -> "Watch it"
            else -> "On track"
        }

        return PaceStats(
            spentPaise = spentPaise,
            limitPaise = limitPaise,
            remainingPaise = remaining,
            percentUsed = pct,
            daysLeft = daysLeft,
            dailyAllowancePaise = dailyAllowance,
            projectedEndPaise = projected,
            statusLabel = status
        )
    }

    fun periodWindow(period: BudgetPeriod, customDays: Int, nowMillis: Long = System.currentTimeMillis()): Triple<Long, Int, Int> {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        return when (period) {
            BudgetPeriod.WEEKLY -> {
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                val daysFromMonday = ((dow - Calendar.MONDAY) + 7) % 7
                cal.add(Calendar.DAY_OF_YEAR, -daysFromMonday)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                Triple(cal.timeInMillis, daysFromMonday + 1, 7)
            }
            BudgetPeriod.MONTHLY -> {
                Triple(
                    FormatUtils.startOfMonthMillis(nowMillis),
                    cal.get(Calendar.DAY_OF_MONTH),
                    cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                )
            }
            BudgetPeriod.CUSTOM -> {
                val safeDays = customDays.coerceAtLeast(1)
                val start = FormatUtils.startOfDayMillis(nowMillis - (safeDays - 1) * 24L * 60 * 60 * 1000)
                Triple(start, safeDays, safeDays)
            }
        }
    }
}

@Composable
fun BudgetsScreen(vm: XpendViewModel) {
    val budgets by vm.budgets.collectAsState()
    val transactions by vm.transactions.collectAsState()
    val categories by vm.categories.collectAsState()
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    var showAddBudget by remember { mutableStateOf(false) }
    var pendingDeleteBudget by remember { mutableStateOf<BudgetEntity?>(null) }

    val now = remember { System.currentTimeMillis() }
    val monthStart = remember { FormatUtils.startOfMonthMillis(now) }
    val cal = remember { Calendar.getInstance() }
    val daysElapsed = cal.get(Calendar.DAY_OF_MONTH)
    val totalDaysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    val monthExpenses = remember(transactions) {
        transactions.filter { it.type == TransactionType.EXPENSE && it.timestamp >= monthStart }
    }

    val overallBudget = budgets.firstOrNull { it.categoryId == null }
    val categoryBudgets = budgets.filter { it.categoryId != null }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("XPEND · LIMITS", fontSize = 11.sp, letterSpacing = 1.2.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
                    Text("Budgets", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                FilledIconButton(
                    onClick = { showAddBudget = true },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = XpendColors.AccentViolet, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add budget")
                }
            }
        }

        if (overallBudget != null) {
            item {
                val (pStart, pElapsed, pTotal) = BudgetPaceCalculator.periodWindow(overallBudget.period, overallBudget.customDays, now)
                val periodExpenses = transactions.filter { it.type == TransactionType.EXPENSE && it.timestamp >= pStart }
                val totalSpent = periodExpenses.sumOf { it.amountPaise }
                val stats = BudgetPaceCalculator.compute(
                    spentPaise = totalSpent,
                    limitPaise = overallBudget.limitPaise,
                    daysElapsed = pElapsed,
                    totalDaysInPeriod = pTotal,
                    alertThresholdPercent = overallBudget.alertThresholdPercent
                )
                val animProgress by animateFloatAsState(
                    targetValue = (stats.percentUsed / 100f).coerceIn(0f, 1f),
                    label = "overall_budget_progress"
                )
                XpendCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🎯 ${overallBudget.name}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        XpendPill(
                            text = stats.statusLabel,
                            containerColor = when (stats.statusLabel) {
                                "Over limit" -> XpendColors.Danger.copy(alpha = 0.2f)
                                "Watch it" -> XpendColors.Warning.copy(alpha = 0.2f)
                                else -> XpendColors.Positive.copy(alpha = 0.2f)
                            },
                            contentColor = when (stats.statusLabel) {
                                "Over limit" -> XpendColors.Danger
                                "Watch it" -> XpendColors.Warning
                                else -> XpendColors.Positive
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { animProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp)),
                        color = XpendColors.AccentViolet
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(FormatUtils.formatCurrency(stats.spentPaise), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Text("${FormatUtils.formatCurrency(stats.limitPaise)} max", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Spent", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatCompactCurrency(stats.spentPaise), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("${stats.percentUsed}% of limit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Left", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatCompactCurrency(stats.remainingPaise), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("${monthExpenses.size} trans.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Days left", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${stats.daysLeft}", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("${FormatUtils.formatCompactCurrency(stats.dailyAllowancePaise)}/day", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Category Budgets", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${categoryBudgets.size} TOTAL", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (budgets.isEmpty()) {
            item {
                XpendCard {
                    Text("🎯 No budgets configured yet", fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Tap + to set a monthly overall limit or category limits with pace alerts.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        items(categoryBudgets, key = { it.id }) { budget ->
            val cat = budget.categoryId?.let { categoryMap[it] }
            val (pStart, pElapsed, pTotal) = BudgetPaceCalculator.periodWindow(budget.period, budget.customDays, now)
            val catSpent = transactions.filter {
                it.type == TransactionType.EXPENSE && it.timestamp >= pStart && it.categoryId == budget.categoryId
            }.sumOf { it.amountPaise }
            val stats = BudgetPaceCalculator.compute(
                spentPaise = catSpent,
                limitPaise = budget.limitPaise,
                daysElapsed = pElapsed,
                totalDaysInPeriod = pTotal,
                alertThresholdPercent = budget.alertThresholdPercent
            )
            val animProgress by animateFloatAsState(
                targetValue = (stats.percentUsed / 100f).coerceIn(0f, 1f),
                label = "cat_budget_${budget.id}"
            )
            val catColor = Color(cat?.colorHex ?: 0xFF8B5CF6)
            XpendCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(categoryEmoji(cat?.iconKey ?: "", cat?.name ?: budget.name), fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(cat?.name ?: budget.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(
                            "${FormatUtils.formatCurrency(stats.remainingPaise)} remaining",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("${stats.percentUsed}% used", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = catColor)
                    IconButton(onClick = { pendingDeleteBudget = budget }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { animProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = catColor
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${FormatUtils.formatCurrency(stats.spentPaise)} / ${FormatUtils.formatCurrency(stats.limitPaise)}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stats.projectedEndPaise > stats.limitPaise) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "⚠️ At this pace you'll reach ${FormatUtils.formatCurrency(stats.projectedEndPaise)} by the end of the period.",
                        fontSize = 12.sp,
                        color = XpendColors.Warning
                    )
                }
            }
        }
    }

    if (showAddBudget) {
        AddBudgetSheet(
            categories = categories,
            onDismiss = { showAddBudget = false },
            onSave = { budget ->
                vm.saveBudget(budget)
                showAddBudget = false
            }
        )
    }

    pendingDeleteBudget?.let { b ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Budget?",
            message = "Remove the \"${b.name}\" budget limit?",
            onDismiss = { pendingDeleteBudget = null },
            onConfirm = { vm.deleteBudget(b) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddBudgetSheet(
    categories: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (BudgetEntity) -> Unit
) {
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var limitText by remember { mutableStateOf("") }
    var period by remember { mutableStateOf(BudgetPeriod.MONTHLY) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("🎯 New Budget", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("SCOPE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedCategoryId == null,
                    onClick = { selectedCategoryId = null },
                    label = { Text("🌟 Overall Spending") }
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategoryId == cat.id,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") }
                    )
                }
            }
            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it },
                label = { Text("Limit Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BudgetPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Button(
                onClick = {
                    val paise = ((limitText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    if (paise > 0L) {
                        val name = selectedCategoryId?.let { id ->
                            categories.firstOrNull { it.id == id }?.name
                        } ?: "Monthly spending"
                        onSave(
                            BudgetEntity(
                                name = name,
                                categoryId = selectedCategoryId,
                                limitPaise = paise,
                                period = period
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp)
            ) { Text("Save Budget", fontWeight = FontWeight.Bold) }
        }
    }
}
