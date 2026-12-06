package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DirectoryProfile
import com.example.data.model.UiState
import com.example.ui.components.AvatarView
import com.example.util.BartaStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatScreen(
    strings: BartaStrings,
    currentUserId: String,
    directoryState: UiState<List<DirectoryProfile>>,
    isDialingLookup: Boolean,
    onBack: () -> Unit,
    onContactClick: (DirectoryProfile) -> Unit,
    onStartDirectChat: (DirectoryProfile) -> Unit,
    onLookupByPhoneOrId: (String) -> Unit,
    onCreateGroupChat: (String, List<DirectoryProfile>) -> Unit
) {
    var isGroupMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var groupTitle by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf(setOf<String>()) }

    val contacts = remember(directoryState, currentUserId, searchQuery) {
        val list = (directoryState as? UiState.Success)?.data.orEmpty()
            .filter { it.userId != currentUserId }
        if (searchQuery.isBlank()) list
        else list.filter {
            it.displayName.contains(searchQuery, ignoreCase = true) ||
                it.handle.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isGroupMode) strings.newGroup else strings.newChat,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("new_chat_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = !isGroupMode,
                    onClick = { isGroupMode = false },
                    label = { Text(strings.newChat) },
                    leadingIcon = { Icon(Icons.Filled.PersonAdd, contentDescription = null) },
                    modifier = Modifier.testTag("mode_direct_chip")
                )
                FilterChip(
                    selected = isGroupMode,
                    onClick = { isGroupMode = true },
                    label = { Text(strings.newGroup) },
                    leadingIcon = { Icon(Icons.Filled.GroupAdd, contentDescription = null) },
                    modifier = Modifier.testTag("mode_group_chip")
                )
            }

            if (isGroupMode) {
                OutlinedTextField(
                    value = groupTitle,
                    onValueChange = { groupTitle = it.take(80) },
                    label = { Text(strings.groupNameHint) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("group_title_input")
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search name, phone number, or @unique_id...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("contact_search_input")
            )

            if (!isGroupMode && searchQuery.trim().length >= 3) {
                Button(
                    onClick = { onLookupByPhoneOrId(searchQuery) },
                    enabled = !isDialingLookup,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .testTag("lookup_phone_id_button")
                ) {
                    Text("Find & Message \"${searchQuery.trim()}\" by Phone / @ID")
                }
            }

            if (contacts.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No name match in list. Tap \"Find & Message\" above to look up by exact phone number or @unique_id."
                        } else {
                            "No other contacts found yet. Sign in with another Google account on a second device or emulator to start messaging!"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) {
                    items(contacts, key = { it.userId }) { contact ->
                        val isSelected = contact.userId in selectedUids
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isGroupMode) {
                                        selectedUids = if (isSelected) selectedUids - contact.userId
                                        else selectedUids + contact.userId
                                    } else {
                                        onContactClick(contact)
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("contact_row_${contact.userId}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarView(
                                name = contact.displayName,
                                avatarData = contact.avatarData,
                                size = 48.dp,
                                isOnline = contact.onlineStatus == "online"
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = contact.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = contact.bio.ifBlank { "@${contact.handle}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isGroupMode) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Filled.CheckCircle
                                    else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = if (isSelected) "Selected" else "Not selected",
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isGroupMode) {
                Button(
                    onClick = {
                        val chosen = contacts.filter { it.userId in selectedUids }
                        onCreateGroupChat(groupTitle, chosen)
                    },
                    enabled = groupTitle.isNotBlank() && selectedUids.isNotEmpty(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(52.dp)
                        .testTag("create_group_button")
                ) {
                    Text("${strings.createGroup} (${selectedUids.size})")
                }
            }
        }
    }
}
