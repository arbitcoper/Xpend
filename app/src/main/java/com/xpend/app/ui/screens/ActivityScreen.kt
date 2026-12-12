package com.xpend.app.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.*
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.ConfirmDeleteSheet
import com.xpend.app.ui.components.DateTimePickerRow
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.components.categoryEmoji
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlin.math.roundToLong

@Composable
fun ActivityScreen(
    vm: XpendViewModel,
    openAddImmediately: Boolean = false,
    onAddConsumed: () -> Unit = {}
) {
    val transactions by vm.transactions.collectAsState()
    val needsReview by vm.needsReview.collectAsState()
    val accounts by vm.accounts.collectAsState()
    val categories by vm.categories.collectAsState()
    val people by vm.people.collectAsState()
    val splits by vm.splitRecords.collectAsState()

    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<TransactionType?>(null) }
    var filterCategoryId by remember { mutableStateOf<Long?>(null) }
    var filterAccountId by remember { mutableStateOf<Long?>(null) }
    var showReviewOnly by remember { mutableStateOf(false) }

    var showAddSheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
    var showReviewSheet by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<TransactionEntity?>(null) }

    LaunchedEffect(openAddImmediately) {
        if (openAddImmediately) {
            showAddSheet = true
            onAddConsumed()
        }
    }

    val accountsTotalPaise = remember(accounts) { accounts.sumOf { it.balancePaise } }
    val (splitsNetPaise, youOweNetPaise) = remember(people, splits) {
        var totalNet = 0L
        var totalYouOwe = 0L
        val byPerson = splits.groupBy { it.personId }
        for ((_, pSplits) in byPerson) {
            val pNet = pSplits.sumOf { rec ->
                when (rec.direction) {
                    SplitDirection.OWES_YOU -> rec.amountPaise
                    SplitDirection.SETTLEMENT_IN -> -rec.amountPaise
                    SplitDirection.YOU_OWE -> -rec.amountPaise
                    SplitDirection.SETTLEMENT_OUT -> rec.amountPaise
                }
            }
            totalNet += pNet
            if (pNet < 0L) totalYouOwe += (-pNet)
        }
        totalNet to totalYouOwe
    }
    val netWorthPaise = accountsTotalPaise + splitsNetPaise
    // Money currently with me that actually belongs to me: Accounts - what I owe others (excluding what others owe me)
    val myMoneyPaise = accountsTotalPaise - youOweNetPaise

    val monthStart = remember { FormatUtils.startOfMonthMillis() }
    val monthSpentPaise = remember(transactions) {
        transactions.filter { it.type == TransactionType.EXPENSE && it.timestamp >= monthStart }
            .sumOf { it.amountPaise }
    }

    val filtered = remember(transactions, searchQuery, filterType, filterCategoryId, filterAccountId, showReviewOnly) {
        transactions.filter { tx ->
            if (showReviewOnly && !tx.needsReview) return@filter false
            if (filterType != null && tx.type != filterType) return@filter false
            if (filterCategoryId != null && tx.categoryId != filterCategoryId && tx.secondaryCategoryId != filterCategoryId) return@filter false
            if (filterAccountId != null && tx.accountId != filterAccountId) return@filter false
            if (searchQuery.isNotBlank()) {
                val q = searchQuery.trim().lowercase()
                val catName = tx.categoryId?.let { categoryMap[it]?.name.orEmpty() }.orEmpty()
                val secCatName = tx.secondaryCategoryId?.let { categoryMap[it]?.name.orEmpty() }.orEmpty()
                val matches = tx.merchantName.lowercase().contains(q) ||
                    tx.description.lowercase().contains(q) ||
                    tx.note.lowercase().contains(q) ||
                    catName.lowercase().contains(q) ||
                    secCatName.lowercase().contains(q)
                if (!matches) return@filter false
            }
            true
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { FormatUtils.formatDayHeader(it.timestamp) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editingTx = null; showAddSheet = true },
                containerColor = XpendColors.AccentViolet,
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add transaction")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("XPEND", fontSize = 11.sp, letterSpacing = 1.2.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
                        Text("Activity", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                    XpendPill(
                        text = "🔒 OFFLINE · LOCAL",
                        containerColor = XpendColors.Positive.copy(alpha = 0.14f),
                        contentColor = XpendColors.Positive
                    )
                }
            }

            item {
                XpendCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("TRUE NET WORTH", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.8.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = FormatUtils.formatCurrency(netWorthPaise),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (netWorthPaise < 0L) XpendColors.Danger else MaterialTheme.colorScheme.onSurface
                            )
                            if (splitsNetPaise != 0L) {
                                Text(
                                    text = "Accounts ${FormatUtils.formatCompactCurrency(accountsTotalPaise)} · Splits ${if (splitsNetPaise > 0) "+" else ""}${FormatUtils.formatCompactCurrency(splitsNetPaise)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("THIS MONTH", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.8.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(FormatUtils.formatCurrency(monthSpentPaise), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = XpendColors.AccentCyan)
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("MY MONEY (WITH ME)", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 0.7.sp)
                            Text("Accounts − What I owe", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            text = FormatUtils.formatCurrency(myMoneyPaise),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (myMoneyPaise < 0L) XpendColors.Danger else XpendColors.Positive
                        )
                    }
                }
            }

            if (needsReview.isNotEmpty()) {
                item {
                    XpendCard(modifier = Modifier.clickable { showReviewSheet = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🤔", fontSize = 22.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${needsReview.size} payment(s) need review",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = "Tap to confirm Expense / Income / Self Transfer or discard",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            XpendPill(
                                text = "REVIEW",
                                containerColor = XpendColors.Warning.copy(alpha = 0.18f),
                                contentColor = XpendColors.Warning
                            )
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search merchant, note, category...",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = TextStyle(fontSize = 14.sp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    maxLines = 1,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterType == null && filterCategoryId == null && filterAccountId == null && !showReviewOnly,
                        onClick = {
                            filterType = null; filterCategoryId = null; filterAccountId = null; showReviewOnly = false
                        },
                        label = { Text("All") }
                    )
                    TransactionType.entries.forEach { t ->
                        val emoji = when (t) {
                            TransactionType.EXPENSE -> "💸"
                            TransactionType.INCOME -> "💰"
                            TransactionType.TRANSFER -> "🔄"
                        }
                        FilterChip(
                            selected = filterType == t,
                            onClick = { filterType = if (filterType == t) null else t },
                            label = { Text("$emoji ${t.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                        )
                    }
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = filterAccountId == acc.id,
                            onClick = { filterAccountId = if (filterAccountId == acc.id) null else acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    XpendCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No transactions yet", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Tap + to add cash/manual spend or pay via UPI to auto-detect.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                grouped.forEach { (dayLabel, dayTxs) ->
                    item(key = "header_$dayLabel") {
                        Text(
                            text = dayLabel.uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(dayTxs, key = { it.id }) { tx ->
                        val cat = tx.categoryId?.let { categoryMap[it] }
                        val secCat = tx.secondaryCategoryId?.let { categoryMap[it] }
                        val acc = accountMap[tx.accountId]
                        val currentTx by rememberUpdatedState(tx)
                        val dismissState = rememberSwipeToDismissBoxState(
                            confirmValueChange = { value ->
                                when (value) {
                                    SwipeToDismissBoxValue.StartToEnd -> vm.toggleStar(currentTx)
                                    SwipeToDismissBoxValue.EndToStart -> pendingDeleteTx = currentTx
                                    SwipeToDismissBoxValue.Settled -> {}
                                }
                                false
                            }
                        )
                        SwipeToDismissBox(
                            state = dismissState,
                            backgroundContent = {
                                val dir = dismissState.dismissDirection
                                val bgColor = when (dir) {
                                    SwipeToDismissBoxValue.StartToEnd -> Color(0xFFEAB308).copy(alpha = 0.22f)
                                    SwipeToDismissBoxValue.EndToStart -> XpendColors.Danger.copy(alpha = 0.22f)
                                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                                }
                                val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                                val label = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                    if (tx.isStarred) "☆ Unstar" else "⭐ Star"
                                } else {
                                    "🗑️ Trash"
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(bgColor)
                                        .padding(horizontal = 20.dp),
                                    contentAlignment = align
                                ) {
                                    Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        ) {
                            TransactionRowCard(
                                tx = tx,
                                category = cat,
                                secondaryCategory = secCat,
                                account = acc,
                                onClick = { editingTx = tx; showAddSheet = true },
                                onQuickConfirm = { vm.confirmTransaction(tx) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        TransactionEditorSheet(
            initial = editingTx,
            accounts = accounts,
            categories = categories,
            people = people,
            onDismiss = { showAddSheet = false },
            onSave = { newTx ->
                val old = editingTx
                if (old == null) vm.addTransaction(newTx)
                else vm.updateTransaction(old, newTx)
                showAddSheet = false
            },
            onDelete = editingTx?.let { old ->
                {
                    showAddSheet = false
                    pendingDeleteTx = old
                }
            }
        )
    }

    if (showReviewSheet && needsReview.isNotEmpty()) {
        NeedsReviewQueueSheet(
            items = needsReview,
            categories = categories,
            accounts = accounts,
            onConfirm = { tx, newTx -> vm.updateTransaction(tx, newTx.copy(needsReview = false)) },
            onDiscard = { tx -> pendingDeleteTx = tx },
            onDismiss = { showReviewSheet = false }
        )
    }

    pendingDeleteTx?.let { txToDelete ->
        ConfirmDeleteSheet(
            title = "Move to Trash?",
            message = "\"${txToDelete.merchantName}\" (${FormatUtils.formatCurrency(txToDelete.amountPaise)}) will be moved to Trash for 30 days and its balance effect will be reversed.",
            confirmLabel = "Move to Trash",
            onDismiss = { pendingDeleteTx = null },
            onConfirm = { vm.deleteTransaction(txToDelete) }
        )
    }
}

@Composable
private fun TransactionRowCard(
    tx: TransactionEntity,
    category: CategoryEntity?,
    secondaryCategory: CategoryEntity?,
    account: AccountEntity?,
    onClick: () -> Unit,
    onQuickConfirm: () -> Unit
) {
    val catColor = Color(category?.colorHex ?: 0xFF8B5CF6)
    val emoji = if (tx.type == TransactionType.TRANSFER) "🔄" else categoryEmoji(category?.iconKey ?: "", category?.name.orEmpty())
    XpendCard(modifier = Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(catColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Text(emoji, fontSize = 19.sp)
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tx.isStarred) {
                        Text("⭐ ", fontSize = 13.sp)
                    }
                    Text(
                        text = tx.merchantName,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        maxLines = 1
                    )
                }
                val displayNote = listOf(tx.description, tx.note).filter { it.isNotBlank() }.joinToString(" · ")
                if (displayNote.isNotBlank()) {
                    Text(
                        text = displayNote,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                val catLabel = buildString {
                    append(category?.name ?: if (tx.type == TransactionType.TRANSFER) "Transfer" else "Uncategorized")
                    if (secondaryCategory != null) append(" + ${secondaryCategory.name}")
                    if (account != null) append(" · ${account.name}")
                    append(" · ${FormatUtils.formatTime(tx.timestamp)}")
                }
                Text(catLabel, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                val (prefix, color) = when (tx.type) {
                    TransactionType.INCOME -> "+" to XpendColors.Positive
                    TransactionType.TRANSFER -> "⇄ " to XpendColors.AccentCyan
                    TransactionType.EXPENSE -> "-" to MaterialTheme.colorScheme.onSurface
                }
                Text(
                    text = "$prefix${FormatUtils.formatCurrency(tx.amountPaise)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = color
                )
                if (tx.needsReview) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Confirm ✓",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = XpendColors.Warning,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(XpendColors.Warning.copy(alpha = 0.16f))
                            .clickable(onClick = onQuickConfirm)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NeedsReviewQueueSheet(
    items: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    accounts: List<AccountEntity>,
    onConfirm: (TransactionEntity, TransactionEntity) -> Unit,
    onDiscard: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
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
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("🤔 Needs Review (${items.size})", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "Confirm what kind of payment each auto-detected alert was, or move it to Trash.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            items.forEach { tx ->
                var selectedType by remember(tx.id) { mutableStateOf(tx.type) }
                var selectedCatId by remember(tx.id) { mutableStateOf(tx.categoryId) }
                var catDropdownOpen by remember(tx.id) { mutableStateOf(false) }
                var selectedToAccId by remember(tx.id) {
                    mutableStateOf(tx.toAccountId ?: accounts.firstOrNull { it.id != tx.accountId }?.id)
                }
                val selectedCat = categories.firstOrNull { it.id == selectedCatId }

                XpendCard(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.merchantName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(FormatUtils.formatTime(tx.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(FormatUtils.formatCurrency(tx.amountPaise), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransactionType.entries.forEach { t ->
                            val lbl = when (t) {
                                TransactionType.EXPENSE -> "💸 Expense"
                                TransactionType.INCOME -> "💰 Income"
                                TransactionType.TRANSFER -> "🔄 Self Transfer"
                            }
                            FilterChip(selected = selectedType == t, onClick = { selectedType = t }, label = { Text(lbl, fontSize = 12.sp) })
                        }
                    }
                    if (selectedType == TransactionType.TRANSFER) {
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            accounts.filter { it.id != tx.accountId }.forEach { acc ->
                                FilterChip(
                                    selected = selectedToAccId == acc.id,
                                    onClick = { selectedToAccId = acc.id },
                                    label = { Text("→ 🏦 ${acc.name}", fontSize = 11.sp) }
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                    .clickable { catDropdownOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = selectedCat?.let { "${categoryEmoji(it.iconKey, it.name)} ${it.name}" } ?: "Select Category",
                                    fontSize = 13.sp
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                            DropdownMenu(expanded = catDropdownOpen, onDismissRequest = { catDropdownOpen = false }) {
                                categories.forEach { cat ->
                                    DropdownMenuItem(
                                        text = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") },
                                        onClick = {
                                            selectedCatId = cat.id
                                            catDropdownOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    val transferBlocked = selectedType == TransactionType.TRANSFER && (selectedToAccId == null || selectedToAccId == tx.accountId)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onDiscard(tx) }, modifier = Modifier.weight(1f)) {
                            Text("Trash", color = XpendColors.Danger)
                        }
                        Button(
                            enabled = !transferBlocked,
                            onClick = {
                                onConfirm(
                                    tx,
                                    tx.copy(
                                        type = selectedType,
                                        categoryId = if (selectedType == TransactionType.TRANSFER) null else selectedCatId,
                                        toAccountId = if (selectedType == TransactionType.TRANSFER) selectedToAccId else null
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Confirm ✓") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionEditorSheet(
    initial: TransactionEntity?,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>,
    people: List<PersonEntity>,
    onDismiss: () -> Unit,
    onSave: (TransactionEntity) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var type by remember { mutableStateOf(initial?.type ?: TransactionType.EXPENSE) }
    var amountText by remember {
        mutableStateOf(if (initial != null) String.format("%.2f", initial.amountPaise / 100.0) else "")
    }
    var merchant by remember { mutableStateOf(initial?.merchantName ?: "") }
    var note by remember {
        mutableStateOf(
            if (initial != null) listOf(initial.description, initial.note).filter { it.isNotBlank() }.joinToString("\n")
            else ""
        )
    }
    var categoryId by remember { mutableStateOf(initial?.categoryId ?: categories.firstOrNull()?.id) }
    var secondaryCategoryId by remember { mutableStateOf(initial?.secondaryCategoryId) }
    var accountId by remember { mutableStateOf(initial?.accountId ?: accounts.firstOrNull()?.id ?: 1L) }
    var toAccountId by remember { mutableStateOf(initial?.toAccountId ?: accounts.getOrNull(1)?.id) }
    var personId by remember { mutableStateOf(initial?.personId) }
    var timestamp by remember { mutableLongStateOf(initial?.timestamp ?: System.currentTimeMillis()) }

    var primaryDropdownOpen by remember { mutableStateOf(false) }
    var secondaryDropdownOpen by remember { mutableStateOf(false) }

    val primaryCat = categories.firstOrNull { it.id == categoryId }
    val secondaryCat = categories.firstOrNull { it.id == secondaryCategoryId }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (initial == null) "✨ New Transaction" else "✏️ Edit Transaction",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Trash", color = XpendColors.Danger, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TransactionType.entries.forEach { t ->
                    val emoji = when (t) {
                        TransactionType.EXPENSE -> "💸"
                        TransactionType.INCOME -> "💰"
                        TransactionType.TRANSFER -> "🔄"
                    }
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text("$emoji ${t.name.lowercase().replaceFirstChar { it.uppercase() }}") }
                    )
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (₹)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(if (type == TransactionType.TRANSFER) "Transfer label" else "Merchant / Payee") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Notes") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = false,
                minLines = 2,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Text("DATE & TIME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            DateTimePickerRow(timestampMillis = timestamp, onTimestampChange = { timestamp = it })

            Text("ACCOUNT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach { acc ->
                    FilterChip(
                        selected = accountId == acc.id,
                        onClick = { accountId = acc.id },
                        label = { Text(acc.name) }
                    )
                }
            }

            if (type == TransactionType.TRANSFER) {
                Text("TO ACCOUNT", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.filter { it.id != accountId }.forEach { acc ->
                        FilterChip(
                            selected = toAccountId == acc.id,
                            onClick = { toAccountId = acc.id },
                            label = { Text(acc.name) }
                        )
                    }
                }
            } else {
                Text("CATEGORIES (PRIMARY & OPTIONAL SECONDARY)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable { primaryDropdownOpen = true }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = primaryCat?.let { "${categoryEmoji(it.iconKey, it.name)} ${it.name}" } ?: "Primary",
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = primaryDropdownOpen, onDismissRequest = { primaryDropdownOpen = false }) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") },
                                    onClick = {
                                        categoryId = cat.id
                                        if (secondaryCategoryId == cat.id) secondaryCategoryId = null
                                        primaryDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable { secondaryDropdownOpen = true }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = secondaryCat?.let { "${categoryEmoji(it.iconKey, it.name)} ${it.name}" } ?: "+ 2nd (Opt)",
                                fontSize = 13.sp,
                                color = if (secondaryCat != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = secondaryDropdownOpen, onDismissRequest = { secondaryDropdownOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    secondaryCategoryId = null
                                    secondaryDropdownOpen = false
                                }
                            )
                            categories.filter { it.id != categoryId }.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text("${categoryEmoji(cat.iconKey, cat.name)} ${cat.name}") },
                                    onClick = {
                                        secondaryCategoryId = cat.id
                                        secondaryDropdownOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (people.isNotEmpty()) {
                Text("PERSON (OPTIONAL)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    people.forEach { p ->
                        FilterChip(
                            selected = personId == p.id,
                            onClick = { personId = if (personId == p.id) null else p.id },
                            label = { Text("👤 ${p.name}") }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            val isTransferInvalid = type == TransactionType.TRANSFER && (toAccountId == null || toAccountId == accountId)
            if (isTransferInvalid) {
                Text(
                    "Add a second account in Accounts & Cards to record transfers.",
                    fontSize = 12.sp,
                    color = XpendColors.Warning
                )
            }
            Button(
                enabled = !isTransferInvalid,
                onClick = {
                    val paise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                    if (paise > 0L) {
                        val tx = (initial ?: TransactionEntity(
                            type = type,
                            amountPaise = paise,
                            merchantName = merchant.ifBlank { type.name },
                            accountId = accountId
                        )).copy(
                            type = type,
                            amountPaise = paise,
                            merchantName = merchant.ifBlank { type.name },
                            description = "",
                            note = note.trim(),
                            categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                            secondaryCategoryId = if (type == TransactionType.TRANSFER) null else secondaryCategoryId,
                            accountId = accountId,
                            toAccountId = if (type == TransactionType.TRANSFER) toAccountId else null,
                            personId = personId,
                            timestamp = timestamp,
                            needsReview = false
                        )
                        onSave(tx)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp)
            ) {
                Text("Save Transaction", fontWeight = FontWeight.Bold)
            }
        }
    }
}
