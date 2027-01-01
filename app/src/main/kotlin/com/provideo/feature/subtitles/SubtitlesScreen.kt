package com.provideo.feature.subtitles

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.HearingDisabled
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provideo.core.common.FormatUtils
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.SubtitleFontFamily

private val SUBTITLE_LANGS = listOf(
    "en" to "EN",
    "ar" to "AR",
    "es" to "ES",
    "fr" to "FR",
    "de" to "DE",
    "hi" to "HI",
    "ja" to "JA",
    "zh-cn" to "ZH"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSubtitlesScreen(
    viewModel: SubtitlesViewModel,
    videoId: Long,
    initialTitle: String,
    videoUri: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.onlineState.collectAsStateWithLifecycle()

    LaunchedEffect(initialTitle, videoUri) {
        viewModel.initializeForVideo(initialTitle, videoUri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Online Subtitles", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    TextButton(onClick = onOpenSettings) {
                        Text("API Config", color = ProVideoColors.AccentGold)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!state.hasApiKeyConfigured && state.proxyUrl.isBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("OpenSubtitles API Setup Needed", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "ProVideo does not bundle private API keys in the APK. Configure your backend proxy URL (recommended) or personal OpenSubtitles API key in Subtitle Settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ProVideoColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onOpenSettings) { Text("Configure OpenSubtitles") }
                        }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    label = { Text("Movie title or release filename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.imdbId,
                    onValueChange = viewModel::updateImdbId,
                    label = { Text("IMDb ID (optional, e.g. tt0133093)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                state.computedHash?.let { hash ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Computed file hash: $hash", style = MaterialTheme.typography.labelMedium, color = ProVideoColors.AccentTeal)
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SUBTITLE_LANGS) { (code, label) ->
                        FilterChip(
                            selected = code in state.selectedLanguages,
                            onClick = { viewModel.toggleLanguage(code) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = viewModel::search,
                    enabled = !state.isSearching,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (state.isSearching) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ProVideoColors.OnAccent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Searching...")
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Search OpenSubtitles", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            state.errorMessage?.let { msg ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.AccentCrimson.copy(alpha = 0.16f))) {
                        Text(msg, color = ProVideoColors.AccentCrimson, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            state.successMessage?.let { msg ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = ProVideoColors.AccentEmerald.copy(alpha = 0.16f))) {
                        Text(msg, color = ProVideoColors.AccentEmerald, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            items(state.results, key = { it.fileId }) { item ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium, color = ProVideoColors.TextPrimary)
                            Text(item.releaseName, style = MaterialTheme.typography.bodyMedium, color = ProVideoColors.TextSecondary, maxLines = 2)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(text = item.language.uppercase(), contentColor = ProVideoColors.AccentGold)
                                BadgePill(text = item.format.name, contentColor = ProVideoColors.AccentTeal)
                                BadgePill(text = "${item.downloadCount} dl")
                                if (item.hearingImpaired) {
                                    Icon(Icons.Rounded.HearingDisabled, contentDescription = "HI", tint = ProVideoColors.TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        IconButton(
                            enabled = state.isDownloadingId == null,
                            onClick = { viewModel.downloadAndLoad(item, videoId) }
                        ) {
                            if (state.isDownloadingId == item.fileId) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = ProVideoColors.AccentGold)
                            } else {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = "Download subtitle", tint = ProVideoColors.AccentGold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSettingsScreen(
    viewModel: SubtitlesViewModel,
    onBack: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val online by viewModel.onlineState.collectAsStateWithLifecycle()
    val style = settings.subtitleStyle

    var proxyDraft by remember(online.proxyUrl) { mutableStateOf(online.proxyUrl) }
    var apiKeyDraft by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = { Text("Subtitles & Styling", style = MaterialTheme.typography.titleLarge) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Preview Card
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .background(Color(0xFF0A0A0D), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val font = when (style.fontFamily) {
                        SubtitleFontFamily.SANS_SERIF -> FontFamily.SansSerif
                        SubtitleFontFamily.SERIF -> FontFamily.Serif
                        SubtitleFontFamily.MONOSPACE -> FontFamily.Monospace
                        SubtitleFontFamily.CONDENSED -> FontFamily.SansSerif
                    }
                    Text(
                        text = "The theatre is ready for tonight's feature.",
                        color = Color(style.textColorHex),
                        fontSize = style.fontSizeSp.sp,
                        fontFamily = font,
                        modifier = Modifier
                            .padding(bottom = (style.bottomMarginFraction * 160f).dp)
                            .background(Color.Black.copy(alpha = style.backgroundOpacity), RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            item {
                Text("Font Size: ${style.fontSizeSp.toInt()} sp", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = style.fontSizeSp,
                    onValueChange = { sz -> viewModel.updateSubtitleStyle { it.copy(fontSizeSp = sz) } },
                    valueRange = 12f..34f,
                    colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentGold, activeTrackColor = ProVideoColors.AccentGold)
                )
            }

            item {
                Text("Background Opacity: ${(style.backgroundOpacity * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = style.backgroundOpacity,
                    onValueChange = { op -> viewModel.updateSubtitleStyle { it.copy(backgroundOpacity = op) } },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentGold, activeTrackColor = ProVideoColors.AccentGold)
                )
            }

            item {
                Text("Bottom Position: ${(style.bottomMarginFraction * 100).toInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = style.bottomMarginFraction,
                    onValueChange = { pos -> viewModel.updateSubtitleStyle { it.copy(bottomMarginFraction = pos) } },
                    valueRange = 0.02f..0.30f,
                    colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentGold, activeTrackColor = ProVideoColors.AccentGold)
                )
            }

            item {
                Text("Text Color", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0xFFFFFFFFL to "White",
                        0xFFFFD54FL to "Cinema Yellow",
                        0xFF4FD1C5L to "Cyan",
                        0xFFB0BEC5L to "Soft Grey"
                    ).forEach { (hex, label) ->
                        FilterChip(
                            selected = style.textColorHex == hex,
                            onClick = { viewModel.updateSubtitleStyle { it.copy(textColorHex = hex) } },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                Text("Font Family", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubtitleFontFamily.entries.forEach { family ->
                        FilterChip(
                            selected = style.fontFamily == family,
                            onClick = { viewModel.updateSubtitleStyle { it.copy(fontFamily = family) } },
                            label = { Text(family.name.replace('_', ' ')) }
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Drop Shadow", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = style.shadowEnabled,
                        onCheckedChange = { on -> viewModel.updateSubtitleStyle { it.copy(shadowEnabled = on) } }
                    )
                }
            }

            item {
                Text("Default Delay (LibVLC live sync): ${FormatUtils.formatDelayMs(style.delayMs)}", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = style.delayMs.toFloat(),
                    onValueChange = { d -> viewModel.updateSubtitleStyle { it.copy(delayMs = (d / 100f).toLong() * 100L) } },
                    valueRange = -5000f..5000f,
                    colors = SliderDefaults.colors(thumbColor = ProVideoColors.AccentTeal, activeTrackColor = ProVideoColors.AccentTeal)
                )
            }

            item {
                Text("Preferred Language", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SUBTITLE_LANGS) { (code, label) ->
                        FilterChip(
                            selected = settings.preferredSubtitleLanguage == code,
                            onClick = { viewModel.setPreferredLanguage(code) },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("OpenSubtitles REST API Configuration", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        Text(
                            "For production apps, route requests through a backend proxy to keep API credentials off client devices. Alternatively enter a personal OpenSubtitles API key, stored encrypted in Android Keystore.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ProVideoColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = proxyDraft,
                            onValueChange = { proxyDraft = it },
                            label = { Text("Backend Proxy Base URL (optional)") },
                            placeholder = { Text("https://your-proxy.example.com/api/v1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = { apiKeyDraft = it },
                            label = {
                                Text(if (online.hasApiKeyConfigured) "Replace API Key (saved in Keystore)" else "Personal API Key (optional)")
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    viewModel.saveProxyAndKey(proxyDraft, apiKeyDraft)
                                    apiKeyDraft = ""
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent)
                            ) {
                                Text("Save")
                            }
                            if (online.hasApiKeyConfigured) {
                                OutlinedButton(onClick = viewModel::clearApiKey) {
                                    Text("Clear Key")
                                }
                            }
                        }
                        online.successMessage?.let {
                            Text(it, color = ProVideoColors.AccentEmerald, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
