package com.example.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.ui.viewmodel.AvailabilityResult
import com.example.util.BartaStrings
import kotlinx.coroutines.delay

@Composable
fun PhoneRegistrationScreen(
    strings: BartaStrings,
    initialDisplayName: String,
    initialUniqueId: String,
    isSubmitting: Boolean,
    registrationError: String?,
    availabilityResult: AvailabilityResult?,
    onCheckAvailability: (countryCode: String, phone: String, uniqueId: String) -> Unit,
    onRegister: (displayName: String, countryCode: String, phone: String, uniqueId: String) -> Unit,
    onClearError: () -> Unit,
    onSignOut: () -> Unit
) {
    var displayName by rememberSaveable(initialDisplayName) {
        mutableStateOf(initialDisplayName.ifBlank { "" })
    }
    var countryCode by rememberSaveable { mutableStateOf("+880") }
    var phoneInput by rememberSaveable { mutableStateOf("") }
    var uniqueIdInput by rememberSaveable(initialUniqueId) {
        mutableStateOf(initialUniqueId.ifBlank { "" })
    }

    val presetCodes = remember {
        listOf(
            "+880" to "BD +880",
            "+91" to "IN +91",
            "+1" to "US +1",
            "+44" to "UK +44",
            "+971" to "UAE +971",
            "+65" to "SG +65",
            "+60" to "MY +60"
        )
    }

    LaunchedEffect(countryCode, phoneInput, uniqueIdInput) {
        onClearError()
        delay(450)
        if (phoneInput.filter { it.isDigit() }.length >= 6 || uniqueIdInput.trim().length >= 3) {
            onCheckAvailability(countryCode, phoneInput, uniqueIdInput)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .imePadding()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Phone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = strings.phoneRegTitle,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = strings.phoneRegSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(60) },
                label = { Text("Display Name") },
                leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_name_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presetCodes.forEach { (code, label) ->
                    FilterChip(
                        selected = countryCode == code,
                        onClick = { countryCode = code },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                OutlinedTextField(
                    value = countryCode,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(4)
                        countryCode = if (digits.isEmpty()) "+" else "+$digits"
                    },
                    label = { Text("Code") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .width(104.dp)
                        .testTag("reg_country_code_input")
                )

                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { raw ->
                        phoneInput = raw.filter { it.isDigit() }.take(15)
                    },
                    label = { Text(strings.phoneNumberLabel) },
                    leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reg_phone_input")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = uniqueIdInput,
                onValueChange = { raw ->
                    uniqueIdInput = raw.lowercase()
                        .replace(" ", "_")
                        .filter { it.isLetterOrDigit() || it == '_' }
                        .take(30)
                },
                label = { Text(strings.uniqueIdLabel) },
                leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reg_unique_id_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { onCheckAvailability(countryCode, phoneInput, uniqueIdInput) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("check_availability_button")
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Check Availability")
                }

                if (availabilityResult != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        AvailabilityBadge(
                            label = if (availabilityResult.phoneAvailable) {
                                "${availabilityResult.normalizedPhone} free"
                            } else {
                                "Number taken/short"
                            },
                            available = availabilityResult.phoneAvailable
                        )
                        AvailabilityBadge(
                            label = if (availabilityResult.idAvailable) {
                                "@${availabilityResult.normalizedId} unique"
                            } else {
                                "ID taken/short"
                            },
                            available = availabilityResult.idAvailable
                        )
                    }
                }
            }

            if (!registrationError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = registrationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            val digitsCount = phoneInput.filter { it.isDigit() }.length
            val canSubmit = !isSubmitting &&
                displayName.trim().isNotEmpty() &&
                digitsCount >= 6 &&
                uniqueIdInput.trim().length >= 3

            Button(
                onClick = {
                    onRegister(displayName, countryCode, phoneInput, uniqueIdInput)
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("complete_registration_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(
                        text = strings.completeRegBtn,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("reg_sign_out_button")
            ) {
                Text(strings.signOut, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AvailabilityBadge(label: String, available: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (available) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}
