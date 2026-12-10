package com.example.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.SmartOpenDocumentTree
import com.example.i18n.AppStrings
import com.example.model.AppLanguage
import com.example.model.WorkspaceTab
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.TidyBoxViewModel

private data class TabNavItem(
    val tab: WorkspaceTab,
    val icon: ImageVector,
    val label: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    viewModel: TidyBoxViewModel,
    onSignOutRequested: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val devicesState by viewModel.devicesState.collectAsStateWithLifecycle()
    val cloudRulesState by viewModel.cloudRulesState.collectAsStateWithLifecycle()

    val strings = AppStrings.forLang(state.language)
    val context = LocalContext.current

    // SAF & Document Pickers
    val folderLauncher = rememberLauncherForActivityResult(SmartOpenDocumentTree()) { uri ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, flags)
            }.onFailure { err ->
                viewModel.appendLog("[!] Could not persist folder permission: ${err.localizedMessage}")
            }
            viewModel.addPickedFolder(uri)
        }
    }

    val pdfFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addPickedPdfs(uris)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 50)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.runVisualDedupOnPickedPhotos(uris)
        }
    }

    val createMergedPdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.completePendingMergeSave(uri) else viewModel.clearPendingExports()
    }

    val createExtractedTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) viewModel.completePendingTxtSave(uri) else viewModel.clearPendingExports()
    }

    val createRulesJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.completeRulesJsonExport(uri) else viewModel.clearPendingExports()
    }

    val importRulesJsonLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importRulesFromJsonUri(uri)
    }

    LaunchedEffect(state.pendingExportMergeUris) {
        if (state.pendingExportMergeUris != null) {
            createMergedPdfLauncher.launch("TidyBoxHub_Merged.pdf")
        }
    }
    LaunchedEffect(state.pendingExportTxtContent) {
        val pending = state.pendingExportTxtContent
        if (pending != null) {
            createExtractedTxtLauncher.launch(pending.first)
        }
    }
    LaunchedEffect(state.pendingExportRulesJson) {
        if (state.pendingExportRulesJson != null) {
            createRulesJsonLauncher.launch("tidyboxhub_rules.json")
        }
    }

    val navItems = listOf(
        TabNavItem(WorkspaceTab.DEDUP, Icons.Rounded.ContentCopy, strings.tabDedup),
        TabNavItem(WorkspaceTab.SORT, Icons.Rounded.AutoAwesome, strings.tabSort),
        TabNavItem(WorkspaceTab.PDF, Icons.Rounded.PictureAsPdf, strings.tabPdf),
        TabNavItem(WorkspaceTab.CLEANUP, Icons.Rounded.CleaningServices, strings.tabCleanup),
        TabNavItem(WorkspaceTab.RULES, Icons.Rounded.Rule, strings.tabRules)
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_tidyboxhub_mark),
                                contentDescription = strings.appName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = strings.appName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        FilterChip(
                            selected = state.dryRunEnabled,
                            onClick = { viewModel.setDryRunEnabled(!state.dryRunEnabled) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (state.dryRunEnabled) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (state.language == AppLanguage.ARABIC) "معاينة" else "Dry-Run",
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .testTag("dry_run_toggle")
                        )

                        IconButton(
                            onClick = { viewModel.setShowUndoDialog(true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_undo_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (state.undoBatches.isNotEmpty()) {
                                        Badge(containerColor = CobaltBlue) {
                                            Text(state.undoBatches.size.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = strings.undoJournalLabel
                                )
                            }
                        }

                        TextButton(
                            onClick = viewModel::toggleLanguage,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("workspace_language_toggle")
                        ) {
                            Text(
                                text = if (state.language == AppLanguage.ENGLISH) "AR" else "EN",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = { viewModel.setShowAccountDialog(true) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_account_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccountCircle,
                                contentDescription = strings.accountTitle
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isWideScreen) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            NavigationBarItem(
                                selected = state.activeTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navItems.forEach { item ->
                            NavigationRailItem(
                                selected = state.activeTab == item.tab,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("rail_tab_${item.tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Privacy & Dry-Run Status Pill
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = strings.privacyBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        FolderPickerCard(
                            strings = strings,
                            folders = state.folders,
                            onAddFolder = { folderLauncher.launch(null) },
                            onRemoveFolder = viewModel::removePickedFolder,
                            onClearFolders = viewModel::clearPickedFolders,
                            onOpenSafGuide = { viewModel.setShowSafGuideDialog(true) }
                        )

                        when (state.activeTab) {
                            WorkspaceTab.DEDUP -> DedupTabContent(
                                strings = strings,
                                state = state,
                                onSetMode = viewModel::setDedupMode,
                                onSetThreshold = viewModel::setSimilarityThreshold,
                                onToggleSubfolders = viewModel::setIncludeSubfolders,
                                onToggleCleanEmpty = viewModel::setCleanEmptyAfter,
                                onRunDedup = viewModel::runDeduplication,
                                onPickPhotosDirectly = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            )

                            WorkspaceTab.SORT -> SortTabContent(
                                strings = strings,
                                state = state,
                                onToggleSubfolders = viewModel::setIncludeSubfolders,
                                onToggleCleanEmpty = viewModel::setCleanEmptyAfter,
                                onRunSmartSort = viewModel::runSmartSort
                            )

                            WorkspaceTab.PDF -> PdfTabContent(
                                strings = strings,
                                state = state,
                                onAddPdfFiles = { pdfFilesLauncher.launch(arrayOf("application/pdf")) },
                                onRemovePdfFile = viewModel::removePickedPdf,
                                onClearPdfFiles = viewModel::clearPickedPdfs,
                                onToggleSubfolders = viewModel::setIncludeSubfolders,
                                onMergePdfs = viewModel::runPdfMerge,
                                onExtractPdfText = viewModel::runPdfExtractText
                            )

                            WorkspaceTab.CLEANUP -> CleanupTabContent(
                                strings = strings,
                                state = state,
                                onToggleCleanEmpty = viewModel::setCleanEmptyAfter,
                                onFlattenFolders = viewModel::runFlattenFolders,
                                onRemoveEmptyFolders = viewModel::runRemoveEmptyFolders
                            )

                            WorkspaceTab.RULES -> RulesTabContent(
                                strings = strings,
                                state = state,
                                onAddRule = viewModel::addLocalRule,
                                onRemoveRule = viewModel::removeLocalRule,
                                onMoveRule = viewModel::moveLocalRule,
                                onSetUnmatched = viewModel::setUnmatchedAction,
                                onRunRulesSort = viewModel::runCustomRulesSort,
                                onPushCloud = viewModel::pushRulesToCloud,
                                onPullCloud = viewModel::pullRulesFromCloud,
                                onImportJson = {
                                    importRulesJsonLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                                onExportJson = viewModel::requestExportRulesJson
                            )
                        }

                        ConsoleLogCard(
                            strings = strings,
                            logs = state.logs,
                            isBusy = state.isBusy,
                            progressText = state.progressText,
                            onStop = viewModel::cancelCurrentOperation,
                            onClear = viewModel::clearLogs
                        )
                    }
                }
            }
        }
    }

    // Active Modals
    state.activeDryRunPlan?.let { plan ->
        DryRunPreviewDialog(
            strings = strings,
            plan = plan,
            onDismiss = viewModel::dismissDryRunPlan,
            onConfirm = viewModel::confirmDryRunPlan
        )
    }

    if (state.showUndoDialog) {
        UndoJournalDialog(
            strings = strings,
            batches = state.undoBatches,
            onDismiss = { viewModel.setShowUndoDialog(false) },
            onRestore = viewModel::restoreUndoBatch
        )
    }

    if (state.showSafGuideDialog) {
        SafGuideDialog(
            strings = strings,
            onDismiss = { viewModel.setShowSafGuideDialog(false) },
            onChooseFolderNow = { folderLauncher.launch(null) }
        )
    }

    state.visualReviewGroups?.let { groups ->
        VisualDuplicateReviewDialog(
            strings = strings,
            groups = groups,
            onToggleItem = viewModel::toggleVisualItemSelection,
            onDismiss = viewModel::dismissVisualReview,
            onConfirmDelete = viewModel::confirmVisualReviewDeletion
        )
    }

    state.extractedPreview?.let { output ->
        ExtractedTextPreviewDialog(
            strings = strings,
            output = output,
            onDismiss = viewModel::dismissExtractedPreview,
            onSaveTxt = { name, text ->
                viewModel.requestSaveExtractedTxt(name, text)
            }
        )
    }

    if (state.showAccountDialog) {
        AccountAndSyncDialog(
            strings = strings,
            profileState = profileState,
            devicesState = devicesState,
            cloudRulesState = cloudRulesState,
            onSyncDevice = viewModel::refreshDeviceRegistration,
            onRemoveDevice = viewModel::removeCloudDevice,
            onSignOut = {
                viewModel.setShowAccountDialog(false)
                onSignOutRequested()
            },
            onDismiss = { viewModel.setShowAccountDialog(false) }
        )
    }
}
