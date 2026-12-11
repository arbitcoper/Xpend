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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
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
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlinx.coroutines.launch

@Composable
fun QuickConfirmSheetContent(
    txId: Long,
    queuedCount: Int = 0,
    repository: XpendRepository,
    database: XpendDatabase,
    onDismiss: () -> Unit,
    onConfirmed: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var tx by remember(txId) { mutableStateOf<TransactionEntity?>(null) }
    val categories by repository.categories.collectAsState(initial = emptyList())
    val accounts by repository.accounts.collectAsState(initial = emptyList())

    var selectedType by remember(txId) { mutableStateOf(TransactionType.EXPENSE) }
    var selectedCategoryId by remember(txId) { mutableStateOf<Long?>(null) }
    var selectedSecondaryCategoryId by remember(txId) { mutableStateOf<Long?>(null) }
    var selectedAccountId by remember(txId) { mutableStateOf<Long?>(null) }
    var selectedToAccountId by remember(txId) { mutableStateOf<Long?>(null) }
    var description by remember(txId) { mutableStateOf("") }
    var note by remember(txId) { mutableStateOf("") }
    var showNoteField by remember(txId) { mutableStateOf(false) }
    var showAccountPicker by remember(txId) { mutableStateOf(false) }
    var primaryDropdownOpen by remember(txId) { mutableStateOf(false) }
    var secondaryDropdownOpen by remember(txId) { mutableStateOf(false) }
    var confirmDelete by remember(txId) { mutableStateOf(false) }

    LaunchedEffect(txId) {
        val loaded = database.transactionDao().getById(txId)
        tx = loaded
        if (loaded != null) {
            selectedType = loaded.type
            selectedCategoryId = loaded.categoryId
            selectedSecondaryCategoryId = loaded.secondaryCategoryId
            selectedAccountId = loaded.accountId
            selectedToAccountId = loaded.toAccountId ?: accounts.firstOrNull { it.id != loaded.accountId }?.id
            description = loaded.description
            note = loaded.note
            showNoteField = loaded.note.isNotBlank()
        }
    }

    val currentTx = tx ?: return
    val currentAccount: AccountEntity? = accounts.firstOrNull { it.id == selectedAccountId } ?: accounts.firstOrNull()
    val primaryCat = categories.firstOrNull { it.id == selectedCategoryId }
    val secondaryCat = categories.firstOrNull { it.id == selectedSecondaryCategoryId }
    val sourceLabel = when (currentTx.source) {
        TransactionSource.NOTIFICATION -> TransactionParser.appDisplayName(currentTx.sourcePackage).uppercase()
        TransactionSource.SMS -> "BANK SMS"
        else -> "XPEND"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Header badges + close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PillBadge(text = "AUTO-DETECTED", bg = Color(0xFF232329), fg = Color(0xFFD4D4DC))
                Spacer(modifier = Modifier.width(6.dp))
                if (queuedCount > 0) {
                    PillBadge(text = "+$queuedCount QUEUED", bg = XpendColors.AccentViolet.copy(alpha = 0.25f), fg = Color(0xFFC4B5FD))
                    Spacer(modifier = Modifier.width(6.dp))
                }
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

            Spacer(modifier = Modifier.height(14.dp))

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
                    val prefix = when (selectedType) {
                        TransactionType.INCOME -> "+"
                        TransactionType.TRANSFER -> "⇄ "
                        TransactionType.EXPENSE -> "-"
                    }
                    Text(
                        text = "$prefix${FormatUtils.formatCurrency(currentTx.amountPaise)}",
                        color = if (selectedType == TransactionType.INCOME) Color(0xFF22C55E) else Color.White,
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
                Text(
                    text = "CATEGORIES",
                    color = Color(0xFF8E8E98),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    // Primary Category Dropdown
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1B1B20))
                                .border(1.dp, Color(0xFF2E2E36), RoundedCornerShape(12.dp))
                                .clickable { primaryDropdownOpen = true }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = primaryCat?.let { "${categoryEmoji(it.iconKey, it.name)} ${it.name}" } ?: "Primary category",
                                color = Color.White,
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = primaryDropdownOpen,
                            onDismissRequest = { primaryDropdownOpen = false }
                        ) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") },
                                    onClick = {
                                        selectedCategoryId = cat.id
                                        if (selectedSecondaryCategoryId == cat.id) selectedSecondaryCategoryId = null
                                        primaryDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    // Optional Secondary Category Dropdown
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1B1B20))
                                .border(1.dp, Color(0xFF2E2E36), RoundedCornerShape(12.dp))
                                .clickable { secondaryDropdownOpen = true }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = secondaryCat?.let { "${categoryEmoji(it.iconKey, it.name)} ${it.name}" } ?: "+ 2nd (Optional)",
                                color = if (secondaryCat != null) Color.White else Color(0xFF8E8E98),
                                fontSize = 13.sp,
                                maxLines = 1
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color(0xFF8E8E98))
                        }
                        DropdownMenu(
                            expanded = secondaryDropdownOpen,
                            onDismissRequest = { secondaryDropdownOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedSecondaryCategoryId = null
                                    secondaryDropdownOpen = false
                                }
                            )
                            categories.filter { it.id != selectedCategoryId }.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") },
                                    onClick = {
                                        selectedSecondaryCategoryId = cat.id
                                        secondaryDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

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

            Spacer(modifier = Modifier.height(14.dp))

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

            Spacer(modifier = Modifier.height(10.dp))

            if (showNoteField) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Add multi-line notes...", color = Color(0xFF6B6B76)) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0xFF2B2B33),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (confirmDelete) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(XpendColors.Danger.copy(alpha = 0.14f))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Move to 30-day Trash?", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = Color.White) }
                        Button(
                            onClick = {
                                scope.launch {
                                    repository.deleteTransaction(currentTx)
                                    onConfirmed()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = XpendColors.Danger, contentColor = Color.White)
                        ) { Text("Delete") }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (showNoteField) "Hide note" else "+ Add note",
                        color = Color(0xFFB4B4BC),
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clickable { showNoteField = !showNoteField }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Default.Delete, contentDescription = "Move to Trash", tint = XpendColors.Danger, modifier = Modifier.size(20.dp))
                    }
                }

                val transferInvalid = selectedType == TransactionType.TRANSFER &&
                    (selectedToAccountId == null || selectedToAccountId == selectedAccountId)
                Button(
                    enabled = !transferInvalid,
                    onClick = {
                        scope.launch {
                            val updated = currentTx.copy(
                                type = selectedType,
                                categoryId = if (selectedType == TransactionType.TRANSFER) null else selectedCategoryId,
                                secondaryCategoryId = if (selectedType == TransactionType.TRANSFER) null else selectedSecondaryCategoryId,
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
