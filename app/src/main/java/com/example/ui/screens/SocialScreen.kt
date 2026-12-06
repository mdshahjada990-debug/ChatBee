package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BroadcastChannel
import com.example.data.model.Community
import com.example.data.model.DirectoryProfile
import com.example.data.model.StatusStory
import com.example.data.model.UiState
import com.example.ui.components.AvatarView
import com.example.ui.components.formatTimestampShort
import com.example.ui.viewmodel.SocialAiToolsViewModel
import com.example.util.BartaStrings
import com.example.util.MediaUtils

@Composable
fun SocialScreen(
    strings: BartaStrings,
    currentUserId: String,
    myProfile: DirectoryProfile?,
    directoryState: UiState<List<DirectoryProfile>>,
    toolsViewModel: SocialAiToolsViewModel,
    onToggleFollowUser: (String, Boolean) -> Unit,
    onContactClick: (DirectoryProfile) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf("statuses") }
    val statusesState by toolsViewModel.statusesState.collectAsStateWithLifecycle()
    val channelsState by toolsViewModel.channelsState.collectAsStateWithLifecycle()
    val communitiesState by toolsViewModel.communitiesState.collectAsStateWithLifecycle()

    val directoryList = remember(directoryState, currentUserId) {
        (directoryState as? UiState.Success)?.data.orEmpty().filter { it.userId != currentUserId }
    }
    val directoryMap = remember(directoryState) {
        (directoryState as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
    }
    val authorProfile = myProfile ?: DirectoryProfile(userId = currentUserId, displayName = "ChatBee User")
    val followingSet = remember(myProfile) { myProfile?.followingUids?.toSet().orEmpty() }

    var showTextStatusDialog by remember { mutableStateOf(false) }
    var activeViewerStatusId by remember { mutableStateOf<String?>(null) }
    var pendingMediaUri by remember { mutableStateOf<Uri?>(null) }
    var showCreateChannelDialog by remember { mutableStateOf(false) }
    var activeChannel by remember { mutableStateOf<BroadcastChannel?>(null) }
    var showCreateCommunityDialog by remember { mutableStateOf(false) }
    var activeCommunity by remember { mutableStateOf<Community?>(null) }

    val statusMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) pendingMediaUri = uri
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "statuses" to strings.statuses,
                "channels" to strings.channels,
                "communities" to strings.communities,
                "friends" to strings.friends
            ).forEach { (key, label) ->
                FilterChip(
                    selected = selectedSubTab == key,
                    onClick = { selectedSubTab = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("social_tab_$key")
                )
            }
        }

        when (selectedSubTab) {
            "statuses" -> {
                val nowMs = System.currentTimeMillis()
                val visibleStatuses = remember(statusesState, currentUserId, directoryMap) {
                    (statusesState as? UiState.Success)?.data.orEmpty().filter { st ->
                        val notExpired = (st.expiresAt?.toDate()?.time ?: (nowMs + 10_000L)) > nowMs
                        if (!notExpired) return@filter false
                        if (st.userId == currentUserId) return@filter true
                        when (st.privacyMode) {
                            "only" -> currentUserId in st.allowedUids
                            "except" -> currentUserId !in st.excludedUids
                            "followers" -> currentUserId in (directoryMap[st.userId]?.followingUids.orEmpty()) ||
                                st.userId in followingSet
                            else -> true
                        }
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showTextStatusDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("create_text_status_button")
                            ) {
                                Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Text Story")
                            }
                            OutlinedButton(
                                onClick = {
                                    statusMediaPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("create_media_status_button")
                            ) {
                                Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Photo / Video")
                            }
                        }
                    }
                    if (statusesState is UiState.Loading) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (visibleStatuses.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "No active 24h stories right now. Share one with text, photo, or video!",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(visibleStatuses, key = { it.id }) { status ->
                            val isLiked = currentUserId in status.likedByUids
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .clickable { activeViewerStatusId = status.id }
                                    .testTag("status_card_${status.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AvatarView(name = status.authorName, avatarData = status.authorAvatar, size = 42.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(status.authorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = "${formatTimestampShort(status.createdAt)} • Privacy: ${status.privacyMode}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(
                                            onClick = { toolsViewModel.toggleStatusLike(status) },
                                            modifier = Modifier.testTag("like_status_${status.id}")
                                        ) {
                                            Icon(
                                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                contentDescription = "Like status",
                                                tint = if (isLiked) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text("${status.likedByUids.size}", style = MaterialTheme.typography.labelMedium)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (status.statusType == "text") {
                                        val bgColor = runCatching { Color(status.bgColorHex.toColorInt()) }.getOrElse { Color(0xFF1D4ED8) }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(110.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(bgColor)
                                                .padding(14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = status.textContent,
                                                color = Color.White,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        val bmp = remember(status.mediaData) { status.mediaData?.let { MediaUtils.decodeBase64Bitmap(it) } }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "Status media",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(160.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            )
                                        }
                                        if (status.textContent.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(status.textContent, style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Tap to view & comment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            "channels" -> {
                val channels = (channelsState as? UiState.Success)?.data.orEmpty()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = { showCreateChannelDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_channel_button")
                        ) {
                            Icon(Icons.Filled.Campaign, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Public Channel")
                        }
                    }
                    items(channels, key = { it.id }) { ch ->
                        val isFollowing = currentUserId in ch.followerUids
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { activeChannel = ch }
                                .testTag("channel_card_${ch.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape, modifier = Modifier.size(46.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(ch.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                    Text("${ch.followerUids.size} followers • by ${ch.ownerName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                OutlinedButton(onClick = { toolsViewModel.toggleFollowChannel(ch) }) {
                                    Text(if (isFollowing) "Following" else "Follow")
                                }
                            }
                        }
                    }
                }
            }

            "communities" -> {
                val communities = (communitiesState as? UiState.Success)?.data.orEmpty()
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Button(
                            onClick = { showCreateCommunityDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("create_community_button")
                        ) {
                            Icon(Icons.Filled.Groups, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Community")
                        }
                    }
                    items(communities, key = { it.id }) { comm ->
                        val isMember = currentUserId in comm.memberUids
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { activeCommunity = comm }
                                .testTag("community_card_${comm.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape, modifier = Modifier.size(46.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Filled.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(comm.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(comm.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                                    Text("${comm.category} • ${comm.memberUids.size} members", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                OutlinedButton(onClick = { toolsViewModel.toggleJoinCommunity(comm) }) {
                                    Text(if (isMember) "Joined" else "Join")
                                }
                            }
                        }
                    }
                }
            }

            "friends" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(directoryList, key = { it.userId }) { user ->
                        val isFollowing = user.userId in followingSet
                        val coverBmp = remember(user.coverPhotoData) {
                            if (user.coverPhotoData.isNotBlank()) MediaUtils.decodeBase64Bitmap(user.coverPhotoData) else null
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onContactClick(user) }
                                .testTag("social_person_${user.userId}")
                        ) {
                            Column {
                                if (coverBmp != null) {
                                    Image(
                                        bitmap = coverBmp.asImageBitmap(),
                                        contentDescription = "${user.displayName} cover",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(74.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarView(
                                        name = user.displayName,
                                        avatarData = user.avatarData,
                                        size = 48.dp,
                                        isOnline = user.onlineStatus == "online" && currentUserId !in user.lastSeenHiddenFromUids
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(user.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("@${user.handle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        if (user.bio.isNotBlank()) {
                                            Text(user.bio, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { onToggleFollowUser(user.userId, isFollowing) },
                                        modifier = Modifier.testTag("follow_btn_${user.userId}")
                                    ) {
                                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isFollowing) "Following" else "Add Friend")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Text Status Dialog
    if (showTextStatusDialog) {
        var text by remember { mutableStateOf("") }
        var selectedHex by remember { mutableStateOf("#1D4ED8") }
        var privacy by remember { mutableStateOf("all") }
        val selectedTargets = remember { mutableStateListOf<String>() }

        AlertDialog(
            onDismissRequest = { showTextStatusDialog = false },
            title = { Text("Share 24h Text Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(300) },
                        label = { Text("What's on your mind?") },
                        maxLines = 4
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("#1D4ED8", "#047857", "#7C3AED", "#BE123C", "#111827").forEach { hex ->
                            Surface(
                                color = Color(hex.toColorInt()),
                                shape = CircleShape,
                                border = if (selectedHex == hex) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedHex = hex }
                            ) {}
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        listOf("all" to "Everyone", "followers" to "Friends", "except" to "Except...", "only" to "Only...").forEach { (k, lbl) ->
                            FilterChip(
                                selected = privacy == k,
                                onClick = { privacy = k },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                    if (privacy == "except" || privacy == "only") {
                        Column(modifier = Modifier.height(110.dp).padding(vertical = 4.dp)) {
                            directoryList.take(4).forEach { person ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable {
                                        if (person.userId in selectedTargets) selectedTargets.remove(person.userId)
                                        else selectedTargets.add(person.userId)
                                    }
                                ) {
                                    Checkbox(
                                        checked = person.userId in selectedTargets,
                                        onCheckedChange = {
                                            if (it) selectedTargets.add(person.userId) else selectedTargets.remove(person.userId)
                                        }
                                    )
                                    Text(person.displayName, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = text.isNotBlank(),
                    onClick = {
                        toolsViewModel.postTextStatus(authorProfile, text, selectedHex, privacy, selectedTargets.toList())
                        showTextStatusDialog = false
                    }
                ) { Text("Post 24h") }
            },
            dismissButton = { TextButton(onClick = { showTextStatusDialog = false }) { Text("Cancel") } }
        )
    }

    // Media Status Caption Dialog
    val pickedMediaUri = pendingMediaUri
    if (pickedMediaUri != null) {
        var caption by remember { mutableStateOf("") }
        var privacy by remember { mutableStateOf("all") }
        AlertDialog(
            onDismissRequest = { pendingMediaUri = null },
            title = { Text("Post Photo / Video Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(200) },
                        label = { Text("Caption (optional)") }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("all" to "Everyone", "followers" to "Friends Only").forEach { (k, lbl) ->
                            FilterChip(selected = privacy == k, onClick = { privacy = k }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    toolsViewModel.postMediaStatus(authorProfile, pickedMediaUri, caption, privacy)
                    pendingMediaUri = null
                }) { Text("Share 24h") }
            },
            dismissButton = { TextButton(onClick = { pendingMediaUri = null }) { Text("Cancel") } }
        )
    }

    // Status Viewer + Like + Comments Dialog
    val viewerStatus = remember(activeViewerStatusId, statusesState) {
        (statusesState as? UiState.Success)?.data?.firstOrNull { it.id == activeViewerStatusId }
    }
    if (viewerStatus != null) {
        val comments by remember(viewerStatus.id) {
            toolsViewModel.observeStatusComments(viewerStatus.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        var commentInput by remember { mutableStateOf("") }
        val isLiked = currentUserId in viewerStatus.likedByUids

        AlertDialog(
            onDismissRequest = { activeViewerStatusId = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AvatarView(name = viewerStatus.authorName, avatarData = viewerStatus.authorAvatar, size = 34.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(viewerStatus.authorName, style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (viewerStatus.statusType == "text") {
                        val bg = runCatching { Color(viewerStatus.bgColorHex.toColorInt()) }.getOrElse { Color(0xFF1D4ED8) }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(bg)
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(viewerStatus.textContent, color = Color.White, style = MaterialTheme.typography.titleMedium)
                        }
                    } else {
                        val bmp = remember(viewerStatus.mediaData) { viewerStatus.mediaData?.let { MediaUtils.decodeBase64Bitmap(it) } }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Story photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        if (viewerStatus.textContent.isNotBlank()) Text(viewerStatus.textContent)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { toolsViewModel.toggleStatusLike(viewerStatus) }) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "Like",
                                tint = if (isLiked) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("${viewerStatus.likedByUids.size} Likes")
                        }
                    }

                    Text("Comments (${comments.size})", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        comments.takeLast(5).forEach { c ->
                            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Text(c.authorName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                    Text(c.text, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = commentInput,
                            onValueChange = { commentInput = it.take(240) },
                            placeholder = { Text("Add comment...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            enabled = commentInput.isNotBlank(),
                            onClick = {
                                toolsViewModel.commentOnStatus(viewerStatus.id, authorProfile.displayName, commentInput)
                                commentInput = ""
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send comment")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeViewerStatusId = null }) { Text("Close") } }
        )
    }

    // Create Channel Dialog
    if (showCreateChannelDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateChannelDialog = false },
            title = { Text("Create Public Channel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Channel Name") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it.take(180) }, label = { Text("Description") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        toolsViewModel.createChannel(authorProfile, name, desc)
                        showCreateChannelDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateChannelDialog = false }) { Text("Cancel") } }
        )
    }

    // Channel Feed Dialog
    val channelOpen = activeChannel
    if (channelOpen != null) {
        val posts by remember(channelOpen.id) {
            toolsViewModel.observeChannelPosts(channelOpen.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        var postInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeChannel = null },
            title = { Text(channelOpen.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(channelOpen.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (channelOpen.ownerId == currentUserId) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = postInput,
                                onValueChange = { postInput = it.take(1000) },
                                placeholder = { Text("Broadcast update...") },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                enabled = postInput.isNotBlank(),
                                onClick = {
                                    toolsViewModel.publishChannelPost(channelOpen.id, postInput)
                                    postInput = ""
                                }
                            ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Publish") }
                        }
                    }
                    posts.take(8).forEach { post ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(post.text, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("👍", "❤️", "🔥").forEach { emoji ->
                                        val count = post.reactions.values.count { it == emoji }
                                        Surface(
                                            color = if (post.reactions[currentUserId] == emoji) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            shape = RoundedCornerShape(50),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { toolsViewModel.reactChannelPost(channelOpen.id, post, emoji) }
                                        ) {
                                            Text(
                                                text = if (count > 0) "$emoji $count" else emoji,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeChannel = null }) { Text("Close") } }
        )
    }

    // Create Community Dialog
    if (showCreateCommunityDialog) {
        var name by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Tech") }
        AlertDialog(
            onDismissRequest = { showCreateCommunityDialog = false },
            title = { Text("Create Community") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, label = { Text("Community Name") })
                    OutlinedTextField(value = desc, onValueChange = { desc = it.take(180) }, label = { Text("About") }, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Tech", "Study", "Local", "Gaming").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = name.isNotBlank(), onClick = {
                    toolsViewModel.createCommunity(authorProfile, name, desc, category)
                    showCreateCommunityDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateCommunityDialog = false }) { Text("Cancel") } }
        )
    }

    // Community Discussions Dialog
    val commOpen = activeCommunity
    if (commOpen != null) {
        val topics by remember(commOpen.id) {
            toolsViewModel.observeCommunityTopics(commOpen.id)
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        var topicTitle by remember { mutableStateOf("") }
        var topicBody by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { activeCommunity = null },
            title = { Text(commOpen.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${commOpen.category} • ${commOpen.memberUids.size} members", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = topicTitle, onValueChange = { topicTitle = it.take(80) }, label = { Text("Topic Title") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = topicBody, onValueChange = { topicBody = it.take(300) }, label = { Text("Discussion...") }, modifier = Modifier.weight(1f))
                        IconButton(
                            enabled = topicTitle.isNotBlank() || topicBody.isNotBlank(),
                            onClick = {
                                toolsViewModel.postCommunityTopic(
                                    commOpen.id,
                                    authorProfile.displayName,
                                    topicTitle.ifBlank { "Discussion" },
                                    topicBody
                                )
                                topicTitle = ""
                                topicBody = ""
                            }
                        ) { Icon(Icons.Filled.Forum, contentDescription = "Post topic") }
                    }
                    topics.take(6).forEach { topic ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Text(topic.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text(topic.body, style = MaterialTheme.typography.bodySmall)
                                Text("by ${topic.authorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { activeCommunity = null }) { Text("Close") } }
        )
    }
}
