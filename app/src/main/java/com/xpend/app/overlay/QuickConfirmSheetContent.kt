package com.xpend.app.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.AccountEntity
import com.xpend.app.data.db.CategoryEntity
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionSource
import com.xpend.app.data.db.TransactionType
import com.xpend.app.data.db.XpendDatabase
import com.xpend.app.data.repo.XpendRepository
import com.xpend.app.detection.TransactionParser
import com.xpend.app.ui.components.categoryEmoji
import com.xpend.app.util.FormatUtils
import kotlinx.coroutines.launch

@Composable
fun QuickConfirmSheetContent(
    txId: Long,
    repository: XpendRepository,
    database: XpendDatabase,
    onDismiss: () -> Unit,
    onConfirmed: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tx by remember { mutableStateOf<TransactionEntity?>(null) }
    val categories by repository.categories.collectAsState(initial = emptyList())
    val accounts by repository.accounts.collectAsState(initial = emptyList())

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember { mutableStateOf<Long?>(null) }
    var selectedToAccountId by remember { mutableStateOf<Long?>(null) }
    var description by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var showNoteField by remember { mutableStateOf(false) }
    var showAccountPicker by remember { mutableStateOf(false) }

    LaunchedEffect(txId) {
        val loaded = database.transactionDao().getById(txId)
        tx = loaded
        if (loaded != null) {
            selectedType = loaded.type
            selectedCategoryId = loaded.categoryId
            selectedAccountId = loaded.accountId
            selectedToAccountId = loaded.toAccountId ?: accounts.firstOrNull { it.id != loaded.accountId }?.id
            description = loaded.description
            note = loaded.note
        }
    }

    val currentTx = tx ?: return
    val currentAccount: AccountEntity? = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val sourceLabel = when (currentTx.source) {
        TransactionSource.NOTIFICATION -> TransactionParser.appDisplayName(currentTx.sourcePackage).uppercase()
        TransactionSource.SMS -> "BANK SMS"
        else -> "XPEND"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { /* consume clicks inside sheet */ },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        color = Color(0xFF141418),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Header badges + close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillBadge(text = "AUTO-DETECTED", bg = Color(0xFF232329), fg = Color(0xFFD4D4DC))
                Spacer(modifier = Modifier.width(8.dp))
                PillBadge(
                    text = if (currentTx.type == TransactionType.INCOME) "LIKELY RECEIVED" else "LIKELY A PAYMENT",
                    bg = Color(0xFF1E293B),
                    fg = Color(0xFF93C5FD)
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF232329))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Merchant + Amount row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentTx.merchantName,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$sourceLabel · ${FormatUtils.formatTime(currentTx.timestamp)}",
                        color = Color(0xFF8E8E98),
                        fontSize = 12.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    val prefix = if (currentTx.type == TransactionType.INCOME) "+" else "-"
                    Text(
                        text = "$prefix${FormatUtils.formatCurrency(currentTx.amountPaise)}",
                        color = if (currentTx.type == TransactionType.INCOME) Color(0xFF22C55E) else Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "INR ACCOUNT",
                        color = Color(0xFF8E8E98),
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Type selector (Expense / Income / Self Transfer)
            Text(
                text = "WHAT KIND OF PAYMENT WAS THIS?",
                color = Color(0xFF8E8E98),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionType.entries.forEach { t ->
                    val label = when (t) {
                        TransactionType.EXPENSE -> "💸 Expense"
                        TransactionType.INCOME -> "💰 Income"
                        TransactionType.TRANSFER -> "🔄 Self Transfer"
                    }
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedType == TransactionType.TRANSFER) {
                Text(
                    text = "TO ACCOUNT (SELF TRANSFER)",
                    color = Color(0xFF8E8E98),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.filter { it.id != selectedAccountId }.forEach { acc ->
                        FilterChip(
                            selected = selectedToAccountId == acc.id,
                            onClick = { selectedToAccountId = acc.id },
                            label = { Text("🏦 ${acc.name}") }
                        )
                    }
                }
            } else {
                // Suggested Category Chips
                Text(
                    text = "SUGGESTED CATEGORY",
                    color = Color(0xFF8E8E98),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat: CategoryEntity ->
                        val selected = cat.id == selectedCategoryId
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (selected) Color.White else Color(0xFF202026))
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color.White else Color(0xFF2E2E36),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clickable { selectedCategoryId = cat.id }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}",
                                color = if (selected) Color(0xFF0D0D0F) else Color(0xFFE4E4EA),
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                            if (selected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF0D0D0F),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Description field
            Text(
                text = "DESCRIPTION",
                color = Color(0xFF8E8E98),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                placeholder = { Text("What was this for?", color = Color(0xFF6B6B76)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color(0xFF2B2B33),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color(0xFF1B1B20),
                    unfocusedContainerColor = Color(0xFF1B1B20)
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Account card
            Text(
                text = "ACCOUNT",
                color = Color(0xFF8E8E98),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (currentAccount != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1B1B20))
                        .border(1.dp, Color(0xFF2B2B33), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF26262E)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (currentAccount.last4Digits.isNotBlank())
                                    "${currentAccount.name} (..${currentAccount.last4Digits})"
                                else currentAccount.name,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            PillBadge(text = currentAccount.type.name, bg = Color(0xFF2B2B33), fg = Color(0xFFB4B4BC))
                        }
                        Text(
                            text = "Available: ${FormatUtils.formatCurrency(currentAccount.balancePaise)}",
                            color = Color(0xFF8E8E98),
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "Change",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showAccountPicker = !showAccountPicker }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (showAccountPicker) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = acc.id == selectedAccountId,
                            onClick = {
                                selectedAccountId = acc.id
                                showAccountPicker = false
                            },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (showNoteField) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Add a private note...", color = Color(0xFF6B6B76)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0xFF2B2B33),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (showNoteField) "Hide note" else "+ Add note...",
                    color = Color(0xFFB4B4BC),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clickable { showNoteField = !showNoteField }
                        .padding(vertical = 8.dp)
                )

                Button(
                    onClick = {
                        scope.launch {
                            val updated = currentTx.copy(
                                type = selectedType,
                                categoryId = if (selectedType == TransactionType.TRANSFER) null else selectedCategoryId,
                                accountId = selectedAccountId ?: currentTx.accountId,
                                toAccountId = if (selectedType == TransactionType.TRANSFER) selectedToAccountId else null,
                                description = description.trim(),
                                note = note.trim(),
                                needsReview = false
                            )
                            repository.updateTransaction(currentTx, updated)
                            onConfirmed()
                        }
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color(0xFF0D0D0F)
                    )
                ) {
                    Text("Confirm", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PillBadge(text: String, bg: Color, fg: Color) {
    Text(
        text = text,
        color = fg,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}
