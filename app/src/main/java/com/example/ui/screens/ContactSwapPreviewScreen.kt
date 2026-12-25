package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContactPhone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.components.ContactCardPreviewModel
import com.example.ui.components.ContactSwapBottomSheet
import com.example.ui.components.SwapExchangeAction
import com.example.util.HapticsHelper

private val IosAccentBlue = Color(0xFF0A84FF)
private val IosSuccessGreen = Color(0xFF30D158)

@Composable
fun ContactSwapPreviewScreen(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = isSystemInDarkTheme()

    val bgColor = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F7)
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val subtleBg = if (isDark) Color(0xFF2C2C2E) else Color(0xFFE5E5EA)
    val textPrimary = if (isDark) Color(0xFFFFFFFF) else Color(0xFF000000)
    val textSecondary = Color(0xFF8E8E93)
    val borderColor = if (isDark) Color(0xFF38383A) else Color(0xFFE5E5EA)

    var contactModel by remember {
        mutableStateOf(
            ContactCardPreviewModel(
                displayName = "Maya Lin",
                subtitleHandle = "@mayalin · Product Designer",
                phoneNumber = "+1 (415) 555-0142",
                email = "maya.lin@studio.dev",
                avatarUri = null,
                avatarAccentIndex = 0
            )
        )
    }

    var sheetVisible by remember { mutableStateOf(false) }
    var waveTriggerSeq by remember { mutableLongStateOf(0L) }
    var confirmationMessage by remember { mutableStateOf<String?>(null) }
    var lastAction by remember { mutableStateOf<SwapExchangeAction?>(null) }
    var showContactSettingsModal by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 540.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.contact_swap_screen_title),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = textPrimary
                    )
                    Text(
                        text = stringResource(R.string.contact_swap_screen_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = textSecondary
                    )
                }

                // Active Contact Summary Card
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(IosAccentBlue, Color(0xFF5AC8FA))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!contactModel.avatarUri.isNullOrBlank()) {
                                        AsyncImage(
                                            model = contactModel.avatarUri,
                                            contentDescription = contactModel.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.ContactPhone,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = contactModel.displayName,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = contactModel.subtitleHandle.ifBlank { contactModel.phoneNumber },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showContactSettingsModal = true },
                                modifier = Modifier.testTag("preview_edit_contact_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.contact_settings_title),
                                    tint = IosAccentBlue
                                )
                            }
                        }

                        // Status readout
                        val statusText = when {
                            sheetVisible -> "Card bottom sheet open"
                            lastAction == SwapExchangeAction.RECEIVE_ONLY -> "Received only ✓"
                            lastAction == SwapExchangeAction.SHARE -> "Shared & swapped ✓"
                            else -> "Ready to trigger"
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = subtleBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Exchange State",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = textSecondary
                                )
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (lastAction != null) IosSuccessGreen else IosAccentBlue,
                                    modifier = Modifier.testTag("preview_exchange_state_text")
                                )
                            }
                        }
                    }
                }

                // Confirmation Banner (shown after Receive only / Share)
                AnimatedVisibility(
                    visible = confirmationMessage != null,
                    enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
                    exit = fadeOut(tween(260, easing = FastOutSlowInEasing))
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = IosSuccessGreen.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, IosSuccessGreen.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirmation_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = IosSuccessGreen,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = confirmationMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isDark) Color.White else Color(0xFF0B5D2E),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Preview Controls: Trigger Contact Card + Reset
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Preview Controls",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = textPrimary
                        )

                        Button(
                            onClick = {
                                HapticsHelper.playNameDropPulse(context)
                                confirmationMessage = null
                                lastAction = null
                                waveTriggerSeq = System.currentTimeMillis()
                                sheetVisible = true
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = IosAccentBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("trigger_contact_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sensors,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.trigger_contact_card_cta),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                sheetVisible = false
                                waveTriggerSeq = 0L
                                confirmationMessage = null
                                lastAction = null
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, borderColor),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = subtleBg,
                                contentColor = textPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("reset_contact_card_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.reset_cta),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // Top-Edge Contact Card Bottom Sheet & Wave Overlay
        ContactSwapBottomSheet(
            visible = sheetVisible,
            contact = contactModel,
            triggerWaveSeq = waveTriggerSeq,
            onReceiveOnly = {
                HapticsHelper.playNameDropPulse(context)
                val msg = "Received only: ${contactModel.displayName}'s contact saved"
                confirmationMessage = msg
                lastAction = SwapExchangeAction.RECEIVE_ONLY
                sheetVisible = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onShare = {
                HapticsHelper.playNameDropPulse(context)
                val msg = "Shared & swapped contact card with ${contactModel.displayName}"
                confirmationMessage = msg
                lastAction = SwapExchangeAction.SHARE
                sheetVisible = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onManageSettings = {
                showContactSettingsModal = true
            },
            onDismiss = {
                sheetVisible = false
            }
        )

        // Contact Settings Modal (triggered by "Manage info in contact settings")
        if (showContactSettingsModal) {
            ContactSettingsModal(
                initial = contactModel,
                isDark = isDark,
                onSave = { updated ->
                    contactModel = updated
                    showContactSettingsModal = false
                    Toast.makeText(context, "Contact settings updated", Toast.LENGTH_SHORT).show()
                },
                onDismiss = { showContactSettingsModal = false }
            )
        }
    }
}

@Composable
private fun ContactSettingsModal(
    initial: ContactCardPreviewModel,
    isDark: Boolean,
    onSave: (ContactCardPreviewModel) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial.displayName) }
    var subtitle by remember { mutableStateOf(initial.subtitleHandle) }
    var phone by remember { mutableStateOf(initial.phoneNumber) }
    var email by remember { mutableStateOf(initial.email) }
    var avatarUri by remember { mutableStateOf(initial.avatarUri) }
    var accentIndex by remember { mutableStateOf(initial.avatarAccentIndex) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) avatarUri = uri.toString()
    }

    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val textPrimary = if (isDark) Color(0xFFFFFFFF) else Color(0xFF000000)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardBg,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .clickable(enabled = false) {}
                .testTag("contact_settings_modal")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.contact_settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = textPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFF8E8E93))
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pick Photo")
                    }
                    if (!avatarUri.isNullOrBlank()) {
                        TextButton(onClick = { avatarUri = null }) {
                            Text("Clear Photo")
                        }
                    } else {
                        TextButton(onClick = { accentIndex = (accentIndex + 1) % 4 }) {
                            Text("Cycle Color")
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("Subtitle / Handle") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.cancel_cta))
                    }
                    Button(
                        onClick = {
                            onSave(
                                initial.copy(
                                    displayName = name.trim().ifBlank { "Maya Lin" },
                                    subtitleHandle = subtitle.trim(),
                                    phoneNumber = phone.trim(),
                                    email = email.trim(),
                                    avatarUri = avatarUri,
                                    avatarAccentIndex = accentIndex
                                )
                            )
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = IosAccentBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Text(stringResource(R.string.save_changes_cta), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
