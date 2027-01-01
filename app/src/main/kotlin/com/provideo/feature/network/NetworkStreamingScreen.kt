package com.provideo.feature.network

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.provideo.core.design.components.BadgePill
import com.provideo.core.design.components.EmptyStatePanel
import com.provideo.core.design.theme.ProVideoColors
import com.provideo.domain.model.PlaybackEngineType

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkStreamingScreen(
    viewModel: NetworkStreamingViewModel,
    onBack: () -> Unit,
    onPlayStream: (url: String, title: String, engine: PlaybackEngineType, streamId: Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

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
                title = { Text("Network Streaming", style = MaterialTheme.typography.titleLarge) }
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
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Open Stream URL", style = MaterialTheme.typography.titleMedium, color = ProVideoColors.AccentGold)
                        OutlinedTextField(
                            value = state.urlInput,
                            onValueChange = viewModel::updateUrl,
                            label = { Text("Stream URL") },
                            placeholder = { Text("https://.../stream.m3u8 or rtsp:// or smb://") },
                            singleLine = true,
                            isError = state.validationError != null,
                            modifier = Modifier.fillMaxWidth()
                        )
                        state.validationError?.let {
                            Text(it, color = ProVideoColors.AccentCrimson, style = MaterialTheme.typography.labelMedium)
                        }
                        if (state.detectedProtocol != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                BadgePill(text = state.detectedProtocol!!.name, contentColor = ProVideoColors.AccentTeal)
                                BadgePill(text = "Engine: ${state.recommendedEngine.name}", contentColor = ProVideoColors.AccentGold)
                            }
                        }
                        OutlinedTextField(
                            value = state.titleInput,
                            onValueChange = viewModel::updateTitle,
                            label = { Text("Display title (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = state.usernameInput,
                                onValueChange = viewModel::updateUsername,
                                label = { Text("Username (optional)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = state.passwordInput,
                                onValueChange = viewModel::updatePassword,
                                label = { Text("Password") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Save as favorite stream", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = state.saveAsFavorite, onCheckedChange = viewModel::setSaveFavorite)
                        }
                        Text(
                            "Passwords are encrypted using Android Keystore and never written to logs. SMB/FTP/SFTP require the LibVLC engine.",
                            style = MaterialTheme.typography.labelMedium,
                            color = ProVideoColors.TextTertiary
                        )
                        Button(
                            onClick = { viewModel.submitAndPlay(onPlayStream) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = ProVideoColors.AccentGold, contentColor = ProVideoColors.OnAccent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play Stream", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            item {
                Text("Saved & Recent Streams", style = MaterialTheme.typography.titleLarge)
            }

            if (state.streams.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Public,
                        title = "No saved streams",
                        message = "Supports HTTP, HTTPS, HLS (.m3u8), MPEG-DASH (.mpd), RTSP, and SMB/FTP/SFTP via LibVLC."
                    )
                }
            } else {
                items(state.streams, key = { it.id }) { stream ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val engine = viewModel.recommendEngineFor(stream)
                                onPlayStream(stream.url, stream.title, engine, stream.id)
                            },
                        colors = CardDefaults.cardColors(containerColor = ProVideoColors.SurfaceCard),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stream.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (stream.hasStoredPassword) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(Icons.Outlined.Lock, contentDescription = "Authenticated", tint = ProVideoColors.AccentTeal, modifier = Modifier.height(14.dp))
                                    }
                                }
                                Text(
                                    stream.url,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ProVideoColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                BadgePill(text = stream.protocol.name, contentColor = ProVideoColors.AccentGold)
                            }
                            IconButton(onClick = { viewModel.toggleFavorite(stream.id) }) {
                                Icon(
                                    imageVector = if (stream.isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favorite stream",
                                    tint = if (stream.isFavorite) ProVideoColors.AccentGold else ProVideoColors.TextTertiary
                                )
                            }
                            IconButton(onClick = { viewModel.deleteStream(stream.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete stream", tint = ProVideoColors.AccentCrimson)
                            }
                        }
                    }
                }
            }
        }
    }
}
