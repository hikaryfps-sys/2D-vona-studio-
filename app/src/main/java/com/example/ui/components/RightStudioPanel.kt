package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BoneNode
import com.example.model.DecomposePartSpec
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

/**
 * Full 2-column right studio dock mirroring Image 2:
 * - Left column: LAYERS / PUPPET PARTS
 * - Right column: ANIMATION PRESETS / PHYSICS (top) + PART DECOMPOSITION PREVIEW (bottom)
 */
@Composable
fun RightStudioDock(
    layers: List<PuppetLayer>,
    bones: List<BoneNode>,
    selectedLayerId: String?,
    selectedBoneId: String?,
    selectedBoneRotationDeg: Float,
    editPivotMode: Boolean,
    physics: PhysicsConfig,
    activeCurve: InterpolationCurve,
    decomposeState: DecomposeSessionState,
    isCompactHeight: Boolean,
    onAddPngLayer: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleLayerVisibility: (String) -> Unit,
    onToggleLayerLock: (String) -> Unit,
    onMoveLayerOrder: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onSetLayerParentBone: (String, String?) -> Unit,
    onToggleEditPivot: () -> Unit,
    onSetBoneRotation: (Float) -> Unit,
    onSelectCurve: (InterpolationCurve) -> Unit,
    onAddKeyframe: () -> Unit,
    onApplyPreset: (String) -> Unit,
    onApplyHeadNod: () -> Unit,
    onUpdatePhysics: ((PhysicsConfig) -> PhysicsConfig) -> Unit,
    onValidateCandidate: (DecomposePartSpec) -> Unit,
    onRedoCandidate: (DecomposePartSpec) -> Unit,
    onSkipCandidate: (DecomposePartSpec) -> Unit,
    onCancelDecompose: () -> Unit,
    onEnhanceSelectedLayer: () -> Unit,
    onOpenApiConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Column 1: LAYERS / PUPPET PARTS
        LayersPuppetPartsPanel(
            layers = layers,
            bones = bones,
            selectedLayerId = selectedLayerId,
            editPivotMode = editPivotMode,
            isCompactHeight = isCompactHeight,
            onAddPngLayer = onAddPngLayer,
            onSelectLayer = onSelectLayer,
            onToggleLayerVisibility = onToggleLayerVisibility,
            onToggleLayerLock = onToggleLayerLock,
            onMoveLayerOrder = onMoveLayerOrder,
            onDuplicateLayer = onDuplicateLayer,
            onDeleteLayer = onDeleteLayer,
            onSetLayerParentBone = onSetLayerParentBone,
            onToggleEditPivot = onToggleEditPivot,
            modifier = Modifier
                .weight(1.04f)
                .fillMaxHeight()
        )

        // Column 2: ANIMATION PRESETS / PHYSICS + PART DECOMPOSITION PREVIEW
        Column(
            modifier = Modifier
                .weight(0.96f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AnimationPresetsPhysicsPanel(
                bones = bones,
                selectedBoneId = selectedBoneId,
                selectedBoneRotationDeg = selectedBoneRotationDeg,
                physics = physics,
                activeCurve = activeCurve,
                editPivotMode = editPivotMode,
                isCompactHeight = isCompactHeight,
                onSetBoneRotation = onSetBoneRotation,
                onSelectCurve = onSelectCurve,
                onAddKeyframe = onAddKeyframe,
                onToggleEditPivot = onToggleEditPivot,
                onApplyPreset = onApplyPreset,
                onApplyHeadNod = onApplyHeadNod,
                onUpdatePhysics = onUpdatePhysics,
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxWidth()
            )

            PartDecompositionPreviewPanel(
                layers = layers,
                selectedLayerId = selectedLayerId,
                decomposeState = decomposeState,
                isCompactHeight = isCompactHeight,
                onSelectLayer = onSelectLayer,
                onValidateCandidate = onValidateCandidate,
                onRedoCandidate = onRedoCandidate,
                onSkipCandidate = onSkipCandidate,
                onCancelDecompose = onCancelDecompose,
                onEnhanceSelectedLayer = onEnhanceSelectedLayer,
                onOpenApiConfig = onOpenApiConfig,
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxWidth()
            )
        }
    }
}

/**
 * Narrow portrait fallback using tabs when width < 520dp.
 */
