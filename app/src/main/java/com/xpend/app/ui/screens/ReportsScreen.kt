package com.xpend.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.TransactionType
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.*
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import java.util.Calendar
import kotlin.math.roundToInt

enum class ReportPeriod(val label: String) {
    THIS_MONTH("This month"),
    LAST_30_DAYS("Last 30 days"),
    LAST_MONTH("Last month"),
    ALL_TIME("All time"),
    CUSTOM("Custom")
}

fun resolveReportPeriodRange(
    period: ReportPeriod,
    now: Long,
    customStartMillis: Long,
    customEndMillis: Long
): Pair<Long, Long> = when (period) {
    ReportPeriod.THIS_MONTH -> FormatUtils.startOfMonthMillis(now) to now
    ReportPeriod.LAST_30_DAYS -> (now - 30L * 24 * 60 * 60 * 1000) to now
    ReportPeriod.LAST_MONTH -> {
        val endPrev = FormatUtils.startOfMonthMillis(now) - 1
        val cal = Calendar.getInstance().apply {
            timeInMillis = endPrev
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        cal.timeInMillis to endPrev
    }
    ReportPeriod.ALL_TIME -> 0L to now
    ReportPeriod.CUSTOM -> minOf(customStartMillis, customEndMillis) to maxOf(customStartMillis, customEndMillis)
}

fun formatReportPeriodLabel(
    period: ReportPeriod,
    customStartMillis: Long,
    customEndMillis: Long
): String = if (period == ReportPeriod.CUSTOM) {
    "${FormatUtils.formatDate(minOf(customStartMillis, customEndMillis))} to ${FormatUtils.formatDate(maxOf(customStartMillis, customEndMillis))}"
} else {
    period.label
}

@Composable
fun ReportsScreen(vm: XpendViewModel) {
    val transactions by vm.transactions.collectAsState()
    val categories by vm.categories.collectAsState()
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    val now = remember { System.currentTimeMillis() }
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.THIS_MONTH) }
    var customStartMillis by remember { mutableStateOf(FormatUtils.startOfMonthMillis(now)) }
    var customEndMillis by remember { mutableStateOf(localDayBoundaryMillis(now, endOfDay = true)) }

    val (startMillis, endMillis) = remember(selectedPeriod, now, customStartMillis, customEndMillis) {
        resolveReportPeriodRange(selectedPeriod, now, customStartMillis, customEndMillis)
    }

    val periodTx = remember(transactions, startMillis, endMillis) {
        transactions.filter { it.timestamp in startMillis..endMillis }
    }
    val expenses = remember(periodTx) { periodTx.filter { it.type == TransactionType.EXPENSE } }
    val incomes = remember(periodTx) { periodTx.filter { it.type == TransactionType.INCOME } }

    val totalSpent = remember(expenses) { expenses.sumOf { it.amountPaise } }
    val totalIncome = remember(incomes) { incomes.sumOf { it.amountPaise } }

    // Category breakdown
    val categoryGroups = remember(expenses, categoryMap) {
        expenses.groupBy { it.categoryId }
            .map { (catId, list) ->
                val cat = catId?.let { categoryMap[it] }
                val sum = list.sumOf { it.amountPaise }
                val topMerchant = list.groupBy { it.merchantName }
                    .maxByOrNull { (_, txs) -> txs.sumOf { it.amountPaise } }?.key.orEmpty()
                Triple(cat, sum, list.size to topMerchant)
            }
            .sortedByDescending { it.second }
    }

    val slices = remember(categoryGroups) {
        categoryGroups.map { (cat, sum, _) ->
            DonutSlice(
                label = cat?.name ?: "Other",
                valuePaise = sum,
                color = Color(cat?.colorHex ?: 0xFF9CA3AF)
            )
        }
    }

    // Daily spending curve (up to 30 buckets)
    val (dailyTotals, busiestDayLabel, busiestAmount, hasWeekendSpike) = remember(expenses, startMillis, endMillis) {
        val dayMs = 24L * 60 * 60 * 1000
        val effectiveStart = if (startMillis == 0L) (expenses.minOfOrNull { it.timestamp } ?: (endMillis - 29 * dayMs)) else startMillis
        val numDays = (((endMillis - effectiveStart) / dayMs).toInt() + 1).coerceIn(2, 31)
        val buckets = LongArray(numDays)
        val dayLabels = Array(numDays) { idx ->
            FormatUtils.formatShortDate(effectiveStart + idx * dayMs)
        }
        var weekendSum = 0L
        var weekdaySum = 0L
        val cal = Calendar.getInstance()
        for (tx in expenses) {
            val idx = ((tx.timestamp - effectiveStart) / dayMs).toInt().coerceIn(0, numDays - 1)
            buckets[idx] += tx.amountPaise
            cal.timeInMillis = tx.timestamp
            val dow = cal.get(Calendar.DAY_OF_WEEK)
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) weekendSum += tx.amountPaise
            else weekdaySum += tx.amountPaise
        }
        val peakIdx = buckets.indices.maxByOrNull { buckets[it] } ?: 0
        val spike = weekendSum > 0 && (weekendSum / 2.0) > (weekdaySum / 5.0) * 1.2
        Quad(buckets.toList(), dayLabels[peakIdx], buckets[peakIdx], spike)
    }

    // Top merchants
    val topMerchants = remember(expenses) {
        expenses.groupBy { it.merchantName }
            .map { (name, list) -> name to list.sumOf { it.amountPaise } }
            .sortedByDescending { it.second }
            .take(5)
    }
    val maxMerchantPaise = (topMerchants.firstOrNull()?.second ?: 1L).coerceAtLeast(1L)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("XPEND · ANALYTICS", fontSize = 11.sp, letterSpacing = 1.2.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            Text("Reports", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReportPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = selectedPeriod == period,
                        onClick = { selectedPeriod = period },
                        label = { Text(period.label) }
                    )
                }
            }
            if (selectedPeriod == ReportPeriod.CUSTOM) {
                Spacer(modifier = Modifier.height(10.dp))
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

        // Cashflow quick card
        item {
            XpendCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("SPENT", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FormatUtils.formatCurrency(totalSpent), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("RECEIVED", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FormatUtils.formatCurrency(totalIncome), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = XpendColors.Positive)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("NET", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val net = totalIncome - totalSpent
                        Text(
                            FormatUtils.formatCurrency(net, showSign = true),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (net >= 0) XpendColors.Positive else XpendColors.Danger
                        )
                    }
                }
            }
        }

        // Donut Chart Card
        item {
            XpendCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("SPENDING BY CATEGORY", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (categoryGroups.isNotEmpty() && totalSpent > 0L) {
                        val biggest = categoryGroups.first()
                        val pct = ((biggest.second * 100.0) / totalSpent).roundToInt()
                        XpendPill(text = "BIGGEST · ${biggest.first?.name ?: "Other"} $pct%")
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    SpendingDonutChart(slices = slices, totalPaise = totalSpent)
                }
                Spacer(modifier = Modifier.height(16.dp))
                categoryGroups.forEach { (cat, sum, meta) ->
                    val pct = if (totalSpent > 0L) ((sum * 100.0) / totalSpent).roundToInt() else 0
                    val catColor = Color(cat?.colorHex ?: 0xFF9CA3AF)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(catColor))
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(catColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(categoryEmoji(cat?.iconKey ?: "", cat?.name.orEmpty()), fontSize = 18.sp)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cat?.name ?: "Other", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("${meta.first} transactions · ${meta.second}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("$pct%", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = catColor)
                            Text(FormatUtils.formatCurrency(sum), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Daily Spending Line Chart
        item {
            XpendCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("DAILY SPENDING", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Busiest day: ${FormatUtils.formatCurrency(busiestAmount)} ($busiestDayLabel)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (hasWeekendSpike) {
                        XpendPill(text = "Weekend spikes")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                DailySpendingLineChart(dailyTotalsPaise = dailyTotals)
            }
        }

        // Top Merchants
        item {
            XpendCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TOP MERCHANTS", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Ranked by spend", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (topMerchants.isEmpty()) {
                    Text("No merchant data for this period.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    topMerchants.forEach { (name, sum) ->
                        val ratio = (sum.toFloat() / maxMerchantPaise.toFloat()).coerceIn(0.05f, 1f)
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text(FormatUtils.formatCurrency(sum), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(ratio)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(MaterialTheme.colorScheme.onBackground)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
