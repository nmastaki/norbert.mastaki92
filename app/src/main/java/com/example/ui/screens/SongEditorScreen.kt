package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.AudioPlayerController
import com.example.audio.formatDuration
import com.example.data.model.CoverPreset
import com.example.data.model.Song
import com.example.data.model.SongStatus
import com.example.ui.components.SongCoverImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongEditorScreen(
    existingSong: Song?,
    defaultArtistName: String,
    defaultPromoTagline: String,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (
        editingSongId: String?,
        title: String,
        artistName: String,
        genre: String,
        promoMessage: String,
        shareLink: String,
        coverPreset: CoverPreset,
        localCoverUri: String,
        localAudioUri: String,
        audioFileName: String,
        durationMs: Long,
        status: SongStatus
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember(existingSong?.id) { mutableStateOf(existingSong?.title ?: "") }
    var artistName by remember(existingSong?.id) {
        mutableStateOf(existingSong?.artistName?.ifBlank { defaultArtistName } ?: defaultArtistName)
    }
    var genre by remember(existingSong?.id) {
        mutableStateOf(existingSong?.genre?.ifBlank { "Afro-Acoustic" } ?: "Afro-Acoustic")
    }
    var promoMessage by remember(existingSong?.id) {
        mutableStateOf(
            existingSong?.promoMessage ?: defaultPromoTagline.ifBlank {
                "Voici mon nouveau morceau ! Dis-moi ce que tu en penses."
            }
        )
    }
    var shareLink by remember(existingSong?.id) { mutableStateOf(existingSong?.shareLink ?: "") }
    var coverPreset by remember(existingSong?.id) {
        mutableStateOf(CoverPreset.fromKey(existingSong?.coverPreset ?: CoverPreset.ACOUSTIC.key))
    }
    var localCoverUri by remember(existingSong?.id) { mutableStateOf(existingSong?.localCoverUri ?: "") }
    var localAudioUri by remember(existingSong?.id) { mutableStateOf(existingSong?.localAudioUri ?: "") }
    var audioFileName by remember(existingSong?.id) { mutableStateOf(existingSong?.audioFileName ?: "") }
    var durationMs by remember(existingSong?.id) { mutableLongStateOf(existingSong?.durationMs ?: 0L) }
    var status by remember(existingSong?.id) {
        mutableStateOf(SongStatus.fromKey(existingSong?.status ?: SongStatus.DRAFT.key))
    }
    var generatingPreview by remember { mutableStateOf(false) }

    val genreSuggestions = listOf(
        "Afro-Acoustic", "Rumba", "Afrobeats", "Gospel", "R&B", "Hip-Hop", "Pop", "Folk"
    )

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            val meta = AudioPlayerController.extractAudioMetadata(context, uri)
            localAudioUri = uri.toString()
            audioFileName = meta.fileName.take(180)
            durationMs = meta.durationMs
            if (title.isBlank()) {
                title = meta.fileName.substringBeforeLast('.').replace('_', ' ').take(100)
            }
        }
    }

    val coverPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            localCoverUri = uri.toString()
            coverPreset = CoverPreset.CUSTOM
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (existingSong == null) stringResource(R.string.action_new_song)
                        else "Modifier la chanson",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("editor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Audio Import Card
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AudioFile,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = stringResource(R.string.label_audio_file),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (localAudioUri.isNotBlank()) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = audioFileName.ifBlank { "Fichier audio importé" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (durationMs > 0L) "Durée : ${formatDuration(durationMs)}" else "Prêt pour l'écoute",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { audioPicker.launch(arrayOf("audio/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("import_audio_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importer MP3/WAV", maxLines = 1)
                            }

                            OutlinedButton(
                                onClick = {
                                    generatingPreview = true
                                    scope.launch {
                                        val (uri, meta) = AudioPlayerController.createAcousticPreviewWav(context)
                                        localAudioUri = uri.toString()
                                        audioFileName = meta.fileName
                                        durationMs = meta.durationMs
                                        generatingPreview = false
                                    }
                                },
                                enabled = !generatingPreview,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("generate_preview_audio_button"),
                                shape = MaterialTheme.shapes.small
                            ) {
                                if (generatingPreview) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Aperçu guitare", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Cover Art Selection
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.label_cover_art),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(
                                onClick = {
                                    coverPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .height(42.dp)
                                    .testTag("pick_cover_photo_button"),
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_pick_cover))
                            }
                        }

                        val presetsToShow = buildList {
                            add(CoverPreset.ACOUSTIC)
                            add(CoverPreset.ELECTRIC)
                            add(CoverPreset.STUDIO)
                            if (localCoverUri.isNotBlank()) add(CoverPreset.CUSTOM)
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(presetsToShow) { preset ->
                                val isSelected = coverPreset == preset
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { coverPreset = preset }
                                        .padding(4.dp)
                                ) {
                                    SongCoverImage(
                                        coverPreset = preset.key,
                                        localCoverUri = if (preset == CoverPreset.CUSTOM) localCoverUri else "",
                                        contentDescription = preset.label,
                                        modifier = Modifier
                                            .size(84.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Song Metadata Fields
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100) },
                    label = { Text(stringResource(R.string.label_song_title)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("song_title_input")
                )

                OutlinedTextField(
                    value = artistName,
                    onValueChange = { artistName = it.take(80) },
                    label = { Text(stringResource(R.string.label_artist_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("song_artist_input")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it.take(40) },
                        label = { Text(stringResource(R.string.label_genre)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(genreSuggestions) { item ->
                            FilterChip(
                                selected = genre == item,
                                onClick = { genre = item },
                                label = { Text(item) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = promoMessage,
                    onValueChange = { promoMessage = it.take(400) },
                    label = { Text(stringResource(R.string.label_promo_message)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("song_promo_input")
                )

                OutlinedTextField(
                    value = shareLink,
                    onValueChange = { shareLink = it.take(300) },
                    label = { Text(stringResource(R.string.label_share_link)) },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Statut :", style = MaterialTheme.typography.labelLarge)
                    SongStatus.entries.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s.label) }
                        )
                    }
                }

                Button(
                    onClick = {
                        onSave(
                            existingSong?.id,
                            title,
                            artistName,
                            genre,
                            promoMessage,
                            shareLink,
                            coverPreset,
                            localCoverUri,
                            localAudioUri,
                            audioFileName,
                            durationMs,
                            status
                        )
                    },
                    enabled = !isBusy && title.isNotBlank() && artistName.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("save_song_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
