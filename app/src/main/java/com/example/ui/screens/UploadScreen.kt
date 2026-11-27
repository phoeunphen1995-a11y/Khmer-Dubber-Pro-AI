package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.StagedVideoDraft
import com.example.data.model.VoiceGender
import com.example.pipeline.VideoInspector
import com.example.ui.UploadUiState
import com.example.ui.components.StudioBadge
import com.example.ui.components.StudioCard
import com.example.ui.components.VideoThumbnailBox
import com.example.ui.components.VoiceGenderChip
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber

@Composable
fun UploadScreen(
    state: UploadUiState,
    onVideosPicked: (List<Uri>) -> Unit,
    onSelectVoice: (VoiceGender) -> Unit,
    onToggleSubtitles: (Boolean) -> Unit,
    onTogglePreserveBgm: (Boolean) -> Unit,
    onToggleDraftVoice: (String) -> Unit,
    onRemoveDraft: (String) -> Unit,
    onDismissWarnings: () -> Unit,
    onStartTranslation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) onVideosPicked(uris)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) onVideosPicked(uris)
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Studio Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(StudioSurfaceElevated)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_studio_hero),
                        contentDescription = "ផ្ទាំងស្ទូឌីយោបកប្រែវីដេអូ AI ខ្មែរ",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x55080B12),
                                        Color(0xCC080B12),
                                        Color(0xF5080B12)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StudioBadge(text = "MP4 / MOV", accent = CyanPrimary)
                            StudioBadge(text = "គាំទ្រវីដេអូវែង (៣ ម៉ោង)", accent = KhmerGold)
                            StudioBadge(text = "២ ព្រមគ្នា", accent = EmeraldAccent)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Khmer AI Video Translator Pro",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "បកប្រែសំឡេងវីដេអូពហុភាសាជាភាសាខ្មែរធម្មជាតិ ជាមួយសំឡេង AI ប្រុស/ស្រី អក្សររត់ និងភ្លេងផ្ទៃខាងក្រោយ",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Pickers Card
            item {
                StudioCard(highlighted = true) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "បង្ហោះវីដេអូច្រើនក្នុងពេលតែមួយ",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "ជ្រើសរើសវីដេអូ MP4 ឬ MOV (ទាំងវីដេអូខ្លី និងវីដេអូវែងរហូតដល់ ៣ ម៉ោង)។ ប្រព័ន្ធនឹងបែងចែកសំឡេង និងវិភាគភាសាស្វ័យប្រវត្តិ។",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("pick_gallery_videos_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPrimary,
                                contentColor = OnCyanPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ជ្រើសវីដេអូច្រើនពីវិចិត្រសាល",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                documentPickerLauncher.launch(arrayOf("video/mp4", "video/quicktime"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pick_document_videos_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = KhmerGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ជ្រើសឯកសារ MP4 / MOV ពីឧបករណ៍",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary
                            )
                        }

                        if (state.isInspecting) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = CyanPrimary
                                )
                                Text(
                                    text = "កំពុងត្រួតពិនិត្យទម្រង់ និងរយៈពេលវីដេអូ...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CyanPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Warnings if any invalid files were picked
            if (state.warnings.isNotEmpty()) {
                item {
                    Surface(
                        color = ErrorRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, ErrorRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = WarningAmber,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "ឯកសារមិនត្រឹមត្រូវតាមលក្ខខណ្ឌ",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = WarningAmber
                                    )
                                }
                                IconButton(
                                    onClick = onDismissWarnings,
                                    modifier = Modifier.testTag("dismiss_warnings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "បិទការព្រមាន",
                                        tint = TextSecondary
                                    )
                                }
                            }
                            state.warnings.forEach { msg ->
                                Text(
                                    text = "• $msg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Translation Options Card
            item {
                StudioCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = "ជម្រើសបកប្រែ និងសំឡេង AI ខ្មែរ",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )

                        // Male / Female voice cards
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceGender.entries.forEach { gender ->
                                val selected = state.selectedVoice == gender
                                val accent = if (gender == VoiceGender.FEMALE) KhmerGold else CyanPrimary
                                Surface(
                                    color = if (selected) accent.copy(alpha = 0.16f) else StudioSurfaceHighlight,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) accent else StudioBorder
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onSelectVoice(gender) }
                                        .testTag("voice_option_${gender.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (gender == VoiceGender.FEMALE) Icons.Rounded.Female else Icons.Rounded.Male,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = gender.khmerTitle,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary
                                            )
                                            Text(
                                                text = gender.khmerDescription,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Synchronized Khmer Subtitles Switch
                        OptionSwitchRow(
                            icon = Icons.Rounded.Subtitles,
                            title = "បន្ថែមអក្សររត់ខ្មែរតាមពេលវេលា",
                            subtitle = "បង្ហាញអក្សររត់ភាសាខ្មែរសមកាលកម្មលើវីដេអូ និងឯកសារ .SRT",
                            checked = state.burnSubtitles,
                            onCheckedChange = onToggleSubtitles,
                            testTag = "toggle_subtitles_switch"
                        )

                        // Preserve BGM Switch
                        OptionSwitchRow(
                            icon = Icons.Rounded.MusicNote,
                            title = "រក្សាភ្លេងផ្ទៃខាងក្រោយ (BGM)",
                            subtitle = "កាត់បន្ថយសំឡេងនិយាយដើម ជំនួសដោយសំឡេងខ្មែរ និងរក្សាភ្លេងដើម",
                            checked = state.preserveBgm,
                            onCheckedChange = onTogglePreserveBgm,
                            testTag = "toggle_preserve_bgm_switch"
                        )
                    }
                }
            }

            // Staged Videos Queue Preview
            if (state.stagedDrafts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "វីដេអូត្រៀមបកប្រែ (${state.stagedDrafts.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "ចុចលើសំឡេងដើម្បីប្តូរ ប្រុស/ស្រី",
                            style = MaterialTheme.typography.bodySmall,
                            color = CyanPrimary
                        )
                    }
                }

                items(state.stagedDrafts, key = { it.uriString }) { draft ->
                    StagedVideoRowCard(
                        draft = draft,
                        onToggleVoice = { onToggleDraftVoice(draft.uriString) },
                        onRemove = { onRemoveDraft(draft.uriString) }
                    )
                }

                item {
                    Button(
                        onClick = onStartTranslation,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("start_batch_translation_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = KhmerGold,
                            contentColor = Color(0xFF1E1400)
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ចាប់ផ្តើមបកប្រែទាំងអស់ (${state.stagedDrafts.size} វីដេអូ)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceHighlight),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CyanPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnCyanPrimary,
                checkedTrackColor = CyanPrimary,
                uncheckedTrackColor = StudioSurfaceHighlight
            )
        )
    }
}

@Composable
private fun StagedVideoRowCard(
    draft: StagedVideoDraft,
    onToggleVoice: () -> Unit,
    onRemove: () -> Unit
) {
    StudioCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            VideoThumbnailBox(
                thumbnailPath = draft.thumbnailPath,
                formatLabel = draft.format.label,
                durationText = VideoInspector.formatDuration(draft.durationMs),
                modifier = Modifier.size(width = 104.dp, height = 72.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = draft.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${draft.width}×${draft.height} • ${VideoInspector.formatFileSize(draft.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleVoice)
                        .testTag("toggle_draft_voice_button")
                ) {
                    VoiceGenderChip(gender = draft.voiceGender)
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("remove_draft_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "ដកវីដេអូចេញ",
                    tint = TextSecondary
                )
            }
        }
    }
}
