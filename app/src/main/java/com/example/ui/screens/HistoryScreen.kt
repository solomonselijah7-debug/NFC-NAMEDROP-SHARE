package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DropRecord
import com.example.data.model.DropType
import com.example.data.model.UiState
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoseDecline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    dropsState: UiState<List<DropRecord>>,
    aiLoading: Boolean,
    onUnreceive: (DropRecord) -> Unit,
    onSaveToContacts: (DropRecord) -> Unit,
    onGenerateIcebreaker: (DropRecord) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (dropsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NeonCyan)
            }
        }
        is UiState.Error -> {
            Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(text = dropsState.message, color = RoseDecline)
            }
        }
        is UiState.Success -> {
            val drops = dropsState.data
            if (drops.isEmpty()) {
                Box(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.widthIn(max = 360.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No NameDrops Yet",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Bring two phones together at the top edge or use the Debug Lab on the Drop tab to test Contact & Photo drops.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(drops, key = { it.id }) { drop ->
                        DropHistoryCard(
                            drop = drop,
                            aiLoading = aiLoading,
                            onUnreceive = { onUnreceive(drop) },
                            onSaveToContacts = { onSaveToContacts(drop) },
                            onGenerateIcebreaker = { onGenerateIcebreaker(drop) },
                            onDelete = { onDelete(drop.id) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DropHistoryCard(
    drop: DropRecord,
    aiLoading: Boolean,
    onUnreceive: () -> Unit,
    onSaveToContacts: () -> Unit,
    onGenerateIcebreaker: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (drop.dropTypeEnum) {
        DropType.CONTACT_RECEIVED, DropType.PHOTO_RECEIVED -> EmeraldSignal
        DropType.CONTACT_SWAPPED, DropType.PHOTO_SHARED -> NeonCyan
        DropType.CONTACT_DECLINED -> RoseDecline
    }
    val statusIcon = when (drop.dropTypeEnum) {
        DropType.CONTACT_SWAPPED -> Icons.Rounded.SwapHoriz
        DropType.PHOTO_SHARED, DropType.PHOTO_RECEIVED -> Icons.Rounded.PhotoLibrary
        DropType.CONTACT_DECLINED -> Icons.AutoMirrored.Rounded.Undo
        DropType.CONTACT_RECEIVED -> Icons.Rounded.CheckCircle
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = GlassSurface.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier
            .widthIn(max = 600.dp)
            .fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = drop.peerName,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "${drop.dropTypeEnum.label} • ${drop.rssiDbm} dBm • ${(drop.topEdgeScore * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor
                        )
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_drop_${drop.id}")) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete record", tint = TextMuted)
                }
            }

            if (drop.peerTagline.isNotBlank()) {
                Text(text = drop.peerTagline, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }

            val contactDetails = listOfNotNull(
                drop.peerPhone.takeIf { it.isNotBlank() },
                drop.peerEmail.takeIf { it.isNotBlank() },
                drop.peerSocial.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (contactDetails.isNotBlank()) {
                Text(text = contactDetails, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            }

            if (drop.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NeonPurple.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = drop.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (drop.dropTypeEnum != DropType.PHOTO_SHARED && drop.dropTypeEnum != DropType.PHOTO_RECEIVED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (drop.dropTypeEnum != DropType.CONTACT_DECLINED) {
                        OutlinedButton(
                            onClick = onUnreceive,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, RoseDecline.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, tint = RoseDecline, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Unreceive", color = RoseDecline, maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onSaveToContacts,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save Contact", color = NeonCyan, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = onGenerateIcebreaker,
                        enabled = !aiLoading,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.55f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Icebreaker", color = TextPrimary, maxLines = 1)
                    }
                }
            }
        }
    }
}
