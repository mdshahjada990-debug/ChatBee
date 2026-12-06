package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Panorama
import androidx.compose.material.icons.filled.PhonelinkLock
import androidx.compose.material.icons.filled.ScheduleSend
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.CloudBackup
import com.example.data.model.DirectoryProfile
import com.example.data.model.LinkedDevice
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.ui.components.AvatarView
import com.example.ui.components.formatTimestampShort
import com.example.util.BartaStrings
import com.example.util.BiometricHelper
import com.example.util.MediaUtils
import com.example.util.NotificationHelper
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    strings: BartaStrings,
    currentUserId: String,
    currentDeviceId: String,
    myProfile: DirectoryProfile?,
    contacts: List<DirectoryProfile>,
    userAccountState: UiState<UserAccount?>,
    linkedDevicesState: UiState<List<LinkedDevice>>,
    backupsState: UiState<List<CloudBackup>>,
    themeMode: String,
    energySaverEnabled: Boolean,
    languageCode: String,
    biometricLockEnabled: Boolean,
    screenshotProtectionEnabled: Boolean,
    onUpdateProfile: (displayName: String, bio: String, avatarData: String) -> Unit,
    onUpdateCoverPhoto: (coverData: String) -> Unit,
    onUpdateSettings: (
        notificationEnabled: Boolean,
        readReceiptsEnabled: Boolean,
        energySaverEnabled: Boolean,
        themeMode: String,
        languageCode: String
    ) -> Unit,
    onSetTwoFactorPin: (String) -> Unit,
    onDisableTwoFactor: () -> Unit,
    onLockAppNow: () -> Unit,
    onSetBiometricLock: (Boolean) -> Unit,
    onSetScreenshotProtection: (Boolean) -> Unit,
    onToggleHideLastSeen: (String, Boolean) -> Unit,
    onToggleBlockUser: (String, Boolean) -> Unit,
    onRevokeDevice: (String) -> Unit,
    onTriggerBackup: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenPay: () -> Unit,
    onOpenScheduler: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val account = (userAccountState as? UiState.Success)?.data
    val devices = (linkedDevicesState as? UiState.Success)?.data.orEmpty()
    val backups = (backupsState as? UiState.Success)?.data.orEmpty()

    var showProfileDialog by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showDevicesDialog by remember { mutableStateOf(false) }
    var showHideLastSeenDialog by remember { mutableStateOf(false) }
    var showBlockedUsersDialog by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val base64 = MediaUtils.compressUriToBase64(context, uri, maxDimension = 256, quality = 70)
                if (base64 != null && myProfile != null) {
                    onUpdateProfile(myProfile.displayName, myProfile.bio, base64)
                }
            }
        }
    }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val base64 = MediaUtils.compressUriToBase64(context, uri, maxDimension = 720, quality = 72)
                if (base64 != null) onUpdateCoverPhoto(base64)
            }
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (account != null) {
            onUpdateSettings(granted, account.readReceiptsEnabled, energySaverEnabled, themeMode, languageCode)
        }
    }

    val coverBitmap = remember(myProfile?.coverPhotoData) {
        val raw = myProfile?.coverPhotoData.orEmpty()
        if (raw.isNotBlank()) MediaUtils.decodeBase64Bitmap(raw) else null
    }
    val hasBiometricHardware = remember(context) { BiometricHelper.isBiometricAvailable(context) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Profile & Cover Photo Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    if (coverBitmap != null) {
                        Box(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            Image(
                                bitmap = coverBitmap.asImageBitmap(),
                                contentDescription = strings.coverPhoto,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AvatarView(
                            name = myProfile?.displayName ?: "ChatBee User",
                            avatarData = myProfile?.avatarData ?: "",
                            size = 64.dp,
                            isOnline = true
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = myProfile?.displayName ?: "ChatBee User",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = myProfile?.bio ?: "Encrypted on ChatBee",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val handleText = account?.uniqueId?.ifBlank { myProfile?.handle } ?: myProfile?.handle
                            if (!account?.phoneNumber.isNullOrBlank() || !handleText.isNullOrBlank()) {
                                val idLine = buildString {
                                    if (!account?.phoneNumber.isNullOrBlank()) append(account?.phoneNumber)
                                    if (!account?.phoneNumber.isNullOrBlank() && !handleText.isNullOrBlank()) append("  •  ")
                                    if (!handleText.isNullOrBlank()) append("@$handleText")
                                }
                                Text(
                                    text = idLine,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(
                            onClick = { coverPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.testTag("change_cover_button")
                        ) {
                            Icon(Icons.Filled.Panorama, contentDescription = strings.coverPhoto)
                        }
                        IconButton(
                            onClick = { avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.testTag("change_avatar_button")
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Change avatar")
                        }
                        IconButton(
                            onClick = { showProfileDialog = true },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
                        }
                    }
                }
            }
        }

        // 2. ChatBee Tools: File Vault, ChatBee Pay, Message Scheduler
        item {
            SectionHeader("ChatBee Tools")
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsNavRow(
                        icon = Icons.Filled.FolderZip,
                        title = strings.fileVault,
                        subtitle = "AES-256 encrypted personal files & notes",
                        testTag = "open_file_vault_row",
                        onClick = onOpenVault
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        icon = Icons.Filled.AccountBalanceWallet,
                        title = strings.chatBeePay,
                        subtitle = "Payment requests & bill splits ledger (BDT)",
                        testTag = "open_chatbee_pay_row",
                        onClick = onOpenPay
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        icon = Icons.Filled.ScheduleSend,
                        title = strings.scheduledMessages,
                        subtitle = "View & manage queued scheduled messages",
                        testTag = "open_scheduler_row",
                        onClick = onOpenScheduler
                    )
                }
            }
        }

        // 3. Privacy & Security
        item {
            SectionHeader(strings.privacySecurity)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsSwitchRow(
                        icon = Icons.Filled.DoneAll,
                        title = strings.readReceipts,
                        subtitle = "Show double emerald ticks when you read messages",
                        checked = account?.readReceiptsEnabled ?: true,
                        testTag = "read_receipts_switch",
                        onCheckedChange = { checked ->
                            onUpdateSettings(account?.notificationEnabled ?: true, checked, energySaverEnabled, themeMode, languageCode)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPinDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                            .testTag("two_factor_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.PhonelinkLock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.twoFactorLock, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (account?.twoFactorEnabled == true) "Enabled • PIN protected"
                                else "Off • Tap to set 4-6 digit PIN",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (account?.twoFactorEnabled == true || biometricLockEnabled) {
                            OutlinedButton(onClick = onLockAppNow) { Text("Lock") }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Filled.Fingerprint,
                        title = strings.biometricLock,
                        subtitle = if (hasBiometricHardware) "Protect ChatBee with fingerprint or face unlock"
                        else "Biometric / device lock unavailable on this hardware",
                        checked = biometricLockEnabled,
                        testTag = "biometric_lock_switch",
                        onCheckedChange = { onSetBiometricLock(it) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Filled.ScreenshotMonitor,
                        title = strings.screenshotProtection,
                        subtitle = "Block screenshots & screen recording (FLAG_SECURE)",
                        checked = screenshotProtectionEnabled,
                        testTag = "screenshot_protection_switch",
                        onCheckedChange = { onSetScreenshotProtection(it) }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        icon = Icons.Filled.VisibilityOff,
                        title = strings.hideLastSeen,
                        subtitle = "${myProfile?.lastSeenHiddenFromUids?.size ?: 0} contact(s) hidden",
                        testTag = "hide_last_seen_row",
                        onClick = { showHideLastSeenDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        icon = Icons.Filled.Block,
                        title = strings.blockedUsers,
                        subtitle = "${account?.blockedUids?.size ?: 0} blocked user(s)",
                        testTag = "blocked_users_row",
                        onClick = { showBlockedUsersDialog = true }
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val canFsi = NotificationHelper.canUseFullScreenIntent(context)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("full_screen_call_perm_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Lock-Screen Call Pop-up", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (canFsi) "Enabled • Calls wake screen when locked"
                                    else "Tap Enable to allow incoming calls over lock screen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (canFsi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                            if (!canFsi) {
                                OutlinedButton(onClick = { NotificationHelper.openFullScreenIntentSettings(context) }) { Text("Enable") }
                            }
                        }
                    }
                }
            }
        }

        // 4. Multi-Device Sync & Encrypted Cloud Backup
        item {
            SectionHeader("${strings.linkedDevices} & ${strings.cloudBackup}")
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { showDevicesDialog = true }.testTag("linked_devices_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Devices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.linkedDevices, style = MaterialTheme.typography.titleSmall)
                            val activeCount = devices.count { it.activeStatus == "active" }
                            Text("$activeCount active device(s) synced in real time", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { showDevicesDialog = true }) { Text("Manage") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(strings.cloudBackup, style = MaterialTheme.typography.titleSmall)
                            val lastTime = backups.firstOrNull()?.createdAt ?: account?.lastBackupAt
                            Text(
                                text = if (lastTime != null) "Last backup: ${formatTimestampShort(lastTime)} (${backups.size} snapshot)"
                                else "No encrypted backup yet",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(onClick = onTriggerBackup, shape = RoundedCornerShape(12.dp), modifier = Modifier.testTag("backup_now_button")) {
                            Text(strings.backupNow)
                        }
                    }
                }
            }
        }

        // 5. Appearance, Energy Saver, Notifications & Language
        item {
            SectionHeader(strings.appearanceEnergy)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DarkMode, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Theme", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("amoled" to strings.amoledTheme, "dark" to strings.darkTheme, "light" to strings.lightTheme).forEach { (key, label) ->
                            FilterChip(
                                selected = themeMode == key,
                                onClick = {
                                    onUpdateSettings(account?.notificationEnabled ?: true, account?.readReceiptsEnabled ?: true, energySaverEnabled, key, languageCode)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("theme_chip_$key")
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Filled.BatterySaver,
                        title = strings.energySaverMode,
                        subtitle = "True-black OLED pixels & reduced background work",
                        checked = energySaverEnabled,
                        testTag = "energy_saver_switch",
                        onCheckedChange = { checked ->
                            onUpdateSettings(account?.notificationEnabled ?: true, account?.readReceiptsEnabled ?: true, checked, if (checked) "amoled" else themeMode, languageCode)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        icon = Icons.Filled.Notifications,
                        title = strings.notifications,
                        subtitle = "Instant message, missed call & alert notifications",
                        checked = account?.notificationEnabled ?: true,
                        testTag = "notifications_switch",
                        onCheckedChange = { checked ->
                            if (checked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onUpdateSettings(checked, account?.readReceiptsEnabled ?: true, energySaverEnabled, themeMode, languageCode)
                            }
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = languageCode == "en",
                                onClick = {
                                    onUpdateSettings(account?.notificationEnabled ?: true, account?.readReceiptsEnabled ?: true, energySaverEnabled, themeMode, "en")
                                },
                                label = { Text("EN") }
                            )
                            FilterChip(
                                selected = languageCode == "bn",
                                onClick = {
                                    onUpdateSettings(account?.notificationEnabled ?: true, account?.readReceiptsEnabled ?: true, energySaverEnabled, themeMode, "bn")
                                },
                                label = { Text("বাংলা") }
                            )
                        }
                    }
                }
            }
        }

        // 6. Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(strings.signOut, style = MaterialTheme.typography.titleSmall)
            }
        }
    }

    if (showProfileDialog) {
        var nameInput by remember { mutableStateOf(myProfile?.displayName ?: "") }
        var bioInput by remember { mutableStateOf(myProfile?.bio ?: "") }
        AlertDialog(
            onDismissRequest = { showProfileDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it.take(60) }, label = { Text("Display Name") }, singleLine = true)
                    OutlinedTextField(value = bioInput, onValueChange = { bioInput = it.take(160) }, label = { Text("About / Bio") }, maxLines = 3)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (nameInput.isNotBlank()) {
                        onUpdateProfile(nameInput, bioInput, myProfile?.avatarData ?: "")
                        showProfileDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showProfileDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            icon = { Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(strings.twoFactorLock) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set a 4 to 6 digit security PIN synced across your devices.")
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { s -> pinInput = s.filter { it.isDigit() }.take(6) },
                        label = { Text("4-6 Digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(enabled = pinInput.length in 4..6, onClick = { onSetTwoFactorPin(pinInput); showPinDialog = false }) { Text("Enable 2FA") }
            },
            dismissButton = {
                Row {
                    if (account?.twoFactorEnabled == true) {
                        TextButton(onClick = { onDisableTwoFactor(); showPinDialog = false }) {
                            Text("Disable", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showPinDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showHideLastSeenDialog) {
        val hiddenSet = myProfile?.lastSeenHiddenFromUids.orEmpty().toSet()
        AlertDialog(
            onDismissRequest = { showHideLastSeenDialog = false },
            title = { Text(strings.hideLastSeen) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (contacts.isEmpty()) Text("No contacts found yet.")
                    contacts.forEach { peer ->
                        val isHidden = peer.userId in hiddenSet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { onToggleHideLastSeen(peer.userId, isHidden) }
                        ) {
                            Checkbox(checked = isHidden, onCheckedChange = { onToggleHideLastSeen(peer.userId, isHidden) })
                            Text(peer.displayName)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showHideLastSeenDialog = false }) { Text("Done") } }
        )
    }

    if (showBlockedUsersDialog) {
        val blockedSet = account?.blockedUids.orEmpty()
        AlertDialog(
            onDismissRequest = { showBlockedUsersDialog = false },
            title = { Text(strings.blockedUsers) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (blockedSet.isEmpty()) Text("No users are currently blocked.")
                    blockedSet.forEach { uid ->
                        val name = contacts.firstOrNull { it.userId == uid }?.displayName ?: uid
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(name, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onToggleBlockUser(uid, true) }) { Text("Unblock") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showBlockedUsersDialog = false }) { Text("Done") } }
        )
    }

    if (showDevicesDialog) {
        AlertDialog(
            onDismissRequest = { showDevicesDialog = false },
            title = { Text(strings.linkedDevices) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (devices.isEmpty()) Text("No devices synced yet.")
                    else devices.forEach { dev ->
                        val isThisDevice = dev.id == currentDeviceId
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.deviceName + if (isThisDevice) " (This device)" else "", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${dev.platform} • ${dev.activeStatus}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (dev.activeStatus == "active") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                            if (!isThisDevice && dev.activeStatus == "active") {
                                IconButton(onClick = { onRevokeDevice(dev.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Revoke device", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDevicesDialog = false }) { Text("Done") } }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = Modifier.testTag(testTag))
    }
}
