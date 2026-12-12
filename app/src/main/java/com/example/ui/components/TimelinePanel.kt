package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.engine.RigEngine
import com.example.model.BoneNode
import com.example.model.InterpolationCurve
import com.example.model.Keyframe
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioPanel)
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .testTag("timeline_panel")
    ) {
        // Header bar (44dp compact height, horizontally scrollable if narrow)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioBar)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
            ) {
                IconButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.size(44.dp).testTag("timeline_collapse_button")
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = if (isExpanded) "Replier timeline" else "Déplier timeline",
                        tint = StudioTextPrimary
                    )
                }
                Text(
                    text = "TIMELINE",
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextSecondary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = { onSeekFrame(0) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.FirstPage, contentDescription = "Début", tint = StudioTextPrimary)
                }
                IconButton(onClick = { onStepFrame(-1) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = "Frame précédente", tint = StudioTextPrimary)
                }
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(44.dp).testTag("timeline_play_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Lecture",
                        tint = StudioAccentRed
                    )
                }
                IconButton(onClick = { onStepFrame(1) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = "Frame suivante", tint = StudioTextPrimary)
                }
                IconButton(onClick = { onSeekFrame(totalFrames) }, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.LastPage, contentDescription = "Fin", tint = StudioTextPrimary)
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    onClick = onAddKeyframe,
                    shape = RoundedCornerShape(10.dp),
                    color = StudioCard,
                    border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("add_keyframe_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = StudioAccentRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("◆ Clé", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                    }
                }
                IconButton(onClick = onDeleteKeyframe, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer image clé", tint = StudioTextSecondary)
                }
            }

            // Frame Scrubber + Readout + FPS
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(start = 6.dp, end = 4.dp)
            ) {
                Box(
                    modifier = Modifier.width(96.dp).height(44.dp),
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
                    text = "$currentFrame/$totalFrames",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextPrimary,
                    maxLines = 1
                )
                Text(
                    text = "$fps FPS",
                    style = MaterialTheme.typography.labelSmall,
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
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Track list + Diamond Keyframe Ruler (scrollable so text never clips or overlaps!)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        // Frame ruler 0..120
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(120.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text("Pistes d'os", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary, maxLines = 1)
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
                                val step = 10
                                for (f in 0..totalFrames step step) {
                                    val x = (f.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                    drawLine(
                                        color = StudioBorder,
                                        start = Offset(x, size.height * 0.45f),
                                        end = Offset(x, size.height),
                                        strokeWidth = 1.5f
                                    )
                                }
                                val playX = (currentFrame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                drawLine(
                                    color = StudioAccentRed,
                                    start = Offset(playX, 0f),
                                    end = Offset(playX, size.height),
                                    strokeWidth = 2.5f
                                )
                            }
                        }

                        // Scrollable Bone Keyframe Rows (fixed 22dp height per row so zero clipping!)
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            items(bones, key = { it.id }) { bone ->
                                val isSelected = bone.id == selectedBoneId
                                val boneKeyframes = keyframes.filter { it.targetBoneId == bone.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 24.dp)
                                        .clickable { onSelectBone(bone.id) },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.width(120.dp).padding(end = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) StudioAccentRed else StudioAccentBlue)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = bone.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) StudioTextPrimary else StudioTextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Canvas(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .background(if (isSelected) StudioCard.copy(alpha = 0.45f) else StudioBar.copy(alpha = 0.5f))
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
                                            color = StudioBorder,
                                            start = Offset(0f, cy),
                                            end = Offset(size.width, cy),
                                            strokeWidth = 1.5f
                                        )

                                        val playX = (currentFrame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                        drawLine(
                                            color = StudioAccentRed.copy(alpha = 0.7f),
                                            start = Offset(playX, 0f),
                                            end = Offset(playX, size.height),
                                            strokeWidth = 2f
                                        )

                                        for (kf in boneKeyframes) {
                                            val kx = (kf.frame.toFloat() / totalFrames.coerceAtLeast(1)) * size.width
                                            val r = 6f
                                            val diamond = Path().apply {
                                                moveTo(kx, cy - r)
                                                lineTo(kx + r, cy)
                                                lineTo(kx, cy + r)
                                                lineTo(kx - r, cy)
                                                close()
                                            }
                                            val color = if (kf.frame == currentFrame) StudioAccentRed else StudioTextPrimary
                                            drawPath(diamond, color = color)
                                            drawPath(diamond, color = StudioBar, style = Stroke(width = 1.2f))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Interpolation Curve Mini-Graph
                    Column(
                        modifier = Modifier
                            .width(148.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StudioBar)
                            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                            .clickable { onCycleCurve() }
                            .padding(6.dp)
                            .testTag("timeline_curve_graph")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Courbe", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                            Text(activeCurve.label, style = MaterialTheme.typography.labelMedium, color = StudioAccentBlue)
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pad = 6f
                            val w = (size.width - pad * 2).coerceAtLeast(1f)
                            val h = (size.height - pad * 2).coerceAtLeast(1f)

                            drawLine(
                                color = StudioBorder,
                                start = Offset(pad, pad + h),
                                end = Offset(pad + w, pad),
                                strokeWidth = 1f
                            )

                            val path = Path()
                            val steps = 32
                            for (i in 0..steps) {
                                val t = i.toFloat() / steps
                                val v = RigEngine.evaluateCurve(t, activeCurve)
                                val px = pad + t * w
                                val py = pad + h - (v * h * 0.8f + h * 0.1f)
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(
                                path = path,
                                color = StudioTextPrimary,
                                style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                            )
                            drawCircle(color = StudioAccentRed, radius = 4f, center = Offset(pad, pad + h * 0.9f))
                            drawCircle(color = StudioAccentBlue, radius = 4f, center = Offset(pad + w, pad + h * 0.1f))
                        }
                    }
                }
            }
        }
    }
}
