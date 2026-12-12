package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiDecomposerService
import com.example.ai.DecomposePartResult
import com.example.ai.GeminiApiPreferences
import com.example.ai.GeminiModelOption
import com.example.engine.AutoRigEngine
import com.example.engine.EvaluatedPose
import com.example.engine.RigEngine
import com.example.engine.SamplePuppetFactory
import com.example.io.ChromaKeyProcessor
import com.example.io.ExportEngine
import com.example.io.ProjectStorage
import com.example.io.PsdParser
import com.example.io.SavedProjectSummary
import com.example.model.BoneNode
import com.example.model.BoneRole
import com.example.model.DecomposeCandidate
import com.example.model.DecomposePartSpec
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.model.PhysicsConfig
import com.example.model.PuppetLayer
import com.example.model.PuppetProject
import com.example.model.RightPanelTab
import com.example.model.StudioSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_HISTORY = 40

data class ProjectSnapshot(
    val layers: List<PuppetLayer>,
    val bones: List<BoneNode>,
    val keyframes: List<Keyframe>,
    val physics: PhysicsConfig,
    val isRigValidated: Boolean
)

data class DecomposeSessionState(
    val showConfirmDialog: Boolean = false,
    val selectedSpecs: Set<DecomposePartSpec> = DecomposePartSpec.entries.toSet(),
    val isRunning: Boolean = false,
    val currentSpecName: String? = null,
    val completedCount: Int = 0,
    val totalRequested: Int = 0,
    val candidates: List<DecomposeCandidate> = emptyList(),
    val quotaErrorMessage: String? = null,
    val lastErrorMessage: String? = null
)

data class GeminiApiUiState(
    val showConfigDialog: Boolean = false,
    val apiKeyInput: String = "",
    val hasSavedKey: Boolean = false,
    val selectedModel: String = GeminiApiPreferences.DEFAULT_MODEL_ID,
    val availableModels: List<GeminiModelOption> = GeminiApiPreferences.DEFAULT_MODELS,
    val isFetchingModels: Boolean = false,
    val modelsStatusMessage: String? = null,
    val modelsErrorMessage: String? = null
)

data class StudioUiState(
    val project: PuppetProject = PuppetProject(),
    val activeSection: StudioSection = StudioSection.IMPORT,
    val rightPanelTab: RightPanelTab = RightPanelTab.LAYERS,
    val selectedLayerId: String? = null,
    val selectedBoneId: String? = null,
    val currentFrame: Int = 0,
    val isPlaying: Boolean = false,
    val isTimelineExpanded: Boolean = true,
    val activeCurve: InterpolationCurve = InterpolationCurve.S_CURVE,
    val editPivotMode: Boolean = false,
    val canvasZoom: Float = 1f,
    val canvasPanX: Float = 0f,
    val canvasPanY: Float = 0f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val statusMessage: String? = null,
    val exportProgress: Float? = null,
    val savedProjects: List<SavedProjectSummary> = emptyList(),
    val decomposeState: DecomposeSessionState = DecomposeSessionState(),
    val geminiApiState: GeminiApiUiState = GeminiApiUiState(),
    val showSkeletonOverlay: Boolean = true
) {
    val evaluatedPose: EvaluatedPose
        get() = RigEngine.evaluatePose(project, currentFrame)
}

class StudioViewModel : ViewModel() {

    private val aiDecomposer = AiDecomposerService()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val undoStack = ArrayDeque<ProjectSnapshot>()
    private val redoStack = ArrayDeque<ProjectSnapshot>()

    private var playbackJob: Job? = null
    private var decomposeJob: Job? = null
    private var dragSnapshotPushed = false

    fun refreshSavedProjects(context: Context) {
        viewModelScope.launch(Dispatchers.IO) {
            val list = ProjectStorage.listLocalProjects(context)
            _uiState.update { it.copy(savedProjects = list) }
        }
    }

