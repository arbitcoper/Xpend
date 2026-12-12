package com.xpend.app.ui.screens

import android.content.Intent
import android.net.Uri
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
import com.xpend.app.ui.components.AutoShrinkText
import com.xpend.app.ui.components.ConfirmDeleteSheet
import com.xpend.app.ui.components.DateTimePickerRow
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import java.net.URLEncoder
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
    val trashSplits by vm.trashSplitRecords.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PeopleFilter.ALL) }
    var selectedPersonId by remember { mutableStateOf<Long?>(null) }

    var showPersonSheet by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<PersonEntity?>(null) }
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
            trashedForPerson = trashSplits.filter { it.personId == selectedPerson.id },
            onBack = { selectedPersonId = null },
            onSaveRecord = { vm.saveSplitRecord(it) },
            onDeleteRecord = { vm.deleteSplitRecord(it) },
            onRestoreRecord = { vm.restoreSplitRecord(it) },
            onEditPerson = {
                editingPerson = selectedPerson
                showPersonSheet = true
            },
            onDeletePerson = { pendingDeletePerson = selectedPerson }
        )
    } else {
        val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
            uri ?: return@rememberLauncherForActivityResult
            var pickedName = ""
            var pickedPhone = ""
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME, ContactsContract.Contacts.HAS_PHONE_NUMBER),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val contactId = c.getString(0)
                    pickedName = c.getString(1).orEmpty()
                    val hasPhone = c.getInt(2) > 0
                    if (hasPhone) {
                        context.contentResolver.query(
                            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                            arrayOf(contactId),
                            null
                        )?.use { pc ->
                            if (pc.moveToFirst()) pickedPhone = pc.getString(0).orEmpty()
                        }
                    }
                }
            }
            if (pickedName.isNotBlank()) {
                vm.savePerson(PersonEntity(name = pickedName, phone = pickedPhone.trim()))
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
                val matchesSearch = searchQuery.isBlank() ||
                    p.name.contains(searchQuery.trim(), ignoreCase = true) ||
                    p.phone.contains(searchQuery.trim(), ignoreCase = true)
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
                                "Search name or phone...",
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
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoShrinkText("Import contact", initialFontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                editingPerson = null
                                showPersonSheet = true
                            },
                            shape = RoundedCornerShape(24.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            AutoShrinkText("Add Person", initialFontSize = 13.sp)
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
                                val subtitle = buildString {
                                    if (person.phone.isNotBlank()) append("${person.phone} · ")
                                    append(
                                        when {
                                            net > 0 -> "You'll get · $count"
                                            net < 0 -> "You'll give · $count"
                                            else -> "Settled · $count"
                                        }
                                    )
                                }
                                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
    }

    if (showPersonSheet) {
        var name by remember(editingPerson) { mutableStateOf(editingPerson?.name ?: "") }
        var phone by remember(editingPerson) { mutableStateOf(editingPerson?.phone ?: "") }
        var note by remember(editingPerson) { mutableStateOf(editingPerson?.note ?: "") }
        ModalBottomSheet(
            onDismissRequest = { showPersonSheet = false },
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
                Text(if (editingPerson == null) "👤 Add Person" else "✏️ Edit Person", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone / WhatsApp Number (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            val updated = (editingPerson ?: PersonEntity(name = name.trim())).copy(
                                name = name.trim(),
                                phone = phone.trim(),
                                note = note.trim()
                            )
                            vm.savePerson(updated)
                        }
                        showPersonSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Person", fontWeight = FontWeight.Bold) }
            }
        }
    }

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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonLedgerDetail(
    person: PersonEntity,
    splits: List<SplitRecordEntity>,
    trashedForPerson: List<SplitRecordEntity>,
    onBack: () -> Unit,
    onSaveRecord: (SplitRecordEntity) -> Unit,
    onDeleteRecord: (SplitRecordEntity) -> Unit,
    onRestoreRecord: (SplitRecordEntity) -> Unit,
    onEditPerson: () -> Unit,
    onDeletePerson: () -> Unit
) {
    val context = LocalContext.current
    var editingRecord by remember { mutableStateOf<SplitRecordEntity?>(null) }
    var entryDirection by remember { mutableStateOf<SplitDirection?>(null) }
    var pendingDeleteRecord by remember { mutableStateOf<SplitRecordEntity?>(null) }
    var showSettleConfirm by remember { mutableStateOf(false) }
    var showTrashRestoreSheet by remember { mutableStateOf(false) }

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

    fun buildReminderMessage(): String {
        val lastNote = runningPairs.firstOrNull()?.first?.description?.takeIf { it.isNotBlank() }
        val noteHint = if (lastNote != null) " ($lastNote)" else ""
        return if (netBalance > 0) {
            "Hi ${person.name}, gentle reminder from Xpend: a balance of ${FormatUtils.formatCurrency(netBalance)}$noteHint is pending on our ledger. Please settle when convenient. Thank you!"
        } else {
            "Hi ${person.name}, just a quick note that I owe you ${FormatUtils.formatCurrency(abs(netBalance))}$noteHint on our ledger. Will settle soon!"
        }
    }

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
                    onClick = { editingRecord = null; entryDirection = SplitDirection.OWES_YOU },
                    colors = ButtonDefaults.buttonColors(containerColor = XpendColors.Positive, contentColor = Color.White),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("YOU GAVE ₹", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { editingRecord = null; entryDirection = SplitDirection.YOU_OWE },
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    Column {
                        Text(person.name, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        val meta = buildString {
                            if (person.phone.isNotBlank()) append("${person.phone} · ")
                            append("${splits.size} entry(s)")
                        }
                        Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
                Row {
                    if (trashedForPerson.isNotEmpty()) {
                        TextButton(onClick = { showTrashRestoreSheet = true }) {
                            Text("🗑️ ${trashedForPerson.size}", color = XpendColors.Warning, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = onEditPerson) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Person")
                    }
                    IconButton(onClick = onDeletePerson) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Person", tint = XpendColors.Danger)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    XpendCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    Button(
                                        onClick = { showSettleConfirm = true },
                                        shape = RoundedCornerShape(20.dp)
                                    ) { Text("Settle Up", fontSize = 12.sp) }
                                }
                            }

                            if (netBalance != 0L) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    val digits = person.phone.filter { it.isDigit() }
                                    OutlinedButton(
                                        onClick = {
                                            val encoded = URLEncoder.encode(buildReminderMessage(), "UTF-8")
                                            val url = if (digits.length >= 10) "https://wa.me/$digits?text=$encoded"
                                            else "https://wa.me/?text=$encoded"
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                            }
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { AutoShrinkText("WhatsApp", initialFontSize = 12.sp) }

                                    OutlinedButton(
                                        onClick = {
                                            val smsUri = if (person.phone.isNotBlank()) Uri.parse("smsto:${person.phone}") else Uri.parse("smsto:")
                                            val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                                                putExtra("sms_body", buildReminderMessage())
                                            }
                                            runCatching { context.startActivity(smsIntent) }
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { AutoShrinkText("SMS", initialFontSize = 12.sp) }

                                    OutlinedButton(
                                        onClick = {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, buildReminderMessage())
                                                    },
                                                    "Share Reminder"
                                                )
                                            )
                                        },
                                        shape = RoundedCornerShape(20.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) { AutoShrinkText("Share", initialFontSize = 12.sp) }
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
                        XpendCard(modifier = Modifier.clickable {
                            editingRecord = rec
                            entryDirection = rec.direction
                        }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        XpendPill(text = tag, containerColor = color.copy(alpha = 0.16f), contentColor = color)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${FormatUtils.formatDate(rec.timestamp)} · ${FormatUtils.formatTime(rec.timestamp)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (rec.description.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(rec.description, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    }
                                    rec.dueDateMillis?.let { due ->
                                        Text("Due: ${FormatUtils.formatDate(due)}", fontSize = 11.sp, color = XpendColors.Warning)
                                    }
                                    Text(
                                        "Bal: ${if (balAfter >= 0) "+" else "-"}${FormatUtils.formatCurrency(abs(balAfter))} · Tap to edit",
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

    entryDirection?.let { initialDir ->
        var dir by remember(editingRecord, initialDir) { mutableStateOf(editingRecord?.direction ?: initialDir) }
        var amountText by remember(editingRecord) {
            mutableStateOf(editingRecord?.let { String.format("%.2f", it.amountPaise / 100.0) } ?: "")
        }
        var desc by remember(editingRecord) { mutableStateOf(editingRecord?.description ?: "") }
        var timestamp by remember(editingRecord) { mutableLongStateOf(editingRecord?.timestamp ?: System.currentTimeMillis()) }
        var dueDays by remember(editingRecord) { mutableStateOf<Int?>(null) }

        ModalBottomSheet(
            onDismissRequest = { entryDirection = null; editingRecord = null },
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
                    if (editingRecord != null) "✏️ Edit Entry (${person.name})"
                    else if (dir == SplitDirection.OWES_YOU) "💸 You Gave to ${person.name}"
                    else "💰 You Got from ${person.name}",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (editingRecord != null) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SplitDirection.entries.forEach { d ->
                            FilterChip(selected = dir == d, onClick = { dir = d }, label = { Text(d.name.replace("_", " "), fontSize = 11.sp) })
                        }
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
                Text("DATE & TIME", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DateTimePickerRow(timestampMillis = timestamp, onTimestampChange = { timestamp = it })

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
                            val nextDue = dueDays?.let { timestamp + it * 24L * 60 * 60 * 1000 } ?: editingRecord?.dueDateMillis
                            onSaveRecord(
                                (editingRecord ?: SplitRecordEntity(
                                    personId = person.id,
                                    amountPaise = paise,
                                    direction = dir,
                                    description = desc.trim()
                                )).copy(
                                    amountPaise = paise,
                                    direction = dir,
                                    description = desc.trim(),
                                    timestamp = timestamp,
                                    dueDateMillis = nextDue
                                )
                            )
                        }
                        entryDirection = null
                        editingRecord = null
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Entry", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showTrashRestoreSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTrashRestoreSheet = false },
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("🗑️ Deleted Entries (${person.name})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                trashedForPerson.forEach { rec ->
                    XpendCard {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${rec.direction.name.replace("_", " ")} · ${FormatUtils.formatCurrency(rec.amountPaise)}", fontWeight = FontWeight.SemiBold)
                                Text(rec.description.ifBlank { FormatUtils.formatDate(rec.timestamp) }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Button(onClick = { onRestoreRecord(rec) }) { Text("Restore ↺", fontSize = 12.sp) }
                        }
                    }
                }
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
                onSaveRecord(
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
            title = "Move Entry to Trash?",
            message = "Move ${FormatUtils.formatCurrency(rec.amountPaise)} (${rec.description.ifBlank { rec.direction.name }}) to 30-day Trash?",
            confirmLabel = "Move to Trash",
            onDismiss = { pendingDeleteRecord = null },
            onConfirm = { onDeleteRecord(rec) }
        )
    }
}
