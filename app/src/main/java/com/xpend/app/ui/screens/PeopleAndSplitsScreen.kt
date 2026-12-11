package com.xpend.app.ui.screens

import android.content.Intent
import android.provider.ContactsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.PersonEntity
import com.xpend.app.data.db.SplitDirection
import com.xpend.app.data.db.SplitRecordEntity
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.ConfirmDeleteSheet
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlin.math.abs
import kotlin.math.roundToLong

private enum class PeopleFilter(val label: String) {
    ALL("All"),
    OWES_YOU("You'll Get"),
    YOU_OWE("You'll Give"),
    SETTLED("Settled")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleAndSplitsScreen(
    vm: XpendViewModel,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val people by vm.people.collectAsState()
    val splits by vm.splitRecords.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PeopleFilter.ALL) }
    var selectedPersonId by remember { mutableStateOf<Long?>(null) }

    var showAddPerson by remember { mutableStateOf(false) }
    var pendingDeletePerson by remember { mutableStateOf<PersonEntity?>(null) }

    val selectedPerson = remember(people, selectedPersonId) {
        people.firstOrNull { it.id == selectedPersonId }
    }

    BackHandler(enabled = selectedPerson != null) {
        selectedPersonId = null
    }

    if (selectedPerson != null) {
        PersonLedgerDetail(
            person = selectedPerson,
            splits = splits.filter { it.personId == selectedPerson.id },
            onBack = { selectedPersonId = null },
            onAddRecord = { vm.saveSplitRecord(it) },
            onDeleteRecord = { vm.deleteSplitRecord(it) },
            onDeletePerson = { pendingDeletePerson = selectedPerson }
        )
        pendingDeletePerson?.let { p ->
            ConfirmDeleteSheet(
                title = "Remove ${p.name}?",
                message = "This will also remove all ledger records with ${p.name} and update your Net Worth.",
                confirmLabel = "Remove",
                onDismiss = { pendingDeletePerson = null },
                onConfirm = {
                    vm.deletePerson(p)
                    selectedPersonId = null
                }
            )
        }
        return
    }

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0).orEmpty()
                if (name.isNotBlank()) {
                    vm.savePerson(PersonEntity(name = name))
                }
            }
        }
    }

    val balancesByPerson = remember(people, splits) {
        people.associate { p ->
            val pSplits = splits.filter { it.personId == p.id }
            val net = pSplits.sumOf { rec ->
                when (rec.direction) {
                    SplitDirection.OWES_YOU -> rec.amountPaise
                    SplitDirection.SETTLEMENT_IN -> -rec.amountPaise
                    SplitDirection.YOU_OWE -> -rec.amountPaise
                    SplitDirection.SETTLEMENT_OUT -> rec.amountPaise
                }
            }
            p.id to (net to pSplits.size)
        }
    }

    val totalYouGet = balancesByPerson.values.filter { it.first > 0 }.sumOf { it.first }
    val totalYouGive = balancesByPerson.values.filter { it.first < 0 }.sumOf { abs(it.first) }

    val filteredPeople = remember(people, balancesByPerson, searchQuery, filter) {
        people.filter { p ->
            val net = balancesByPerson[p.id]?.first ?: 0L
            val matchesFilter = when (filter) {
                PeopleFilter.ALL -> true
                PeopleFilter.OWES_YOU -> net > 0L
                PeopleFilter.YOU_OWE -> net < 0L
                PeopleFilter.SETTLED -> net == 0L
            }
            val matchesSearch = searchQuery.isBlank() || p.name.contains(searchQuery.trim(), ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (onBack != null) 8.dp else 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Column {
                    Text("XPEND · KHATABOOK", fontSize = 11.sp, letterSpacing = 1.2.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
                    Text("People & Splits", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
            }
            XpendPill(text = "🤝 ${people.size} PEOPLE", containerColor = XpendColors.AccentViolet.copy(alpha = 0.14f), contentColor = XpendColors.AccentViolet)
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                XpendCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("YOU WILL GET", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatCompactCurrency(totalYouGet), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = XpendColors.Positive)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("YOU WILL GIVE", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FormatUtils.formatCompactCurrency(totalYouGive),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalYouGive > 0) XpendColors.Warning else MaterialTheme.colorScheme.onSurface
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
                            "Search person...",
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = TextStyle(fontSize = 14.sp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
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
                    PeopleFilter.entries.forEach { f ->
                        FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { contactPicker.launch(null) },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import contact", maxLines = 1)
                    }
                    Button(
                        onClick = { showAddPerson = true },
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Person", maxLines = 1)
                    }
                }
            }

            items(filteredPeople, key = { it.id }) { person ->
                val (net, count) = balancesByPerson[person.id] ?: (0L to 0)
                val initials = person.name.trim().split(" ").take(2)
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "👤" }
                val accent = when {
                    net > 0 -> XpendColors.Positive
                    net < 0 -> XpendColors.Warning
                    else -> XpendColors.AccentViolet
                }
                XpendCard(modifier = Modifier.clickable { selectedPersonId = person.id }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(initials, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = accent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(person.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            val subtitle = when {
                                net > 0 -> "You'll get · $count entry(s)"
                                net < 0 -> "You'll give · $count entry(s)"
                                else -> "Settled · $count entry(s)"
                            }
                            Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = FormatUtils.formatCurrency(abs(net)),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = accent
                            )
                            Text("Open ledger ›", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showAddPerson) {
        var name by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showAddPerson = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("👤 Add Person", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (name.isNotBlank()) vm.savePerson(PersonEntity(name = name.trim()))
                        showAddPerson = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Person", fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonLedgerDetail(
    person: PersonEntity,
    splits: List<SplitRecordEntity>,
    onBack: () -> Unit,
    onAddRecord: (SplitRecordEntity) -> Unit,
    onDeleteRecord: (SplitRecordEntity) -> Unit,
    onDeletePerson: () -> Unit
) {
    val context = LocalContext.current
    var entryDirection by remember { mutableStateOf<SplitDirection?>(null) }
    var pendingDeleteRecord by remember { mutableStateOf<SplitRecordEntity?>(null) }
    var showSettleConfirm by remember { mutableStateOf(false) }

    val sortedChronological = remember(splits) { splits.sortedBy { it.timestamp } }
    val runningPairs = remember(sortedChronological) {
        var bal = 0L
        sortedChronological.map { rec ->
            bal += when (rec.direction) {
                SplitDirection.OWES_YOU -> rec.amountPaise
                SplitDirection.SETTLEMENT_IN -> -rec.amountPaise
                SplitDirection.YOU_OWE -> -rec.amountPaise
                SplitDirection.SETTLEMENT_OUT -> rec.amountPaise
            }
            rec to bal
        }.reversed()
    }
    val netBalance = runningPairs.firstOrNull()?.second ?: 0L

    Scaffold(
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { entryDirection = SplitDirection.OWES_YOU },
                    colors = ButtonDefaults.buttonColors(containerColor = XpendColors.Positive, contentColor = Color.White),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("YOU GAVE ₹", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { entryDirection = SplitDirection.YOU_OWE },
                    colors = ButtonDefaults.buttonColors(containerColor = XpendColors.Warning, contentColor = Color.Black),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("YOU GOT ₹", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(inner)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Column {
                        Text(person.name, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("${splits.size} entry(s)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                IconButton(onClick = onDeletePerson) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Person", tint = XpendColors.Danger)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    XpendCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = when {
                                        netBalance > 0 -> "YOU WILL GET"
                                        netBalance < 0 -> "YOU WILL GIVE"
                                        else -> "ALL SETTLED"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = FormatUtils.formatCurrency(abs(netBalance)),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        netBalance > 0 -> XpendColors.Positive
                                        netBalance < 0 -> XpendColors.Warning
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            if (netBalance != 0L) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val msg = if (netBalance > 0) {
                                                "Hi ${person.name}, friendly reminder: ${FormatUtils.formatCurrency(netBalance)} is pending on our ledger."
                                            } else {
                                                "Hi ${person.name}, I owe you ${FormatUtils.formatCurrency(abs(netBalance))}. Let me know when to settle."
                                            }
                                            context.startActivity(
                                                Intent.createChooser(
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, msg)
                                                    },
                                                    "Share Reminder"
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(20.dp)
                                    ) { Text("Remind", fontSize = 12.sp) }

                                    Button(
                                        onClick = { showSettleConfirm = true },
                                        shape = RoundedCornerShape(20.dp)
                                    ) { Text("Settle Up", fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }

                if (runningPairs.isEmpty()) {
                    item {
                        XpendCard {
                            Text("No entries yet with ${person.name}", fontWeight = FontWeight.SemiBold)
                            Text("Use YOU GAVE ₹ or YOU GOT ₹ below to start tracking.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    items(runningPairs, key = { it.first.id }) { (rec, balAfter) ->
                        val (tag, color) = when (rec.direction) {
                            SplitDirection.OWES_YOU -> "YOU GAVE" to XpendColors.Positive
                            SplitDirection.YOU_OWE -> "YOU GOT" to XpendColors.Warning
                            SplitDirection.SETTLEMENT_IN -> "SETTLED IN" to XpendColors.AccentCyan
                            SplitDirection.SETTLEMENT_OUT -> "SETTLED OUT" to XpendColors.AccentViolet
                        }
                        XpendCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        XpendPill(text = tag, containerColor = color.copy(alpha = 0.16f), contentColor = color)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(FormatUtils.formatDate(rec.timestamp), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (rec.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(rec.description, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    }
                                    rec.dueDateMillis?.let { due ->
                                        Text("Due: ${FormatUtils.formatDate(due)}", fontSize = 11.sp, color = XpendColors.Warning)
                                    }
                                    Text(
                                        "Bal: ${if (balAfter >= 0) "+" else "-"}${FormatUtils.formatCurrency(abs(balAfter))}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(FormatUtils.formatCurrency(rec.amountPaise), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = color)
                                IconButton(onClick = { pendingDeleteRecord = rec }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete entry", modifier = Modifier.size(18.dp), tint = XpendColors.Danger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    entryDirection?.let { dir ->
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var dueDays by remember { mutableStateOf<Int?>(null) }

        ModalBottomSheet(
            onDismissRequest = { entryDirection = null },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    if (dir == SplitDirection.OWES_YOU) "💸 You Gave to ${person.name}" else "💰 You Got from ${person.name}",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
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
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Details / Note") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("DUE DATE (OPTIONAL)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null to "None", 7 to "7 days", 15 to "15 days", 30 to "30 days").forEach { (d, lbl) ->
                        FilterChip(selected = dueDays == d, onClick = { dueDays = d }, label = { Text(lbl) })
                    }
                }
                Button(
                    onClick = {
                        val paise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (paise > 0L) {
                            onAddRecord(
                                SplitRecordEntity(
                                    personId = person.id,
                                    amountPaise = paise,
                                    direction = dir,
                                    description = desc.trim(),
                                    dueDateMillis = dueDays?.let { System.currentTimeMillis() + it * 24L * 60 * 60 * 1000 }
                                )
                            )
                        }
                        entryDirection = null
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Entry", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showSettleConfirm && netBalance != 0L) {
        ConfirmDeleteSheet(
            title = "Settle ${FormatUtils.formatCurrency(abs(netBalance))}?",
            message = "Records a settlement entry with ${person.name} to bring the balance to ₹0.00.",
            confirmLabel = "Settle Up",
            onDismiss = { showSettleConfirm = false },
            onConfirm = {
                val dir = if (netBalance > 0) SplitDirection.SETTLEMENT_IN else SplitDirection.SETTLEMENT_OUT
                onAddRecord(
                    SplitRecordEntity(
                        personId = person.id,
                        amountPaise = abs(netBalance),
                        direction = dir,
                        description = "Full settlement"
                    )
                )
            }
        )
    }

    pendingDeleteRecord?.let { rec ->
        ConfirmDeleteSheet(
            title = "Delete Entry?",
            message = "Remove ${FormatUtils.formatCurrency(rec.amountPaise)} (${rec.description.ifBlank { rec.direction.name }})?",
            onDismiss = { pendingDeleteRecord = null },
            onConfirm = { onDeleteRecord(rec) }
        )
    }
}
