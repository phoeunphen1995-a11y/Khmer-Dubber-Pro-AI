package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.VideoJobEntity
import com.example.data.model.VideoProcessingStatus
import com.example.pipeline.VideoInspector
import com.example.ui.components.StageProgressBar
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.components.VoiceGenderChip
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun QueueScreen(
    jobs: List<VideoJobEntity>,
    onRetryJob: (String) -> Unit,
    onCancelJob: (String) -> Unit,
    onDeleteJob: (String) -> Unit,
    onGoToDownloads: () -> Unit,
    onGoToUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeJobs = jobs.filter { it.parsedStatus.isActive }
    val queuedJobs = jobs.filter { it.parsedStatus == VideoProcessingStatus.QUEUED }
    val recentJobs = jobs.filter { it.parsedStatus.isTerminal }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (jobs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_studio),
                    contentDescription = "មិនទាន់មានវីដេអូក្នុងជួរដំណើរការ",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 240.dp, height = 180.dp)
                        .clip(RoundedCornerShape(22.dp))
                )
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "ជួរដំណើរការនៅទំនេរ",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "សូមបង្ហោះវីដេអូ MP4 ឬ MOV ដើម្បីចាប់ផ្តើមបកប្រែ ២ វីដេអូព្រមគ្នាដោយស្វ័យប្រវត្តិ។",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onGoToUpload,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("queue_empty_upload_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanPrimary,
                        contentColor = OnCyanPrimary
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("ទៅកាន់ផ្ទាំងបង្ហោះវីដេអូ", style = MaterialTheme.typography.labelLarge)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Concurrency Status Header
                item {
                    StudioCard(highlighted = activeJobs.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "ស្ថានភាពដំណើរការព្រមគ្នា (២ វីដេអូ)",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "កំពុងដំណើរការ ${activeJobs.size}/2 • រង់ចាំក្នុងជួរ ${queuedJobs.size}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanPrimary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SlotIndicator(slotNumber = 1, busy = activeJobs.isNotEmpty())
                                SlotIndicator(slotNumber = 2, busy = activeJobs.size >= 2)
                            }
                        }
                    }
                }

                items(activeJobs + queuedJobs + recentJobs, key = { it.id }) { job ->
                    QueueJobCard(
                        job = job,
                        onRetry = { onRetryJob(job.id) },
                        onCancel = { onCancelJob(job.id) },
                        onDelete = { onDeleteJob(job.id) },
                        onGoToDownloads = onGoToDownloads
                    )
                }
            }
        }
    }
}

@Composable
private fun SlotIndicator(slotNumber: Int, busy: Boolean) {
    Surface(
        color = if (busy) CyanPrimary.copy(alpha = 0.2f) else StudioSurfaceHighlight,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (busy) CyanPrimary else StudioBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (busy) CyanPrimary else TextMuted)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "S$slotNumber",
                style = MaterialTheme.typography.labelMedium,
                color = if (busy) CyanPrimary else TextSecondary
            )
        }
    }
}

@Composable
fun QueueJobCard(
    job: VideoJobEntity,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onGoToDownloads: () -> Unit
) {
    val status = job.parsedStatus
    StudioCard(highlighted = status.isActive) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                VideoThumbnailBox(
                    thumbnailPath = job.thumbnailPath,
                    formatLabel = job.format,
                    durationText = VideoInspector.formatDuration(job.durationMs),
                    modifier = Modifier.size(width = 96.dp, height = 66.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = job.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(status = status)
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VoiceGenderChip(gender = job.parsedVoiceGender)
                        if (!job.detectedLanguage.isNullOrBlank()) {
                            Surface(
                                color = StudioSurfaceHighlight,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Translate,
                                        contentDescription = null,
                                        tint = EmeraldAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = job.detectedLanguage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = EmeraldAccent,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (status.isActive || status == VideoProcessingStatus.QUEUED) {
                StageProgressBar(
                    progress = job.progress,
                    stageMessage = job.stageMessage,
                    isActive = status.isActive
                )
            }

            if (status == VideoProcessingStatus.FAILED && !job.errorMessage.isNullOrBlank()) {
                Surface(
                    color = ErrorRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = job.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = ErrorRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    status.isActive || status == VideoProcessingStatus.QUEUED -> {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("cancel_job_button_${job.id}"),
                            border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cancel,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("បោះបង់", color = WarningAmber, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    status == VideoProcessingStatus.FAILED || status == VideoProcessingStatus.CANCELLED -> {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_job_button_${job.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "លុបការងារ",
                                tint = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("retry_job_button_${job.id}"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KhmerGold,
                                contentColor = OnCyanPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ព្យាយាមម្តងទៀត", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    status == VideoProcessingStatus.COMPLETED -> {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_job_button_${job.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "លុប",
                                tint = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onGoToDownloads,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("open_download_button_${job.id}"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldAccent,
                                contentColor = OnCyanPrimary
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("មើល និងទាញយក MP4", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
