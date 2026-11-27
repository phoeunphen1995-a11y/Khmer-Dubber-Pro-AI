package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.VideoProcessingStatus
import com.example.data.model.VoiceGender
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import java.io.File

@Composable
fun VideoThumbnailBox(
    thumbnailPath: String?,
    formatLabel: String,
    durationText: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioSurfaceHighlight)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
    ) {
        if (!thumbnailPath.isNullOrBlank() && File(thumbnailPath).exists()) {
            AsyncImage(
                model = File(thumbnailPath),
                contentDescription = "រូបភាពតំណាងវីដេអូ",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.Center)
            )
        }

        // Format pill top-left
        Surface(
            color = Color(0xCC080B12),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
        ) {
            Text(
                text = formatLabel,
                style = MaterialTheme.typography.labelSmall,
                color = CyanPrimary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // Duration pill bottom-right
        Surface(
            color = Color(0xCC080B12),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
        ) {
            Text(
                text = durationText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun StatusPill(status: VideoProcessingStatus) {
    val bgColor by animateColorAsState(
        targetValue = when (status) {
            VideoProcessingStatus.COMPLETED -> EmeraldAccent.copy(alpha = 0.16f)
            VideoProcessingStatus.FAILED -> ErrorRed.copy(alpha = 0.16f)
            VideoProcessingStatus.CANCELLED -> TextMuted.copy(alpha = 0.2f)
            VideoProcessingStatus.QUEUED -> WarningAmber.copy(alpha = 0.16f)
            else -> CyanPrimary.copy(alpha = 0.18f)
        },
        label = "status_bg"
    )
    val contentColor = when (status) {
        VideoProcessingStatus.COMPLETED -> EmeraldAccent
        VideoProcessingStatus.FAILED -> ErrorRed
        VideoProcessingStatus.CANCELLED -> TextSecondary
        VideoProcessingStatus.QUEUED -> WarningAmber
        else -> CyanPrimary
    }
    val icon = when (status) {
        VideoProcessingStatus.COMPLETED -> Icons.Rounded.CheckCircle
        VideoProcessingStatus.FAILED -> Icons.Rounded.Error
        VideoProcessingStatus.CANCELLED -> Icons.Rounded.Cancel
        VideoProcessingStatus.QUEUED -> Icons.Rounded.HourglassTop
        else -> Icons.Rounded.GraphicEq
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = status.khmerLabel,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun VoiceGenderChip(gender: VoiceGender, modifier: Modifier = Modifier) {
    val isFemale = gender == VoiceGender.FEMALE
    val accent = if (isFemale) KhmerGold else CyanPrimary
    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = if (isFemale) Icons.Rounded.Female else Icons.Rounded.Male,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = gender.khmerTitle,
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        color = StudioSurfaceElevated,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(
            width = if (highlighted) 1.5.dp else 1.dp,
            brush = if (highlighted) {
                Brush.linearGradient(listOf(CyanPrimary.copy(alpha = 0.7f), KhmerGold.copy(alpha = 0.6f)))
            } else {
                Brush.linearGradient(listOf(StudioBorder, StudioBorder))
            }
        ),
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        content()
    }
}

@Composable
fun StageProgressBar(
    progress: Float,
    stageMessage: String,
    isActive: Boolean
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stageMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (isActive) CyanPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
            color = CyanPrimary,
            trackColor = StudioSurfaceHighlight
        )
    }
}

@Composable
fun StudioBadge(
    text: String,
    accent: Color = CyanPrimary
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = accent
            )
        }
    }
}
