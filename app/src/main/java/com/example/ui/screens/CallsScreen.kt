package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CallSession
import com.example.data.model.DirectoryProfile
import com.example.data.model.UiState
import com.example.ui.components.AvatarView
import com.example.ui.components.formatTimestampShort
import com.example.util.BartaStrings

@Composable
fun CallsScreen(
    strings: BartaStrings,
    currentUserId: String,
    callsState: UiState<List<CallSession>>,
    directoryState: UiState<List<DirectoryProfile>>,
    isDialingLookup: Boolean,
    onContactClick: (DirectoryProfile) -> Unit,
    onCallContact: (DirectoryProfile, String) -> Unit,
    onDialPhoneOrId: (String, String) -> Unit,
    onDeleteCall: (String) -> Unit,
    onClearCallHistory: (List<String>) -> Unit,
    onStartGroupVideoCall: (String, List<DirectoryProfile>) -> Unit,
    modifier: Modifier = Modifier
) {
    val directoryMap = remember(directoryState) {
        (directoryState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }
    val contacts = remember(directoryState, currentUserId) {
        (directoryState as? UiState.Success)?.data.orEmpty().filter { it.userId != currentUserId }
    }

    var dialInput by rememberSaveable { mutableStateOf("") }
    var showKeypad by rememberSaveable { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showGroupCallDialog by remember { mutableStateOf(false) }

    when (callsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(callsState.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is UiState.Success -> {
            val visibleCalls = remember(callsState.data, currentUserId) {
                callsState.data.filter { currentUserId !in it.deletedByUids }
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Phone,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = strings.dialTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(
                                    onClick = { showKeypad = !showKeypad },
                                    modifier = Modifier.testTag("toggle_dialpad_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Dialpad,
                                        contentDescription = "Toggle Dialpad",
                                        tint = if (showKeypad) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = dialInput,
                                onValueChange = { dialInput = it.take(36) },
                                placeholder = { Text(strings.dialNumberHint) },
                                singleLine = true,
                                trailingIcon = {
                                    if (dialInput.isNotEmpty()) {
                                        IconButton(onClick = { dialInput = dialInput.dropLast(1) }) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Backspace"
                                            )
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dial_number_input")
                            )

                            if (showKeypad) {
                                val padRows = listOf(
                                    listOf("1", "2", "3"),
                                    listOf("4", "5", "6"),
                                    listOf("7", "8", "9"),
                                    listOf("+", "0", "@")
                                )
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    for (row in padRows) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            for (digit in row) {
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                    shape = RoundedCornerShape(14.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            if (dialInput.length < 36) dialInput += digit
                                                        }
                                                        .testTag("dialpad_key_$digit")
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            text = digit,
                                                            style = MaterialTheme.typography.titleMedium,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { onDialPhoneOrId(dialInput, "voice") },
                                    enabled = dialInput.isNotBlank() && !isDialingLookup,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dial_voice_button")
                                ) {
                                    if (isDialingLookup) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.voiceCall)
                                    }
                                }

                                FilledTonalButton(
                                    onClick = { onDialPhoneOrId(dialInput, "video") },
                                    enabled = dialInput.isNotBlank() && !isDialingLookup,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("dial_video_button")
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.videoCall)
                                }
                            }

                            if (contacts.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showGroupCallDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("start_group_video_call_button")
                                ) {
                                    Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.groupVideoCall)
                                }
                            }
                        }
                    }
                }

                if (visibleCalls.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = CircleShape,
                                    modifier = Modifier.size(56.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Call,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = strings.noCallsYet,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Recent Encrypted Calls (${visibleCalls.size})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier.testTag("clear_call_history_button")
                            ) {
                                Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.clearCallHistory, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    items(visibleCalls, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == currentUserId
                        val peerUid = if (isOutgoing) call.calleeId else call.callerId
                        val peer = directoryMap[peerUid]
                        val peerName = if (call.isGroupCall) {
                            call.calleeName.ifBlank { "Group Call" }
                        } else {
                            peer?.displayName ?: if (isOutgoing) call.calleeName else call.callerName
                        }
                        val peerOnline = peer != null &&
                            peer.onlineStatus == "online" &&
                            currentUserId !in peer.lastSeenHiddenFromUids

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (!call.isGroupCall && peer != null) onContactClick(peer)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("call_history_${call.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                name = peerName,
                                avatarData = peer?.avatarData ?: call.callerAvatar,
                                size = 48.dp,
                                isOnline = peerOnline,
                                isGroup = call.isGroupCall
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = peerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isOutgoing) Icons.AutoMirrored.Filled.CallMade
                                        else Icons.AutoMirrored.Filled.CallReceived,
                                        contentDescription = null,
                                        tint = if (call.status == "declined" || call.status == "missed") {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.primary
                                        },
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${call.callType.replaceFirstChar { it.uppercase() }} • ${call.status} • ${formatTimestampShort(call.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!call.isGroupCall && peer != null) {
                                IconButton(onClick = { onCallContact(peer, call.callType) }) {
                                    Icon(
                                        imageVector = if (call.callType == "video") Icons.Filled.Videocam else Icons.Filled.Call,
                                        contentDescription = "Call back",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onDeleteCall(call.id) },
                                modifier = Modifier.testTag("delete_call_${call.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = strings.deleteCall,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                if (contacts.isNotEmpty()) {
                    item {
                        Text(
                            text = "Start a Voice or Video Call",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                    items(contacts, key = { "call_contact_${it.userId}" }) { contact ->
                        val isOnline = contact.onlineStatus == "online" && currentUserId !in contact.lastSeenHiddenFromUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onContactClick(contact) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("saved_call_contact_${contact.userId}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                name = contact.displayName,
                                avatarData = contact.avatarData,
                                size = 44.dp,
                                isOnline = isOnline
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (isOnline) "Available" else "@${contact.handle}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { onCallContact(contact, "voice") },
                                    modifier = Modifier.testTag("start_voice_${contact.userId}")
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(
                                    onClick = { onCallContact(contact, "video") },
                                    modifier = Modifier.testTag("start_video_${contact.userId}")
                                ) {
                                    Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }

            if (showClearConfirm) {
                AlertDialog(
                    onDismissRequest = { showClearConfirm = false },
                    title = { Text("Clear Call History?") },
                    text = { Text("This will remove all ${visibleCalls.size} call logs from your Call List.") },
                    confirmButton = {
                        Button(onClick = {
                            onClearCallHistory(visibleCalls.map { it.id })
                            showClearConfirm = false
                        }) { Text("Clear All") }
                    },
                    dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
                )
            }
        }
    }

    if (showGroupCallDialog) {
        var title by remember { mutableStateOf("Group Video Call") }
        val selected = remember { mutableStateListOf<DirectoryProfile>() }
        AlertDialog(
            onDismissRequest = { showGroupCallDialog = false },
            title = { Text(strings.groupVideoCall) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it.take(50) }, label = { Text("Call Title") }, singleLine = true)
                    contacts.forEach { person ->
                        val checked = selected.any { it.userId == person.userId }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selected.removeAll { it.userId == person.userId }
                                    else selected.add(person)
                                }
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    if (c) selected.add(person) else selected.removeAll { it.userId == person.userId }
                                }
                            )
                            Text(person.displayName, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selected.isNotEmpty(),
                    onClick = {
                        onStartGroupVideoCall(title.ifBlank { "Group Call" }, selected.toList())
                        showGroupCallDialog = false
                    }
                ) { Text("Start Call (${selected.size})") }
            },
            dismissButton = { TextButton(onClick = { showGroupCallDialog = false }) { Text("Cancel") } }
        )
    }
}
