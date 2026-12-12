package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LastPage
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.RigEngine
import com.example.model.BoneNode
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBg
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun TimelinePanel(
    currentFrame: Int,
    totalFrames: Int,
    fps: Int,
    isPlaying: Boolean,
    isExpanded: Boolean,
    expandedBodyHeight: Dp,
    isCompactHeight: Boolean,
    bones: List<BoneNode>,
    keyframes: List<Keyframe>,
    selectedBoneId: String?,
    activeCurve: InterpolationCurve,
    onToggleExpanded: () -> Unit,
    onSeekFrame: (Int) -> Unit,
    onStepFrame: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onAddKeyframe: () -> Unit,
    onDeleteKeyframe: () -> Unit,
    onSelectBone: (String) -> Unit,
    onCycleCurve: () -> Unit,
    modifier: Modifier = Modifier
) {
    val headerHeight = if (isCompactHeight) 28.dp else 34.dp
    val trackLabelWidth = if (isCompactHeight) 96.dp else 118.dp
    val curveGraphWidth = if (isCompactHeight) 114.dp else 148.dp
    val textMeasurer = rememberTextMeasurer()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .testTag("timeline_panel")
    ) {
        // Header bar matching Image 2: TIMELINE - ANIMATION SEQUENCE | transport | + Clé | slider | 24 / 120 | Framerate: 60 FPS
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .background(StudioBar)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(onClick = onToggleExpanded)
                        .testTag("timeline_collapse_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (isExpanded) "Replier timeline" else "Déplier timeline",
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Text(
                    text = "TIMELINE - ANIMATION SEQUENCE",
                    fontSize = if (isCompactHeight) 10.sp else 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioTextSecondary,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.width(6.dp))

                TimelineIconButton(
                    icon = Icons.Default.FirstPage,
                    contentDescription = "Début",
                    onClick = { onSeekFrame(0) }
                )
                TimelineIconButton(
                    icon = Icons.Default.ChevronLeft,
                    contentDescription = "Frame précédente",
                    onClick = { onStepFrame(-1) }
                )
                TimelineIconButton(
                    icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Lecture",
                    tint = StudioAccentRed,
                    tag = "timeline_play_button",
                    onClick = onTogglePlay
                )
                TimelineIconButton(
                    icon = Icons.Default.ChevronRight,
                    contentDescription = "Frame suivante",
                    onClick = { onStepFrame(1) }
                )
                TimelineIconButton(
                    icon = Icons.AutoMirrored.Filled.LastPage,
                    contentDescription = "Fin",
                    onClick = { onSeekFrame(totalFrames) }
                )

                Spacer(modifier = Modifier.width(2.dp))

                Surface(
                    onClick = onAddKeyframe,
                    shape = RoundedCornerShape(6.dp),
                    color = StudioCard,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier
                        .height(22.dp)
                        .testTag("add_keyframe_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = StudioAccentRed,
                            modifier = Modifier.size(12.dp)
                        )
                        Text("◆ Clé", fontSize = 10.sp, color = StudioTextPrimary, maxLines = 1)
                    }
                }

                TimelineIconButton(
                    icon = Icons.Default.Delete,
                    contentDescription = "Supprimer image clé",
                    tint = StudioTextSecondary,
                    onClick = onDeleteKeyframe
                )
            }

            // Right side: Scrubber slider + 24 / 120 + Framerate: 60 FPS
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 6.dp, end = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isCompactHeight) 68.dp else 92.dp)
                        .height(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Slider(
                        value = currentFrame.toFloat(),
                        onValueChange = { onSeekFrame(it.toInt()) },
                        valueRange = 0f..totalFrames.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = StudioAccentRed,
                            activeTrackColor = StudioAccentRed,
                            inactiveTrackColor = StudioBorder
                        )
                    )
                }
                Text(
                    text = "$currentFrame / $totalFrames",
                    fontSize = 10.sp,
                    color = StudioTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = "Framerate: $fps FPS",
                    fontSize = 10.sp,
                    color = StudioTextSecondary,
                    maxLines = 1
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(),
            exit = shrinkVertically()
        ) {
            Column {
                HorizontalDivider(color = StudioBorder, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(expandedBodyHeight)
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Left & Center: Ruler 0..120 + Bone tracks with connecting spline curves & diamonds
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        // Frame ruler 0..120 with numbered ticks & red current-frame badge
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .width(trackLabelWidth)
                                    .padding(end = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pistes d'os",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = StudioTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Canvas(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .pointerInput(totalFrames) {
                                        detectTapGestures { offset ->
                                            val f = ((offset.x / size.width.coerceAtLeast(1)) * totalFrames).toInt()
                                            onSeekFrame(f)
                                        }
                                    }
                            ) {
                                val majorStep = if (size.width < 340f) 20 else 10
                                val minorStep = 5
                                val labelStyle = TextStyle(
                                    color = StudioTextSecondary,
                                    fontSize = 8.sp
                                )

                                for (f in 0..totalFrames step minorStep) {
                                    val x = (f.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                    val isMajor = f % majorStep == 0
                                    drawLine(
                                        color = StudioBorder,
                                        start = Offset(x, if (isMajor) size.height * 0.5f else size.height * 0.72f),
                                        end = Offset(x, size.height),
                                        strokeWidth = if (isMajor) 1.5f else 1f
                                    )
                                    if (isMajor) {
                                        val measured = textMeasurer.measure(f.toString(), style = labelStyle)
                                        val tx = (x - measured.size.width / 2f)
                                            .coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                                        drawText(
                                            textLayoutResult = measured,
                                            topLeft = Offset(tx, 1f)
                                        )
                                    }
                                }

                                // Red playhead pill + marker line
                                val playX = (currentFrame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                val pillText = textMeasurer.measure(
                                    currentFrame.toString(),
                                    style = TextStyle(
                                        color = StudioTextPrimary,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                val pillW = (pillText.size.width + 10f).coerceAtLeast(18f)
                                val pillH = (pillText.size.height + 2f).coerceAtLeast(12f)
                                val pillX = (playX - pillW / 2f).coerceIn(0f, (size.width - pillW).coerceAtLeast(0f))
                                drawRoundRect(
                                    color = StudioAccentRed,
                                    topLeft = Offset(pillX, 0f),
                                    size = Size(pillW, pillH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                drawText(
                                    textLayoutResult = pillText,
                                    topLeft = Offset(
                                        pillX + (pillW - pillText.size.width) / 2f,
                                        (pillH - pillText.size.height) / 2f
                                    )
                                )
                                drawLine(
                                    color = StudioAccentRed,
                                    start = Offset(playX, pillH),
                                    end = Offset(playX, size.height),
                                    strokeWidth = 2f
                                )
                            }
                        }

                        HorizontalDivider(color = StudioBorder.copy(alpha = 0.6f), thickness = 1.dp)

                        // Scrollable bone tracks
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(bones, key = { it.id }) { bone ->
                                val isSelected = bone.id == selectedBoneId
                                val boneKeyframes = keyframes
                                    .filter { it.targetBoneId == bone.id }
                                    .sortedBy { it.frame }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(if (isCompactHeight) 16.dp else 19.dp)
                                        .clickable { onSelectBone(bone.id) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .width(trackLabelWidth)
                                            .padding(end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> StudioAccentRed
                                                        boneKeyframes.isNotEmpty() -> StudioAccentRed.copy(alpha = 0.7f)
                                                        else -> StudioTextSecondary.copy(alpha = 0.45f)
                                                    }
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = bone.name,
                                            fontSize = if (isCompactHeight) 9.sp else 10.sp,
                                            color = if (isSelected) StudioTextPrimary else StudioTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Canvas(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(if (isSelected) StudioCard.copy(alpha = 0.45f) else StudioBg.copy(alpha = 0.45f))
                                            .pointerInput(totalFrames, boneKeyframes) {
                                                detectTapGestures { offset ->
                                                    val tappedFrame = ((offset.x / size.width.coerceAtLeast(1)) * totalFrames).toInt()
                                                    val nearest = boneKeyframes.minByOrNull { kotlin.math.abs(it.frame - tappedFrame) }
                                                    if (nearest != null && kotlin.math.abs(nearest.frame - tappedFrame) <= 3) {
                                                        onSeekFrame(nearest.frame)
                                                    } else {
                                                        onSeekFrame(tappedFrame)
                                                    }
                                                    onSelectBone(bone.id)
                                                }
                                            }
                                    ) {
                                        val cy = size.height / 2f
                                        drawLine(
                                            color = StudioBorder.copy(alpha = 0.65f),
                                            start = Offset(0f, cy),
                                            end = Offset(size.width, cy),
                                            strokeWidth = 1f
                                        )

                                        // Connect consecutive keyframes with red segment or curve spline matching Image 2
                                        if (boneKeyframes.size >= 2) {
                                            for (idx in 0 until boneKeyframes.lastIndex) {
                                                val k1 = boneKeyframes[idx]
                                                val k2 = boneKeyframes[idx + 1]
                                                val x1 = (k1.frame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                                val x2 = (k2.frame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                                val isActiveSpan = currentFrame in k1.frame..k2.frame
                                                val arcHeight = ((k2.rotationDeg - k1.rotationDeg) / 45f)
                                                    .coerceIn(-1f, 1f) * (size.height * 0.34f)
                                                val spanPath = Path().apply {
                                                    moveTo(x1, cy)
                                                    cubicTo(
                                                        x1 + (x2 - x1) * 0.35f,
                                                        cy - arcHeight,
                                                        x1 + (x2 - x1) * 0.65f,
                                                        cy - arcHeight,
                                                        x2,
                                                        cy
                                                    )
                                                }
                                                drawPath(
                                                    path = spanPath,
                                                    color = if (isSelected || isActiveSpan) {
                                                        StudioAccentRed.copy(alpha = 0.85f)
                                                    } else {
                                                        StudioTextSecondary.copy(alpha = 0.55f)
                                                    },
                                                    style = Stroke(width = 1.6f, cap = StrokeCap.Round)
                                                )
                                            }
                                        }

                                        // Playhead vertical line
                                        val playX = (currentFrame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                        drawLine(
                                            color = StudioAccentRed.copy(alpha = 0.75f),
                                            start = Offset(playX, 0f),
                                            end = Offset(playX, size.height),
                                            strokeWidth = 1.8f
                                        )

                                        // Keyframe diamonds
                                        for (kf in boneKeyframes) {
                                            val kx = (kf.frame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                            val r = if (isCompactHeight) 4.5f else 5.5f
                                            val diamond = Path().apply {
                                                moveTo(kx, cy - r)
                                                lineTo(kx + r, cy)
                                                lineTo(kx, cy + r)
                                                lineTo(kx - r, cy)
                                                close()
                                            }
                                            val fill = if (kf.frame == currentFrame) StudioAccentRed else StudioTextPrimary
                                            drawPath(diamond, color = fill)
                                            drawPath(diamond, color = StudioBar, style = Stroke(width = 1f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Right Curve Mini-Graph matching Image 2
                    Column(
                        modifier = Modifier
                            .width(curveGraphWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioBg)
                            .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                            .clickable { onCycleCurve() }
                            .padding(5.dp)
                            .testTag("timeline_curve_graph")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Courbe", fontSize = 9.sp, color = StudioTextSecondary)
                            Text(activeCurve.label, fontSize = 9.sp, fontWeight = FontWeight.Medium, color = StudioAccentBlue)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pad = 4f
                            val w = (size.width - pad * 2).coerceAtLeast(1f)
                            val h = (size.height - pad * 2).coerceAtLeast(1f)

                            // Subtle grid matching Image 2
                            for (i in 1..3) {
                                val gx = pad + (w * i / 4f)
                                val gy = pad + (h * i / 4f)
                                drawLine(StudioBorder.copy(alpha = 0.35f), Offset(gx, pad), Offset(gx, pad + h), 1f)
                                drawLine(StudioBorder.copy(alpha = 0.35f), Offset(pad, gy), Offset(pad + w, gy), 1f)
                            }

                            val path = Path()
                            val steps = 32
                            for (i in 0..steps) {
                                val t = i.toFloat() / steps
                                val v = RigEngine.evaluateCurve(t, activeCurve)
                                val px = pad + t * w
                                val py = pad + h - (v * h * 0.78f + h * 0.11f)
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path = path,
                                color = StudioTextPrimary,
                                style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                            )
                            drawCircle(color = StudioAccentRed, radius = 3.5f, center = Offset(pad, pad + h * 0.89f))
                            drawCircle(
                                color = StudioTextPrimary,
                                radius = 3.5f,
                                center = Offset(pad + w * 0.5f, pad + h - (RigEngine.evaluateCurve(0.5f, activeCurve) * h * 0.78f + h * 0.11f))
                            )
                            drawCircle(color = StudioAccentBlue, radius = 3.5f, center = Offset(pad + w, pad + h * 0.11f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineIconButton(
    icon: ImageVector,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color = StudioTextPrimary,
    tag: String? = null,
    onClick: () -> Unit
) {
    val base = Modifier
        .size(22.dp)
        .clip(RoundedCornerShape(5.dp))
        .clickable(onClick = onClick)
    val mod = if (tag != null) base.testTag(tag) else base
    Box(modifier = mod, contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(15.dp)
        )
    }
}
