package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.DirectoryProfile
import com.example.ui.theme.CyanReadTick
import com.example.ui.theme.Emerald40
import com.example.ui.theme.Emerald50
import com.example.ui.theme.SkyTeal
import com.example.util.BartaStrings
import com.example.util.MediaUtils
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun BartaBrandLogo(
    size: Dp = 38.dp,
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(cornerRadius),
        border = BorderStroke(1.dp, Emerald50.copy(alpha = 0.55f)),
        shadowElevation = 4.dp,
        modifier = modifier.size(size)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_barta_logo),
            contentDescription = "ChatBee brand emblem",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun AvatarView(
    name: String,
    avatarData: String,
    size: Dp = 48.dp,
    isOnline: Boolean = false,
    isGroup: Boolean = false,
    modifier: Modifier = Modifier
) {
    val decodedBitmap: Bitmap? = remember(avatarData) {
        if (avatarData.startsWith("data:image") || (avatarData.length > 100 && !avatarData.startsWith("http"))) {
            MediaUtils.decodeBase64Bitmap(avatarData)
        } else null
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(Emerald40, Emerald50.copy(alpha = 0.78f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                decodedBitmap != null -> {
                    Image(
                        bitmap = decodedBitmap.asImageBitmap(),
                        contentDescription = "$name avatar",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                avatarData.startsWith("http") -> {
                    AsyncImage(
                        model = avatarData,
                        contentDescription = "$name avatar",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                isGroup -> {
                    Icon(
                        imageVector = Icons.Filled.Group,
                        contentDescription = name,
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.52f)
                    )
                }
                else -> {
                    val initials = name.trim()
                        .split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .joinToString("") { it.first().uppercase() }
                        .ifBlank { "C" }
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        if (isOnline && !isGroup) {
            Box(
                modifier = Modifier
                    .size(size * 0.28f)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(Emerald50)
                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactQuickActionsSheet(
    contact: DirectoryProfile,
    currentUserId: String,
    strings: BartaStrings,
    isFollowing: Boolean,
    isBlocked: Boolean,
    onDismiss: () -> Unit,
    onMessage: (DirectoryProfile) -> Unit,
    onVoiceCall: (DirectoryProfile) -> Unit,
    onVideoCall: (DirectoryProfile) -> Unit,
    onToggleFollow: (DirectoryProfile) -> Unit,
    onToggleBlock: (DirectoryProfile) -> Unit,
    onReport: (DirectoryProfile, String, String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showReportDialog by remember { mutableStateOf(false) }

    val isVisibleOnline = contact.onlineStatus == "online" &&
        currentUserId !in contact.lastSeenHiddenFromUids
    val coverBmp = remember(contact.coverPhotoData) {
        if (contact.coverPhotoData.isNotBlank()) MediaUtils.decodeBase64Bitmap(contact.coverPhotoData) else null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (coverBmp != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    Image(
                        bitmap = coverBmp.asImageBitmap(),
                        contentDescription = "${contact.displayName} cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            AvatarView(
                name = contact.displayName,
                avatarData = contact.avatarData,
                size = 76.dp,
                isOnline = isVisibleOnline
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = contact.displayName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = "@${contact.handle}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Surface(
                    color = if (isVisibleOnline) {
                        Emerald50.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (isVisibleOnline) "Online" else "Offline",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isVisibleOnline) Emerald50 else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (contact.bio.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = contact.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "End-to-End Encrypted Contact",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ContactActionTile(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    label = "Message",
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    testTag = "contact_action_message",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onMessage(contact)
                    }
                )
                ContactActionTile(
                    icon = Icons.Filled.Call,
                    label = strings.voiceCall,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                    testTag = "contact_action_voice_call",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onVoiceCall(contact)
                    }
                )
                ContactActionTile(
                    icon = Icons.Filled.Videocam,
                    label = strings.videoCall,
                    containerColor = SkyTeal.copy(alpha = 0.20f),
                    contentColor = SkyTeal,
                    testTag = "contact_action_video_call",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onVideoCall(contact)
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Social Follow + Safety Block & Report Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                FilterChip(
                    selected = isFollowing,
                    onClick = { onToggleFollow(contact) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (isFollowing) "Following" else "Follow") },
                    modifier = Modifier.testTag("contact_action_follow")
                )
                FilterChip(
                    selected = isBlocked,
                    onClick = { onToggleBlock(contact) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(if (isBlocked) "Unblock" else "Block") },
                    modifier = Modifier.testTag("contact_action_block")
                )
                FilterChip(
                    selected = false,
                    onClick = { showReportDialog = true },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text("Report") },
                    modifier = Modifier.testTag("contact_action_report")
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showReportDialog) {
        var reason by remember { mutableStateOf("Spam") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report ${contact.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Spam", "Abuse", "Impersonation").forEach { opt ->
                            FilterChip(
                                selected = reason == opt,
                                onClick = { reason = opt },
                                label = { Text(opt) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it.take(300) },
                        label = { Text("Additional details (optional)") },
                        maxLines = 3
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onReport(contact, reason, details)
                    showReportDialog = false
                }) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ContactActionTile(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .height(78.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ReadReceiptIcon(
    isPending: Boolean,
    deliveredCount: Int,
    readCount: Int,
    modifier: Modifier = Modifier
) {
    val (icon, tint, desc) = when {
        isPending -> Triple(Icons.Filled.Schedule, MaterialTheme.colorScheme.onSurfaceVariant, "Pending")
        readCount > 1 -> Triple(Icons.Filled.DoneAll, CyanReadTick, "Read")
        deliveredCount > 1 -> Triple(Icons.Filled.DoneAll, MaterialTheme.colorScheme.onSurfaceVariant, "Delivered")
        else -> Triple(Icons.Filled.Check, MaterialTheme.colorScheme.onSurfaceVariant, "Sent")
    }
    Icon(
        imageVector = icon,
        contentDescription = desc,
        tint = tint,
        modifier = modifier.size(16.dp)
    )
}

@Composable
fun OfflineStatusBanner(
    isOnline: Boolean,
    text: String
) {
    AnimatedVisibility(
        visible = !isOnline,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.18f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

fun formatTimestampShort(timestamp: Timestamp?): String {
    if (timestamp == null) return ""
    val date = timestamp.toDate()
    val cal = Calendar.getInstance().apply { time = date }
    val now = Calendar.getInstance()
    return if (cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
    ) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(date)
    } else {
        SimpleDateFormat("dd MMM", Locale.getDefault()).format(date)
    }
}
