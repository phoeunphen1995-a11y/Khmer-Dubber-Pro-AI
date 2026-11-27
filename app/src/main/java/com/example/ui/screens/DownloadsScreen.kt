package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.local.VideoJobEntity
import com.example.pipeline.VideoInspector
import com.example.ui.components.StudioCard
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.components.VoiceGenderChip
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    completedJobs: List<VideoJobEntity>,
    onSaveToDevice: (VideoJobEntity) -> Unit,
    onCreateShareVideoIntent: (VideoJobEntity) -> Intent?,
    onCreateShareSrtIntent: (VideoJobEntity) -> Intent?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var previewJob by remember { mutableStateOf<VideoJobEntity?>(null) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        if (completedJobs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 460.dp)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DownloadDone,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "មិនទាន់មានវីដេអូសម្រាប់ទាញយកទេ",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "វីដេអូ MP4 ដែលបានបកប្រែរួចរាល់នឹងបង្ហាញនៅទីនេះ ដើម្បីចាក់មើល និងរក្សាទុក។",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "វីដេអូបកប្រែរួចរាល់ (${completedJobs.size} MP4)",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                }

                items(completedJobs, key = { it.id }) { job ->
                    val outputFile = job.outputVideoPath?.let { File(it) }
                    val fileExists = outputFile?.exists() == true
                    val outputSize = if (fileExists) VideoInspector.formatFileSize(outputFile!!.length()) else "—"

                    StudioCard(highlighted = true) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                VideoThumbnailBox(
                                    thumbnailPath = job.thumbnailPath,
                                    formatLabel = "MP4",
                                    durationText = VideoInspector.formatDuration(job.durationMs),
                                    modifier = Modifier.size(width = 104.dp, height = 72.dp)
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
                                    Text(
                                        text = "${job.detectedLanguage ?: "ពហុភាសា"} → ភាសាខ្មែរ • $outputSize",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyanPrimary
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        VoiceGenderChip(gender = job.parsedVoiceGender)
                                        if (job.savedToDeviceGallery) {
                                            Surface(
                                                color = EmeraldAccent.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.CheckCircle,
                                                        contentDescription = null,
                                                        tint = EmeraldAccent,
                                                        modifier = Modifier.size(13.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "បានរក្សាទុក",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = EmeraldAccent
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { if (fileExists) previewJob = job },
                                    enabled = fileExists,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("preview_video_button_${job.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = CyanPrimary,
                                        contentColor = OnCyanPrimary
                                    )
                                ) {
                                    Icon(Icons.Rounded.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ចាក់មើល", style = MaterialTheme.typography.labelLarge)
                                }

                                Button(
                                    onClick = { onSaveToDevice(job) },
                                    enabled = fileExists,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("save_mp4_button_${job.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = KhmerGold,
                                        contentColor = OnCyanPrimary
                                    )
                                ) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("រក្សាទុក MP4", style = MaterialTheme.typography.labelLarge)
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onCreateShareVideoIntent(job)?.let { intent ->
                                            context.startActivity(Intent.createChooser(intent, "ចែករំលែកវីដេអូ MP4"))
                                        }
                                    },
                                    enabled = fileExists,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("share_mp4_button_${job.id}"),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioBorder)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(17.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ចែករំលែក MP4", color = TextPrimary)
                                }

                                if (!job.outputSrtPath.isNullOrBlank() && File(job.outputSrtPath).exists()) {
                                    OutlinedButton(
                                        onClick = {
                                            onCreateShareSrtIntent(job)?.let { intent ->
                                                context.startActivity(Intent.createChooser(intent, "នាំចេញអក្សររត់ .SRT"))
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("share_srt_button_${job.id}"),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, StudioBorder)
                                    ) {
                                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(17.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("នាំចេញ .SRT", color = EmeraldAccent)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewJob?.let { job ->
        val path = job.outputVideoPath
        if (path != null && File(path).exists()) {
            ModalBottomSheet(
                onDismissRequest = { previewJob = null },
                containerColor = StudioSurface
            ) {
                VideoPlayerSheetContent(
                    title = job.fileName,
                    videoPath = path
                )
            }
        }
    }
}

@Composable
private fun VideoPlayerSheetContent(
    title: String,
    videoPath: String
) {
    val context = LocalContext.current
    val player = remember(videoPath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(videoPath))))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(12.dp))
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .testTag("exo_player_view")
        )
        Spacer(modifier = Modifier.height(28.dp))
    }
}
