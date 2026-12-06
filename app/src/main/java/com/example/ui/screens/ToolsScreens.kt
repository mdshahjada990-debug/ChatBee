package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DirectoryProfile
import com.example.data.model.UiState
import com.example.ui.components.formatTimestampShort
import com.example.ui.viewmodel.SocialAiToolsViewModel
import com.example.util.BartaStrings
import com.example.util.MediaUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileVaultScreen(
    strings: BartaStrings,
    toolsViewModel: SocialAiToolsViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val vaultState by toolsViewModel.vaultState.collectAsStateWithLifecycle()
    val vaultProgress by toolsViewModel.vaultProgress.collectAsStateWithLifecycle()

    var showNoteDialog by remember { mutableStateOf(false) }
    var decryptedNote by remember { mutableStateOf<Pair<String, String>?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            toolsViewModel.addVaultFile(uri)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.fileVault) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vault_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (vaultProgress != null) {
                LinearProgressIndicator(
                    progress = { (vaultProgress ?: 0f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vault_add_file_button")
                ) {
                    Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lock Any File")
                }
                OutlinedButton(
                    onClick = { showNoteDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vault_add_note_button")
                ) {
                    Icon(Icons.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Secret Note")
                }
            }

            when (val st = vaultState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> Text(st.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                is UiState.Success -> {
                    if (st.data.isEmpty()) {
                        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "Your personal AES-256 encrypted File Vault is empty. Upload documents, photos, or secret notes.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(st.data, key = { it.id }) { item ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            toolsViewModel.openVaultItem(
                                                item = item,
                                                onNoteDecrypted = { t, body -> decryptedNote = t to body },
                                                onFileReady = { file -> MediaUtils.openOrShareFile(context, file, item.mimeType) }
                                            )
                                        }
                                        .testTag("vault_item_${item.id}")
                                ) {
                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (item.itemType == "note") Icons.Filled.Lock else Icons.AutoMirrored.Filled.InsertDriveFile,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = if (item.itemType == "note") "Encrypted Note • ${formatTimestampShort(item.createdAt)}"
                                                else "${MediaUtils.formatFileSize(item.sizeBytes)} • ${formatTimestampShort(item.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { toolsViewModel.deleteVaultItem(item.id) }) {
                                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete vault item", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("New Encrypted Vault Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, label = { Text("Title") })
                    OutlinedTextField(value = body, onValueChange = { body = it.take(4000) }, label = { Text("Secret Content") }, minLines = 3)
                }
            },
            confirmButton = {
                Button(enabled = title.isNotBlank() && body.isNotBlank(), onClick = {
                    toolsViewModel.addVaultNote(title, body)
                    showNoteDialog = false
                }) { Text("Encrypt & Save") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }

    val noteOpen = decryptedNote
    if (noteOpen != null) {
        AlertDialog(
            onDismissRequest = { decryptedNote = null },
            title = { Text(noteOpen.first) },
            text = { Text(noteOpen.second) },
            confirmButton = { TextButton(onClick = { decryptedNote = null }) { Text("Close") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatBeePayScreen(
    strings: BartaStrings,
    contacts: List<DirectoryProfile>,
    toolsViewModel: SocialAiToolsViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val ledgerState by toolsViewModel.payLedgerState.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.chatBeePay) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pay_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Payment Request & Split Ledger", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Live bank, card, or MFS money transfers require central bank PSP/EMI licensing and an authorized payment gateway partner. Track verified IOU payment requests & shared bill splits here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Button(
                    onClick = { showCreateDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("new_pay_entry_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Record Request / Split Bill (BDT ৳)")
                }
            }

            when (val st = ledgerState) {
                is UiState.Loading -> item { CircularProgressIndicator() }
                is UiState.Error -> item { Text(st.message, color = MaterialTheme.colorScheme.error) }
                is UiState.Success -> {
                    if (st.data.isEmpty()) {
                        item {
                            Text(
                                "No payment requests or bill splits recorded yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(st.data, key = { it.id }) { entry ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${entry.counterpartyName} • ৳${"%.2f".format(entry.amountBdt)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${entry.direction} • ${entry.status.uppercase()} ${if (entry.note.isNotBlank()) "• ${entry.note}" else ""}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (entry.status == "pending") {
                                        IconButton(onClick = { toolsViewModel.updatePayLedgerStatus(entry.id, "settled") }) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = "Mark settled", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var selectedContact by remember { mutableStateOf(contacts.firstOrNull()) }
        var customName by remember { mutableStateOf(contacts.firstOrNull()?.displayName ?: "") }
        var amountText by remember { mutableStateOf("") }
        var direction by remember { mutableStateOf("request_in") }
        var note by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Payment Request / Split") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (contacts.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            contacts.take(3).forEach { c ->
                                FilterChip(
                                    selected = selectedContact?.userId == c.userId,
                                    onClick = { selectedContact = c; customName = c.displayName },
                                    label = { Text(c.displayName, maxLines = 1) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = customName, onValueChange = { customName = it.take(60) }, label = { Text("Contact Name") })
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' }.take(10) },
                        label = { Text("Amount (BDT ৳)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("request_in" to "Request", "split_note" to "Split Bill", "request_out" to "Owe").forEach { (k, lbl) ->
                            FilterChip(selected = direction == k, onClick = { direction = k }, label = { Text(lbl) })
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it.take(120) }, label = { Text("Reference / Note") })
                }
            },
            confirmButton = {
                val amount = amountText.toDoubleOrNull() ?: 0.0
                Button(
                    enabled = customName.isNotBlank() && amount > 0.0,
                    onClick = {
                        toolsViewModel.addPayLedgerEntry(
                            counterpartyUid = selectedContact?.userId ?: "manual",
                            counterpartyName = customName,
                            amountBdt = amount,
                            direction = direction,
                            note = note
                        )
                        showCreateDialog = false
                    }
                ) { Text("Save Entry") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledMessagesScreen(
    strings: BartaStrings,
    toolsViewModel: SocialAiToolsViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scheduledState by toolsViewModel.scheduledState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.scheduledMessages) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("scheduler_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when (val st = scheduledState) {
            is UiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            is UiState.Error -> Text(st.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(padding).padding(16.dp))
            is UiState.Success -> {
                if (st.data.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No scheduled messages. Schedule a message from any chat's attachment menu!", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(st.data, key = { it.id }) { sched ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.ScheduleSend, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("To: ${sched.recipientName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${sched.status.uppercase()} • Scheduled ${formatTimestampShort(sched.scheduledFor)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (sched.status == "pending") {
                                        TextButton(onClick = { toolsViewModel.cancelScheduledMessage(sched.id) }) {
                                            Text("Cancel", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
