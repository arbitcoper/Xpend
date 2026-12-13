package com.xpend.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.Calendar
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.util.FormatUtils

val CATEGORY_EMOJI_POOL = listOf(
    "☕", "🍕", "🍔", "🍽️", "🛒", "🛍️", "⛽", "🚕",
    "✈️", "🚆", "⚡", "📱", "🏠", "💊", "🏋️", "🎬",
    "🎮", "🎵", "📚", "🎓", "🐶", "🎁", "💄", "💇",
    "👶", "💰", "💸", "🏦", "💳", "📈", "🤝", "🔄",
    "🛠️", "🧾", "🌿", "🍷", "🏖️", "💻", "📷", "📦"
)

val CATEGORY_COLOR_POOL = listOf(
    0xFF22D3EE, 0xFFA855F7, 0xFF10B981, 0xFFF97316,
    0xFF3B82F6, 0xFFEAB308, 0xFFEC4899, 0xFFEF4444,
    0xFF6366F1, 0xFF14B8A6, 0xFF22C55E, 0xFFF43F5E
)

fun autoDetectCategoryEmoji(name: String): String {
    val n = name.lowercase()
    return when {
        n.containsAny("coffee", "cafe", "tea", "chai") -> "☕"
        n.containsAny("pizza", "burger", "snack", "fast food") -> "🍕"
        n.containsAny("food", "dining", "restaurant", "lunch", "dinner", "breakfast") -> "🍽️"
        n.containsAny("grocer", "supermarket", "veg", "milk", "fruit") -> "🛒"
        n.containsAny("shop", "clothes", "fashion", "mall", "amazon", "flipkart") -> "🛍️"
        n.containsAny("fuel", "petrol", "diesel", "gas") -> "⛽"
        n.containsAny("cab", "uber", "ola", "taxi", "transport", "commute", "auto") -> "🚕"
        n.containsAny("flight", "travel", "trip", "vacation", "hotel") -> "✈️"
        n.containsAny("train", "metro", "bus", "rail") -> "🚆"
        n.containsAny("bill", "electric", "water", "utility", "power") -> "⚡"
        n.containsAny("phone", "mobile", "recharge", "wifi", "internet", "broadband") -> "📱"
        n.containsAny("rent", "house", "home", "flat", "maintenance") -> "🏠"
        n.containsAny("health", "med", "doctor", "pharmacy", "hospital") -> "💊"
        n.containsAny("gym", "fitness", "sport", "workout") -> "🏋️"
        n.containsAny("movie", "cinema", "entertain", "show") -> "🎬"
        n.containsAny("game", "gaming", "steam", "ps5") -> "🎮"
        n.containsAny("music", "spotify", "concert") -> "🎵"
        n.containsAny("book", "read", "study", "course") -> "📚"
        n.containsAny("edu", "school", "college", "tuition", "fee") -> "🎓"
        n.containsAny("pet", "dog", "cat", "vet") -> "🐶"
        n.containsAny("gift", "birthday", "present") -> "🎁"
        n.containsAny("beauty", "makeup", "skin") -> "💄"
        n.containsAny("salon", "hair", "barber", "groom") -> "💇"
        n.containsAny("baby", "kid", "child") -> "👶"
        n.containsAny("salary", "income", "bonus", "pay") -> "💰"
        n.containsAny("refund", "cashback", "reward") -> "💸"
        n.containsAny("invest", "stock", "mutual", "sip", "fd") -> "📈"
        n.containsAny("split", "friend", "loan", "debt") -> "🤝"
        n.containsAny("sub", "renew", "netflix", "prime") -> "🔄"
        n.containsAny("repair", "service", "tool", "fix") -> "🛠️"
        n.containsAny("tax", "gst", "insurance") -> "🧾"
        n.containsAny("tech", "laptop", "pc", "software") -> "💻"
        else -> "📦"
    }
}

private fun String.containsAny(vararg terms: String): Boolean = terms.any { this.contains(it) }

