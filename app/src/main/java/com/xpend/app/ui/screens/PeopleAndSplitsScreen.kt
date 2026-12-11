package com.xpend.app.ui.screens

import android.provider.ContactsContract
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xpend.app.data.db.PersonEntity
import com.xpend.app.data.db.SplitDirection
import com.xpend.app.data.db.SplitRecordEntity
import com.xpend.app.ui.XpendViewModel
import com.xpend.app.ui.components.XpendCard
import com.xpend.app.ui.components.XpendPill
import com.xpend.app.ui.theme.XpendColors
import com.xpend.app.util.FormatUtils
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleAndSplitsScreen(vm: XpendViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val people by vm.people.collectAsState()
    val splits by vm.splitRecords.collectAsState()

    var showAddPerson by remember { mutableStateOf(false) }
    var selectedPersonForSplit by remember { mutableStateOf<PersonEntity?>(null) }
    var pendingDeletePerson by remember { mutableStateOf<PersonEntity?>(null) }
    var pendingDeleteSplit by remember { mutableStateOf<SplitRecordEntity?>(null) }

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

    val totalOwedToYou = balancesByPerson.values.filter { it.first > 0 }.sumOf { it.first }
    val totalYouOwe = balancesByPerson.values.filter { it.first < 0 }.sumOf { abs(it.first) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Column {
                Text("XPEND · SPLITS & DEBTS", fontSize = 10.sp, letterSpacing = 1.sp, color = XpendColors.AccentViolet, fontWeight = FontWeight.Bold)
                Text("🤝 People & Splits", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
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
                            Text("OWED TO YOU", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.formatCompactCurrency(totalOwedToYou), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = XpendColors.Positive)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("YOU OWE", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                FormatUtils.formatCompactCurrency(totalYouOwe),
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (totalYouOwe > 0) XpendColors.Warning else MaterialTheme.colorScheme.onSurface
                            )
                        }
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
                        Text("Add manually", maxLines = 1)
                    }
                }
            }

            items(people, key = { it.id }) { person ->
                val (net, count) = balancesByPerson[person.id] ?: (0L to 0)
                val initials = person.name.trim().split(" ").take(2)
                    .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifBlank { "👤" }
                val accent = when {
                    net > 0 -> XpendColors.Positive
                    net < 0 -> XpendColors.Warning
                    else -> XpendColors.AccentViolet
                }
                XpendCard(modifier = Modifier.clickable { selectedPersonForSplit = person }) {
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
                                net > 0 -> "owes you · $count record(s)"
                                net < 0 -> "you owe · $count record(s)"
                                else -> "settled · $count record(s)"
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
                            Text("Tap to record", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { pendingDeletePerson = person }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            item {
                XpendCard {
                    Text(
                        "🛡️ Importing uses Android's contact picker: Xpend sees only the person you pick, never your address book, and sends none of it anywhere.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("👤 Add Person", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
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

    selectedPersonForSplit?.let { person ->
        var direction by remember { mutableStateOf(SplitDirection.OWES_YOU) }
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        val personSplits = splits.filter { it.personId == person.id }.take(5)

        ModalBottomSheet(
            onDismissRequest = { selectedPersonForSplit = null },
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🤝 Record with ${person.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    XpendPill(text = "SPLIT / DEBT", containerColor = XpendColors.AccentViolet.copy(alpha = 0.16f), contentColor = XpendColors.AccentViolet)
                }

                Text("TYPE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SplitDirection.entries.forEach { d ->
                        val label = when (d) {
                            SplitDirection.OWES_YOU -> "💸 They owe you"
                            SplitDirection.YOU_OWE -> "🙋 You owe them"
                            SplitDirection.SETTLEMENT_IN -> "✅ Paid you back"
                            SplitDirection.SETTLEMENT_OUT -> "💳 You paid back"
                        }
                        FilterChip(
                            selected = direction == d,
                            onClick = { direction = d },
                            label = { Text(label) }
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
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Reason (e.g. Team dinner, Cab)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (personSplits.isNotEmpty()) {
                    Text("RECENT HISTORY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    personSplits.forEach { rec ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${rec.description.ifBlank { rec.direction.name.replace("_", " ") }} · ${FormatUtils.formatShortDate(rec.timestamp)}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Text(FormatUtils.formatCurrency(rec.amountPaise), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            IconButton(
                                onClick = { pendingDeleteSplit = rec },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete record", modifier = Modifier.size(15.dp), tint = XpendColors.Danger)
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        val paise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (paise > 0L) {
                            vm.saveSplitRecord(
                                SplitRecordEntity(
                                    personId = person.id,
                                    amountPaise = paise,
                                    direction = direction,
                                    description = desc.trim()
                                )
                            )
                        }
                        selectedPersonForSplit = null
                    },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(25.dp)
                ) { Text("Save Record", fontWeight = FontWeight.Bold) }
            }
        }
    }

    pendingDeletePerson?.let { person ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Remove ${person.name}?",
            message = "This will also remove all split/debt records with ${person.name} and update your Net Worth.",
            confirmLabel = "Remove",
            onDismiss = { pendingDeletePerson = null },
            onConfirm = { vm.deletePerson(person) }
        )
    }

    pendingDeleteSplit?.let { rec ->
        com.xpend.app.ui.components.ConfirmDeleteSheet(
            title = "Delete Split Record?",
            message = "Remove ${FormatUtils.formatCurrency(rec.amountPaise)} (${rec.description.ifBlank { rec.direction.name }})?",
            onDismiss = { pendingDeleteSplit = null },
            onConfirm = { vm.deleteSplitRecord(rec) }
        )
    }
}
