package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.VideoJobEntity
import com.example.data.model.SubtitleSegment
import com.example.data.model.VideoProcessingStatus
import com.example.pipeline.VideoInspector
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.components.VoiceGenderChip
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter(val label: String) {
    ALL("ទាំងអស់"),
    COMPLETED("បានបញ្ចប់"),
    FAILED("បរាជ័យ"),
    CANCELLED("បានបោះបង់")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    jobs: List<VideoJobEntity>,
    parseSegments: (VideoJobEntity) -> List<SubtitleSegment>,
    onRetryJob: (String) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var inspectedJob by remember { mutableStateOf<VideoJobEntity?>(null) }

    val filtered = remember(jobs, query, selectedFilter) {
        jobs.filter { job ->
            val matchesFilter = when (selectedFilter) {
                HistoryFilter.ALL -> true
                HistoryFilter.COMPLETED -> job.parsedStatus == VideoProcessingStatus.COMPLETED
                HistoryFilter.FAILED -> job.parsedStatus == VideoProcessingStatus.FAILED
                HistoryFilter.CANCELLED -> job.parsedStatus == VideoProcessingStatus.CANCELLED
            }
            val q = query.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                job.fileName.lowercase().contains(q) ||
                job.detectedLanguage.orEmpty().lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ប្រវត្តិនៃការបកប្រែ (${jobs.size})",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    if (jobs.any { it.parsedStatus.isTerminal }) {
                        TextButton(
                            onClick = onClearHistory,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("សម្អាតប្រវត្តិ", color = TextSecondary)
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ស្វែងរកឈ្មោះវីដេអូ ឬភាសា...", color = TextMuted) },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyanPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedContainerColor = StudioSurfaceElevated,
                        unfocusedContainerColor = StudioSurfaceElevated
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("history_search_input")
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(HistoryFilter.entries) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanPrimary,
                                selectedLabelColor = OnCyanPrimary,
                                containerColor = StudioSurfaceElevated,
                                labelColor = TextSecondary
                            ),
                            modifier = Modifier.testTag("history_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "មិនមានកំណត់ត្រាប្រវត្តិទេ",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                items(filtered, key = { it.id }) { job ->
                    HistoryJobRow(
                        job = job,
                        onInspect = { inspectedJob = job },
                        onRetry = { onRetryJob(job.id) }
                    )
                }
            }
        }
    }

    inspectedJob?.let { job ->
        val segments = remember(job.id, job.segmentsJson) { parseSegments(job) }
        ModalBottomSheet(
            onDismissRequest = { inspectedJob = null },
            containerColor = StudioSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Text(
                    text = job.fileName,
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "ភាសាដើម៖ ${job.detectedLanguage ?: "កំពុងវិភាគ"} • អក្សររត់ ${segments.size} ឃ្លា",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))

                if (segments.isEmpty()) {
                    Text(
                        text = job.errorMessage ?: "មិនទាន់មានទិន្នន័យអក្សររត់សម្រាប់វីដេអូនេះទេ។",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(bottom = 28.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(segments) { seg ->
                            Surface(
                                color = StudioSurfaceElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "${VideoInspector.formatDuration(seg.startMs)} → ${VideoInspector.formatDuration(seg.endMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KhmerGold
                                    )
                                    if (seg.originalText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = seg.originalText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = seg.khmerText,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryJobRow(
    job: VideoJobEntity,
    onInspect: () -> Unit,
    onRetry: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    StudioCard(
        modifier = Modifier
            .clickable(onClick = onInspect)
            .testTag("history_item_card_${job.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VideoThumbnailBox(
                thumbnailPath = job.thumbnailPath,
                formatLabel = job.format,
                durationText = VideoInspector.formatDuration(job.durationMs),
                modifier = Modifier.size(width = 88.dp, height = 64.dp)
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
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusPill(status = job.parsedStatus)
                    VoiceGenderChip(gender = job.parsedVoiceGender)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${dateFormat.format(Date(job.createdAt))}${job.detectedLanguage?.let { " • $it" } ?: ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (job.parsedStatus == VideoProcessingStatus.FAILED || job.parsedStatus == VideoProcessingStatus.CANCELLED) {
                IconButton(
                    onClick = onRetry,
                    modifier = Modifier.testTag("history_retry_button_${job.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "ព្យាយាមម្តងទៀត",
                        tint = KhmerGold
                    )
                }
            } else if (!job.segmentsJson.isNullOrBlank()) {
                IconButton(
                    onClick = onInspect,
                    modifier = Modifier.testTag("history_subtitles_button_${job.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Subtitles,
                        contentDescription = "មើលអក្សររត់",
                        tint = CyanPrimary
                    )
                }
            }
        }
    }
}
