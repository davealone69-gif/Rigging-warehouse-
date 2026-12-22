package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.SamplePresets
import com.example.model.ConversionStage
import com.example.model.RigCategory
import com.example.data.CostumeLayoutMode
import com.example.data.CostumeStylePreset
import com.example.model.RigDensity
import com.example.model.RigUiState
import com.example.model.SampleAsset
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.viewmodel.RigStudioScreenState

@Composable
fun StudioScreen(
    state: RigStudioScreenState,
    onImagePicked: (android.net.Uri) -> Unit,
    onSelectSample: (SampleAsset) -> Unit,
    onSelectCategory: (RigCategory) -> Unit,
    onSelectDensity: (RigDensity) -> Unit,
    onStartConversion: () -> Unit,
    onCancelConversion: () -> Unit,
    onOpenViewport: () -> Unit,
    onSelectCostumeStyle: (CostumeStylePreset) -> Unit,
    onSelectCostumeLayout: (CostumeLayoutMode) -> Unit,
    onCopyCostumePrompt: () -> Unit,
    onCollectCurrent: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onLoadElenith: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImagePicked(uri)
    }

    val isConverting = state.rigState is RigUiState.Converting
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .verticalScroll(scrollState)
                .padding(bottom = 28.dp)
        ) {
            StudioHeroHeader(onOpenDiagnostics = onOpenDiagnostics)

            Spacer(modifier = Modifier.height(16.dp))

            // Source Image Preview Card with animated scan beam during conversion
            SourceImageCard(
                state = state,
                isConverting = isConverting,
                onPickPhoto = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onCollectCurrent = onCollectCurrent,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Studio Samples Strip
            SectionLabel(
                text = stringResource(R.string.label_studio_samples),
                badge = "${SamplePresets.samples.size} READY",
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(SamplePresets.samples, key = { it.id }) { sample ->
                    val isSelected = state.customImageLabel == null && state.selectedSample.id == sample.id
                    SampleThumbCard(
                        sample = sample,
                        selected = isSelected,
                        enabled = !isConverting,
                        onClick = { onSelectSample(sample) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Rigging Archetype Chips
            SectionLabel(
                text = stringResource(R.string.label_rig_topology),
                badge = state.selectedCategory.label.uppercase(),
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(RigCategory.entries, key = { it.name }) { category ->
                    val selected = state.selectedCategory == category
                    Surface(
                        onClick = { if (!isConverting) onSelectCategory(category) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) RigCyan.copy(alpha = 0.16f) else StudioSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) RigCyan else StudioOutline
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("category_${category.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = category.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Density Selector
            SectionLabel(
                text = stringResource(R.string.label_rig_density),
                badge = if (state.selectedDensity == RigDensity.HEAD_62) "74 FACE + DENTAL" else "${state.selectedDensity.minBones}–${state.selectedDensity.maxBones} BONES",
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RigDensity.entries.forEach { density ->
                    val selected = state.selectedDensity == density
                    Surface(
                        onClick = { if (!isConverting) onSelectDensity(density) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) RigAmber.copy(alpha = 0.14f) else StudioSurface,
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) RigAmber else StudioOutline
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("density_${density.name.lowercase()}")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = density.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) RigAmber else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = if (density == RigDensity.HEAD_62) "62-74 joints" else "${density.minBones}-${density.maxBones} joints",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.selectedCategory == RigCategory.COSTUME_SHEET) {
                Column {
                    Spacer(modifier = Modifier.height(18.dp))
                    CostumeSheetStudioCard(
                        selectedStyle = state.selectedCostumeStyle,
                        selectedLayout = state.selectedCostumeLayout,
                        enabled = !isConverting,
                        onSelectStyle = onSelectCostumeStyle,
                        onSelectLayout = onSelectCostumeLayout,
                        onCopyPrompt = onCopyCostumePrompt,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Streaming Pipeline Progress or Error Banner
            AnimatedVisibility(visible = state.rigState is RigUiState.Converting) {
                val converting = state.rigState as? RigUiState.Converting
                if (converting != null) {
                    ConversionProgressCard(
                        converting = converting,
                        onCancel = onCancelConversion,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            AnimatedVisibility(visible = state.rigState is RigUiState.Error) {
                val err = state.rigState as? RigUiState.Error
                if (err != null) {
                    ConversionErrorCard(
                        message = err.message,
                        onRetry = onStartConversion,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // Primary Action CTA
            if (!isConverting) {
                Button(
                    onClick = onStartConversion,
                    enabled = state.previewBitmap != null,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RigCyan,
                        contentColor = StudioVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(56.dp)
                        .testTag("convert_rig_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = when {
                            state.selectedCategory == RigCategory.HEAD_CLONE || state.selectedDensity == RigDensity.HEAD_62 ->
                                stringResource(R.string.action_clone_head)
                            state.selectedCategory == RigCategory.COSTUME_SHEET ->
                                stringResource(R.string.action_rig_costume)
                            else -> stringResource(R.string.action_convert_rig)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                // Instant 1-tap showcase button to jump straight into Elenith's live 74-joint rig
                if (state.selectedSample.id == "sample_elenith" && state.customImageLabel == null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onLoadElenith,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .height(50.dp)
                            .testTag("studio_load_elenith_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = RigCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_load_elenith),
                            color = RigCoral,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }

            // Quick jump back to existing rigged model
            if (state.currentModel != null && state.modelStats != null && !isConverting) {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenViewport,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(52.dp)
                        .testTag("open_viewport_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewInAr,
                        contentDescription = null,
                        tint = RigCyan,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${state.currentModel.title} • ${state.modelStats.jointCount} bones",
                        color = RigCyan,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = RigCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioHeroHeader(onOpenDiagnostics: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_studio_hero),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            StudioVoid.copy(alpha = 0.94f),
                            StudioVoid.copy(alpha = 0.72f),
                            StudioVoid.copy(alpha = 0.25f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            StudioVoid.copy(alpha = 0.96f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RigCyan.copy(alpha = 0.16f))
                        .border(1.dp, RigCyan.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = RigCyan,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = RigAmber.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "3D RIG",
                        style = MaterialTheme.typography.labelSmall,
                        color = RigAmber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.studio_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = CircleShape,
            color = StudioVoid.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.45f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            IconButton(
                onClick = onOpenDiagnostics,
                modifier = Modifier.testTag("studio_diagnostics_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.HealthAndSafety,
                    contentDescription = stringResource(R.string.diagnostics_title),
                    tint = RigCyan,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SourceImageCard(
    state: RigStudioScreenState,
    isConverting: Boolean,
    onPickPhoto: () -> Unit,
    onCollectCurrent: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scanTransition = rememberInfiniteTransition(label = "scan")
    val scanY by scanTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanY"
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(
            width = 1.dp,
            color = if (isConverting) RigCyan.copy(alpha = 0.7f) else StudioOutline
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.15f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111827))
                    .then(
                        if (isConverting) {
                            Modifier.drawWithContent {
                                drawContent()
                                val y = size.height * scanY
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            RigCyan.copy(alpha = 0.25f),
                                            RigCyan.copy(alpha = 0.02f)
                                        ),
                                        startY = y - 48f,
                                        endY = y + 18f
                                    )
                                )
                                drawLine(
                                    color = RigCyan,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = 3f
                                )
                            }
                        } else Modifier
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (state.previewBitmap != null) {
                    Image(
                        bitmap = state.previewBitmap.asImageBitmap(),
                        contentDescription = "Source subject image for 3D rigging",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = "Select an image to convert",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Corner subtle label pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioVoid.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (state.customImageLabel != null) "CUSTOM INPUT" else state.selectedSample.title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = RigCyan,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.customImageLabel ?: state.selectedSample.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (state.customImageLabel != null) {
                            "Ready for AI silhouette & skeleton analysis"
                        } else {
                            state.selectedSample.subtitle
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onCollectCurrent,
                    enabled = !isConverting && state.previewBitmap != null,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("studio_collect_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = stringResource(R.string.action_save_to_collection),
                        modifier = Modifier.size(18.dp),
                        tint = RigAmber
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                OutlinedButton(
                    onClick = onPickPhoto,
                    enabled = !isConverting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioOutline),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("pick_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = RigCyan
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_pick_photo),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun SampleThumbCard(
    sample: SampleAsset,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(114.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) StudioCardElevated else StudioSurface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) RigCyan else StudioOutline,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(6.dp)
            .testTag("sample_${sample.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(98.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Color(0xFF151C26))
        ) {
            Image(
                painter = painterResource(id = sample.drawableRes),
                contentDescription = sample.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected sample",
                    tint = RigCyan,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .background(StudioVoid.copy(alpha = 0.7f), CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = sample.title,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) RigCyan else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = sample.suggestedCategory.label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun ConversionProgressCard(
    converting: RigUiState.Converting,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCardElevated),
        border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = converting.stage.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = RigCyan
                    )
                    Text(
                        text = converting.detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_conversion_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_cancel))
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { converting.stage.progress },
                color = RigCyan,
                trackColor = StudioSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val stages = listOf(
                    ConversionStage.ANALYZING_SILHOUETTE to "Vision",
                    ConversionStage.RIGGING_SKELETON to "Skeleton",
                    ConversionStage.SYNTHESIZING_MESH to "Mesh",
                    ConversionStage.BINDING_WEIGHTS to "Weights"
                )
                stages.forEach { (st, label) ->
                    val reached = converting.stage.ordinal >= st.ordinal
                    val active = converting.stage == st
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = when {
                            active -> RigCyan.copy(alpha = 0.2f)
                            reached -> RigMint.copy(alpha = 0.14f)
                            else -> StudioSurface
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                active -> RigCyan
                                reached -> RigMint.copy(alpha = 0.45f)
                                else -> StudioOutline
                            }
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 5.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    active -> RigCyan
                                    reached -> RigMint
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversionErrorCard(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = RigCoral.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.5f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = RigCoral,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            TextButton(
                onClick = onRetry,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("retry_conversion_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = RigCoral, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.action_retry), color = RigCoral)
            }
        }
    }
}

@Composable
private fun SectionLabel(
    text: String,
    badge: String,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            color = RigCyan
        )
    }
}