    fun initGeminiPrefs(context: Context) {
        val savedKey = GeminiApiPreferences.loadApiKey(context)
        val savedModel = GeminiApiPreferences.loadSelectedModel(context)
        val cachedModels = GeminiApiPreferences.loadModels(context)
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(
                    apiKeyInput = savedKey,
                    hasSavedKey = savedKey.isNotBlank(),
                    selectedModel = savedModel,
                    availableModels = cachedModels
                )
            )
        }
    }

    fun openApiConfigDialog() {
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(
                    showConfigDialog = true,
                    modelsErrorMessage = null
                )
            )
        }
    }

    fun dismissApiConfigDialog() {
        _uiState.update { s ->
            s.copy(geminiApiState = s.geminiApiState.copy(showConfigDialog = false))
        }
    }

    fun updateApiKeyInput(value: String) {
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(
                    apiKeyInput = value,
                    modelsErrorMessage = null
                )
            )
        }
    }

    fun selectGeminiModel(context: Context, modelId: String) {
        val clean = modelId.trim().ifBlank { GeminiApiPreferences.DEFAULT_MODEL_ID }
        GeminiApiPreferences.saveSelectedModel(context, clean)
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(selectedModel = clean),
                statusMessage = "Modèle Gemini sélectionné : $clean"
            )
        }
    }

    fun saveApiConfig(context: Context) {
        val cur = _uiState.value.geminiApiState
        val cleanKey = cur.apiKeyInput.trim()
        val cleanModel = cur.selectedModel.trim().ifBlank { GeminiApiPreferences.DEFAULT_MODEL_ID }
        GeminiApiPreferences.saveApiKey(context, cleanKey)
        GeminiApiPreferences.saveSelectedModel(context, cleanModel)
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(
                    showConfigDialog = false,
                    apiKeyInput = cleanKey,
                    hasSavedKey = cleanKey.isNotBlank(),
                    selectedModel = cleanModel
                ),
                statusMessage = if (cleanKey.isNotBlank()) {
                    "Clé API Gemini et modèle ($cleanModel) enregistrés"
                } else {
                    "Mode Firebase AI Logic actif ($cleanModel)"
                }
            )
        }
    }

    fun clearApiKey(context: Context) {
        GeminiApiPreferences.saveApiKey(context, "")
        GeminiApiPreferences.saveSelectedModel(context, GeminiApiPreferences.DEFAULT_MODEL_ID)
        GeminiApiPreferences.saveModels(context, GeminiApiPreferences.DEFAULT_MODELS)
        _uiState.update { s ->
            s.copy(
                geminiApiState = s.geminiApiState.copy(
                    apiKeyInput = "",
                    hasSavedKey = false,
                    selectedModel = GeminiApiPreferences.DEFAULT_MODEL_ID,
                    availableModels = GeminiApiPreferences.DEFAULT_MODELS,
                    modelsStatusMessage = "Clé effacée — mode par défaut restauré.",
                    modelsErrorMessage = null
                )
            )
        }
    }

    fun fetchAvailableGeminiModels(context: Context) {
        val key = _uiState.value.geminiApiState.apiKeyInput.trim()
        if (key.isBlank()) {
            _uiState.update { s ->
                s.copy(
                    geminiApiState = s.geminiApiState.copy(
                        modelsErrorMessage = "Saisissez d'abord votre clé API Gemini pour lister les modèles disponibles."
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { s ->
                s.copy(
                    geminiApiState = s.geminiApiState.copy(
                        isFetchingModels = true,
                        modelsErrorMessage = null,
                        modelsStatusMessage = "Interrogation de l'API Gemini..."
                    )
                )
            }
            val result = aiDecomposer.fetchAvailableModels(key)
            result.onSuccess { fetched ->
                GeminiApiPreferences.saveApiKey(context, key)
                GeminiApiPreferences.saveModels(context, fetched)
                val currentSelected = _uiState.value.geminiApiState.selectedModel
                val nextSelected = if (fetched.any { it.id == currentSelected }) {
                    currentSelected
                } else {
                    fetched.firstOrNull { it.supportsImageOutput }?.id
                        ?: fetched.firstOrNull()?.id
                        ?: currentSelected
                }
                GeminiApiPreferences.saveSelectedModel(context, nextSelected)
                _uiState.update { s ->
                    s.copy(
                        geminiApiState = s.geminiApiState.copy(
                            hasSavedKey = true,
                            isFetchingModels = false,
                            availableModels = fetched,
                            selectedModel = nextSelected,
                            modelsStatusMessage = "${fetched.size} modèle(s) Gemini disponible(s) chargé(s).",
                            modelsErrorMessage = null
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update { s ->
                    s.copy(
                        geminiApiState = s.geminiApiState.copy(
                            isFetchingModels = false,
                            modelsStatusMessage = null,
                            modelsErrorMessage = err.localizedMessage ?: "Impossible de récupérer les modèles Gemini."
                        )
                    )
                }
            }
        }
    }

    fun selectSection(section: StudioSection) {
        _uiState.update { it.copy(activeSection = section) }
    }

    fun selectRightTab(tab: RightPanelTab) {
        _uiState.update { it.copy(rightPanelTab = tab) }
    }

    fun toggleTimelineExpanded() {
        _uiState.update { it.copy(isTimelineExpanded = !it.isTimelineExpanded) }
    }

    fun setTimelineExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isTimelineExpanded = expanded) }
    }

    fun toggleSkeletonOverlay() {
        _uiState.update { it.copy(showSkeletonOverlay = !it.showSkeletonOverlay) }
    }

    fun toggleEditPivotMode() {
        _uiState.update { it.copy(editPivotMode = !it.editPivotMode) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun selectLayer(layerId: String?) {
        val layer = _uiState.value.project.layers.find { it.id == layerId }
        _uiState.update {
            it.copy(
                selectedLayerId = layerId,
                selectedBoneId = layer?.parentBoneId ?: it.selectedBoneId
            )
        }
    }

    fun selectBone(boneId: String?) {
        _uiState.update { it.copy(selectedBoneId = boneId) }
    }

    fun updateZoomPan(zoomDelta: Float, panDx: Float, panDy: Float) {
        _uiState.update { s ->
            val newZoom = (s.canvasZoom * zoomDelta).coerceIn(0.35f, 5.0f)
            s.copy(
                canvasZoom = newZoom,
                canvasPanX = s.canvasPanX + panDx,
                canvasPanY = s.canvasPanY + panDy
            )
        }
    }

    fun resetZoomPan() {
        _uiState.update { it.copy(canvasZoom = 1f, canvasPanX = 0f, canvasPanY = 0f) }
    }

    // --- History (Undo / Redo) ---

    private fun pushSnapshot(project: PuppetProject = _uiState.value.project) {
        if (undoStack.size >= MAX_HISTORY) {
            undoStack.removeFirst()
        }
        undoStack.addLast(
            ProjectSnapshot(
                layers = project.layers,
                bones = project.bones,
                keyframes = project.keyframes,
                physics = project.physics,
                isRigValidated = project.isRigValidated
            )
        )
        redoStack.clear()
    }

    private fun applyProjectUpdate(recordHistory: Boolean = true, transform: (PuppetProject) -> PuppetProject) {
        _uiState.update { s ->
            if (recordHistory) pushSnapshot(s.project)
            val updated = transform(s.project)
            s.copy(
                project = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        _uiState.update { s ->
            val cur = ProjectSnapshot(
                layers = s.project.layers,
                bones = s.project.bones,
                keyframes = s.project.keyframes,
                physics = s.project.physics,
                isRigValidated = s.project.isRigValidated
            )
            redoStack.addLast(cur)
            val prev = undoStack.removeLast()
            s.copy(
                project = s.project.copy(
                    layers = prev.layers,
                    bones = prev.bones,
                    keyframes = prev.keyframes,
                    physics = prev.physics,
                    isRigValidated = prev.isRigValidated
                ),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Annulé"
            )
        }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        _uiState.update { s ->
            val cur = ProjectSnapshot(
                layers = s.project.layers,
                bones = s.project.bones,
                keyframes = s.project.keyframes,
                physics = s.project.physics,
                isRigValidated = s.project.isRigValidated
            )
            undoStack.addLast(cur)
            val next = redoStack.removeLast()
            s.copy(
                project = s.project.copy(
                    layers = next.layers,
                    bones = next.bones,
                    keyframes = next.keyframes,
                    physics = next.physics,
                    isRigValidated = next.isRigValidated
                ),
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                statusMessage = "Rétabli"
            )
        }
    }

    // --- Import (works without AI) ---

    fun importFileOrImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Importation en cours...") }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveDisplayName(context, uri)
                    val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
                    val isPsd = fileName.lowercase().endsWith(".psd") || "photoshop" in mime

                    if (isPsd) {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val doc = PsdParser.parse(stream)
                            val bones = AutoRigEngine.detectAndBuildSkeleton(doc.width, doc.height, doc.layers)
                            val boundLayers = RigEngine.autoBindLayersToBones(doc.layers, bones)
                            val composite = RigEngine.renderFrameToBitmap(
                                PuppetProject(
                                    canvasWidth = doc.width,
                                    canvasHeight = doc.height,
                                    layers = boundLayers,
                                    bones = bones
                                ),
                                frame = 0,
                                transparentBackground = false
                            )
                            PuppetProject(
                                name = fileName.substringBeforeLast('.').ifBlank { "Projet PSD" },
                                canvasWidth = doc.width,
                                canvasHeight = doc.height,
                                layers = boundLayers,
                                bones = bones,
                                sourceImage = composite,
                                isRigValidated = false
                            )
                        } ?: error("Impossible d'ouvrir le fichier PSD")
                    } else {
                        val decoded = decodeBoundedBitmap(context, uri, maxDim = 2048)
                            ?: error("Impossible de décoder l'image")
                        val clean = ChromaKeyProcessor.removeGreenScreenIfPresent(decoded)
                        if (clean !== decoded) decoded.recycle()

                        val current = _uiState.value.project
                        val isEmptyProject = current.layers.isEmpty()
                        val w = if (isEmptyProject) clean.width else current.canvasWidth
                        val h = if (isEmptyProject) clean.height else current.canvasHeight
                        val lower = fileName.lowercase()
                        val isBg = "fond" in lower || "background" in lower
                        val bones = when {
                            isEmptyProject -> AutoRigEngine.detectAndBuildSkeleton(w, h, sourceImage = clean)
                            current.bones.isEmpty() -> AutoRigEngine.detectAndBuildSkeleton(w, h, current.layers, clean)
                            else -> current.bones
                        }
                        val role = RigEngine.inferBoneRoleForLayerName(fileName)
                        val targetBone = bones.find { it.role == role } ?: bones.firstOrNull()
                        val newLayer = PuppetLayer(
                            name = fileName.substringBeforeLast('.').ifBlank { "Calque PNG" },
                            bitmap = clean,
                            x = 0f,
                            y = 0f,
                            pivotX = targetBone?.restX ?: (clean.width / 2f),
                            pivotY = targetBone?.restY ?: (clean.height / 2f),
                            parentBoneId = if (isBg) null else targetBone?.id,
                            zOrder = if (isEmptyProject) 0 else (current.layers.maxOfOrNull { it.zOrder } ?: -1) + 1,
                            isBackground = isBg,
                            isHairOrAccessory = "cheveu" in lower || "hair" in lower || "mèche" in lower || "accessoire" in lower,
                            isHalo = "halo" in lower
                        )
                        if (isEmptyProject) {
                            PuppetProject(
                                name = fileName.substringBeforeLast('.').ifBlank { "Projet PNG" },
                                canvasWidth = w,
                                canvasHeight = h,
                                layers = listOf(newLayer),
                                bones = bones,
                                sourceImage = clean
                            )
                        } else {
                            current.copy(
                                layers = current.layers + newLayer,
                                bones = bones,
                                sourceImage = current.sourceImage ?: clean
                            )
                        }
                    }
                }
            }

            result.onSuccess { newProject ->
                undoStack.clear()
                redoStack.clear()
                _uiState.update {
                    it.copy(
                        project = newProject,
                        selectedLayerId = newProject.layers.lastOrNull()?.id,
                        selectedBoneId = newProject.bones.firstOrNull()?.id,
                        currentFrame = 0,
                        isBusy = false,
                        busyMessage = null,
                        canUndo = false,
                        canRedo = false,
                        canvasZoom = 1f,
                        canvasPanX = 0f,
                        canvasPanY = 0f,
                        statusMessage = "Importé : ${newProject.name} (${newProject.layers.size} calque(s))"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Erreur import : ${err.localizedMessage ?: "format invalide"}"
                    )
                }
            }
        }
    }

    fun importMultiplePngs(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Importation de ${uris.size} PNG...") }
            val imported = withContext(Dispatchers.IO) {
                runCatching {
                    val existing = _uiState.value.project
                    val isNew = existing.layers.isEmpty()
                    var canvasW = existing.canvasWidth
                    var canvasH = existing.canvasHeight
                    val createdLayers = mutableListOf<PuppetLayer>()
                    var baseZ = if (isNew) 0 else (existing.layers.maxOfOrNull { it.zOrder } ?: -1) + 1

                    var bones = existing.bones

                    uris.forEachIndexed { index, uri ->
                        val name = resolveDisplayName(context, uri)
                        val decoded = decodeBoundedBitmap(context, uri, maxDim = 2048)
                            ?: return@forEachIndexed
                        val clean = ChromaKeyProcessor.removeGreenScreenIfPresent(decoded)
                        if (clean !== decoded) decoded.recycle()

                        if (isNew && index == 0) {
                            canvasW = clean.width
                            canvasH = clean.height
                        }

                        val lower = name.lowercase()
                        val isBg = "fond" in lower || "background" in lower

                        createdLayers.add(
                            PuppetLayer(
                                name = name.substringBeforeLast('.').ifBlank { "PNG ${index + 1}" },
                                bitmap = clean,
                                x = 0f,
                                y = 0f,
                                pivotX = clean.width / 2f,
                                pivotY = clean.height / 2f,
                                parentBoneId = null,
                                zOrder = baseZ++,
                                isBackground = isBg,
                                isHairOrAccessory = "cheveu" in lower || "hair" in lower || "mèche" in lower || "accessoire" in lower,
                                isHalo = "halo" in lower
                            )
                        )
                    }

                    if (createdLayers.isEmpty()) error("Aucune image PNG valide trouvée")
                    if (isNew) {
                        bones = AutoRigEngine.detectAndBuildSkeleton(
                            canvasW,
                            canvasH,
                            createdLayers,
                            createdLayers.last().bitmap
                        )
                        val boundLayers = RigEngine.autoBindLayersToBones(createdLayers, bones)
                        PuppetProject(
                            name = "Pantin_${boundLayers.size}_Calques",
                            canvasWidth = canvasW,
                            canvasHeight = canvasH,
                            layers = boundLayers,
                            bones = bones,
                            sourceImage = boundLayers.last().bitmap
                        )
                    } else {
                        if (bones.isEmpty()) {
                            bones = AutoRigEngine.detectAndBuildSkeleton(
                                canvasW,
                                canvasH,
                                existing.layers + createdLayers,
                                createdLayers.last().bitmap
                            )
                        }
                        val boundNew = RigEngine.autoBindLayersToBones(createdLayers, bones)
                        existing.copy(
                            layers = existing.layers + boundNew,
                            bones = bones
                        )
                    }
                }
            }

            imported.onSuccess { updated ->
                pushSnapshot()
                _uiState.update {
                    it.copy(
                        project = updated,
                        selectedLayerId = updated.layers.lastOrNull()?.id,
                        selectedBoneId = updated.bones.firstOrNull()?.id,
                        isBusy = false,
                        busyMessage = null,
                        canUndo = undoStack.isNotEmpty(),
                        canvasZoom = 1f,
                        canvasPanX = 0f,
                        canvasPanY = 0f,
                        statusMessage = "${uris.size} image(s) PNG importée(s) avec transparence"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Erreur PNG : ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun loadSampleEightLayerPuppet() {
        val sample = SamplePuppetFactory.createEightLayerTestProject()
        undoStack.clear()
        redoStack.clear()
        _uiState.update {
            it.copy(
                project = sample,
                selectedLayerId = sample.layers.lastOrNull()?.id,
                selectedBoneId = sample.bones.find { b -> b.role == BoneRole.HEAD }?.id,
                currentFrame = 0,
                canUndo = false,
                canRedo = false,
                canvasZoom = 1f,
                canvasPanX = 0f,
                canvasPanY = 0f,
                statusMessage = "Pantin test chargé (8 calques, squelette + animation 120 frames)"
            )
        }
    }

    // --- Layer Operations ---

    fun toggleLayerVisibility(layerId: String) {
        applyProjectUpdate { proj ->
            proj.copy(layers = proj.layers.map { if (it.id == layerId) it.copy(visible = !it.visible) else it })
        }
    }

    fun toggleLayerLock(layerId: String) {
        applyProjectUpdate { proj ->
            proj.copy(layers = proj.layers.map { if (it.id == layerId) it.copy(locked = !it.locked) else it })
        }
    }

    fun setLayerParentBone(layerId: String, boneId: String?) {
        applyProjectUpdate { proj ->
            val bone = proj.bones.find { it.id == boneId }
            proj.copy(
                layers = proj.layers.map { l ->
                    if (l.id == layerId) {
                        l.copy(
                            parentBoneId = boneId,
                            pivotX = bone?.restX ?: l.pivotX,
                            pivotY = bone?.restY ?: l.pivotY
                        )
                    } else l
                }
            )
        }
    }

    fun moveLayerOrder(layerId: String, delta: Int) {
        applyProjectUpdate { proj ->
            val sorted = proj.layers.sortedBy { it.zOrder }.toMutableList()
            val idx = sorted.indexOfFirst { it.id == layerId }
            if (idx < 0) return@applyProjectUpdate proj
            val targetIdx = (idx + delta).coerceIn(0, sorted.lastIndex)
            if (idx == targetIdx) return@applyProjectUpdate proj
            val item = sorted.removeAt(idx)
            sorted.add(targetIdx, item)
            val reindexed = sorted.mapIndexed { i, l -> l.copy(zOrder = i) }
            proj.copy(layers = reindexed)
        }
    }

    fun duplicateLayer(layerId: String) {
        applyProjectUpdate { proj ->
            val src = proj.layers.find { it.id == layerId } ?: return@applyProjectUpdate proj
            val copy = src.copy(
                id = RigEngine.newId(),
                name = "${src.name} (copie)",
                zOrder = (proj.layers.maxOfOrNull { it.zOrder } ?: 0) + 1
            )
            proj.copy(layers = proj.layers + copy)
        }
    }

    fun deleteLayer(layerId: String) {
        applyProjectUpdate { proj ->
            val remaining = proj.layers.filterNot { it.id == layerId }
                .sortedBy { it.zOrder }
                .mapIndexed { idx, l -> l.copy(zOrder = idx) }
            proj.copy(layers = remaining)
        }
    }

    // --- Optional AI Auto-Decomposition ---

    fun openDecomposeConfirmation() {
        val proj = _uiState.value.project
        if (proj.sourceImage == null && proj.layers.isEmpty()) {
            _uiState.update { it.copy(statusMessage = "Importez d'abord une image ou un PSD avant d'utiliser la découpe IA.") }
            return
        }
        _uiState.update { s ->
            s.copy(
                decomposeState = s.decomposeState.copy(
                    showConfirmDialog = true,
                    quotaErrorMessage = null,
                    lastErrorMessage = null
                )
            )
        }
    }

    fun dismissDecomposeConfirmation() {
        _uiState.update { s ->
            s.copy(decomposeState = s.decomposeState.copy(showConfirmDialog = false))
        }
    }

    fun toggleDecomposeSpec(spec: DecomposePartSpec) {
        _uiState.update { s ->
            val current = s.decomposeState.selectedSpecs
            val next = if (spec in current) current - spec else current + spec
            s.copy(decomposeState = s.decomposeState.copy(selectedSpecs = next))
        }
    }

    fun startAutoDecompose() {
        val state = _uiState.value
        val specs = DecomposePartSpec.entries.filter { it in state.decomposeState.selectedSpecs }
        if (specs.isEmpty()) return

        val referenceBitmap = state.project.sourceImage ?: RigEngine.renderFrameToBitmap(
            project = state.project,
            frame = 0,
            transparentBackground = false
        )

        decomposeJob?.cancel()
        decomposeJob = viewModelScope.launch {
            _uiState.update { s ->
                s.copy(
                    activeSection = StudioSection.DECOMPOSE,
                    rightPanelTab = RightPanelTab.PART_PREVIEW,
                    decomposeState = s.decomposeState.copy(
                        showConfirmDialog = false,
                        isRunning = true,
                        completedCount = 0,
                        totalRequested = specs.size,
                        quotaErrorMessage = null,
                        lastErrorMessage = null
                    )
                )
            }

            for ((index, spec) in specs.withIndex()) {
                if (!isActive) break
                _uiState.update { s ->
                    s.copy(
                        decomposeState = s.decomposeState.copy(
                            currentSpecName = spec.partName,
                            completedCount = index
                        )
                    )
                }

                val apiCfg = _uiState.value.geminiApiState
                when (
                    val result = aiDecomposer.generatePart(
                        sourceImage = referenceBitmap,
                        spec = spec,
                        modelName = apiCfg.selectedModel,
                        customApiKey = apiCfg.apiKeyInput
                    )
                ) {
                    is DecomposePartResult.Success -> {
                        val candidate = result.candidate
                        val isEmpty = !spec.isBackground && aiDecomposer.isEffectivelyEmpty(candidate.processedBitmap)
                        if (!isEmpty) {
                            _uiState.update { s ->
                                val filtered = s.decomposeState.candidates.filterNot { it.spec == spec }
                                s.copy(
                                    decomposeState = s.decomposeState.copy(
                                        candidates = filtered + candidate,
                                        completedCount = index + 1
                                    )
                                )
                            }
                        } else {
                            _uiState.update { s ->
                                s.copy(
                                    decomposeState = s.decomposeState.copy(
                                        completedCount = index + 1
                                    )
                                )
                            }
                        }
                    }
                    is DecomposePartResult.QuotaReached -> {
                        // Stop immediately, keep all completed pieces, NO automatic retry.
                        _uiState.update { s ->
                            s.copy(
                                decomposeState = s.decomposeState.copy(
                                    isRunning = false,
                                    currentSpecName = null,
                                    quotaErrorMessage = result.shortMessage
                                ),
                                statusMessage = result.shortMessage
                            )
                        }
                        return@launch
                    }
                    is DecomposePartResult.Failure -> {
                        _uiState.update { s ->
                            s.copy(
                                decomposeState = s.decomposeState.copy(
                                    completedCount = index + 1,
                                    lastErrorMessage = result.message
                                )
                            )
                        }
                    }
                }
            }

            _uiState.update { s ->
                s.copy(
                    decomposeState = s.decomposeState.copy(
                        isRunning = false,
                        currentSpecName = null,
                        completedCount = specs.size
                    ),
                    statusMessage = "Découpe IA terminée (${s.decomposeState.candidates.size} pièce(s) prête(s) à valider)"
                )
            }
        }
    }

    fun cancelAutoDecompose() {
        decomposeJob?.cancel()
        _uiState.update { s ->
            s.copy(
                decomposeState = s.decomposeState.copy(isRunning = false, currentSpecName = null),
                statusMessage = "Découpe IA interrompue (pièces générées conservées)"
            )
        }
    }

    fun validateDecomposeCandidate(spec: DecomposePartSpec) {
        val candidate = _uiState.value.decomposeState.candidates.find { it.spec == spec } ?: return
        applyProjectUpdate { proj ->
            val bones = if (proj.bones.isEmpty()) {
                AutoRigEngine.detectAndBuildSkeleton(proj.canvasWidth, proj.canvasHeight, proj.layers, proj.sourceImage)
            } else proj.bones
            val targetBone = bones.find { it.role == spec.defaultBoneRole } ?: bones.firstOrNull()
            val newLayer = PuppetLayer(
                name = spec.partName.replaceFirstChar { it.uppercase() },
                bitmap = candidate.processedBitmap,
                x = 0f,
                y = 0f,
                pivotX = targetBone?.restX ?: (proj.canvasWidth / 2f),
                pivotY = targetBone?.restY ?: (proj.canvasHeight / 2f),
                parentBoneId = if (spec.isBackground) null else targetBone?.id,
                zOrder = spec.defaultZOrder,
                isBackground = spec.isBackground,
                isHairOrAccessory = spec.isHairOrAccessory,
                isHalo = spec.isHalo
            )
            val filtered = proj.layers.filterNot { it.name.equals(newLayer.name, ignoreCase = true) }
            val merged = (filtered + newLayer).sortedBy { it.zOrder }.mapIndexed { idx, l -> l.copy(zOrder = idx) }
            proj.copy(
                layers = merged,
                bones = bones
            )
        }
        _uiState.update { s ->
            s.copy(
                decomposeState = s.decomposeState.copy(
                    candidates = s.decomposeState.candidates.map {
                        if (it.spec == spec) it.copy(validated = true, skipped = false) else it
                    }
                ),
                statusMessage = "Pièce « ${spec.partName} » validée et ajoutée aux calques"
            )
        }
    }

    fun redoDecomposeCandidate(spec: DecomposePartSpec) {
        val state = _uiState.value
        val referenceBitmap = state.project.sourceImage ?: return
        viewModelScope.launch {
            _uiState.update { s ->
                s.copy(
                    decomposeState = s.decomposeState.copy(
                        isRunning = true,
                        currentSpecName = spec.partName,
                        quotaErrorMessage = null,
                        lastErrorMessage = null
                    )
                )
            }
            val apiCfg = _uiState.value.geminiApiState
            when (
                val res = aiDecomposer.generatePart(
                    sourceImage = referenceBitmap,
                    spec = spec,
                    modelName = apiCfg.selectedModel,
                    customApiKey = apiCfg.apiKeyInput
                )
            ) {
                is DecomposePartResult.Success -> {
                    _uiState.update { s ->
                        val next = s.decomposeState.candidates.filterNot { it.spec == spec } + res.candidate
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                candidates = next
                            )
                        )
                    }
                }
                is DecomposePartResult.QuotaReached -> {
                    _uiState.update { s ->
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                quotaErrorMessage = res.shortMessage
                            ),
                            statusMessage = res.shortMessage
                        )
                    }
                }
                is DecomposePartResult.Failure -> {
                    _uiState.update { s ->
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                lastErrorMessage = res.message
                            )
                        )
                    }
                }
            }
        }
    }

    fun skipDecomposeCandidate(spec: DecomposePartSpec) {
        _uiState.update { s ->
            s.copy(
                decomposeState = s.decomposeState.copy(
                    candidates = s.decomposeState.candidates.map {
                        if (it.spec == spec) it.copy(skipped = true, validated = false) else it
                    }
                )
            )
        }
    }

    // --- Skeleton Rigging & Canvas Drag ---

    fun onCanvasDragStart() {
        if (!dragSnapshotPushed) {
            pushSnapshot()
            dragSnapshotPushed = true
        }
    }

    fun onCanvasDragEnd() {
        dragSnapshotPushed = false
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    /**
     * Moves a bone's rest joint (in Rig mode) or poses the bone (in Animate mode),
     * always in image coordinates.
     */
    fun onBoneDraggedInImageSpace(boneId: String, imageX: Float, imageY: Float) {
        val state = _uiState.value
        val clampedX = imageX.coerceIn(0f, state.project.canvasWidth.toFloat())
        val clampedY = imageY.coerceIn(0f, state.project.canvasHeight.toFloat())

        if (state.editPivotMode && state.selectedLayerId != null) {
            _uiState.update { s ->
                val updatedLayers = s.project.layers.map { l ->
                    if (l.id == s.selectedLayerId) l.copy(pivotX = clampedX, pivotY = clampedY) else l
                }
                s.copy(project = s.project.copy(layers = updatedLayers))
            }
            return
        }

        if (state.activeSection == StudioSection.ANIMATE) {
            poseBoneAtCurrentFrame(boneId, clampedX, clampedY)
        } else {
            _uiState.update { s ->
                val updatedBones = s.project.bones.map { b ->
                    if (b.id == boneId) b.copy(restX = clampedX, restY = clampedY) else b
                }
                val updatedLayers = s.project.layers.map { l ->
                    if (l.parentBoneId == boneId) l.copy(pivotX = clampedX, pivotY = clampedY) else l
                }
                s.copy(
                    selectedBoneId = boneId,
                    project = s.project.copy(
                        bones = updatedBones,
                        layers = updatedLayers,
                        isRigValidated = false
                    )
                )
            }
        }
    }

    private fun poseBoneAtCurrentFrame(boneId: String, targetWorldX: Float, targetWorldY: Float) {
        val s = _uiState.value
        val bone = s.project.bones.find { it.id == boneId } ?: return
        val pose = s.evaluatedPose
        val parentState = bone.parentId?.let { pose.boneStates[it] }

        if (bone.parentId == null || parentState == null) {
            val ox = targetWorldX - bone.restX
            val oy = targetWorldY - bone.restY
            upsertKeyframeInternal(boneId, s.currentFrame, offsetX = ox, offsetY = oy)
        } else {
            // Compute local rotation around parent joint to aim toward dragged finger point!
            val restDx = bone.restX - parentState.bone.restX
            val restDy = bone.restY - parentState.bone.restY
            val curDx = targetWorldX - parentState.worldPos.x
            val curDy = targetWorldY - parentState.worldPos.y
            val restAngle = kotlin.math.atan2(restDy, restDx)
            val targetAngle = kotlin.math.atan2(curDy, curDx)
            val deltaWorldDeg = Math.toDegrees((targetAngle - restAngle).toDouble()).toFloat()
            val parentGrandRot = parentState.bone.parentId?.let { pose.boneStates[it]?.worldRotationDeg } ?: 0f
            val parentLocalRot = deltaWorldDeg - parentGrandRot
            upsertKeyframeInternal(parentState.bone.id, s.currentFrame, rotationDeg = parentLocalRot)
        }
    }

    private fun upsertKeyframeInternal(
        boneId: String,
        frame: Int,
        rotationDeg: Float? = null,
        offsetX: Float? = null,
        offsetY: Float? = null
    ) {
        _uiState.update { s ->
            val existing = s.project.keyframes.find { it.targetBoneId == boneId && it.frame == frame }
            val updatedList = if (existing != null) {
                s.project.keyframes.map { k ->
                    if (k.id == existing.id) {
                        k.copy(
                            rotationDeg = rotationDeg ?: k.rotationDeg,
                            offsetX = offsetX ?: k.offsetX,
                            offsetY = offsetY ?: k.offsetY,
                            curve = s.activeCurve
                        )
                    } else k
                }
            } else {
                s.project.keyframes + Keyframe(
                    frame = frame,
                    targetBoneId = boneId,
                    rotationDeg = rotationDeg ?: 0f,
                    offsetX = offsetX ?: 0f,
                    offsetY = offsetY ?: 0f,
                    curve = s.activeCurve
                )
            }
            s.copy(project = s.project.copy(keyframes = updatedList))
        }
    }

    fun validateRig() {
        applyProjectUpdate { proj ->
            val bones = if (proj.bones.isEmpty()) {
                AutoRigEngine.detectAndBuildSkeleton(proj.canvasWidth, proj.canvasHeight, proj.layers, proj.sourceImage)
            } else proj.bones
            val bound = RigEngine.autoBindLayersToBones(proj.layers, bones)
            proj.copy(bones = bones, layers = bound, isRigValidated = true)
        }
        _uiState.update {
            it.copy(
                activeSection = StudioSection.ANIMATE,
                statusMessage = "Rig validé ! Prêt pour l'animation."
            )
        }
    }

    /**
     * Re-detects and places all 15 skeleton joints automatically based on the character's
     * current silhouette, face position, arms, halo, and framing (offline, instant).
     */
    fun autoFitSkeletonOffline() {
        val proj = _uiState.value.project
        if (proj.layers.isEmpty() && proj.sourceImage == null) {
            _uiState.update { it.copy(statusMessage = "Importez d'abord un personnage pour placer les points.") }
            return
        }
        viewModelScope.launch {
            val fittedBones = withContext(Dispatchers.Default) {
                AutoRigEngine.detectAndBuildSkeleton(
                    canvasWidth = proj.canvasWidth,
                    canvasHeight = proj.canvasHeight,
                    layers = proj.layers,
                    sourceImage = proj.sourceImage
                )
            }
            applyProjectUpdate { cur ->
                val bound = RigEngine.autoBindLayersToBones(cur.layers, fittedBones)
                cur.copy(bones = fittedBones, layers = bound, isRigValidated = false)
            }
            _uiState.update {
                it.copy(
                    showSkeletonOverlay = true,
                    statusMessage = "Points du squelette replacés automatiquement sur le personnage"
                )
            }
        }
    }

    /**
     * Uses Gemini Vision (Firebase AI Logic or user's custom Gemini API key) to pinpoint
     * the exact 15 anatomical joints for complex or foreshortened poses.
     */
    fun autoRigWithAi() {
        val state = _uiState.value
        val proj = state.project
        val refBitmap = proj.sourceImage ?: if (proj.layers.isNotEmpty()) {
            RigEngine.renderFrameToBitmap(proj, frame = 0, transparentBackground = false)
        } else null
        if (refBitmap == null) {
            _uiState.update { it.copy(statusMessage = "Importez d'abord un personnage pour lancer l'Auto-Rig IA.") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(isBusy = true, busyMessage = "Analyse de la pose par Gemini...")
            }
            val apiCfg = _uiState.value.geminiApiState
            val res = aiDecomposer.detectSkeletonJoints(
                sourceImage = refBitmap,
                selectedModelId = apiCfg.selectedModel,
                customApiKey = apiCfg.apiKeyInput
            )
            res.onSuccess { normMap ->
                val fallback = if (proj.bones.isNotEmpty()) {
                    proj.bones
                } else {
                    AutoRigEngine.detectAndBuildSkeleton(proj.canvasWidth, proj.canvasHeight, proj.layers, refBitmap)
                }
                val aiBones = AutoRigEngine.buildSkeletonFromNormalizedMap(
                    canvasWidth = proj.canvasWidth,
                    canvasHeight = proj.canvasHeight,
                    normalizedCoords = normMap,
                    fallback = fallback
                )
                applyProjectUpdate { cur ->
                    val bound = RigEngine.autoBindLayersToBones(cur.layers, aiBones)
                    cur.copy(bones = aiBones, layers = bound, isRigValidated = false)
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        showSkeletonOverlay = true,
                        statusMessage = "Articulations placées avec précision par Gemini Vision"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = err.localizedMessage ?: "Échec de l'Auto-Rig IA"
                    )
                }
            }
        }
    }

    // --- Animation, Keyframes, Curves, Physics ---

    fun seekToFrame(frame: Int) {
        val maxF = _uiState.value.project.totalFrames
        _uiState.update { it.copy(currentFrame = frame.coerceIn(0, maxF)) }
    }

    fun stepFrame(delta: Int) {
        seekToFrame(_uiState.value.currentFrame + delta)
    }

    fun togglePlayback() {
        if (_uiState.value.isPlaying) {
            stopPlayback()
        } else {
            startPlayback()
        }
    }

    private fun startPlayback() {
        playbackJob?.cancel()
        _uiState.update { it.copy(isPlaying = true) }
        playbackJob = viewModelScope.launch {
            val fps = _uiState.value.project.fps.coerceAtLeast(1)
            val frameNanos = 1_000_000_000L / fps
            var lastTick = System.nanoTime()
            while (isActive) {
                val now = System.nanoTime()
                val elapsed = now - lastTick
                if (elapsed >= frameNanos) {
                    val advance = (elapsed / frameNanos).toInt().coerceAtLeast(1)
                    lastTick += advance * frameNanos
                    _uiState.update { s ->
                        val next = (s.currentFrame + advance) % (s.project.totalFrames + 1)
                        s.copy(currentFrame = next)
                    }
                }
                delay(4L)
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _uiState.update { it.copy(isPlaying = false) }
    }

    fun setActiveCurve(curve: InterpolationCurve) {
        val state = _uiState.value
        val boneId = state.selectedBoneId
        val frame = state.currentFrame
        applyProjectUpdate { proj ->
            val updated = if (boneId != null) {
                proj.keyframes.map { k ->
                    if (k.targetBoneId == boneId && k.frame == frame) k.copy(curve = curve) else k
                }
            } else proj.keyframes
            proj.copy(keyframes = updated)
        }
        _uiState.update { it.copy(activeCurve = curve) }
    }

    fun addOrUpdateKeyframeAtCurrentFrame() {
        val s = _uiState.value
        val boneId = s.selectedBoneId ?: s.project.bones.firstOrNull()?.id ?: return
        val pose = s.evaluatedPose.boneStates[boneId]
        applyProjectUpdate { proj ->
            val existing = proj.keyframes.find { it.targetBoneId == boneId && it.frame == s.currentFrame }
            val next = if (existing != null) {
                proj.keyframes.map { k ->
                    if (k.id == existing.id) k.copy(curve = s.activeCurve) else k
                }
            } else {
                proj.keyframes + Keyframe(
                    frame = s.currentFrame,
                    targetBoneId = boneId,
                    rotationDeg = pose?.localRotationDeg ?: 0f,
                    offsetX = pose?.localOffsetX ?: 0f,
                    offsetY = pose?.localOffsetY ?: 0f,
                    curve = s.activeCurve
                )
            }
            proj.copy(keyframes = next)
        }
        _uiState.update { it.copy(statusMessage = "Image clé enregistrée à la frame ${s.currentFrame}") }
    }

    fun deleteKeyframeAtCurrentFrame() {
        val s = _uiState.value
        val boneId = s.selectedBoneId ?: return
        applyProjectUpdate { proj ->
            proj.copy(keyframes = proj.keyframes.filterNot { it.targetBoneId == boneId && it.frame == s.currentFrame })
        }
    }

    fun setSelectedBoneRotation(rotationDeg: Float) {
        val s = _uiState.value
        val boneId = s.selectedBoneId ?: return
        applyProjectUpdate { proj ->
            val existing = proj.keyframes.find { it.targetBoneId == boneId && it.frame == s.currentFrame }
            val next = if (existing != null) {
                proj.keyframes.map { k ->
                    if (k.id == existing.id) k.copy(rotationDeg = rotationDeg, curve = s.activeCurve) else k
                }
            } else {
                proj.keyframes + Keyframe(
                    frame = s.currentFrame,
                    targetBoneId = boneId,
                    rotationDeg = rotationDeg,
                    curve = s.activeCurve
                )
            }
            proj.copy(keyframes = next)
        }
    }

    fun updatePhysics(transform: (PhysicsConfig) -> PhysicsConfig) {
        applyProjectUpdate(recordHistory = false) { proj ->
            proj.copy(physics = transform(proj.physics))
        }
    }

    fun applySpringPhysicsPreset(presetName: String) {
        if (presetName == "Head Nod") {
            applyHeadNodAnimationPreset()
            return
        }
        applyProjectUpdate { proj ->
            val nextPhys = when (presetName) {
                "Spring" -> proj.physics.copy(
                    springEnabled = true,
                    hairSpringStrength = 0.78f,
                    damping = 0.75f
                )
                "Fluid S-Curve" -> proj.physics.copy(
                    springEnabled = true,
                    hairSpringStrength = 0.55f,
                    breathingAmplitude = 0.65f,
                    damping = 0.85f
                )
                "Idle Breathing" -> proj.physics.copy(
                    springEnabled = true,
                    breathingAmplitude = 0.85f,
                    haloRotationSpeed = 30f
                )
                else -> proj.physics.copy(springEnabled = !proj.physics.springEnabled)
            }
            proj.copy(physics = nextPhys)
        }
        _uiState.update { it.copy(statusMessage = "Préréglage « $presetName » appliqué") }
    }

    /**
     * Generates smooth vector-style head nod / tilt keyframes ("Barre / Hochement de tête")
     * across Head, Neck, Chest, Halo and Left Arm with spring hair follow-through.
     */
    fun applyHeadNodAnimationPreset() {
        applyProjectUpdate { proj ->
            val bones = if (proj.bones.isEmpty()) {
                AutoRigEngine.detectAndBuildSkeleton(proj.canvasWidth, proj.canvasHeight, proj.layers, proj.sourceImage)
            } else proj.bones

            val headId = bones.find { it.role == BoneRole.HEAD }?.id
            val neckId = bones.find { it.role == BoneRole.NECK }?.id
            val chestId = bones.find { it.role == BoneRole.CHEST }?.id
            val haloId = bones.find { it.role == BoneRole.HALO_CENTER }?.id
            val shoulderLId = bones.find { it.role == BoneRole.SHOULDER_L }?.id

            val targetIds = setOfNotNull(headId, neckId, chestId, haloId, shoulderLId)
            val kept = proj.keyframes.filterNot { it.targetBoneId in targetIds }
            val generated = buildList {
                headId?.let { id ->
                    add(Keyframe(frame = 0, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 20, targetBoneId = id, rotationDeg = 14f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 45, targetBoneId = id, rotationDeg = -10f, curve = InterpolationCurve.SPRING))
                    add(Keyframe(frame = 75, targetBoneId = id, rotationDeg = 12f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 100, targetBoneId = id, rotationDeg = -6f, curve = InterpolationCurve.EASE))
                    add(Keyframe(frame = 120, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                }
                neckId?.let { id ->
                    add(Keyframe(frame = 0, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 24, targetBoneId = id, rotationDeg = 6f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 75, targetBoneId = id, rotationDeg = -5f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 120, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                }
                chestId?.let { id ->
                    add(Keyframe(frame = 0, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 30, targetBoneId = id, rotationDeg = 4f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 90, targetBoneId = id, rotationDeg = -3f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 120, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                }
                haloId?.let { id ->
                    add(Keyframe(frame = 0, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.LINEAR))
                    add(Keyframe(frame = 120, targetBoneId = id, rotationDeg = 36f, curve = InterpolationCurve.LINEAR))
                }
                shoulderLId?.let { id ->
                    add(Keyframe(frame = 0, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                    add(Keyframe(frame = 35, targetBoneId = id, rotationDeg = -12f, curve = InterpolationCurve.SPRING))
                    add(Keyframe(frame = 120, targetBoneId = id, rotationDeg = 0f, curve = InterpolationCurve.S_CURVE))
                }
            }
            proj.copy(
                bones = bones,
                keyframes = kept + generated,
                physics = proj.physics.copy(springEnabled = true),
                isRigValidated = true
            )
        }
        _uiState.update {
            it.copy(
                activeCurve = InterpolationCurve.S_CURVE,
                statusMessage = "Animation « Hochement de tête » appliquée (120 frames)"
            )
        }
    }

    /**
     * Enhances / cleans the selected recalqued layer using Gemini AI ("Recalque vectoriel IA")
     * while preserving exact placement, parent bone, pivot and z-order.
     */
    fun enhanceSelectedLayerWithAi() {
        val state = _uiState.value
        val targetLayer = state.project.layers.find { it.id == state.selectedLayerId }
            ?: state.project.layers.lastOrNull { !it.isBackground }
            ?: state.project.layers.firstOrNull()
        if (targetLayer == null) {
            _uiState.update { it.copy(statusMessage = "Importez ou créez d'abord des calques à améliorer.") }
            return
        }

        decomposeJob?.cancel()
        decomposeJob = viewModelScope.launch {
            _uiState.update { s ->
                s.copy(
                    decomposeState = s.decomposeState.copy(
                        isRunning = true,
                        currentSpecName = "Recalque IA : ${targetLayer.name}",
                        completedCount = 0,
                        totalRequested = 1,
                        quotaErrorMessage = null,
                        lastErrorMessage = null
                    )
                )
            }

            val apiCfg = _uiState.value.geminiApiState
            when (
                val res = aiDecomposer.enhanceLayer(
                    layerBitmap = targetLayer.bitmap,
                    partName = targetLayer.name,
                    isBackground = targetLayer.isBackground,
                    modelName = apiCfg.selectedModel,
                    customApiKey = apiCfg.apiKeyInput
                )
            ) {
                is DecomposePartResult.Success -> {
                    val cleaned = res.candidate.processedBitmap
                    applyProjectUpdate { proj ->
                        proj.copy(
                            layers = proj.layers.map { l ->
                                if (l.id == targetLayer.id) l.copy(bitmap = cleaned) else l
                            }
                        )
                    }
                    _uiState.update { s ->
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                completedCount = 1
                            ),
                            statusMessage = "Calque « ${targetLayer.name} » recalqué et amélioré par l'IA"
                        )
                    }
                }
                is DecomposePartResult.QuotaReached -> {
                    _uiState.update { s ->
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                quotaErrorMessage = res.shortMessage
                            ),
                            statusMessage = res.shortMessage
                        )
                    }
                }
                is DecomposePartResult.Failure -> {
                    _uiState.update { s ->
                        s.copy(
                            decomposeState = s.decomposeState.copy(
                                isRunning = false,
                                currentSpecName = null,
                                lastErrorMessage = res.message
                            ),
                            statusMessage = res.message
                        )
                    }
                }
            }
        }
    }

    // --- Save / Load / Export ---

    fun saveProjectLocal(context: Context) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Sauvegarde sur le téléphone...") }
            val res = withContext(Dispatchers.IO) {
                runCatching { ProjectStorage.saveToLocal(context, _uiState.value.project) }
            }
            refreshSavedProjects(context)
            res.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Projet sauvegardé : ${file.name}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Erreur sauvegarde : ${err.localizedMessage}"
                    )
                }
            }
        }
    }

    fun saveProjectToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Enregistrement du projet...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        ProjectStorage.saveToStream(_uiState.value.project, out)
                    } ?: error("Flux de sortie indisponible")
                }
            }
            res.onSuccess {
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Projet enregistré (.nanorig.zip)")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Erreur : ${err.localizedMessage}")
                }
            }
        }
    }

    fun loadProjectFromFile(file: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Chargement du projet...") }
            val res = withContext(Dispatchers.IO) {
                runCatching { file.inputStream().use { ProjectStorage.loadFromStream(it) } }
            }
            res.onSuccess { loaded ->
                undoStack.clear()
                redoStack.clear()
                _uiState.update {
                    it.copy(
                        project = loaded,
                        selectedLayerId = loaded.layers.lastOrNull()?.id,
                        selectedBoneId = loaded.bones.firstOrNull()?.id,
                        currentFrame = 0,
                        isBusy = false,
                        busyMessage = null,
                        canUndo = false,
                        canRedo = false,
                        statusMessage = "Projet chargé : ${loaded.name}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Erreur chargement : ${err.localizedMessage}")
                }
            }
        }
    }

    fun loadProjectFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Ouverture du projet...") }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { ProjectStorage.loadFromStream(it) }
                        ?: error("Impossible de lire le fichier projet")
                }
            }
            res.onSuccess { loaded ->
                undoStack.clear()
                redoStack.clear()
                _uiState.update {
                    it.copy(
                        project = loaded,
                        selectedLayerId = loaded.layers.lastOrNull()?.id,
                        selectedBoneId = loaded.bones.firstOrNull()?.id,
                        currentFrame = 0,
                        isBusy = false,
                        busyMessage = null,
                        canUndo = false,
                        canRedo = false,
                        statusMessage = "Projet ouvert : ${loaded.name}"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Erreur ouverture : ${err.localizedMessage}")
                }
            }
        }
    }

    fun exportPngToUri(context: Context, uri: Uri, transparentBg: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Export PNG...") }
            val res = withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ExportEngine.exportCurrentFramePng(
                        project = _uiState.value.project,
                        frame = _uiState.value.currentFrame,
                        transparentBackground = transparentBg,
                        outputStream = out
                    )
                } ?: Result.failure(IllegalStateException("Impossible d'ouvrir le fichier PNG"))
            }
            res.onSuccess {
                _uiState.update { it.copy(isBusy = false, busyMessage = null, statusMessage = "PNG exporté avec succès") }
            }.onFailure { err ->
                _uiState.update { it.copy(isBusy = false, busyMessage = null, statusMessage = "Erreur PNG : ${err.localizedMessage}") }
            }
        }
    }

    fun exportGifToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Export GIF (gif.kt)...", exportProgress = 0f) }
            val res = context.contentResolver.openOutputStream(uri)?.use { out ->
                ExportEngine.exportGif(context, _uiState.value.project, out) { p ->
                    _uiState.update { it.copy(exportProgress = p) }
                }
            } ?: Result.failure(IllegalStateException("Impossible d'ouvrir le fichier GIF"))

            res.onSuccess {
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, exportProgress = null, statusMessage = "GIF animé exporté avec succès")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, exportProgress = null, statusMessage = "Erreur GIF : ${err.localizedMessage}")
                }
            }
        }
    }

    fun exportMp4ToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Export MP4 (H.264)...", exportProgress = 0f) }
            val res = context.contentResolver.openOutputStream(uri)?.use { out ->
                ExportEngine.exportMp4(context, _uiState.value.project, out) { p ->
                    _uiState.update { it.copy(exportProgress = p) }
                }
            } ?: Result.failure(IllegalStateException("Impossible d'ouvrir le fichier MP4"))

            res.onSuccess {
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, exportProgress = null, statusMessage = "Vidéo MP4 exportée avec succès")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, exportProgress = null, statusMessage = "Erreur MP4 : ${err.localizedMessage}")
                }
            }
        }
    }

    fun exportSvgToUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Export SVG vectoriel animé...") }
            val res = withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    ExportEngine.exportAnimatedSvg(_uiState.value.project, out)
                } ?: Result.failure(IllegalStateException("Impossible d'ouvrir le fichier SVG"))
            }
            res.onSuccess {
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Animation SVG vectorielle exportée avec succès")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, busyMessage = null, statusMessage = "Erreur SVG : ${err.localizedMessage}")
                }
            }
        }
    }

    private fun decodeBoundedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) {
            return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
        var sampleSize = 1
        while (origW / sampleSize > maxDim * 2 || origH / sampleSize > maxDim * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null
        val longest = maxOf(raw.width, raw.height)
        return if (longest > maxDim) {
            val ratio = maxDim.toFloat() / longest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                raw,
                (raw.width * ratio).toInt().coerceAtLeast(1),
                (raw.height * ratio).toInt().coerceAtLeast(1),
                true
            )
            if (scaled !== raw) raw.recycle()
            scaled
        } else {
            ChromaKeyProcessor.ensureArgb8888(raw)
        }
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx) ?: "import"
                }
            }
        return uri.lastPathSegment ?: "import"
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        decomposeJob?.cancel()
    }
}
