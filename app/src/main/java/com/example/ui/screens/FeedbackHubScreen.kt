package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FeedbackReaction
import com.example.data.model.ListenerFeedback
import com.example.data.model.Song
import com.example.data.model.UiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun FeedbackHubScreen(
    songsState: UiState<List<Song>>,
    selectedSongId: String?,
    feedbackState: UiState<List<ListenerFeedback>>,
    onSelectSong: (String) -> Unit,
    onAddFeedback: (
        songId: String,
        listenerName: String,
        channel: String,
        reaction: FeedbackReaction,
        comment: String,
        rating: Int,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteFeedback: (songId: String, feedbackId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val songs = (songsState as? UiState.Success)?.data ?: emptyList()
    val activeSong = songs.firstOrNull { it.id == selectedSongId } ?: songs.firstOrNull()
    var showAddDialog by remember { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Retours d'écoute",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Suivez les avis de vos proches et auditeurs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (activeSong != null) {
                        Button(
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_feedback_button")
                        ) {
                            Icon(Icons.Rounded.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Noter")
                        }
                    }
                }
            }

            if (activeSong == null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forum,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Aucune chanson sélectionnée",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Ajoutez une chanson sur votre plateforme musicale pour suivre les retours d'écoute.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                if (songs.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(songs, key = { it.id }) { song ->
                                FilterChip(
                                    selected = song.id == activeSong.id,
                                    onClick = { onSelectSong(song.id) },
                                    label = { Text(song.title) }
                                )
                            }
                        }
                    }
                }

                when (feedbackState) {
                    UiState.Loading -> {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = feedbackState.message,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val feedbackList = feedbackState.data
                        item {
                            FeedbackSummaryCard(songTitle = activeSong.title, items = feedbackList)
                        }

                        if (feedbackList.isEmpty()) {
                            item {
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = stringResource(R.string.empty_feedback_title),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = stringResource(R.string.empty_feedback_subtitle),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(feedbackList, key = { it.id }) { item ->
                                FeedbackItemCard(
                                    item = item,
                                    onDelete = { onDeleteFeedback(activeSong.id, item.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog && activeSong != null) {
        AddFeedbackDialog(
            songTitle = activeSong.title,
            onDismiss = { showAddDialog = false },
            onSave = { name, channel, reaction, comment, rating ->
                onAddFeedback(activeSong.id, name, channel, reaction, comment, rating) {
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun FeedbackSummaryCard(
    songTitle: String,
    items: List<ListenerFeedback>
) {
    val avg = if (items.isEmpty()) 0.0 else items.map { it.rating }.average()
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = songTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${items.size} avis enregistrés",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (items.isEmpty()) "—" else "%.1f/5".format(avg),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun FeedbackItemCard(
    item: ListenerFeedback,
    onDelete: () -> Unit
) {
    val reaction = FeedbackReaction.fromKey(item.reaction)
    val dateFormat = remember { SimpleDateFormat("dd MMM", Locale.FRENCH) }
    val dateLabel = item.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Aujourd'hui"

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = reaction.emoji, style = MaterialTheme.typography.titleLarge)
                    Column {
                        Text(
                            text = item.listenerName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${item.channel} • $dateLabel • ${item.rating}/5 ★",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Supprimer le retour",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = item.comment,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun AddFeedbackDialog(
    songTitle: String,
    onDismiss: () -> Unit,
    onSave: (String, String, FeedbackReaction, String, Int) -> Unit
) {
    var listenerName by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("WhatsApp") }
    var reaction by remember { mutableStateOf(FeedbackReaction.FIRE) }
    var comment by remember { mutableStateOf("") }
    var rating by remember { mutableIntStateOf(5) }
    val channels = listOf("WhatsApp", "Instagram", "Messages", "Écoute directe")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Retour pour « $songTitle »") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = listenerName,
                    onValueChange = { listenerName = it.take(60) },
                    label = { Text(stringResource(R.string.label_listener_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feedback_listener_input")
                )

                Text("Canal", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(channels) { ch ->
                        FilterChip(
                            selected = channel == ch,
                            onClick = { channel = ch },
                            label = { Text(ch) }
                        )
                    }
                }

                Text("Réaction", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FeedbackReaction.entries) { rx ->
                        FilterChip(
                            selected = reaction == rx,
                            onClick = { reaction = rx },
                            label = { Text("${rx.emoji} ${rx.label}") }
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Note :", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(8.dp))
                    (1..5).forEach { star ->
                        IconButton(
                            onClick = { rating = star },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star étoiles",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(400) },
                    label = { Text(stringResource(R.string.label_comment)) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("feedback_comment_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(listenerName, channel, reaction, comment, rating) },
                enabled = listenerName.isNotBlank() && comment.isNotBlank(),
                modifier = Modifier.testTag("save_feedback_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
