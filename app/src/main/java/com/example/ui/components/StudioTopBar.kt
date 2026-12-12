package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.StudioSection
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun StudioTopBar(
    projectName: String,
    layerCount: Int,
    activeSection: StudioSection,
    isRigValidated: Boolean,
    isPlaying: Boolean,
    hasCustomApiKey: Boolean,
    activeModelId: String,
    canUndo: Boolean,
    canRedo: Boolean,
    isCompactHeight: Boolean,
    onSelectSection: (StudioSection) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenApiConfig: () -> Unit,
    onAutoDecompose: () -> Unit,
    onValidateRig: () -> Unit,
    onApplyPhysics: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val row1Height = if (isCompactHeight) 28.dp else 34.dp
    val row2Height = if (isCompactHeight) 30.dp else 36.dp
    val btnHeight = if (isCompactHeight) 24.dp else 28.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioBar)
    ) {
        // Row 1: Studio Logo + Title + Menu Strip + Undo/Redo + API
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(row1Height)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(StudioAccentRed),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NR",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = StudioTextPrimary
                )
            }
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = if (isCompactHeight) "NanoRig 2D" else "NanoRig 2D Puppet Animator",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = StudioTextPrimary,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(8.dp))

            // Menu Strip (horizontally scrollable so nothing is ever clipped)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioSection.entries.forEach { section ->
                    val selected = section == activeSection
                    val textColor by animateColorAsState(
                        targetValue = if (selected) StudioTextPrimary else StudioTextSecondary,
                        label = "menuText"
                    )
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectSection(section) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("menu_${section.name.lowercase()}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = section.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = if (isCompactHeight) 11.sp else 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = textColor,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .background(
                                    if (selected) StudioAccentRed else StudioBar,
                                    RoundedCornerShape(1.dp)
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Compact Undo / Redo / API pill
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onUndo,
                    enabled = canUndo,
                    shape = RoundedCornerShape(6.dp),
                    color = StudioBar,
                    modifier = Modifier
                        .size(width = 26.dp, height = 24.dp)
                        .testTag("undo_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Undo,
                            contentDescription = "Annuler",
                            tint = if (canUndo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Surface(
                    onClick = onRedo,
                    enabled = canRedo,
                    shape = RoundedCornerShape(6.dp),
                    color = StudioBar,
                    modifier = Modifier
                        .size(width = 26.dp, height = 24.dp)
                        .testTag("redo_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Redo,
                            contentDescription = "Rétablir",
                            tint = if (canRedo) StudioTextPrimary else StudioTextSecondary.copy(alpha = 0.35f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                Surface(
                    onClick = onOpenApiConfig,
                    shape = RoundedCornerShape(6.dp),
                    color = if (hasCustomApiKey) StudioAccentBlue.copy(alpha = 0.18f) else StudioCard,
                    border = BorderStroke(1.dp, if (hasCustomApiKey) StudioAccentBlue else StudioBorder),
                    modifier = Modifier
                        .height(22.dp)
                        .testTag("api_config_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Configurer clé API et modèles Gemini",
                            tint = StudioAccentBlue,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (hasCustomApiKey) "API ✓" else "API Gemini",
                            fontSize = 11.sp,
                            color = StudioTextPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = StudioBorder, thickness = 1.dp)

        // Row 2: Imported status + 4 compact studio action buttons (100% matching Image 2)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(row2Height)
                .background(StudioPanel)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = if (layerCount == 0) "Imported: <IMAGE_0>" else "Imported: $projectName ($layerCount)",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = StudioTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (isRigValidated) StudioSuccess.copy(alpha = 0.15f) else StudioCard,
                    border = BorderStroke(
                        1.dp,
                        if (isRigValidated) StudioSuccess.copy(alpha = 0.5f) else StudioBorder
                    )
                ) {
                    Text(
                        text = if (isRigValidated) "Rig OK" else activeModelId.take(18),
                        fontSize = 10.sp,
                        color = if (isRigValidated) StudioSuccess else StudioTextSecondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioActionChip(
                    label = "AUTO-DECOMPOSE PARTS",
                    icon = Icons.Default.AutoFixHigh,
                    iconTint = StudioAccentBlue,
                    containerColor = StudioCard,
                    borderColor = StudioBorder,
                    height = btnHeight,
                    tag = "auto_decompose_button",
                    onClick = onAutoDecompose
                )

                StudioActionChip(
                    label = if (isRigValidated) "RIG VALIDÉ" else "GENERATE RIG",
                    icon = if (isRigValidated) Icons.Default.CheckCircle else Icons.Default.Build,
                    iconTint = StudioAccentBlue,
                    containerColor = if (isRigValidated) StudioAccentBlue.copy(alpha = 0.18f) else StudioCard,
                    borderColor = if (isRigValidated) StudioAccentBlue else StudioBorder,
                    height = btnHeight,
                    tag = "validate_rig_button",
                    onClick = onValidateRig
                )

                StudioActionChip(
                    label = "APPLY SPRING PHYSICS",
                    icon = Icons.Default.Tune,
                    iconTint = StudioTextSecondary,
                    containerColor = StudioCard,
                    borderColor = StudioBorder,
                    height = btnHeight,
                    tag = "apply_physics_button",
                    onClick = onApplyPhysics
                )

                StudioActionChip(
                    label = if (isPlaying) "PAUSE" else "PLAY PREVIEW",
                    icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    iconTint = StudioTextPrimary,
                    containerColor = StudioAccentRed,
                    borderColor = StudioAccentRed,
                    height = btnHeight,
                    tag = "play_preview_button",
                    onClick = onTogglePlay
                )
            }
        }
    }
}

@Composable
private fun StudioActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    containerColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    height: androidx.compose.ui.unit.Dp,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(7.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .height(height)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = StudioTextPrimary,
                maxLines = 1
            )
        }
    }
}