fun categoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "restaurant" -> Icons.Default.Restaurant
    "shopping_cart" -> Icons.Default.ShoppingCart
    "shopping_bag" -> Icons.Default.ShoppingBag
    "local_gas_station" -> Icons.Default.LocalGasStation
    "directions_car" -> Icons.Default.DirectionsCar
    "receipt_long" -> Icons.AutoMirrored.Filled.ReceiptLong
    "movie" -> Icons.Default.Movie
    "medical_services" -> Icons.Default.MedicalServices
    "autorenew" -> Icons.Default.Autorenew
    "home" -> Icons.Default.Home
    "payments" -> Icons.Default.Payments
    "replay" -> Icons.Default.Replay
    "group" -> Icons.Default.Group
    "savings" -> Icons.Default.Savings
    else -> Icons.Default.Category
}

fun categoryEmoji(iconKey: String, name: String = ""): String = when (iconKey) {
    "restaurant" -> "🍽️"
    "shopping_cart" -> "🛒"
    "shopping_bag" -> "🛍️"
    "local_gas_station" -> "⛽"
    "directions_car" -> "🚕"
    "receipt_long" -> "⚡"
    "movie" -> "🎬"
    "medical_services" -> "💊"
    "autorenew" -> "🔄"
    "home" -> "🏠"
    "payments" -> "💰"
    "replay" -> "💸"
    "group" -> "🤝"
    "savings" -> "🎯"
    "category", "" -> autoDetectCategoryEmoji(name)
    else -> iconKey // Custom emoji stored directly in iconKey
}

