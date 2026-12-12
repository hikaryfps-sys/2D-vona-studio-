package com.example.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withSave
import com.example.engine.EvaluatedPose
import com.example.model.PuppetProject
import com.example.model.StudioSection
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCanvasCheckerA
import com.example.ui.theme.StudioCanvasCheckerB
import com.example.ui.theme.StudioCanvasDark
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun PuppetCanvas(
    project: PuppetProject,
    pose: EvaluatedPose,
    selectedBoneId: String?,
    selectedLayerId: String?,
    activeSection: StudioSection,
    editPivotMode: Boolean,
    showSkeletonOverlay: Boolean,
    canvasZoom: Float,
    canvasPanX: Float,
    canvasPanY: Float,
    onSelectBone: (String?) -> Unit,
    onDragStart: () -> Unit,
    onDragBoneInImageSpace: (boneId: String, imageX: Float, imageY: Float) -> Unit,
    onDragEnd: () -> Unit,
    onZoomPan: (zoomDelta: Float, panDx: Float, panDy: Float) -> Unit,
    onResetView: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onAutoRigOffline: () -> Unit,
    onAutoRigAi: () -> Unit,
    onOpenImport: () -> Unit,
    onLoadSamplePuppet: () -> Unit,
    modifier: Modifier = Modifier
) {
    var viewportSize by remember { mutableStateOf(IntSize(1, 1)) }
    var activeDragScreenPos by remember { mutableStateOf<Offset?>(null) }
    var activeDragImagePos by remember { mutableStateOf<Offset?>(null) }
    var activeDragLabel by remember { mutableStateOf<String?>(null) }

    val baseScale = remember(viewportSize, project.canvasWidth, project.canvasHeight) {
        val vw = viewportSize.width.toFloat().coerceAtLeast(1f)
        val vh = viewportSize.height.toFloat().coerceAtLeast(1f)
        val cw = project.canvasWidth.toFloat().coerceAtLeast(1f)
        val ch = project.canvasHeight.toFloat().coerceAtLeast(1f)
        minOf((vw * 0.92f) / cw, (vh * 0.92f) / ch)
    }

    val totalScale = baseScale * canvasZoom
    val originX = (viewportSize.width - project.canvasWidth * totalScale) / 2f + canvasPanX
    val originY = (viewportSize.height - project.canvasHeight * totalScale) / 2f + canvasPanY

    fun screenToImage(screen: Offset): Offset {
        val ix = (screen.x - originX) / totalScale.coerceAtLeast(0.001f)
        val iy = (screen.y - originY) / totalScale.coerceAtLeast(0.001f)
        return Offset(ix, iy)
    }

    fun imageToScreen(ix: Float, iy: Float): Offset {
        return Offset(originX + ix * totalScale, originY + iy * totalScale)
    }

    val layerPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(StudioCanvasDark)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .onSizeChanged { viewportSize = it }
            .testTag("puppet_canvas")
    ) {
        if (project.layers.isEmpty()) {
            // Empty canvas prompt
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioPanel)
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = null,
                    tint = StudioAccentBlue,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = "Aucun calque chargé",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary
                )
                Text(
                    text = "Importez un PSD multicouche ou des PNG (transparents ou fond vert #00FF00).",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenImport,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("empty_import_button")
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Importer PSD / PNG", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = onLoadSamplePuppet,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("load_sample_puppet_button")
                    ) {
                        Text("Pantin test (8 calques)", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                    }
                }
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(project.bones, totalScale, originX, originY, activeSection, editPivotMode, selectedLayerId) {
                        awaitEachGesture {
                            val firstDown = awaitFirstDown(requireUnconsumed = false)
                            val hitRadiusPx = 46.dp.toPx()

                            // Check if user grabbed a bone joint (or layer pivot)
                            var grabbedBoneId: String? = null
                            var bestDist = hitRadiusPx
                            for ((boneId, state) in pose.boneStates) {
                                val screenPt = imageToScreen(state.worldPos.x, state.worldPos.y)
                                val dist = hypot(firstDown.position.x - screenPt.x, firstDown.position.y - screenPt.y)
                                if (dist < bestDist) {
                                    bestDist = dist
                                    grabbedBoneId = boneId
                                }
                            }

                            if (grabbedBoneId != null) {
                                firstDown.consume()
                                onSelectBone(grabbedBoneId)
                                onDragStart()
                                val boneName = project.bones.find { it.id == grabbedBoneId }?.name ?: "Point"
                                activeDragLabel = if (editPivotMode) "Pivot" else boneName
                                activeDragScreenPos = firstDown.position
                                val imgPt = screenToImage(firstDown.position)
                                activeDragImagePos = imgPt

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == firstDown.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!change.pressed) {
                                        change.consume()
                                        break
                                    }
                                    change.consume()
                                    val pt = screenToImage(change.position)
                                    activeDragScreenPos = change.position
                                    activeDragImagePos = pt
                                    onDragBoneInImageSpace(grabbedBoneId, pt.x, pt.y)
                                }
                                activeDragScreenPos = null
                                activeDragImagePos = null
                                activeDragLabel = null
                                onDragEnd()
                            } else {
                                // Two-finger zoom/pan or single-finger pan
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val anyPressed = event.changes.any { it.pressed }
                                    if (!anyPressed) break
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f || panChange != Offset.Zero) {
                                        onZoomPan(zoomChange, panChange.x, panChange.y)
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            }
                        }
                    }
            ) {
                // 1. Checkerboard for puppet canvas bounds
                val checkerSize = 24f
                val canvasLeft = originX
                val canvasTop = originY
                val canvasRight = originX + project.canvasWidth * totalScale
                val canvasBottom = originY + project.canvasHeight * totalScale

                drawRect(
                    color = StudioCanvasCheckerA,
                    topLeft = Offset(canvasLeft, canvasTop),
                    size = androidx.compose.ui.geometry.Size(
                        (canvasRight - canvasLeft).coerceAtLeast(1f),
                        (canvasBottom - canvasTop).coerceAtLeast(1f)
                    )
                )

                var rowIdx = 0
                var y = canvasTop
                while (y < canvasBottom) {
                    var colIdx = 0
                    var x = canvasLeft
                    val ch = minOf(checkerSize, canvasBottom - y)
                    while (x < canvasRight) {
                        if ((rowIdx + colIdx) % 2 == 1) {
                            val cw = minOf(checkerSize, canvasRight - x)
                            drawRect(
                                color = StudioCanvasCheckerB,
                                topLeft = Offset(x, y),
                                size = androidx.compose.ui.geometry.Size(cw, ch)
                            )
                        }
                        x += checkerSize
                        colIdx++
                    }
                    y += checkerSize
                    rowIdx++
                }

                // 2. Render all visible puppet layers using their evaluated FK + Spring world matrices
                drawIntoCanvas { canvas ->
                    val nc = canvas.nativeCanvas
                    nc.withSave {
                        nc.translate(originX, originY)
                        nc.scale(totalScale, totalScale)
                        for (ls in pose.layerStates) {
                            if (!ls.layer.visible) continue
                            layerPaint.alpha = (ls.layer.opacity * 255f).toInt().coerceIn(0, 255)
                            nc.withSave {
                                nc.concat(ls.worldMatrix)
                                nc.drawBitmap(ls.layer.bitmap, 0f, 0f, layerPaint)
                            }
                        }
                    }
                }

                // 3. Draw skeleton overlay: blue directional arrows + red/blue bones + joint circles
                if (showSkeletonOverlay) {
                    // Blue directional arrows following each bound piece
                    for (ls in pose.layerStates) {
                        if (ls.layer.isBackground || ls.layer.parentBoneId == null) continue
                        val start = imageToScreen(ls.worldPivot.x, ls.worldPivot.y)
                        val tip = imageToScreen(ls.worldDirectionTip.x, ls.worldDirectionTip.y)
                        val isSelectedLayer = ls.layer.id == selectedLayerId
                        val arrowColor = if (isSelectedLayer) StudioAccentBlue else StudioAccentBlue.copy(alpha = 0.72f)
                        drawLine(
                            color = arrowColor,
                            start = start,
                            end = tip,
                            strokeWidth = if (isSelectedLayer) 2.5f else 1.8f,
                            cap = StrokeCap.Round
                        )
                        drawArrowHead(tip, start, arrowColor)
                    }

                    // Parent -> child skeleton lines
                    for ((_, boneState) in pose.boneStates) {
                        val parentId = boneState.bone.parentId ?: continue
                        val parentState = pose.boneStates[parentId] ?: continue
                        val p1 = imageToScreen(parentState.worldPos.x, parentState.worldPos.y)
                        val p2 = imageToScreen(boneState.worldPos.x, boneState.worldPos.y)

                        drawLine(
                            color = StudioAccentBlue.copy(alpha = 0.45f),
                            start = p1,
                            end = p2,
                            strokeWidth = 7f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = StudioAccentRed,
                            start = p1,
                            end = p2,
                            strokeWidth = 2.8f,
                            cap = StrokeCap.Round
                        )
                    }

                    // Joint handles
                    for ((boneId, boneState) in pose.boneStates) {
                        val pt = imageToScreen(boneState.worldPos.x, boneState.worldPos.y)
                        val isSelected = boneId == selectedBoneId
                        val radius = if (isSelected) 11f else 8f
                        drawCircle(
                            color = if (isSelected) StudioAccentBlue.copy(alpha = 0.35f) else Color.Black.copy(alpha = 0.4f),
                            radius = radius + 6f,
                            center = pt
                        )
                        drawCircle(
                            color = if (isSelected) StudioAccentBlue else StudioAccentRed,
                            radius = radius,
                            center = pt
                        )
                        drawCircle(
                            color = StudioTextPrimary,
                            radius = radius,
                            center = pt,
                            style = Stroke(width = 2.2f)
                        )
                    }

                    // Active layer pivot crosshair
                    val selLayerState = pose.layerStates.find { it.layer.id == selectedLayerId }
                    if (selLayerState != null && !selLayerState.layer.isBackground) {
                        val pv = imageToScreen(selLayerState.worldPivot.x, selLayerState.worldPivot.y)
                        drawCircle(
                            color = StudioAccentBlue,
                            radius = 14f,
                            center = pv,
                            style = Stroke(width = 2f)
                        )
                    }
                }
            }

            // Magnifying Loupe overlay while dragging a joint or pivot
            val dragScreen = activeDragScreenPos
            val dragImg = activeDragImagePos
            if (dragScreen != null && dragImg != null) {
                val loupeSizePx = 136.dp
                val offsetX = (dragScreen.x - 170f).roundToInt()
                    .coerceIn(12, (viewportSize.width - 320).coerceAtLeast(12))
                val offsetY = (dragScreen.y - 340f).roundToInt()
                    .coerceIn(12, (viewportSize.height - 320).coerceAtLeast(12))

                Box(
                    modifier = Modifier
                        .offset { IntOffset(offsetX, offsetY) }
                        .size(loupeSizePx)
                        .clip(CircleShape)
                        .background(StudioBar)
                        .border(2.5.dp, StudioAccentBlue, CircleShape)
                        .testTag("rig_loupe")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val loupeZoom = 2.6f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawIntoCanvas { canvas ->
                            val nc = canvas.nativeCanvas
                            nc.withSave {
                                nc.translate(cx - dragImg.x * loupeZoom, cy - dragImg.y * loupeZoom)
                                nc.scale(loupeZoom, loupeZoom)
                                for (ls in pose.layerStates) {
                                    if (!ls.layer.visible) continue
                                    layerPaint.alpha = (ls.layer.opacity * 255f).toInt().coerceIn(0, 255)
                                    nc.withSave {
                                        nc.concat(ls.worldMatrix)
                                        nc.drawBitmap(ls.layer.bitmap, 0f, 0f, layerPaint)
                                    }
                                }
                            }
                        }
                        // Crosshair at exact finger/image target
                        drawLine(
                            color = StudioAccentRed,
                            start = Offset(cx - 16f, cy),
                            end = Offset(cx + 16f, cy),
                            strokeWidth = 2f
                        )
                        drawLine(
                            color = StudioAccentRed,
                            start = Offset(cx, cy - 16f),
                            end = Offset(cx, cy + 16f),
                            strokeWidth = 2f
                        )
                        drawCircle(
                            color = StudioAccentBlue,
                            radius = 5f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 2f)
                        )
                    }
                    Surface(
                        color = StudioBar.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "${activeDragLabel.orEmpty()} (${dragImg.x.toInt()}, ${dragImg.y.toInt()})",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Compact top-left canvas overlay controls (unobtrusive, 26dp high)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = onToggleSkeleton,
                shape = RoundedCornerShape(8.dp),
                color = StudioBar.copy(alpha = 0.82f),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.height(26.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (showSkeletonOverlay) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = "Afficher ou masquer le squelette",
                        tint = StudioAccentBlue,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showSkeletonOverlay) "Rig" else "Masqué",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextPrimary
                    )
                }
            }

            Surface(
                onClick = onResetView,
                shape = RoundedCornerShape(8.dp),
                color = StudioBar.copy(alpha = 0.82f),
                border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.height(26.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Recentrer la vue",
                        tint = StudioTextSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${(canvasZoom * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextPrimary
                    )
                }
            }

            if (project.layers.isNotEmpty()) {
                Surface(
                    onClick = onAutoRigOffline,
                    shape = RoundedCornerShape(8.dp),
                    color = StudioBar.copy(alpha = 0.84f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioAccentBlue.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .height(26.dp)
                        .testTag("auto_rig_offline_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Placer automatiquement les points",
                            tint = StudioAccentBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Auto-Rig",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary
                        )
                    }
                }

                Surface(
                    onClick = onAutoRigAi,
                    shape = RoundedCornerShape(8.dp),
                    color = StudioBar.copy(alpha = 0.84f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioAccentRed.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .height(26.dp)
                        .testTag("auto_rig_ai_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Affiner les articulations par IA",
                            tint = StudioAccentRed,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Auto-Rig IA",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawArrowHead(
    tip: Offset,
    tail: Offset,
    color: Color
) {
    val angle = atan2(tip.y - tail.y, tip.x - tail.x)
    val len = 11f
    val spread = 0.55f
    val p1 = Offset(
        tip.x - len * cos(angle - spread),
        tip.y - len * sin(angle - spread)
    )
    val p2 = Offset(
        tip.x - len * cos(angle + spread),
        tip.y - len * sin(angle + spread)
    )
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(path, color = color)
}
