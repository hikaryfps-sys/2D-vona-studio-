package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BoneNode
import com.example.model.InterpolationCurve
import com.example.model.PhysicsConfig
import com.example.model.PuppetLayer
import com.example.model.RightPanelTab
import com.example.ui.DecomposeSessionState
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCanvasCheckerA
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarning

@Composable
fun RightStudioPanel(
    activeTab: RightPanelTab,
    layers: List<PuppetLayer>,
    bones: List<BoneNode>,
    selectedLayerId: String?,
    selectedBoneId: String?,
    selectedBoneRotationDeg: Float,
    editPivotMode: Boolean,
    physics: PhysicsConfig,
    activeCurve: InterpolationCurve,
    decomposeState: DecomposeSessionState,
    onSelectTab: (RightPanelTab) -> Unit,
    onAddPngLayer: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleLayerVisibility: (String) -> Unit,
    onToggleLayerLock: (String) -> Unit,
    onMoveLayerOrder: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onSetLayerParentBone: (String, String?) -> Unit,
    onToggleEditPivot: () -> Unit,
    onSelectBone: (String) -> Unit,
    onSetBoneRotation: (Float) -> Unit,
    onSelectCurve: (InterpolationCurve) -> Unit,
    onApplyPreset: (String) -> Unit,
    onUpdatePhysics: ((PhysicsConfig) -> PhysicsConfig) -> Unit,
    onValidateCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onRedoCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onSkipCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onCancelDecompose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
    ) {
        // Tab strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            RightPanelTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) StudioCard else StudioBar,
                    border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, StudioBorder) else null,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp)
                        .testTag("right_tab_${tab.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) StudioTextPrimary else StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = StudioBorder, thickness = 1.dp)

        when (activeTab) {
            RightPanelTab.LAYERS -> LayersTabContent(
                layers = layers,
                bones = bones,
                selectedLayerId = selectedLayerId,
                editPivotMode = editPivotMode,
                onAddPngLayer = onAddPngLayer,
                onSelectLayer = onSelectLayer,
                onToggleLayerVisibility = onToggleLayerVisibility,
                onToggleLayerLock = onToggleLayerLock,
                onMoveLayerOrder = onMoveLayerOrder,
                onDuplicateLayer = onDuplicateLayer,
                onDeleteLayer = onDeleteLayer,
                onSetLayerParentBone = onSetLayerParentBone,
                onToggleEditPivot = onToggleEditPivot,
                modifier = Modifier.fillMaxSize()
            )
            RightPanelTab.PRESETS_PHYSICS -> PresetsPhysicsTabContent(
                bones = bones,
                selectedBoneId = selectedBoneId,
                selectedBoneRotationDeg = selectedBoneRotationDeg,
                physics = physics,
                activeCurve = activeCurve,
                onSelectBone = onSelectBone,
                onSetBoneRotation = onSetBoneRotation,
                onSelectCurve = onSelectCurve,
                onApplyPreset = onApplyPreset,
                onUpdatePhysics = onUpdatePhysics,
                modifier = Modifier.fillMaxSize()
            )
            RightPanelTab.PART_PREVIEW -> PartPreviewTabContent(
                decomposeState = decomposeState,
                onValidateCandidate = onValidateCandidate,
                onRedoCandidate = onRedoCandidate,
                onSkipCandidate = onSkipCandidate,
                onCancelDecompose = onCancelDecompose,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun LayersTabContent(
    layers: List<PuppetLayer>,
    bones: List<BoneNode>,
    selectedLayerId: String?,
    editPivotMode: Boolean,
    onAddPngLayer: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleLayerVisibility: (String) -> Unit,
    onToggleLayerLock: (String) -> Unit,
    onMoveLayerOrder: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onSetLayerParentBone: (String, String?) -> Unit,
    onToggleEditPivot: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedLayer = layers.find { it.id == selectedLayerId }
    val displayLayers = remember(layers) { layers.sortedByDescending { it.zOrder } }
    var boneMenuExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.padding(4.dp)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            item(key = "layers_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LAYERS (${layers.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 4.dp, end = 4.dp)
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onAddPngLayer,
                            modifier = Modifier.size(44.dp).testTag("add_layer_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Importer calque PNG", tint = StudioAccentBlue)
                        }
                        IconButton(
                            onClick = { selectedLayer?.let { onDuplicateLayer(it.id) } },
                            enabled = selectedLayer != null,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Dupliquer", tint = StudioTextSecondary)
                        }
                        IconButton(
                            onClick = { selectedLayer?.let { onMoveLayerOrder(it.id, +1) } },
                            enabled = selectedLayer != null,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Default.ArrowUpward, contentDescription = "Monter calque", tint = StudioTextSecondary)
                        }
                        IconButton(
                            onClick = { selectedLayer?.let { onMoveLayerOrder(it.id, -1) } },
                            enabled = selectedLayer != null,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Default.ArrowDownward, contentDescription = "Descendre calque", tint = StudioTextSecondary)
                        }
                        IconButton(
                            onClick = { selectedLayer?.let { onDeleteLayer(it.id) } },
                            enabled = selectedLayer != null,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Supprimer calque", tint = StudioAccentRed)
                        }
                    }
                }
            }

            items(displayLayers, key = { it.id }) { layer ->
                val isSelected = layer.id == selectedLayerId
                val boneName = bones.find { it.id == layer.parentBoneId }?.name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) StudioCard else StudioBar)
                        .border(
                            1.dp,
                            if (isSelected) StudioAccentRed else StudioBorder,
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelectLayer(layer.id) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("layer_item_${layer.name}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) StudioAccentRed else StudioBorder)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioCanvasCheckerA)
                            .border(1.dp, StudioBorder, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = layer.bitmap.asImageBitmap(),
                            contentDescription = layer.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = layer.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (layer.isBackground) "Fond fixe" else "Os : ${boneName ?: "Aucun"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (boneName != null) StudioAccentBlue else StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onToggleLayerVisibility(layer.id) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "Visibilité",
                            tint = if (layer.visible) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = { onToggleLayerLock(layer.id) },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                            contentDescription = "Verrouiller",
                            tint = if (layer.locked) StudioWarning else StudioTextSecondary
                        )
                    }
                }
            }

            if (selectedLayer != null && !selectedLayer.isBackground) {
                item(key = "selected_layer_inspector") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(StudioBar)
                            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            val linkedBoneName = bones.find { it.id == selectedLayer.parentBoneId }?.name ?: "Os parent"
                            OutlinedButton(
                                onClick = { boneMenuExpanded = true },
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                            ) {
                                Text(
                                    text = "Os: $linkedBoneName",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StudioAccentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            DropdownMenu(
                                expanded = boneMenuExpanded,
                                onDismissRequest = { boneMenuExpanded = false }
                            ) {
                                bones.forEach { bone ->
                                    DropdownMenuItem(
                                        text = { Text(bone.name) },
                                        onClick = {
                                            onSetLayerParentBone(selectedLayer.id, bone.id)
                                            boneMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = onToggleEditPivot,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (editPivotMode) StudioAccentBlue.copy(alpha = 0.22f) else StudioCard
                            ),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (editPivotMode) StudioAccentBlue else StudioBorder
                            ),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Icon(
                                Icons.Default.MyLocation,
                                contentDescription = null,
                                tint = StudioAccentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pivot", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsPhysicsTabContent(
    bones: List<BoneNode>,
    selectedBoneId: String?,
    selectedBoneRotationDeg: Float,
    physics: PhysicsConfig,
    activeCurve: InterpolationCurve,
    onSelectBone: (String) -> Unit,
    onSetBoneRotation: (Float) -> Unit,
    onSelectCurve: (InterpolationCurve) -> Unit,
    onApplyPreset: (String) -> Unit,
    onUpdatePhysics: ((PhysicsConfig) -> PhysicsConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedBone = bones.find { it.id == selectedBoneId } ?: bones.firstOrNull()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("Spring", "Fluid S-Curve", "Idle Breathing").forEach { preset ->
                OutlinedButton(
                    onClick = { onApplyPreset(preset) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = StudioCard),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text(preset, style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                }
            }
        }

        // Master Physics Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(StudioCard)
                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Physique & Ressorts", style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
            Switch(
                checked = physics.springEnabled,
                onCheckedChange = { enabled -> onUpdatePhysics { it.copy(springEnabled = enabled) } },
                colors = SwitchDefaults.colors(checkedThumbColor = StudioTextPrimary, checkedTrackColor = StudioAccentRed)
            )
        }

        // Physics Sliders
        PhysicsSliderCard(
            label = "Ressort cheveux",
            value = physics.hairSpringStrength,
            valueText = "${(physics.hairSpringStrength * 100).toInt()}%",
            valueRange = 0f..1f,
            onValueChange = { v -> onUpdatePhysics { it.copy(hairSpringStrength = v) } }
        )
        PhysicsSliderCard(
            label = "Respiration",
            value = physics.breathingAmplitude,
            valueText = "${(physics.breathingAmplitude * 100).toInt()}%",
            valueRange = 0f..1.5f,
            onValueChange = { v -> onUpdatePhysics { it.copy(breathingAmplitude = v) } }
        )
        PhysicsSliderCard(
            label = "Rotation du halo",
            value = physics.haloRotationSpeed,
            valueText = "${physics.haloRotationSpeed.toInt()}°/s",
            valueRange = -120f..120f,
            onValueChange = { v -> onUpdatePhysics { it.copy(haloRotationSpeed = v) } }
        )
        PhysicsSliderCard(
            label = "Vent",
            value = physics.windVelocity,
            valueText = "${(physics.windVelocity * 100).toInt()}%",
            valueRange = -1f..1f,
            onValueChange = { v -> onUpdatePhysics { it.copy(windVelocity = v) } }
        )
        PhysicsSliderCard(
            label = "Amortissement",
            value = physics.damping,
            valueText = "${(physics.damping * 100).toInt()}%",
            valueRange = 0.1f..0.98f,
            onValueChange = { v -> onUpdatePhysics { it.copy(damping = v) } }
        )

        // Bone Pose & Interpolation Curve
        if (selectedBone != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioCard)
                    .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Os actif : ${selectedBone.name} (${selectedBoneRotationDeg.toInt()}°)",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioAccentBlue
                )
                Slider(
                    value = selectedBoneRotationDeg,
                    onValueChange = onSetBoneRotation,
                    valueRange = -180f..180f,
                    colors = SliderDefaults.colors(
                        thumbColor = StudioAccentRed,
                        activeTrackColor = StudioAccentRed,
                        inactiveTrackColor = StudioBorder
                    )
                )
                Text("Courbe d'interpolation", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InterpolationCurve.entries.forEach { curve ->
                        val active = curve == activeCurve
                        Surface(
                            onClick = { onSelectCurve(curve) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) StudioAccentRed else StudioBar,
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.heightIn(min = 44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(curve.label, style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhysicsSliderCard(
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioCard)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = StudioAccentBlue)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = StudioAccentBlue,
                activeTrackColor = StudioAccentBlue,
                inactiveTrackColor = StudioBorder
            )
        )
    }
}

@Composable
private fun PartPreviewTabContent(
    decomposeState: DecomposeSessionState,
    onValidateCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onRedoCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onSkipCandidate: (com.example.model.DecomposePartSpec) -> Unit,
    onCancelDecompose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (decomposeState.isRunning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(StudioCard)
                    .border(1.dp, StudioAccentBlue, RoundedCornerShape(14.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "IA : ${decomposeState.currentSpecName ?: "..."}",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${decomposeState.completedCount}/${decomposeState.totalRequested}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAccentBlue
                    )
                }
                LinearProgressIndicator(
                    progress = {
                        if (decomposeState.totalRequested > 0) {
                            decomposeState.completedCount.toFloat() / decomposeState.totalRequested.toFloat()
                        } else 0f
                    },
                    color = StudioAccentBlue,
                    trackColor = StudioBorder,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onCancelDecompose,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Arrêter", color = StudioAccentRed)
                }
            }
        }

        decomposeState.quotaErrorMessage?.let { quotaMsg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioAccentRed.copy(alpha = 0.18f),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioAccentRed)
            ) {
                Text(
                    text = quotaMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        decomposeState.lastErrorMessage?.let { errMsg ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StudioWarning.copy(alpha = 0.14f),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioWarning)
            ) {
                Text(
                    text = errMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextPrimary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        val visibleCandidates = decomposeState.candidates.filterNot { it.skipped }
        if (visibleCandidates.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioAccentBlue, modifier = Modifier.size(32.dp))
                    Text(
                        text = "Aucune pièce IA en attente.\nUtilisez « Auto-Decompose Parts » (facultatif).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visibleCandidates, key = { it.spec.name }) { cand ->
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(StudioCard)
                            .border(
                                1.dp,
                                if (cand.validated) StudioSuccess else StudioBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioCanvasCheckerA),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = cand.processedBitmap.asImageBitmap(),
                                contentDescription = cand.spec.partName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(4.dp)
                            )
                        }
                        Text(
                            text = cand.spec.partName,
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Button(
                                onClick = { onValidateCandidate(cand.spec) },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (cand.validated) StudioSuccess else StudioAccentBlue
                                ),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = "Valider", modifier = Modifier.size(16.dp), tint = StudioBar)
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Valider", style = MaterialTheme.typography.labelMedium, color = StudioBar, maxLines = 1)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onRedoCandidate(cand.spec) },
                                enabled = !decomposeState.isRunning,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Refaire", modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(2.dp))
                                Text("Refaire", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                            IconButton(
                                onClick = { onSkipCandidate(cand.spec) },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Ignorer", tint = StudioTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
