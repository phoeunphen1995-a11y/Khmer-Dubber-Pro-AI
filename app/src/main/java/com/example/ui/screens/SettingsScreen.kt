package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Male
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.UserSettings
import com.example.data.model.VoiceGender
import com.example.ui.components.StudioCard
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.KhmerGold
import com.example.ui.theme.OnCyanPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "ការកំណត់ស្ទូឌីយោ AI",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
            }

            // Default AI Voice Settings
            item {
                StudioCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "សំឡេង AI ខ្មែរលំនាំដើម",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            VoiceGender.entries.forEach { gender ->
                                val selected = settings.defaultVoiceGender == gender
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
                                        .heightIn(min = 54.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            onUpdateSettings { it.copy(defaultVoiceGender = gender) }
                                        }
                                        .testTag("settings_voice_${gender.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (gender == VoiceGender.FEMALE) Icons.Rounded.Female else Icons.Rounded.Male,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = gender.khmerTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
                                        )
                                    }
                                }
                            }
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("កម្រិតសំឡេង AI ខ្មែរ", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("${(settings.khmerVoiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                            }
                            Slider(
                                value = settings.khmerVoiceVolume,
                                onValueChange = { v -> onUpdateSettings { it.copy(khmerVoiceVolume = v) } },
                                valueRange = 0.5f..1.5f,
                                colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary),
                                modifier = Modifier.testTag("khmer_voice_volume_slider")
                            )
                        }
                    }
                }
            }

            // Subtitles & BGM Settings
            item {
                StudioCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = KhmerGold)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("បញ្ចូលអក្សររត់ខ្មែរលើវីដេអូ", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("បង្ហាញអក្សររត់ខ្មែរសមកាលកម្មដោយស្វ័យប្រវត្តិ", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = settings.burnSubtitles,
                                onCheckedChange = { checked -> onUpdateSettings { it.copy(burnSubtitles = checked) } },
                                modifier = Modifier.testTag("settings_burn_subtitles_switch"),
                                colors = SwitchDefaults.colors(checkedThumbColor = OnCyanPrimary, checkedTrackColor = CyanPrimary)
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("ទំហំអក្សររត់ខ្មែរ", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("${settings.subtitleFontSizeSp.toInt()} sp", style = MaterialTheme.typography.labelMedium, color = KhmerGold)
                            }
                            Slider(
                                value = settings.subtitleFontSizeSp,
                                onValueChange = { v -> onUpdateSettings { it.copy(subtitleFontSizeSp = v) } },
                                valueRange = 14f..30f,
                                colors = SliderDefaults.colors(thumbColor = KhmerGold, activeTrackColor = KhmerGold),
                                modifier = Modifier.testTag("subtitle_size_slider")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CyanPrimary)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("រក្សាភ្លេងផ្ទៃខាងក្រោយ (BGM)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("រក្សាតន្ត្រីដើម និងបន្ថយសំឡេងនិយាយដើម", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = settings.preserveBgm,
                                onCheckedChange = { checked -> onUpdateSettings { it.copy(preserveBgm = checked) } },
                                modifier = Modifier.testTag("settings_preserve_bgm_switch"),
                                colors = SwitchDefaults.colors(checkedThumbColor = OnCyanPrimary, checkedTrackColor = CyanPrimary)
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("កម្រិតភ្លេងផ្ទៃខាងក្រោយ", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                Text("${(settings.bgmVolume * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = CyanPrimary)
                            }
                            Slider(
                                value = settings.bgmVolume,
                                onValueChange = { v -> onUpdateSettings { it.copy(bgmVolume = v) } },
                                valueRange = 0.05f..0.7f,
                                colors = SliderDefaults.colors(thumbColor = CyanPrimary, activeTrackColor = CyanPrimary),
                                modifier = Modifier.testTag("bgm_volume_slider")
                            )
                        }
                    }
                }
            }

            // Security & Server-Side Backend API Settings
            item {
                StudioCard(highlighted = true) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = EmeraldAccent)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "សុវត្ថិភាព Server-Side API",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                        }
                        Surface(
                            color = EmeraldAccent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = EmeraldAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "ប្រើប្រាស់ Firebase AI Logic + App Check ដោយសុវត្ថិភាព (មិនមាន API Key ផ្ទុកក្នុងកម្មវិធីទេ)។",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ភ្ជាប់ម៉ាស៊ីនមេ FFmpeg ផ្ទាល់ខ្លួន (HTTPS)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text("បញ្ជូនវីដេអូទៅ Server-Side Backend API ប្រសិនបើអ្នកមាន", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Switch(
                                checked = settings.useCustomServerBackend,
                                onCheckedChange = { checked ->
                                    onUpdateSettings { it.copy(useCustomServerBackend = checked) }
                                },
                                modifier = Modifier.testTag("settings_custom_backend_switch"),
                                colors = SwitchDefaults.colors(checkedThumbColor = OnCyanPrimary, checkedTrackColor = CyanPrimary)
                            )
                        }

                        if (settings.useCustomServerBackend) {
                            OutlinedTextField(
                                value = settings.backendBaseUrl,
                                onValueChange = { url -> onUpdateSettings { it.copy(backendBaseUrl = url) } },
                                label = { Text("HTTPS Backend Base URL") },
                                placeholder = { Text("https://api.example.com/", color = TextMuted) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedContainerColor = StudioSurfaceElevated,
                                    unfocusedContainerColor = StudioSurfaceElevated
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backend_url_input")
                            )

                            OutlinedTextField(
                                value = settings.backendAuthToken,
                                onValueChange = { tok -> onUpdateSettings { it.copy(backendAuthToken = tok) } },
                                label = { Text("Bearer Token (ស្រេចចិត្ត)") },
                                leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextSecondary) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CyanPrimary,
                                    unfocusedBorderColor = StudioBorder,
                                    focusedContainerColor = StudioSurfaceElevated,
                                    unfocusedContainerColor = StudioSurfaceElevated
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backend_token_input")
                            )
                        }
                    }
                }
            }
        }
    }
}
