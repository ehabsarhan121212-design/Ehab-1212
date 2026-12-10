package com.example.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFolderUpload
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.Strings
import com.example.model.AppLanguage
import com.example.model.DedupMode
import com.example.model.RuleType
import com.example.model.SimilarityThreshold
import com.example.model.UnmatchedAction
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.WorkspaceUiState

@Composable
fun SharedOptionsCard(
    strings: Strings,
    includeSubfolders: Boolean,
    cleanEmptyAfter: Boolean,
    onToggleSubfolders: (Boolean) -> Unit,
    onToggleCleanEmpty: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.includeSubfolders,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = includeSubfolders,
                    onCheckedChange = onToggleSubfolders,
                    modifier = Modifier.testTag("switch_include_subfolders")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.cleanEmptyAfter,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = cleanEmptyAfter,
                    onCheckedChange = onToggleCleanEmpty,
                    modifier = Modifier.testTag("switch_clean_empty")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DedupTabContent(
    strings: Strings,
    state: WorkspaceUiState,
    onSetMode: (DedupMode) -> Unit,
    onSetThreshold: (SimilarityThreshold) -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    onToggleCleanEmpty: (Boolean) -> Unit,
    onRunDedup: () -> Unit,
    onPickPhotosDirectly: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = strings.dedupDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = state.dedupMode == DedupMode.EXACT_HASH,
                        onClick = { onSetMode(DedupMode.EXACT_HASH) },
                        label = { Text(strings.dedupModeExact) },
                        modifier = Modifier.testTag("chip_dedup_exact")
                    )
                    FilterChip(
                        selected = state.dedupMode == DedupMode.VISUAL_DHASH,
                        onClick = { onSetMode(DedupMode.VISUAL_DHASH) },
                        label = { Text(strings.dedupModeVisual) },
                        modifier = Modifier.testTag("chip_dedup_visual")
                    )
                }

                if (state.dedupMode == DedupMode.VISUAL_DHASH) {
                    Text(
                        text = strings.similarityThreshold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SimilarityThreshold.entries.forEach { t ->
                            FilterChip(
                                selected = state.similarityThreshold == t,
                                onClick = { onSetThreshold(t) },
                                label = {
                                    Text(
                                        if (state.language == AppLanguage.ARABIC) t.labelAr else t.labelEn
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        SharedOptionsCard(
            strings = strings,
            includeSubfolders = state.includeSubfolders,
            cleanEmptyAfter = state.cleanEmptyAfter,
            onToggleSubfolders = onToggleSubfolders,
            onToggleCleanEmpty = onToggleCleanEmpty
        )

        Button(
            onClick = onRunDedup,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("run_dedup_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.runDedupBtn, color = Color.White)
        }

        OutlinedButton(
            onClick = onPickPhotosDirectly,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("pick_photos_direct_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.pickPhotosDirectBtn)
        }
    }
}

@Composable
fun SortTabContent(
    strings: Strings,
    state: WorkspaceUiState,
    onToggleSubfolders: (Boolean) -> Unit,
    onToggleCleanEmpty: (Boolean) -> Unit,
    onRunSmartSort: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.sortDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategoryBadgeRow("Legal_and_IDs", "PDF, DOCX, XLSX, TXT, CSV, PPTX", CobaltBlue)
                CategoryBadgeRow("Media_and_Scans", "JPG, PNG, HEIC, WEBP, MP4, MP3", EmeraldSuccess)
                CategoryBadgeRow("General_Files", "ZIP, APK, archives & other files", CoralAccent)
            }
        }

        SharedOptionsCard(
            strings = strings,
            includeSubfolders = state.includeSubfolders,
            cleanEmptyAfter = state.cleanEmptyAfter,
            onToggleSubfolders = onToggleSubfolders,
            onToggleCleanEmpty = onToggleCleanEmpty
        )

        Button(
            onClick = onRunSmartSort,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("run_smart_sort_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.runSortBtn, color = Color.White)
        }
    }
}

@Composable
private fun CategoryBadgeRow(title: String, extensions: String, accent: Color) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = accent,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = extensions,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun PdfTabContent(
    strings: Strings,
    state: WorkspaceUiState,
    onAddPdfFiles: () -> Unit,
    onRemovePdfFile: (Uri) -> Unit,
    onClearPdfFiles: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit,
    onMergePdfs: () -> Unit,
    onExtractPdfText: () -> Unit
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.pdfDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${strings.individualPdfsHeader} (${state.individualPdfs.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (state.individualPdfs.isNotEmpty()) {
                        TextButton(
                            onClick = onClearPdfFiles,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(strings.clearAll, color = CoralAccent)
                        }
                    }
                }

                state.individualPdfs.forEach { pdf ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = null,
                                tint = CoralAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pdf.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = Formatter.formatShortFileSize(context, pdf.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onRemovePdfFile(pdf.uri) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onAddPdfFiles,
                    enabled = !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_pdf_files_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.addPdfFilesBtn)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.includeSubfolders, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(checked = state.includeSubfolders, onCheckedChange = onToggleSubfolders)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onMergePdfs,
                enabled = !state.isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("merge_pdfs_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
            ) {
                Icon(Icons.Rounded.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.mergePdfBtn, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onExtractPdfText,
                enabled = !state.isBusy,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("extract_pdf_text_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CoralAccent)
            ) {
                Icon(Icons.Rounded.TextSnippet, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.extractTxtBtn, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun CleanupTabContent(
    strings: Strings,
    state: WorkspaceUiState,
    onToggleCleanEmpty: (Boolean) -> Unit,
    onFlattenFolders: () -> Unit,
    onRemoveEmptyFolders: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.cleanupDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.cleanEmptyAfter, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(checked = state.cleanEmptyAfter, onCheckedChange = onToggleCleanEmpty)
                }
            }
        }

        Button(
            onClick = onFlattenFolders,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("flatten_folders_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
        ) {
            Icon(Icons.Rounded.DriveFolderUpload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.flattenBtn, color = Color.White)
        }

        OutlinedButton(
            onClick = onRemoveEmptyFolders,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("remove_empty_folders_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.removeEmptyBtn)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesTabContent(
    strings: Strings,
    state: WorkspaceUiState,
    onAddRule: (RuleType, String, String) -> Unit,
    onRemoveRule: (String) -> Unit,
    onMoveRule: (Int, Int) -> Unit,
    onSetUnmatched: (UnmatchedAction) -> Unit,
    onRunRulesSort: () -> Unit,
    onPushCloud: () -> Unit,
    onPullCloud: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit
) {
    var selectedType by remember { mutableStateOf(RuleType.FILENAME_KEYWORDS) }
    var ruleValue by remember { mutableStateOf("") }
    var targetFolder by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.rulesDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(strings.ruleTypeLabel, style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RuleType.entries.forEach { type ->
                        val label = if (state.language == AppLanguage.ARABIC) {
                            type.desktopLabelAr
                        } else {
                            when (type) {
                                RuleType.FILENAME_KEYWORDS -> "Keywords"
                                RuleType.FILE_EXTENSIONS -> "Extensions"
                                RuleType.PATH_FRAGMENT -> "Path Fragment"
                            }
                        }
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = ruleValue,
                    onValueChange = { ruleValue = it },
                    label = { Text(strings.ruleValueLabel) },
                    placeholder = {
                        Text(
                            when (selectedType) {
                                RuleType.FILENAME_KEYWORDS -> "invoice, receipt, contract"
                                RuleType.FILE_EXTENSIONS -> ".pdf, .docx"
                                RuleType.PATH_FRAGMENT -> "WhatsApp, Camera"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_value_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = targetFolder,
                    onValueChange = { targetFolder = it },
                    label = { Text(strings.ruleTargetLabel) },
                    placeholder = { Text("Invoices_2026") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rule_target_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                Button(
                    onClick = {
                        if (ruleValue.isNotBlank() && targetFolder.isNotBlank()) {
                            onAddRule(selectedType, ruleValue, targetFolder)
                            ruleValue = ""
                            targetFolder = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("add_rule_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.addRuleBtn, color = Color.White)
                }
            }
        }

        if (state.localRules.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.localRules.forEachIndexed { index, rule ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "#${index + 1} -> ${rule.targetFolder}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = CobaltBlue
                                    )
                                    Text(
                                        text = "${rule.ruleType.name}: ${rule.rawValue}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveRule(index, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveRule(index, 1) },
                                    enabled = index < state.localRules.lastIndex,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemoveRule(rule.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Unmatched action + Cloud Sync / JSON controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.unmatchedLabel, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.unmatchedAction == UnmatchedAction.KEEP_IN_PLACE,
                        onClick = { onSetUnmatched(UnmatchedAction.KEEP_IN_PLACE) },
                        label = { Text(strings.unmatchedKeep) }
                    )
                    FilterChip(
                        selected = state.unmatchedAction == UnmatchedAction.MOVE_TO_OTHER,
                        onClick = { onSetUnmatched(UnmatchedAction.MOVE_TO_OTHER) },
                        label = { Text(strings.unmatchedOther) }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onPushCloud,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("push_cloud_rules_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pushCloudBtn)
                    }
                    OutlinedButton(
                        onClick = onPullCloud,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("pull_cloud_rules_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pullCloudBtn)
                    }
                    OutlinedButton(
                        onClick = onImportJson,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("import_json_rules_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.importJsonBtn)
                    }
                    OutlinedButton(
                        onClick = onExportJson,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("export_json_rules_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportJsonBtn)
                    }
                }
            }
        }

        Button(
            onClick = onRunRulesSort,
            enabled = !state.isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("run_custom_rules_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CobaltBlue)
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.runRulesBtn, color = Color.White)
        }
    }
}
