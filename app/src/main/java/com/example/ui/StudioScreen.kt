package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.InterpolationCurve
import com.example.model.RightPanelTab
import com.example.model.StudioSection
import com.example.ui.components.DecomposeConfirmDialog
import com.example.ui.components.ExportMenuDialog
import com.example.ui.components.FileMenuDialog
import com.example.ui.components.GeminiApiConfigDialog
import com.example.ui.components.ImportMenuDialog
import com.example.ui.components.PuppetCanvas
import com.example.ui.components.RightStudioDock
import com.example.ui.components.RightStudioTabbedFallback
import com.example.ui.components.StudioTopBar
import com.example.ui.components.TimelinePanel
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun StudioScreen(
    viewModel: StudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showFileDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingPngTransparent by remember { mutableStateOf(true) }

    val psdOrAnyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importFileOrImage(context, uri)
    }

    val pngPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importMultiplePngs(context, uris)
    }

    val openProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadProjectFromUri(context, uri)
    }

    val saveProjectLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.saveProjectToUri(context, uri)
    }

    val exportPngLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        if (uri != null) viewModel.exportPngToUri(context, uri, pendingPngTransparent)
    }

    val exportGifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/gif")
    ) { uri ->
        if (uri != null) viewModel.exportGifToUri(context, uri)
    }

    val exportMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) viewModel.exportMp4ToUri(context, uri)
    }

    val exportSvgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/svg+xml")
    ) { uri ->
        if (uri != null) viewModel.exportSvgToUri(context, uri)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshSavedProjects(context)
        viewModel.initGeminiPrefs(context)
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    val evaluatedPose = remember(state.project, state.currentFrame) {
        state.evaluatedPose
    }

    val selectedBoneRot = state.selectedBoneId
        ?.let { evaluatedPose.boneStates[it]?.localRotationDeg }
        ?: 0f

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val isCompactHeight = maxHeight < 460.dp
        val timelineBodyHeight = if (isCompactHeight) 70.dp else 112.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Top bar
            StudioTopBar(
                projectName = state.project.name,
                layerCount = state.project.layers.size,
                activeSection = state.activeSection,
                isRigValidated = state.project.isRigValidated,
                isPlaying = state.isPlaying,
                hasCustomApiKey = state.geminiApiState.hasSavedKey,
                activeModelId = state.geminiApiState.selectedModel,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                isCompactHeight = isCompactHeight,
                onSelectSection = { section ->
                    viewModel.selectSection(section)
                    when (section) {
                        StudioSection.FILE -> {
                            viewModel.refreshSavedProjects(context)
                            showFileDialog = true
                        }
                        StudioSection.IMPORT -> showImportDialog = true
                        StudioSection.DECOMPOSE -> {
                            viewModel.selectRightTab(RightPanelTab.PART_PREVIEW)
                            viewModel.openDecomposeConfirmation()
                        }
                        StudioSection.RIG -> viewModel.selectRightTab(RightPanelTab.LAYERS)
                        StudioSection.ANIMATE -> viewModel.selectRightTab(RightPanelTab.LAYERS)
                        StudioSection.PHYSICS -> viewModel.selectRightTab(RightPanelTab.PRESETS_PHYSICS)
                        StudioSection.EXPORT -> showExportDialog = true
                    }
                },
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onOpenApiConfig = viewModel::openApiConfigDialog,
                onAutoDecompose = viewModel::openDecomposeConfirmation,
                onValidateRig = viewModel::validateRig,
                onApplyPhysics = { viewModel.applySpringPhysicsPreset("Spring") },
                onTogglePlay = viewModel::togglePlayback,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            )

            // Center Workspace: Canvas (left/center) + Right 2-column Studio Dock
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 120.dp)
                    .fillMaxWidth()
            ) {
                val isWide = maxWidth >= 520.dp
                if (isWide) {
                    val rightDockWidth = (maxWidth * 0.48f).coerceIn(330.dp, 460.dp)
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PuppetCanvas(
                            project = state.project,
                            pose = evaluatedPose,
                            selectedBoneId = state.selectedBoneId,
                            selectedLayerId = state.selectedLayerId,
                            activeSection = state.activeSection,
                            editPivotMode = state.editPivotMode,
                            showSkeletonOverlay = state.showSkeletonOverlay,
                            canvasZoom = state.canvasZoom,
                            canvasPanX = state.canvasPanX,
                            canvasPanY = state.canvasPanY,
                            onSelectBone = viewModel::selectBone,
                            onDragStart = viewModel::onCanvasDragStart,
                            onDragBoneInImageSpace = viewModel::onBoneDraggedInImageSpace,
                            onDragEnd = viewModel::onCanvasDragEnd,
                            onZoomPan = viewModel::updateZoomPan,
                            onResetView = viewModel::resetZoomPan,
                            onToggleSkeleton = viewModel::toggleSkeletonOverlay,
                            onAutoRigOffline = viewModel::autoFitSkeletonOffline,
                            onAutoRigAi = viewModel::autoRigWithAi,
                            onOpenImport = { showImportDialog = true },
                            onLoadSamplePuppet = viewModel::loadSampleEightLayerPuppet,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        RightStudioDock(
                            layers = state.project.layers,
                            bones = state.project.bones,
                            selectedLayerId = state.selectedLayerId,
                            selectedBoneId = state.selectedBoneId,
                            selectedBoneRotationDeg = selectedBoneRot,
                            editPivotMode = state.editPivotMode,
                            physics = state.project.physics,
                            activeCurve = state.activeCurve,
                            decomposeState = state.decomposeState,
                            isCompactHeight = isCompactHeight,
                            onAddPngLayer = {
                                pngPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSelectLayer = viewModel::selectLayer,
                            onToggleLayerVisibility = viewModel::toggleLayerVisibility,
                            onToggleLayerLock = viewModel::toggleLayerLock,
                            onMoveLayerOrder = viewModel::moveLayerOrder,
                            onDuplicateLayer = viewModel::duplicateLayer,
                            onDeleteLayer = viewModel::deleteLayer,
                            onSetLayerParentBone = viewModel::setLayerParentBone,
                            onToggleEditPivot = viewModel::toggleEditPivotMode,
                            onSetBoneRotation = viewModel::setSelectedBoneRotation,
                            onSelectCurve = viewModel::setActiveCurve,
                            onAddKeyframe = viewModel::addOrUpdateKeyframeAtCurrentFrame,
                            onApplyPreset = viewModel::applySpringPhysicsPreset,
                            onApplyHeadNod = viewModel::applyHeadNodAnimationPreset,
                            onUpdatePhysics = viewModel::updatePhysics,
                            onValidateCandidate = viewModel::validateDecomposeCandidate,
                            onRedoCandidate = viewModel::redoDecomposeCandidate,
                            onSkipCandidate = viewModel::skipDecomposeCandidate,
                            onCancelDecompose = viewModel::cancelAutoDecompose,
                            onEnhanceSelectedLayer = viewModel::enhanceSelectedLayerWithAi,
                            onOpenApiConfig = viewModel::openApiConfigDialog,
                            modifier = Modifier
                                .width(rightDockWidth)
                                .fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PuppetCanvas(
                            project = state.project,
                            pose = evaluatedPose,
                            selectedBoneId = state.selectedBoneId,
                            selectedLayerId = state.selectedLayerId,
                            activeSection = state.activeSection,
                            editPivotMode = state.editPivotMode,
                            showSkeletonOverlay = state.showSkeletonOverlay,
                            canvasZoom = state.canvasZoom,
                            canvasPanX = state.canvasPanX,
                            canvasPanY = state.canvasPanY,
                            onSelectBone = viewModel::selectBone,
                            onDragStart = viewModel::onCanvasDragStart,
                            onDragBoneInImageSpace = viewModel::onBoneDraggedInImageSpace,
                            onDragEnd = viewModel::onCanvasDragEnd,
                            onZoomPan = viewModel::updateZoomPan,
                            onResetView = viewModel::resetZoomPan,
                            onToggleSkeleton = viewModel::toggleSkeletonOverlay,
                            onAutoRigOffline = viewModel::autoFitSkeletonOffline,
                            onAutoRigAi = viewModel::autoRigWithAi,
                            onOpenImport = { showImportDialog = true },
                            onLoadSamplePuppet = viewModel::loadSampleEightLayerPuppet,
                            modifier = Modifier
                                .weight(1.1f)
                                .fillMaxWidth()
                        )

                        RightStudioTabbedFallback(
                            activeTab = state.rightPanelTab,
                            onSelectTab = viewModel::selectRightTab,
                            layers = state.project.layers,
                            bones = state.project.bones,
                            selectedLayerId = state.selectedLayerId,
                            selectedBoneId = state.selectedBoneId,
                            selectedBoneRotationDeg = selectedBoneRot,
                            editPivotMode = state.editPivotMode,
                            physics = state.project.physics,
                            activeCurve = state.activeCurve,
                            decomposeState = state.decomposeState,
                            onAddPngLayer = {
                                pngPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onSelectLayer = viewModel::selectLayer,
                            onToggleLayerVisibility = viewModel::toggleLayerVisibility,
                            onToggleLayerLock = viewModel::toggleLayerLock,
                            onMoveLayerOrder = viewModel::moveLayerOrder,
                            onDuplicateLayer = viewModel::duplicateLayer,
                            onDeleteLayer = viewModel::deleteLayer,
                            onSetLayerParentBone = viewModel::setLayerParentBone,
                            onToggleEditPivot = viewModel::toggleEditPivotMode,
                            onSetBoneRotation = viewModel::setSelectedBoneRotation,
                            onSelectCurve = viewModel::setActiveCurve,
                            onAddKeyframe = viewModel::addOrUpdateKeyframeAtCurrentFrame,
                            onApplyPreset = viewModel::applySpringPhysicsPreset,
                            onApplyHeadNod = viewModel::applyHeadNodAnimationPreset,
                            onUpdatePhysics = viewModel::updatePhysics,
                            onValidateCandidate = viewModel::validateDecomposeCandidate,
                            onRedoCandidate = viewModel::redoDecomposeCandidate,
                            onSkipCandidate = viewModel::skipDecomposeCandidate,
                            onCancelDecompose = viewModel::cancelAutoDecompose,
                            onEnhanceSelectedLayer = viewModel::enhanceSelectedLayerWithAi,
                            onOpenApiConfig = viewModel::openApiConfigDialog,
                            modifier = Modifier
                                .weight(0.9f)
                                .fillMaxWidth()
                        )
                    }
                }
            }

            // Collapsible Bottom Timeline (0..120, 60 FPS)
            TimelinePanel(
                currentFrame = state.currentFrame,
                totalFrames = state.project.totalFrames,
                fps = state.project.fps,
                isPlaying = state.isPlaying,
                isExpanded = state.isTimelineExpanded,
                expandedBodyHeight = timelineBodyHeight,
                isCompactHeight = isCompactHeight,
                bones = state.project.bones,
                keyframes = state.project.keyframes,
                selectedBoneId = state.selectedBoneId,
                activeCurve = state.activeCurve,
                onToggleExpanded = viewModel::toggleTimelineExpanded,
                onSeekFrame = viewModel::seekToFrame,
                onStepFrame = viewModel::stepFrame,
                onTogglePlay = viewModel::togglePlayback,
                onAddKeyframe = viewModel::addOrUpdateKeyframeAtCurrentFrame,
                onDeleteKeyframe = viewModel::deleteKeyframeAtCurrentFrame,
                onSelectBone = viewModel::selectBone,
                onCycleCurve = {
                    val values = InterpolationCurve.entries
                    val next = values[(values.indexOf(state.activeCurve) + 1) % values.size]
                    viewModel.setActiveCurve(next)
                }
            )
        }

        // Busy overlay for PSD parsing / GIF / MP4 export
        if (state.isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(StudioBg.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioPanel,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = StudioAccentRed)
                        Text(
                            text = state.busyMessage ?: "Traitement...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextPrimary
                        )
                        state.exportProgress?.let { p ->
                            LinearProgressIndicator(
                                progress = { p },
                                color = StudioAccentBlue,
                                trackColor = StudioBorder,
                                modifier = Modifier.width(220.dp)
                            )
                        }
                    }
                }
            }
        }

        // Snackbar Host
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = StudioCard,
                contentColor = StudioTextPrimary,
                shape = RoundedCornerShape(14.dp)
            )
        }

        if (state.geminiApiState.showConfigDialog) {
            GeminiApiConfigDialog(
                state = state.geminiApiState,
                onApiKeyChanged = viewModel::updateApiKeyInput,
                onFetchModels = { viewModel.fetchAvailableGeminiModels(context) },
                onSelectModel = { modelId -> viewModel.selectGeminiModel(context, modelId) },
                onClearKey = { viewModel.clearApiKey(context) },
                onSave = { viewModel.saveApiConfig(context) },
                onDismiss = viewModel::dismissApiConfigDialog
            )
        }
    }

    // Dialogs
    if (showFileDialog) {
        FileMenuDialog(
            savedProjects = state.savedProjects,
            onDismiss = { showFileDialog = false },
            onCreateSamplePuppet = {
                viewModel.loadSampleEightLayerPuppet()
                showFileDialog = false
            },
            onSaveLocal = { viewModel.saveProjectLocal(context) },
            onSaveArchiveSaf = {
                val cleanName = state.project.name.ifBlank { "projet" }
                saveProjectLauncher.launch("$cleanName.nanorig.zip")
            },
            onOpenArchiveSaf = {
                openProjectLauncher.launch(arrayOf("application/zip", "*/*"))
            },
            onLoadLocalProject = viewModel::loadProjectFromFile
        )
    }

    if (showImportDialog) {
        ImportMenuDialog(
            onDismiss = { showImportDialog = false },
            onImportPsd = {
                psdOrAnyLauncher.launch(arrayOf("*/*"))
            },
            onImportPngs = {
                pngPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        )
    }

    if (state.decomposeState.showConfirmDialog) {
        DecomposeConfirmDialog(
            state = state.decomposeState,
            activeModelId = state.geminiApiState.selectedModel,
            hasCustomApiKey = state.geminiApiState.hasSavedKey,
            onOpenApiConfig = {
                viewModel.dismissDecomposeConfirmation()
                viewModel.openApiConfigDialog()
            },
            onToggleSpec = viewModel::toggleDecomposeSpec,
            onConfirm = viewModel::startAutoDecompose,
            onDismiss = viewModel::dismissDecomposeConfirmation
        )
    }

    if (showExportDialog) {
        ExportMenuDialog(
            onDismiss = { showExportDialog = false },
            onExportPngTransparent = {
                pendingPngTransparent = true
                exportPngLauncher.launch("${state.project.name}_f${state.currentFrame}.png")
            },
            onExportPngComposite = {
                pendingPngTransparent = false
                exportPngLauncher.launch("${state.project.name}_f${state.currentFrame}_bg.png")
            },
            onExportSvg = {
                exportSvgLauncher.launch("${state.project.name}.svg")
            },
            onExportGif = {
                exportGifLauncher.launch("${state.project.name}.gif")
            },
            onExportMp4 = {
                exportMp4Launcher.launch("${state.project.name}.mp4")
            }
        )
    }
}