@Composable
fun XpendCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(containerColor)
                .border(1.dp, MaterialTheme.colorScheme.outline, shape)
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun XpendPill(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Text(
        text = text,
        color = contentColor,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

data class DonutSlice(
    val label: String,
    val valuePaise: Long,
    val color: Color
)

@Composable
fun SpendingDonutChart(
    slices: List<DonutSlice>,
    totalPaise: Long,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(210.dp),
        contentAlignment = Alignment.Center
    ) {
        val emptyColor = MaterialTheme.colorScheme.outline
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeWidth = 26.dp.toPx()
            val diameter = size.minDimension - strokeWidth
            val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
            val arcSize = Size(diameter, diameter)

            if (totalPaise <= 0L || slices.isEmpty()) {
                drawArc(
                    color = emptyColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
            } else {
                var startAngle = -90f
                val gap = if (slices.size > 1) 2.5f else 0f
                for (slice in slices) {
                    val sweep = (slice.valuePaise.toFloat() / totalPaise.toFloat()) * 360f
                    if (sweep > gap) {
                        drawArc(
                            color = slice.color,
                            startAngle = startAngle,
                            sweepAngle = sweep - gap,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                    }
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = FormatUtils.formatCurrency(totalPaise),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "total spent",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun DailySpendingLineChart(
    dailyTotalsPaise: List<Long>,
    modifier: Modifier = Modifier
) {
    val lineColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outline
    val maxVal = (dailyTotalsPaise.maxOrNull() ?: 1L).coerceAtLeast(1L)
    val peakIndex = dailyTotalsPaise.indices.maxByOrNull { dailyTotalsPaise[it] } ?: 0

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        if (dailyTotalsPaise.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val padTop = 16.dp.toPx()
        val padBottom = 12.dp.toPx()
        val usableH = h - padTop - padBottom

        drawLine(
            color = gridColor,
            start = Offset(0f, h - padBottom),
            end = Offset(w, h - padBottom),
            strokeWidth = 1.dp.toPx()
        )

        val stepX = w / (dailyTotalsPaise.size - 1).coerceAtLeast(1)
        val path = Path()
        var peakPoint = Offset.Zero

        dailyTotalsPaise.forEachIndexed { idx, value ->
            val x = idx * stepX
            val ratio = value.toFloat() / maxVal.toFloat()
            val y = padTop + usableH * (1f - ratio)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            if (idx == peakIndex) peakPoint = Offset(x, y)
        }

        drawPath(
            path = path,
            color = lineColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        if (dailyTotalsPaise[peakIndex] > 0L) {
            drawCircle(
                color = lineColor,
                radius = 5.5.dp.toPx(),
                center = peakPoint
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmDeleteSheet(
    title: String,
    message: String,
    confirmLabel: String = "Delete",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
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
            Text("🗑️ $title", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(message, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp)
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        onConfirm()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFEF4444),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(24.dp)
                ) { Text(confirmLabel, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerRow(
    timestampMillis: Long,
    onTimestampChange: (Long) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .clickable { showDatePicker = true }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("📅 ${FormatUtils.formatDate(timestampMillis)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Row(
            modifier = Modifier
                .weight(0.85f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .clickable { showTimePicker = true }
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🕒 ${FormatUtils.formatTime(timestampMillis)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = timestampMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = state.selectedDateMillis
                        if (pickedUtc != null) {
                            val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = pickedUtc
                            }
                            val localCal = Calendar.getInstance().apply {
                                timeInMillis = timestampMillis
                                set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
                                set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
                            }
                            onTimestampChange(localCal.timeInMillis)
                        }
                        showDatePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } }
        ) {
            DatePicker(state = state)
        }
    }

    if (showTimePicker) {
        val cur = remember(timestampMillis) { Calendar.getInstance().apply { timeInMillis = timestampMillis } }
        val timeState = rememberTimePickerState(
            initialHour = cur.get(Calendar.HOUR_OF_DAY),
            initialMinute = cur.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select Time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val updated = Calendar.getInstance().apply {
                            timeInMillis = timestampMillis
                            set(Calendar.HOUR_OF_DAY, timeState.hour)
                            set(Calendar.MINUTE, timeState.minute)
                            set(Calendar.SECOND, 0)
                        }
                        onTimestampChange(updated.timeInMillis)
                        showTimePicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AutoShrinkText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    initialFontSize: TextUnit = 13.sp,
    minFontSize: TextUnit = 9.sp,
    fontWeight: FontWeight? = null
) {
    var fontSize by remember(text, initialFontSize) { mutableStateOf(initialFontSize) }
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize > minFontSize) {
                fontSize = (fontSize.value - 0.8f).coerceAtLeast(minFontSize.value).sp
            }
        }
    )
}

fun localDayBoundaryMillis(millis: Long, endOfDay: Boolean): Long =
    Calendar.getInstance().apply {
        timeInMillis = millis
        if (endOfDay) {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        } else {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }.timeInMillis

private fun utcPickerMillisToLocalDay(pickedUtcMillis: Long, endOfDay: Boolean): Long {
    val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = pickedUtcMillis
    }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
        set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
        if (endOfDay) {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        } else {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomDateRangeRow(
    startMillis: Long,
    endMillis: Long,
    onRangeChange: (Long, Long) -> Unit
) {
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .clickable { pickingStart = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text("FROM", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text("📅 ${FormatUtils.formatDate(startMillis)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .clickable { pickingEnd = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text("TO", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(2.dp))
            Text("📅 ${FormatUtils.formatDate(endMillis)}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }

    if (pickingStart || pickingEnd) {
        val isStart = pickingStart
        val state = rememberDatePickerState(
            initialSelectedDateMillis = if (isStart) startMillis else endMillis
        )
        DatePickerDialog(
            onDismissRequest = {
                pickingStart = false
                pickingEnd = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val pickedUtc = state.selectedDateMillis
                        if (pickedUtc != null) {
                            if (isStart) {
                                val newStart = utcPickerMillisToLocalDay(pickedUtc, endOfDay = false)
                                val newEnd = if (newStart > endMillis) localDayBoundaryMillis(newStart, endOfDay = true) else endMillis
                                onRangeChange(newStart, newEnd)
                            } else {
                                val newEnd = utcPickerMillisToLocalDay(pickedUtc, endOfDay = true)
                                val newStart = if (newEnd < startMillis) localDayBoundaryMillis(newEnd, endOfDay = false) else startMillis
                                onRangeChange(newStart, newEnd)
                            }
                        }
                        pickingStart = false
                        pickingEnd = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pickingStart = false
                    pickingEnd = false
                }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
