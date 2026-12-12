package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.io.SavedProjectSummary
import com.example.model.DecomposePartSpec
import com.example.ui.DecomposeSessionState
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import java.io.File

@Composable
fun FileMenuDialog(
    savedProjects: List<SavedProjectSummary>,
    onDismiss: () -> Unit,
    onCreateSamplePuppet: () -> Unit,
    onSaveLocal: () -> Unit,
    onSaveArchiveSaf: () -> Unit,
    onOpenArchiveSaf: () -> Unit,
    onLoadLocalProject: (File) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanel,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text("Fichier & Projets", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onSaveLocal()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Sauvegarder (téléphone)")
                    }
                    OutlinedButton(
                        onClick = {
                            onSaveArchiveSaf()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Enregistrer sous...", color = StudioTextPrimary)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onOpenArchiveSaf()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Ouvrir (.nanorig.zip)", color = StudioAccentBlue)
                    }
                    OutlinedButton(
                        onClick = {
                            onCreateSamplePuppet()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("Pantin test (8 calques)", color = StudioTextPrimary)
                    }
                }

                if (savedProjects.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Projets sur le téléphone :", style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
                    LazyColumn(modifier = Modifier.heightIn(max = 150.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(savedProjects, key = { it.file.absolutePath }) { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StudioCard)
                                    .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        onLoadLocalProject(item.file)
                                        onDismiss()
                                    }
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(item.name, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                                Text("${item.layerCount} calques", style = MaterialTheme.typography.bodySmall, color = StudioAccentBlue)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Fermer", color = StudioTextSecondary)
            }
        }
    )
}

@Composable
fun ImportMenuDialog(
    onDismiss: () -> Unit,
    onImportPsd: () -> Unit,
    onImportPngs: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanel,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text("Importer sans IA", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "• PSD à calques : garde la transparence, la position, le nom et l'ordre exact.\n• PNG transparents ou fond vert #00FF00 : suppression automatique du vert sans rogner l'image.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
                Button(
                    onClick = {
                        onImportPsd()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentBlue),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dialog_import_psd")
                ) {
                    Text("Importer un fichier PSD à calques", color = StudioBar)
                }
                Button(
                    onClick = {
                        onImportPngs()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dialog_import_png")
                ) {
                    Text("Importer un ou plusieurs PNG (Galerie)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Fermer", color = StudioTextSecondary)
            }
        }
    )
}

@Composable
fun DecomposeConfirmDialog(
    state: DecomposeSessionState,
    onToggleSpec: (DecomposePartSpec) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val count = state.selectedSpecs.size
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanel,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = "Auto-Decompose Parts (gemini-nano-banana-2.1)",
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Cette action facultative enverra exactement $count demande(s) (1 par pièce sélectionnée). Décochez les pièces absentes du personnage :",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(DecomposePartSpec.entries) { spec ->
                        val checked = spec in state.selectedSpecs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioCard)
                                .clickable { onToggleSpec(spec) }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { onToggleSpec(spec) },
                                colors = CheckboxDefaults.colors(checkedColor = StudioAccentBlue)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(spec.partName, style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = count > 0,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_ai_decompose_button")
            ) {
                Text("Confirmer ($count demande${if (count > 1) "s" else ""})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Annuler", color = StudioTextSecondary)
            }
        }
    )
}

@Composable
fun ExportMenuDialog(
    onDismiss: () -> Unit,
    onExportPngTransparent: () -> Unit,
    onExportPngComposite: () -> Unit,
    onExportGif: () -> Unit,
    onExportMp4: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioPanel,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text("Exporter l'animation", style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onExportPngTransparent()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCard),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_png_button")
                ) {
                    Text("Exporter PNG (frame actuelle, transparent)", color = StudioTextPrimary)
                }
                Button(
                    onClick = {
                        onExportPngComposite()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCard),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Exporter PNG (avec fond studio)", color = StudioTextPrimary)
                }
                Button(
                    onClick = {
                        onExportGif()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentBlue),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_gif_button")
                ) {
                    Text("Exporter GIF animé (0–120 frames)", color = StudioBar)
                }
                Button(
                    onClick = {
                        onExportMp4()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_mp4_button")
                ) {
                    Text("Exporter vidéo MP4 (H.264)", color = StudioTextPrimary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                Text("Fermer", color = StudioTextSecondary)
            }
        }
    )
}
