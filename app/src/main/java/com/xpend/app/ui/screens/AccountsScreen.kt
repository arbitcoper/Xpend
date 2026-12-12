package com.xpend.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
import com.xpend.app.data.db.AccountEntity
import com.xpend.app.data.db.AccountType
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionType
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun AccountsScreen(vm: XpendViewModel) {
    val accounts by vm.accounts.collectAsState()
    var showAddAccount by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountEntity?>(null) }
    var payCardTarget by remember { mutableStateOf<AccountEntity?>(null) }
    var pendingDeleteAccount by remember { mutableStateOf<AccountEntity?>(null) }

    val totalAssets = accounts.filter { it.type != AccountType.CREDIT_CARD }.sumOf { it.balancePaise }
    val totalCardDebt = accounts.filter { it.type == AccountType.CREDIT_CARD && it.balancePaise < 0 }
        .sumOf { abs(it.balancePaise) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("XPEND · MONEY MANAGER", fontSize = 11.sp, letterSpacing = 1.2.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
                    Text("Accounts & Cards", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                FilledIconButton(
                    onClick = { editingAccount = null; showAddAccount = true },
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = XpendColors.AccentViolet, contentColor = Color.White)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add account")
                }
            }
        }

        item {
            XpendCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("LIQUID BALANCES", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(FormatUtils.formatCurrency(totalAssets), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = XpendColors.Positive)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("CARD DUES", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            FormatUtils.formatCurrency(totalCardDebt),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (totalCardDebt > 0) XpendColors.Warning else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        items(accounts, key = { it.id }) { acc ->
            val (emoji, accent) = when (acc.type) {
                AccountType.CASH -> "💵" to XpendColors.Positive
                AccountType.CREDIT_CARD -> "💳" to XpendColors.Warning
                AccountType.WALLET -> "👛" to XpendColors.AccentCyan
                else -> "🏦" to XpendColors.AccentViolet
            }
            XpendCard(modifier = Modifier.clickable { editingAccount = acc; showAddAccount = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji, fontSize = 20.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (acc.last4Digits.isNotBlank()) "${acc.name} (..${acc.last4Digits})" else acc.name,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            XpendPill(text = acc.type.name.replace("_", " "), containerColor = accent.copy(alpha = 0.14f), contentColor = accent)
                        }
                        if (acc.type == AccountType.CREDIT_CARD) {
                            Text(
                                text = "Due day: ${acc.dueDayOfMonth} · Limit: ${FormatUtils.formatCompactCurrency(acc.creditLimitPaise)}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val displayAmount = if (acc.type == AccountType.CREDIT_CARD && acc.balancePaise < 0) {
                            "${FormatUtils.formatCurrency(abs(acc.balancePaise))} due"
                        } else {
                            FormatUtils.formatCurrency(acc.balancePaise)
                        }
                        Text(displayAmount, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        if (acc.type == AccountType.CREDIT_CARD && acc.balancePaise < 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Pay Bill",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = XpendColors.Positive,
                                modifier = Modifier.clickable { payCardTarget = acc }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAccount) {
        AccountEditorSheet(
            initial = editingAccount,
            onDismiss = { showAddAccount = false },
            onSave = { acc ->
                vm.saveAccount(acc)
                showAddAccount = false
            },
            onDelete = editingAccount?.let { acc ->
                {
                    showAddAccount = false
                    pendingDeleteAccount = acc
                }
            }
        )
    }

    pendingDeleteAccount?.let { acc ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Remove ${acc.name}?",
            message = "If this account has transactions, it will be archived to preserve your history; otherwise it will be deleted.",
            confirmLabel = "Remove",
            onDismiss = { pendingDeleteAccount = null },
            onConfirm = { vm.deleteAccount(acc) }
        )
    }

    payCardTarget?.let { card ->
        val bankAccounts = accounts.filter { it.id != card.id && it.type != AccountType.CREDIT_CARD }
        var fromId by remember { mutableStateOf(bankAccounts.firstOrNull()?.id) }
        val duePaise = abs(card.balancePaise)
        PayCardBillSheet(
            cardName = card.name,
            duePaise = duePaise,
            bankAccounts = bankAccounts,
            selectedFromId = fromId,
            onSelectFrom = { fromId = it },
            onDismiss = { payCardTarget = null },
            onConfirm = {
                val src = fromId
                if (src != null && duePaise > 0) {
                    vm.addTransaction(
                        TransactionEntity(
                            type = TransactionType.TRANSFER,
                            amountPaise = duePaise,
                            merchantName = "${card.name} Bill Payment",
                            accountId = src,
                            toAccountId = card.id
                        )
                    )
                }
                payCardTarget = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PayCardBillSheet(
    cardName: String,
    duePaise: Long,
    bankAccounts: List<AccountEntity>,
    selectedFromId: Long?,
    onSelectFrom: (Long) -> Unit,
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
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("💳 Pay $cardName Bill", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Records a Transfer of ${FormatUtils.formatCurrency(duePaise)} so spending is never counted twice.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bankAccounts.forEach { b ->
                    FilterChip(selected = selectedFromId == b.id, onClick = { onSelectFrom(b.id) }, label = { Text("🏦 ${b.name}") })
                }
            }
            Button(
                onClick = onConfirm,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp)
            ) { Text("Pay Now", fontWeight = FontWeight.Bold) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountEditorSheet(
    initial: AccountEntity?,
    onDismiss: () -> Unit,
    onSave: (AccountEntity) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: AccountType.SAVINGS) }
    var last4 by remember { mutableStateOf(initial?.last4Digits ?: "") }
    var debitCardLast4 by remember { mutableStateOf(initial?.debitCardLast4 ?: "") }
    var balanceText by remember {
        mutableStateOf(if (initial != null) String.format("%.2f", initial.balancePaise / 100.0) else "0.00")
    }
    var limitText by remember {
        mutableStateOf(if (initial != null && initial.creditLimitPaise > 0) String.format("%.0f", initial.creditLimitPaise / 100.0) else "50000")
    }
    var dueDay by remember { mutableStateOf((initial?.dueDayOfMonth ?: 20).toString()) }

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
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (initial == null) "🏦 Add Account" else "✏️ Edit Account", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = XpendColors.Danger) }
                }
            }
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AccountType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.name.replace("_", " ")) }
                    )
                }
            }
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Account Name") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            if (type != AccountType.CASH) {
                OutlinedTextField(value = last4, onValueChange = { last4 = it.filter(Char::isDigit).take(4) }, label = { Text("Last 4 Digits (A/c or Card)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            }
            if (type == AccountType.SAVINGS || type == AccountType.CURRENT) {
                OutlinedTextField(value = debitCardLast4, onValueChange = { debitCardLast4 = it.filter(Char::isDigit).take(4) }, label = { Text("Linked Debit Card Last 4 (optional)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(value = balanceText, onValueChange = { balanceText = it }, label = { Text(if (type == AccountType.CREDIT_CARD) "Current Balance / Due (-ve)" else "Current Balance (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            if (type == AccountType.CREDIT_CARD) {
                OutlinedTextField(value = limitText, onValueChange = { limitText = it }, label = { Text("Credit Limit (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dueDay, onValueChange = { dueDay = it }, label = { Text("Bill Due Day (1-28)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
            }
            Button(
                onClick = {
                    val balPaise = ((balanceText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    val limPaise = ((limitText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    val acc = (initial ?: AccountEntity(name = name.ifBlank { type.name }, type = type)).copy(
                        name = name.ifBlank { type.name },
                        type = type,
                        last4Digits = last4.trim(),
                        debitCardLast4 = if (type == AccountType.SAVINGS || type == AccountType.CURRENT) debitCardLast4.trim() else "",
                        balancePaise = balPaise,
                        creditLimitPaise = limPaise,
                        dueDayOfMonth = (dueDay.toIntOrNull() ?: 20).coerceIn(1, 28)
                    )
                    onSave(acc)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(25.dp)
            ) { Text("Save Account", fontWeight = FontWeight.Bold) }
        }
    }
}
