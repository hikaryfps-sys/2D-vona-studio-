package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.io.SavedProjectSummary
import com.example.model.DecomposePartSpec
import com.example.ui.DecomposeSessionState
import com.example.ui.GeminiApiUiState
import com.example.ui.theme.StudioAccentBlue
import com.example.ui.theme.StudioAccentRed
import com.example.ui.theme.StudioBar
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.ui.theme.StudioWarning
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
    activeModelId: String,
    hasCustomApiKey: Boolean,
    onOpenApiConfig: () -> Unit,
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
                text = "Auto-Decompose Parts ($activeModelId)",
                style = MaterialTheme.typography.titleMedium,
                color = StudioTextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (hasCustomApiKey) "Source : Clé API Gemini" else "Source : Firebase AI Logic",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioAccentBlue
                    )
                    OutlinedButton(
                        onClick = onOpenApiConfig,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, tint = StudioAccentBlue)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("API & Modèles", color = StudioTextPrimary)
                    }
                }
                Text(
                    text = "Cette action facultative enverra exactement $count demande(s) (1 par pièce sélectionnée). Décochez les pièces absentes du personnage :",
                    style = MaterialTheme.typography.bodyMedium,
                    color = StudioTextSecondary
                )
                LazyColumn(modifier = Modifier.heightIn(max = 200.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
fun GeminiApiConfigDialog(
    state: GeminiApiUiState,
    onApiKeyChanged: (String) -> Unit,
    onFetchModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onClearKey: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    var showKey by remember { mutableStateOf(false) }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBar.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioPanel,
            border = androidx.compose.foundation.BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .widthIn(min = 320.dp, max = 560.dp)
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("gemini_api_dialog")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, tint = StudioAccentBlue)
                    Text(
                        text = "Clé API & Modèles Gemini",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Saisissez votre clé API Gemini pour charger les modèles disponibles sur votre compte et les utiliser pour la découpe IA (laisser vide = mode Firebase par défaut).",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioTextSecondary
                    )

                    OutlinedTextField(
                        value = state.apiKeyInput,
                        onValueChange = onApiKeyChanged,
                        label = { Text("Clé API Gemini (AIza...)") },
                        singleLine = true,
                        visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(onClick = { showKey = !showKey }) {
                                    Icon(
                                        imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showKey) "Masquer la clé" else "Afficher la clé",
                                        tint = StudioTextSecondary
                                    )
                                }
                                if (state.apiKeyInput.isNotBlank()) {
                                    IconButton(onClick = onClearKey) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Effacer la clé",
                                            tint = StudioAccentRed
                                        )
                                    }
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioAccentBlue,
                            unfocusedBorderColor = StudioBorder,
                            focusedTextColor = StudioTextPrimary,
                            unfocusedTextColor = StudioTextPrimary,
                            focusedLabelColor = StudioAccentBlue,
                            unfocusedLabelColor = StudioTextSecondary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_api_key_input")
                    )

                    Button(
                        onClick = onFetchModels,
                        enabled = !state.isFetchingModels,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("fetch_gemini_models_button")
                    ) {
                        if (state.isFetchingModels) {
                            CircularProgressIndicator(
                                color = StudioBar,
                                strokeWidth = 2.dp,
                                modifier = Modifier.height(18.dp).width(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Chargement...", color = StudioBar)
                        } else {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = StudioBar)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Charger les modèles dispo", color = StudioBar)
                        }
                    }

                    state.modelsStatusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = StudioSuccess)
                    }
                    state.modelsErrorMessage?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioWarning.copy(alpha = 0.14f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioWarning)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextPrimary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    Text(
                        text = "Modèles Gemini disponibles (${state.availableModels.size}) :",
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.availableModels.forEach { model ->
                            val isSelected = model.id == state.selectedModel
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSelected) StudioCard else StudioBar)
                                    .border(
                                        1.dp,
                                        if (isSelected) StudioAccentBlue else StudioBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSelectModel(model.id) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .testTag("gemini_model_item_${model.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = if (isSelected) StudioAccentBlue else StudioTextSecondary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = StudioTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = model.id,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (model.supportsImageOutput) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = StudioAccentRed.copy(alpha = 0.18f),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, StudioAccentRed.copy(alpha = 0.5f))
                                    ) {
                                        Text(
                                            text = "Image",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StudioTextPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 44.dp)) {
                        Text("Fermer", color = StudioTextSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onSave,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentRed),
                        modifier = Modifier.heightIn(min = 44.dp).testTag("save_gemini_api_button")
                    ) {
                        Text("Enregistrer")
                    }
                }
            }
        }
    }
}

@Composable
fun ExportMenuDialog(
    onDismiss: () -> Unit,
    onExportPngTransparent: () -> Unit,
    onExportPngComposite: () -> Unit,
    onExportSvg: () -> Unit,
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
                        onExportSvg()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCard),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("export_svg_button")
                ) {
                    Text("Exporter SVG vectoriel animé (.svg)", color = StudioAccentBlue)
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
