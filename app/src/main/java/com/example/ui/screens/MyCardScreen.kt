package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactCardProfile
import com.example.data.model.PosterStyle
import com.example.data.model.UiState
import com.example.data.repository.ExtractedContact
import com.example.ui.components.ContactCardPoster
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoseDecline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian

@Composable
fun MyCardScreen(
    cardState: UiState<ContactCardProfile>,
    aiLoading: Boolean,
    aiError: String?,
    onSaveCard: (ContactCardProfile) -> Unit,
    onPolishTagline: (String, String, String, (String) -> Unit) -> Unit,
    onExtractContact: (String, (ExtractedContact) -> Unit) -> Unit,
    onClearAiError: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (cardState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonCyan)
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(text = cardState.message, color = RoseDecline)
            }
        }
        is UiState.Success -> {
            val saved = cardState.data
            var displayName by remember(saved.userId) { mutableStateOf(saved.displayName) }
            var phoneNumber by remember(saved.userId) { mutableStateOf(saved.phoneNumber) }
            var email by remember(saved.userId) { mutableStateOf(saved.email) }
            var socialHandle by remember(saved.userId) { mutableStateOf(saved.socialHandle) }
            var tagline by remember(saved.userId) { mutableStateOf(saved.tagline) }
            var posterStyle by remember(saved.userId) { mutableStateOf(saved.posterEnum) }
            var avatarUri by remember(saved.userId) { mutableStateOf(saved.avatarUri) }
            var showSmartPasteDialog by remember { mutableStateOf(false) }

            LaunchedEffect(saved) {
                if (displayName.isBlank()) displayName = saved.displayName
            }

            val avatarPicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    avatarUri = uri.toString()
                }
            }

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ContactCardPoster(
                        displayName = displayName,
                        phoneNumber = phoneNumber,
                        email = email,
                        socialHandle = socialHandle,
                        tagline = tagline,
                        posterStyle = posterStyle,
                        avatarUri = avatarUri,
                        badgeLabel = "Live Preview",
                        shareToken = saved.shareToken
                    )

                    // Poster theme picker & Avatar Photo Picker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Poster Backdrop",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        OutlinedButton(
                            onClick = {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f))
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Avatar Photo", color = NeonCyan)
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PosterStyle.entries) { style ->
                            val selected = posterStyle == style
                            FilterChip(
                                selected = selected,
                                onClick = { posterStyle = style },
                                label = { Text(style.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NeonCyan.copy(alpha = 0.22f),
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    // Gemini AI Intelligence Card
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = GlassSurfaceElevated.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonPurple)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Gemini Card Studio",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                            }
                            if (aiError != null) {
                                Text(
                                    text = aiError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = RoseDecline
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onPolishTagline(displayName, socialHandle, tagline) { polished ->
                                            tagline = polished
                                        }
                                    },
                                    enabled = !aiLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gemini_polish_tagline_button")
                                ) {
                                    if (aiLoading) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NeonPurple, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Spark Bio", color = TextPrimary, maxLines = 1)
                                }

                                OutlinedButton(
                                    onClick = {
                                        onClearAiError()
                                        showSmartPasteDialog = true
                                    },
                                    enabled = !aiLoading,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("gemini_smart_paste_button")
                                ) {
                                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Smart Fill", color = NeonCyan, maxLines = 1)
                                }
                            }
                        }
                    }

                    // Editable Contact Card Fields
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = GlassSurface.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CardInputField("Display Name", displayName, { displayName = it.take(60) }, "card_name_input")
                            CardInputField("Phone Number", phoneNumber, { phoneNumber = it.take(30) }, "card_phone_input")
                            CardInputField("Email", email, { email = it.take(100) }, "card_email_input")
                            CardInputField("Social Handle", socialHandle, { socialHandle = it.take(60) }, "card_social_input")
                            CardInputField("Tagline", tagline, { tagline = it.take(120) }, "card_tagline_input")
                        }
                    }

                    Button(
                        onClick = {
                            onSaveCard(
                                saved.copy(
                                    displayName = displayName,
                                    phoneNumber = phoneNumber,
                                    email = email,
                                    socialHandle = socialHandle,
                                    tagline = tagline,
                                    posterStyle = posterStyle.name,
                                    avatarUri = avatarUri
                                )
                            )
                        },
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = VoidObsidian
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("save_card_button")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save & Sync Contact Card", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showSmartPasteDialog) {
                var pasteBuffer by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showSmartPasteDialog = false },
                    containerColor = GlassSurfaceElevated,
                    title = { Text("Gemini Smart Contact Fill", color = TextPrimary) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Paste any email signature, bio, or message and Gemini will extract your card fields automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = pasteBuffer,
                                onValueChange = { pasteBuffer = it },
                                minLines = 4,
                                placeholder = { Text("e.g. Jordan Vance • Mobile Engineer • +1 650-555-0178 • @jordanvance") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                onExtractContact(pasteBuffer) { extracted ->
                                    if (extracted.displayName.isNotBlank()) displayName = extracted.displayName
                                    if (extracted.phoneNumber.isNotBlank()) phoneNumber = extracted.phoneNumber
                                    if (extracted.email.isNotBlank()) email = extracted.email
                                    if (extracted.socialHandle.isNotBlank()) socialHandle = extracted.socialHandle
                                    if (extracted.tagline.isNotBlank()) tagline = extracted.tagline
                                    showSmartPasteDialog = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = VoidObsidian)
                        ) {
                            Text("Extract")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showSmartPasteDialog = false }) {
                            Text("Cancel", color = TextSecondary)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun CardInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NeonCyan,
            unfocusedBorderColor = GlassBorder,
            focusedLabelColor = NeonCyan,
            unfocusedLabelColor = TextSecondary,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}