@Composable
fun RightStudioTabbedFallback(
    activeTab: RightPanelTab,
    onSelectTab: (RightPanelTab) -> Unit,
    layers: List<PuppetLayer>,
    bones: List<BoneNode>,
    selectedLayerId: String?,
    selectedBoneId: String?,
    selectedBoneRotationDeg: Float,
    editPivotMode: Boolean,
    physics: PhysicsConfig,
    activeCurve: InterpolationCurve,
    decomposeState: DecomposeSessionState,
    onAddPngLayer: () -> Unit,
    onSelectLayer: (String) -> Unit,
    onToggleLayerVisibility: (String) -> Unit,
    onToggleLayerLock: (String) -> Unit,
    onMoveLayerOrder: (String, Int) -> Unit,
    onDuplicateLayer: (String) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onSetLayerParentBone: (String, String?) -> Unit,
    onToggleEditPivot: () -> Unit,
    onSetBoneRotation: (Float) -> Unit,
    onSelectCurve: (InterpolationCurve) -> Unit,
    onAddKeyframe: () -> Unit,
    onApplyPreset: (String) -> Unit,
    onApplyHeadNod: () -> Unit,
    onUpdatePhysics: ((PhysicsConfig) -> PhysicsConfig) -> Unit,
    onValidateCandidate: (DecomposePartSpec) -> Unit,
    onRedoCandidate: (DecomposePartSpec) -> Unit,
    onSkipCandidate: (DecomposePartSpec) -> Unit,
    onCancelDecompose: () -> Unit,
    onEnhanceSelectedLayer: () -> Unit,
    onOpenApiConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            RightPanelTab.entries.forEach { tab ->
                val selected = tab == activeTab
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(7.dp),
                    color = if (selected) StudioCard else StudioBar,
                    border = if (selected) BorderStroke(1.dp, StudioBorder) else null,
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp)
                        .testTag("right_tab_${tab.name.lowercase()}")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            color = if (selected) StudioTextPrimary else StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        when (activeTab) {
            RightPanelTab.LAYERS -> LayersPuppetPartsPanel(
                layers = layers,
                bones = bones,
                selectedLayerId = selectedLayerId,
                editPivotMode = editPivotMode,
                isCompactHeight = true,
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
            RightPanelTab.PRESETS_PHYSICS -> AnimationPresetsPhysicsPanel(
                bones = bones,
                selectedBoneId = selectedBoneId,
                selectedBoneRotationDeg = selectedBoneRotationDeg,
                physics = physics,
                activeCurve = activeCurve,
                editPivotMode = editPivotMode,
                isCompactHeight = true,
                onSetBoneRotation = onSetBoneRotation,
                onSelectCurve = onSelectCurve,
                onAddKeyframe = onAddKeyframe,
                onToggleEditPivot = onToggleEditPivot,
                onApplyPreset = onApplyPreset,
                onApplyHeadNod = onApplyHeadNod,
                onUpdatePhysics = onUpdatePhysics,
                modifier = Modifier.fillMaxSize()
            )
            RightPanelTab.PART_PREVIEW -> PartDecompositionPreviewPanel(
                layers = layers,
                selectedLayerId = selectedLayerId,
                decomposeState = decomposeState,
                isCompactHeight = true,
                onSelectLayer = onSelectLayer,
                onValidateCandidate = onValidateCandidate,
                onRedoCandidate = onRedoCandidate,
                onSkipCandidate = onSkipCandidate,
                onCancelDecompose = onCancelDecompose,
                onEnhanceSelectedLayer = onEnhanceSelectedLayer,
                onOpenApiConfig = onOpenApiConfig,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun LayersPuppetPartsPanel(
    layers: List<PuppetLayer>,
    bones: List<BoneNode>,
    selectedLayerId: String?,
    editPivotMode: Boolean,
    isCompactHeight: Boolean,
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
    var showLayerInspector by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .testTag("layers_panel")
    ) {
        // Header: LAYERS / PUPPET PARTS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LAYERS / PUPPET PARTS",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${layers.size}",
                fontSize = 10.sp,
                color = StudioAccentBlue,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        // Toolbar row: +  Duplicate  Up  Down  Delete   |   Visibility  Settings/Bone
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar.copy(alpha = 0.7f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniToolIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Importer calque PNG",
                    tint = StudioAccentBlue,
                    tag = "add_layer_button",
                    onClick = onAddPngLayer
                )
                MiniToolIconButton(
                    icon = Icons.Default.ContentCopy,
                    contentDescription = "Dupliquer calque",
                    enabled = selectedLayer != null,
                    onClick = { selectedLayer?.let { onDuplicateLayer(it.id) } }
                )
                MiniToolIconButton(
                    icon = Icons.Default.ArrowUpward,
                    contentDescription = "Monter calque",
                    enabled = selectedLayer != null,
                    onClick = { selectedLayer?.let { onMoveLayerOrder(it.id, +1) } }
                )
                MiniToolIconButton(
                    icon = Icons.Default.ArrowDownward,
                    contentDescription = "Descendre calque",
                    enabled = selectedLayer != null,
                    onClick = { selectedLayer?.let { onMoveLayerOrder(it.id, -1) } }
                )
                MiniToolIconButton(
                    icon = Icons.Default.Delete,
                    contentDescription = "Supprimer calque",
                    tint = StudioAccentRed,
                    enabled = selectedLayer != null,
                    onClick = { selectedLayer?.let { onDeleteLayer(it.id) } }
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniToolIconButton(
                    icon = if (selectedLayer?.visible != false) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                    contentDescription = "Visibilité calque",
                    enabled = selectedLayer != null,
                    onClick = { selectedLayer?.let { onToggleLayerVisibility(it.id) } }
                )
                MiniToolIconButton(
                    icon = Icons.Default.Settings,
                    contentDescription = "Os parent et pivot",
                    tint = if (showLayerInspector || editPivotMode) StudioAccentBlue else StudioTextSecondary,
                    onClick = { showLayerInspector = !showLayerInspector }
                )
            }
        }

        HorizontalDivider(color = StudioBorder, thickness = 1.dp)

        // Layer stack list
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items(displayLayers, key = { it.id }) { layer ->
                val isSelected = layer.id == selectedLayerId
                val boneName = bones.find { it.id == layer.parentBoneId }?.name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (isSelected) StudioCard else StudioBar.copy(alpha = 0.8f))
                        .border(
                            1.dp,
                            if (isSelected) StudioAccentRed else StudioBorder,
                            RoundedCornerShape(7.dp)
                        )
                        .clickable { onSelectLayer(layer.id) }
                        .padding(horizontal = 5.dp, vertical = if (isCompactHeight) 3.dp else 4.dp)
                        .testTag("layer_item_${layer.name}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) StudioAccentRed else StudioBorder)
                    )
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(if (isCompactHeight) 24.dp else 30.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFFE7EAEF))
                            .border(1.dp, StudioBorder, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = layer.bitmap.asImageBitmap(),
                            contentDescription = layer.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(1.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = layer.name,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = StudioTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (layer.isBackground) "Fond fixe" else (boneName ?: "Sans os"),
                            fontSize = 9.sp,
                            color = if (boneName != null) StudioAccentBlue else StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    MiniToolIconButton(
                        icon = if (layer.visible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Visibilité",
                        tint = if (layer.visible) StudioTextSecondary else StudioTextSecondary.copy(alpha = 0.35f),
                        size = 22.dp,
                        onClick = { onToggleLayerVisibility(layer.id) }
                    )
                    MiniToolIconButton(
                        icon = if (layer.locked) Icons.Default.Lock else Icons.Default.LockOpen,
                        contentDescription = "Verrouiller",
                        tint = if (layer.locked) StudioWarning else StudioTextSecondary,
                        size = 22.dp,
                        onClick = { onToggleLayerLock(layer.id) }
                    )
                }
            }
        }

        // Optional compact Parent-Bone & Pivot bar when toggled or editing pivot
        AnimatedVisibility(visible = (showLayerInspector || editPivotMode) && selectedLayer != null && !selectedLayer.isBackground) {
            selectedLayer?.let { layer ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioBar)
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        val linkedBoneName = bones.find { it.id == layer.parentBoneId }?.name ?: "Os"
                        Surface(
                            onClick = { boneMenuExpanded = true },
                            shape = RoundedCornerShape(6.dp),
                            color = StudioCard,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = "Os: $linkedBoneName",
                                    fontSize = 10.sp,
                                    color = StudioAccentBlue,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = boneMenuExpanded,
                            onDismissRequest = { boneMenuExpanded = false }
                        ) {
                            bones.forEach { bone ->
                                DropdownMenuItem(
                                    text = { Text(bone.name) },
                                    onClick = {
                                        onSetLayerParentBone(layer.id, bone.id)
                                        boneMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    Surface(
                        onClick = onToggleEditPivot,
                        shape = RoundedCornerShape(6.dp),
                        color = if (editPivotMode) StudioAccentBlue.copy(alpha = 0.22f) else StudioCard,
                        border = BorderStroke(1.dp, if (editPivotMode) StudioAccentBlue else StudioBorder),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, tint = StudioAccentBlue, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Pivot", fontSize = 10.sp, color = StudioTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimationPresetsPhysicsPanel(
    bones: List<BoneNode>,
    selectedBoneId: String?,
    selectedBoneRotationDeg: Float,
    physics: PhysicsConfig,
    activeCurve: InterpolationCurve,
    editPivotMode: Boolean,
    isCompactHeight: Boolean,
    onSetBoneRotation: (Float) -> Unit,
    onSelectCurve: (InterpolationCurve) -> Unit,
    onAddKeyframe: () -> Unit,
    onToggleEditPivot: () -> Unit,
    onApplyPreset: (String) -> Unit,
    onApplyHeadNod: () -> Unit,
    onUpdatePhysics: ((PhysicsConfig) -> PhysicsConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedBone = bones.find { it.id == selectedBoneId } ?: bones.firstOrNull()
    var expandedKey by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .testTag("presets_physics_panel")
    ) {
        // Header: ANIMATION PRESETS / PHYSICS (+ compact controls when height is tight)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(horizontal = 5.dp, vertical = if (isCompactHeight) 2.dp else 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ANIMATION PRESETS / PHYSICS",
                fontSize = if (isCompactHeight) 9.sp else 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isCompactHeight) {
                MiniToolIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = "Ajouter clé d'animation",
                    size = 16.dp,
                    onClick = onAddKeyframe
                )
                MiniToolIconButton(
                    icon = Icons.Default.Refresh,
                    contentDescription = "Appliquer Spring",
                    size = 16.dp,
                    onClick = { onApplyPreset("Spring") }
                )
            }
            Surface(
                onClick = { onUpdatePhysics { it.copy(springEnabled = !it.springEnabled) } },
                shape = RoundedCornerShape(5.dp),
                color = if (physics.springEnabled) StudioSuccess.copy(alpha = 0.16f) else StudioCard,
                border = BorderStroke(1.dp, if (physics.springEnabled) StudioSuccess else StudioBorder),
                modifier = Modifier.height(16.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        text = if (physics.springEnabled) "ON" else "OFF",
                        fontSize = 8.sp,
                        color = if (physics.springEnabled) StudioSuccess else StudioTextSecondary
                    )
                }
            }
        }

        // Full toolbar row on medium/tablet height
        if (!isCompactHeight) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioBar.copy(alpha = 0.7f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniToolIconButton(
                        icon = Icons.Default.Add,
                        contentDescription = "Ajouter clé d'animation",
                        size = 24.dp,
                        onClick = onAddKeyframe
                    )
                    MiniToolIconButton(
                        icon = Icons.Default.Edit,
                        contentDescription = "Changer courbe d'interpolation",
                        size = 24.dp,
                        onClick = {
                            val values = InterpolationCurve.entries
                            val next = values[(values.indexOf(activeCurve) + 1) % values.size]
                            onSelectCurve(next)
                        }
                    )
                    MiniToolIconButton(
                        icon = Icons.Default.MyLocation,
                        contentDescription = "Éditer le pivot",
                        tint = if (editPivotMode) StudioAccentBlue else StudioTextSecondary,
                        size = 24.dp,
                        onClick = onToggleEditPivot
                    )
                }
                Surface(
                    onClick = { onApplyPreset("Spring") },
                    shape = RoundedCornerShape(5.dp),
                    color = StudioCard,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.height(22.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = StudioTextPrimary, modifier = Modifier.size(11.dp))
                        Text("Refresh", fontSize = 9.sp, color = StudioTextPrimary, maxLines = 1)
                    }
                }
            }
        }

        HorizontalDivider(color = StudioBorder, thickness = 1.dp)

        // All Image-2 Preset/Physics items + Head Nod preset + inline sliders
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(if (isCompactHeight) 2.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 2.dp else 3.dp)
        ) {
            PhysicsPresetRow(
                icon = Icons.Default.GraphicEq,
                label = "NanoRig Spring",
                valueText = "${(physics.hairSpringStrength * 100).toInt()}%",
                active = expandedKey == "spring",
                compact = isCompactHeight,
                onClick = {
                    onApplyPreset("Spring")
                    expandedKey = if (expandedKey == "spring") null else "spring"
                }
            )
            if (expandedKey == "spring") {
                CompactSliderRow(
                    label = "Ressort cheveux",
                    value = physics.hairSpringStrength,
                    valueRange = 0f..1f,
                    onValueChange = { v -> onUpdatePhysics { it.copy(hairSpringStrength = v) } }
                )
            }

            PhysicsPresetRow(
                icon = Icons.AutoMirrored.Filled.ShowChart,
                label = "Fluid S-Curve",
                valueText = activeCurve.label,
                active = expandedKey == "scurve",
                compact = isCompactHeight,
                onClick = {
                    onApplyPreset("Fluid S-Curve")
                    onSelectCurve(InterpolationCurve.S_CURVE)
                    expandedKey = if (expandedKey == "scurve") null else "scurve"
                }
            )
            if (expandedKey == "scurve") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    InterpolationCurve.entries.forEach { c ->
                        Surface(
                            onClick = { onSelectCurve(c) },
                            shape = RoundedCornerShape(6.dp),
                            color = if (c == activeCurve) StudioAccentRed else StudioBar,
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.height(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(c.label, fontSize = 10.sp, color = StudioTextPrimary)
                            }
                        }
                    }
                }
            }

            PhysicsPresetRow(
                icon = Icons.Default.Sync,
                label = "Hochement de tête",
                valueText = "Anim",
                active = false,
                compact = isCompactHeight,
                tag = "head_nod_preset_row",
                onClick = onApplyHeadNod
            )

            PhysicsPresetRow(
                icon = Icons.Default.WaterDrop,
                label = "Idle Breathing",
                valueText = "${(physics.breathingAmplitude * 100).toInt()}%",
                active = expandedKey == "breath",
                compact = isCompactHeight,
                onClick = {
                    onApplyPreset("Idle Breathing")
                    expandedKey = if (expandedKey == "breath") null else "breath"
                }
            )
            if (expandedKey == "breath") {
                CompactSliderRow(
                    label = "Respiration",
                    value = physics.breathingAmplitude,
                    valueRange = 0f..1.5f,
                    onValueChange = { v -> onUpdatePhysics { it.copy(breathingAmplitude = v) } }
                )
            }

            PhysicsPresetRow(
                icon = Icons.Default.Sync,
                label = "Halo Rotation Speed",
                valueText = "${physics.haloRotationSpeed.toInt()}°/s",
                active = expandedKey == "halo",
                compact = isCompactHeight,
                onClick = { expandedKey = if (expandedKey == "halo") null else "halo" }
            )
            if (expandedKey == "halo") {
                CompactSliderRow(
                    label = "Rotation halo",
                    value = physics.haloRotationSpeed,
                    valueRange = -120f..120f,
                    onValueChange = { v -> onUpdatePhysics { it.copy(haloRotationSpeed = v) } }
                )
            }

            PhysicsPresetRow(
                icon = Icons.Default.Air,
                label = "Wind Velocity",
                valueText = "${(physics.windVelocity * 100).toInt()}%",
                active = expandedKey == "wind",
                compact = isCompactHeight,
                onClick = { expandedKey = if (expandedKey == "wind") null else "wind" }
            )
            if (expandedKey == "wind") {
                CompactSliderRow(
                    label = "Vent",
                    value = physics.windVelocity,
                    valueRange = -1f..1f,
                    onValueChange = { v -> onUpdatePhysics { it.copy(windVelocity = v) } }
                )
            }

            PhysicsPresetRow(
                icon = Icons.Default.Tune,
                label = "Damping",
                valueText = "${(physics.damping * 100).toInt()}%",
                active = expandedKey == "damping",
                compact = isCompactHeight,
                onClick = { expandedKey = if (expandedKey == "damping") null else "damping" }
            )
            if (expandedKey == "damping") {
                CompactSliderRow(
                    label = "Amortissement",
                    value = physics.damping,
                    valueRange = 0.1f..0.98f,
                    onValueChange = { v -> onUpdatePhysics { it.copy(damping = v) } }
                )
            }

            if (selectedBone != null) {
                PhysicsPresetRow(
                    icon = Icons.Default.MyLocation,
                    label = "Os: ${selectedBone.name}",
                    valueText = "${selectedBoneRotationDeg.toInt()}°",
                    active = expandedKey == "bone",
                    compact = isCompactHeight,
                    onClick = { expandedKey = if (expandedKey == "bone") null else "bone" }
                )
                if (expandedKey == "bone") {
                    CompactSliderRow(
                        label = "Angle",
                        value = selectedBoneRotationDeg,
                        valueRange = -180f..180f,
                        onValueChange = onSetBoneRotation
                    )
                }
            }
        }
    }
}

