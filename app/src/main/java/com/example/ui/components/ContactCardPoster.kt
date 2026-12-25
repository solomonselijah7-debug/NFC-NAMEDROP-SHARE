package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.PosterStyle

/**
 * Authentic iPhone NameDrop-style Contact Poster card:
 * - Full-bleed rich portrait mesh/gradient background
 * - Top frosted status capsule ("NameDrop" / NFC / LIVE RSSI)
 * - Large centered circular avatar with crisp translucent glass ring & soft glow
 * - Bold oversized SF-style centered display name
 * - Subtle frosted handle/tagline subtitle
 * - Stacked frosted glass capsule rows for Phone, Email, and Handle
 */
@Composable
fun ContactCardPoster(
    displayName: String,
    phoneNumber: String,
    email: String,
    socialHandle: String,
    tagline: String,
    posterStyle: PosterStyle,
    avatarUri: String? = null,
    badgeLabel: String? = null,
    shareToken: String = "ND-CARD",
    modifier: Modifier = Modifier
) {
    val palette = when (posterStyle) {
        PosterStyle.AURORA -> listOf(
            Color(0xFF0B1F4A),
            Color(0xFF0A4DA2),
            Color(0xFF0E7490),
            Color(0xFF09142B)
        )
        PosterStyle.PRISM -> listOf(
            Color(0xFF2B1055),
            Color(0xFF7597DE),
            Color(0xFFB44CE8),
            Color(0xFF1A1038)
        )
        PosterStyle.NEON_COBALT -> listOf(
            Color(0xFF09122C),
            Color(0xFF1D4ED8),
            Color(0xFF0284C7),
            Color(0xFF0B1120)
        )
        PosterStyle.VOID_VIOLET -> listOf(
            Color(0xFF1F1135),
            Color(0xFF5B21B6),
            Color(0xFF312E81),
            Color(0xFF0F0C1F)
        )
    }

    val avatarGradient = when (posterStyle) {
        PosterStyle.AURORA -> listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
        PosterStyle.PRISM -> listOf(Color(0xFFF472B6), Color(0xFF8B5CF6))
        PosterStyle.NEON_COBALT -> listOf(Color(0xFF60A5FA), Color(0xFF4F46E5))
        PosterStyle.VOID_VIOLET -> listOf(Color(0xFFA78BFA), Color(0xFFEC4899))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(22.dp, RoundedCornerShape(34.dp), spotColor = palette[1].copy(alpha = 0.45f)),
        shape = RoundedCornerShape(34.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        color = palette.last()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(colors = palette)
                )
        ) {
            // Subtle luminous upper halo behind the portrait
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                avatarGradient.first().copy(alpha = 0.34f),
                                Color.Transparent
                            ),
                            radius = 480f
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top frosted NameDrop pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Nfc,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = badgeLabel?.takeIf { it.isNotBlank() } ?: "NameDrop",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.2.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Centered oversized iOS Contact Poster avatar
                Surface(
                    shape = CircleShape,
                    color = avatarGradient.first(),
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(18.dp, CircleShape, spotColor = avatarGradient.first().copy(alpha = 0.5f))
                        .border(3.dp, Color.White.copy(alpha = 0.72f), CircleShape)
                ) {
                    if (!avatarUri.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUri,
                            contentDescription = "$displayName contact poster photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(avatarGradient)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = displayName.trim()
                                    .split(Regex("\\s+"))
                                    .filter { it.isNotBlank() }
                                    .take(2)
                                    .joinToString("") { it.first().uppercaseChar().toString() }
                                    .ifBlank { "ND" },
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 38.sp
                                ),
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Big bold centered display name (iPhone Contact Poster typography)
                Text(
                    text = displayName.ifBlank { "Your Name" },
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 30.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                val subtitle = buildString {
                    if (socialHandle.isNotBlank()) append(socialHandle)
                    if (tagline.isNotBlank()) {
                        if (isNotEmpty()) append(" • ")
                        append(tagline)
                    }
                }.ifBlank { "Digital Contact Poster" }

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 8.dp, end = 8.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Stacked translucent frosted iOS contact rows
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (phoneNumber.isNotBlank()) {
                        IosContactCapsuleRow(
                            icon = Icons.Rounded.Phone,
                            label = "mobile",
                            value = phoneNumber
                        )
                    }
                    if (email.isNotBlank()) {
                        IosContactCapsuleRow(
                            icon = Icons.Rounded.Email,
                            label = "email",
                            value = email
                        )
                    }
                    if (socialHandle.isNotBlank() || (phoneNumber.isBlank() && email.isBlank())) {
                        IosContactCapsuleRow(
                            icon = Icons.Rounded.AlternateEmail,
                            label = "handle",
                            value = socialHandle.ifBlank { shareToken.ifBlank { "@namedrop" } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IosContactCapsuleRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color.White.copy(alpha = 0.13f),
        border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp
                    ),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