@Composable
private fun PhysicsPresetRow(
    icon: ImageVector,
    label: String,
    valueText: String,
    active: Boolean,
    compact: Boolean,
    tag: String? = null,
    onClick: () -> Unit
) {
    val baseMod = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(5.dp))
        .background(if (active) StudioCard else StudioBar.copy(alpha = 0.85f))
        .border(1.dp, if (active) StudioAccentBlue else StudioBorder, RoundedCornerShape(5.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 5.dp, vertical = if (compact) 2.dp else 5.dp)
    val mod = if (tag != null) baseMod.testTag(tag) else baseMod
    Row(
        modifier = mod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) StudioAccentBlue else StudioTextSecondary,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = label,
            fontSize = if (compact) 10.sp else 11.sp,
            color = StudioTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = valueText,
            fontSize = 9.sp,
            color = StudioAccentBlue,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioBar, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(label, fontSize = 10.sp, color = StudioTextSecondary, maxLines = 1)
        Box(modifier = Modifier.weight(1f).height(26.dp), contentAlignment = Alignment.Center) {
            Slider(
                value = value.coerceIn(valueRange.start, valueRange.endInclusive),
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
}

@Composable
private fun PartDecompositionPreviewPanel(
    layers: List<PuppetLayer>,
    selectedLayerId: String?,
    decomposeState: DecomposeSessionState,
    isCompactHeight: Boolean,
    onSelectLayer: (String) -> Unit,
    onValidateCandidate: (DecomposePartSpec) -> Unit,
    onRedoCandidate: (DecomposePartSpec) -> Unit,
    onSkipCandidate: (DecomposePartSpec) -> Unit,
    onCancelDecompose: () -> Unit,
    onEnhanceSelectedLayer: () -> Unit,
    onOpenApiConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleCandidates = decomposeState.candidates.filterNot { it.skipped }
    var selectedCandidateSpec by remember { mutableStateOf<DecomposePartSpec?>(null) }
    val activeCandidate = visibleCandidates.find { it.spec == selectedCandidateSpec }
        ?: visibleCandidates.lastOrNull()

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .testTag("part_preview_panel")
    ) {
        // Header: PART DECOMPOSITION PREVIEW + IA Recalque + API
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PART DECOMPOSITION PREVIEW",
                fontSize = if (isCompactHeight) 9.sp else 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = StudioTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (layers.isNotEmpty() && !decomposeState.isRunning) {
                Surface(
                    onClick = onEnhanceSelectedLayer,
                    shape = RoundedCornerShape(5.dp),
                    color = StudioAccentRed.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, StudioAccentRed.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .height(18.dp)
                        .testTag("enhance_layer_ai_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = "Améliorer le calque recalqué par IA", tint = StudioAccentRed, modifier = Modifier.size(10.dp))
                        Text("IA", fontSize = 8.sp, color = StudioTextPrimary)
                    }
                }
            }
            Surface(
                onClick = onOpenApiConfig,
                shape = RoundedCornerShape(5.dp),
                color = StudioCard,
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.height(18.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = "API Gemini", tint = StudioAccentBlue, modifier = Modifier.size(10.dp))
                    Text("API", fontSize = 8.sp, color = StudioTextPrimary)
                }
            }
        }

        HorizontalDivider(color = StudioBorder, thickness = 1.dp)

        if (decomposeState.isRunning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioCard)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LinearProgressIndicator(
                    progress = {
                        if (decomposeState.totalRequested > 0) {
                            decomposeState.completedCount.toFloat() / decomposeState.totalRequested.toFloat()
                        } else 0f
                    },
                    color = StudioAccentBlue,
                    trackColor = StudioBorder,
                    modifier = Modifier.weight(1f)
                )
                Text("${decomposeState.completedCount}/${decomposeState.totalRequested}", fontSize = 9.sp, color = StudioAccentBlue)
                Surface(onClick = onCancelDecompose, shape = RoundedCornerShape(4.dp), color = StudioBar) {
                    Text("Stop", fontSize = 9.sp, color = StudioAccentRed, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                }
            }
        }

        val errBanner = decomposeState.quotaErrorMessage ?: decomposeState.lastErrorMessage
        if (errBanner != null) {
            Text(
                text = errBanner,
                fontSize = 9.sp,
                color = StudioWarning,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioWarning.copy(alpha = 0.12f))
                    .clickable { onOpenApiConfig() }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }

        // 4-column Thumbnail Grid matching Image 2
        if (visibleCandidates.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(visibleCandidates, key = { it.spec.name }) { cand ->
                    val isSel = activeCandidate?.spec == cand.spec
                    Box(
                        modifier = Modifier
                            .height(if (isCompactHeight) 34.dp else 44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioCanvasCheckerA)
                            .border(
                                1.dp,
                                when {
                                    cand.validated -> StudioSuccess
                                    isSel -> StudioAccentBlue
                                    else -> StudioBorder
                                },
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { selectedCandidateSpec = cand.spec },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = cand.processedBitmap.asImageBitmap(),
                            contentDescription = cand.spec.partName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    }
                }
            }
            if (activeCandidate != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(StudioBar)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = activeCandidate.spec.partName,
                        fontSize = 9.sp,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        onClick = { onValidateCandidate(activeCandidate.spec) },
                        shape = RoundedCornerShape(5.dp),
                        color = if (activeCandidate.validated) StudioSuccess else StudioAccentBlue
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Check, contentDescription = "Valider", tint = StudioBar, modifier = Modifier.size(10.dp))
                            Text("Valider", fontSize = 9.sp, color = StudioBar)
                        }
                    }
                    Surface(
                        onClick = { onRedoCandidate(activeCandidate.spec) },
                        enabled = !decomposeState.isRunning,
                        shape = RoundedCornerShape(5.dp),
                        color = StudioCard,
                        border = BorderStroke(1.dp, StudioBorder)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refaire", tint = StudioTextPrimary, modifier = Modifier.padding(3.dp).size(11.dp))
                    }
                    Surface(
                        onClick = { onSkipCandidate(activeCandidate.spec) },
                        shape = RoundedCornerShape(5.dp),
                        color = StudioCard
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Ignorer", tint = StudioTextSecondary, modifier = Modifier.padding(3.dp).size(11.dp))
                    }
                }
            }
        } else if (layers.isNotEmpty()) {
            // Show current puppet part thumbnails in the 4-column preview grid just like Image 2
            val partLayers = remember(layers) {
                layers.filterNot { it.isBackground }.ifEmpty { layers }.sortedByDescending { it.zOrder }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(partLayers, key = { it.id }) { layer ->
                    val isSel = layer.id == selectedLayerId
                    Box(
                        modifier = Modifier
                            .height(if (isCompactHeight) 34.dp else 44.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StudioCard)
                            .border(1.dp, if (isSel) StudioAccentRed else StudioBorder, RoundedCornerShape(6.dp))
                            .clickable { onSelectLayer(layer.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = layer.bitmap.asImageBitmap(),
                            contentDescription = layer.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier.fillMaxSize().padding(6.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = StudioAccentBlue, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Aperçu 4 colonnes des pièces",
                        fontSize = 10.sp,
                        color = StudioTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniToolIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = StudioTextSecondary,
    enabled: Boolean = true,
    size: androidx.compose.ui.unit.Dp = 24.dp,
    tag: String? = null,
    onClick: () -> Unit
) {
    val baseMod = Modifier
        .size(size)
        .clip(RoundedCornerShape(5.dp))
        .clickable(enabled = enabled, onClick = onClick)
    val finalMod = if (tag != null) baseMod.testTag(tag) else baseMod
    Box(modifier = finalMod, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else StudioTextSecondary.copy(alpha = 0.3f),
            modifier = Modifier.size(size * 0.6f)
        )
    }
}
