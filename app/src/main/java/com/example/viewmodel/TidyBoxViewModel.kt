package com.example.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CloudRepository
import com.example.data.LocalPrefsRepository
import com.example.engine.ImageDHashSample
import com.example.engine.SafFileEngine
import com.example.model.AppLanguage
import com.example.model.CloudSortingRule
import com.example.model.DedupMode
import com.example.model.DryRunPlan
import com.example.model.ExtractedPdfOutput
import com.example.model.LocalSortingRule
import com.example.model.PickedFile
import com.example.model.PickedFolder
import com.example.model.PlannedLine
import com.example.model.RuleType
import com.example.model.ScannedFile
import com.example.model.SimilarImageGroup
import com.example.model.SimilarImageItem
import com.example.model.SimilarityThreshold
import com.example.model.UiState
import com.example.model.UndoBatch
import com.example.model.UndoMoveRecord
import com.example.model.UnmatchedAction
import com.example.model.UserDevice
import com.example.model.UserProfile
import com.example.model.WorkspaceTab
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class WorkspaceUiState(
    val activeTab: WorkspaceTab = WorkspaceTab.DEDUP,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val dryRunEnabled: Boolean = true,
    val folders: List<PickedFolder> = emptyList(),
    val individualPdfs: List<PickedFile> = emptyList(),
    val includeSubfolders: Boolean = true,
    val cleanEmptyAfter: Boolean = true,
    val dedupMode: DedupMode = DedupMode.EXACT_HASH,
    val similarityThreshold: SimilarityThreshold = SimilarityThreshold.RECOMMENDED_95,
    val localRules: List<LocalSortingRule> = emptyList(),
    val unmatchedAction: UnmatchedAction = UnmatchedAction.KEEP_IN_PLACE,
    val undoBatches: List<UndoBatch> = emptyList(),
    val isBusy: Boolean = false,
    val progressText: String? = null,
    val logs: List<String> = emptyList(),
    val activeDryRunPlan: DryRunPlan? = null,
    val visualReviewGroups: List<SimilarImageGroup>? = null,
    val showUndoDialog: Boolean = false,
    val showSafGuideDialog: Boolean = false,
    val showAccountDialog: Boolean = false,
    val extractedPreview: ExtractedPdfOutput? = null,
    val pendingExportMergeUris: List<Uri>? = null,
    val pendingExportTxtContent: Pair<String, String>? = null,
    val pendingExportRulesJson: String? = null
)

class TidyBoxViewModel(
    private val cloudRepo: CloudRepository,
    private val prefsRepo: LocalPrefsRepository,
    private val safEngine: SafFileEngine,
    private val currentUserId: String,
    private val initialDisplayName: String?,
    private val initialEmail: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkspaceUiState())
    val uiState: StateFlow<WorkspaceUiState> = _uiState.asStateFlow()

    private var activeJob: Job? = null

    val profileState: StateFlow<UiState<UserProfile?>> = cloudRepo.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Profile stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val devicesState: StateFlow<UiState<List<UserDevice>>> = cloudRepo.observeDevices(currentUserId)
        .map<List<UserDevice>, UiState<List<UserDevice>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Devices stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load devices"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val cloudRulesState: StateFlow<UiState<List<CloudSortingRule>>> = cloudRepo.observeRules(currentUserId)
        .map<List<CloudSortingRule>, UiState<List<CloudSortingRule>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            Log.w(TAG, "Rules stream error", root)
            emit(UiState.Error(root.message ?: "Failed to load cloud rules"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            val lang = prefsRepo.languageFlow.first()
            cloudRepo.ensureUserProfile(initialDisplayName, initialEmail, lang)
            cloudRepo.registerCurrentDevice()
        }
        viewModelScope.launch {
            prefsRepo.languageFlow.collect { lang ->
                _uiState.update { it.copy(language = lang) }
            }
        }
        viewModelScope.launch {
            prefsRepo.dryRunFlow.collect { dry ->
                _uiState.update { it.copy(dryRunEnabled = dry) }
            }
        }
        viewModelScope.launch {
            prefsRepo.localRulesFlow.collect { rules ->
                _uiState.update { it.copy(localRules = rules) }
            }
        }
        viewModelScope.launch {
            prefsRepo.undoJournalFlow.collect { batches ->
                _uiState.update { it.copy(undoBatches = batches) }
            }
        }
        viewModelScope.launch {
            prefsRepo.savedFolderUrisFlow.collect { uris ->
                val described = uris.map { safEngine.describePickedFolder(it) }
                _uiState.update { it.copy(folders = described) }
            }
        }
    }

    fun appendLog(msg: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        _uiState.update { state ->
            state.copy(logs = (state.logs + "[$stamp] $msg").takeLast(200))
        }
    }

    fun clearLogs() = _uiState.update { it.copy(logs = emptyList()) }
    fun selectTab(tab: WorkspaceTab) = _uiState.update { it.copy(activeTab = tab) }
    fun setIncludeSubfolders(v: Boolean) = _uiState.update { it.copy(includeSubfolders = v) }
    fun setCleanEmptyAfter(v: Boolean) = _uiState.update { it.copy(cleanEmptyAfter = v) }
    fun setDedupMode(mode: DedupMode) = _uiState.update { it.copy(dedupMode = mode) }
    fun setSimilarityThreshold(t: SimilarityThreshold) = _uiState.update { it.copy(similarityThreshold = t) }
    fun setUnmatchedAction(a: UnmatchedAction) = _uiState.update { it.copy(unmatchedAction = a) }
    fun setShowUndoDialog(show: Boolean) = _uiState.update { it.copy(showUndoDialog = show) }
    fun setShowSafGuideDialog(show: Boolean) = _uiState.update { it.copy(showSafGuideDialog = show) }
    fun setShowAccountDialog(show: Boolean) = _uiState.update { it.copy(showAccountDialog = show) }
    fun dismissExtractedPreview() = _uiState.update { it.copy(extractedPreview = null) }
    fun clearPendingExports() = _uiState.update {
        it.copy(pendingExportMergeUris = null, pendingExportTxtContent = null, pendingExportRulesJson = null)
    }

    fun toggleLanguage() {
        val next = if (_uiState.value.language == AppLanguage.ENGLISH) AppLanguage.ARABIC else AppLanguage.ENGLISH
        viewModelScope.launch {
            prefsRepo.setLanguage(next)
            cloudRepo.updatePreferredLanguage(next)
        }
    }

    fun setDryRunEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setDryRun(enabled) }
    }

    fun addPickedFolder(uri: Uri) {
        val current = _uiState.value.folders
        if (current.any { it.uri == uri }) {
            appendLog("[!] Folder already added.")
            return
        }
        val folder = safEngine.describePickedFolder(uri)
        val updated = current + folder
        _uiState.update { it.copy(folders = updated) }
        viewModelScope.launch { prefsRepo.saveFolderUris(updated.map { it.uri }) }
        appendLog("[+] Added folder: ${folder.displayName}")
    }

    fun removePickedFolder(uri: Uri) {
        val updated = _uiState.value.folders.filterNot { it.uri == uri }
        _uiState.update { it.copy(folders = updated) }
        viewModelScope.launch { prefsRepo.saveFolderUris(updated.map { it.uri }) }
    }

    fun clearPickedFolders() {
        _uiState.update { it.copy(folders = emptyList()) }
        viewModelScope.launch { prefsRepo.saveFolderUris(emptyList()) }
    }

    fun addPickedPdfs(uris: List<Uri>) {
        val existing = _uiState.value.individualPdfs.map { it.uri }.toSet()
        val added = uris.filterNot { it in existing }.map { safEngine.describePickedFile(it) }
        if (added.isNotEmpty()) {
            _uiState.update { it.copy(individualPdfs = it.individualPdfs + added) }
            added.forEach { appendLog("[+] Added PDF: ${it.displayName}") }
        }
    }

    fun removePickedPdf(uri: Uri) {
        _uiState.update { it.copy(individualPdfs = it.individualPdfs.filterNot { f -> f.uri == uri }) }
    }

    fun clearPickedPdfs() {
        _uiState.update { it.copy(individualPdfs = emptyList()) }
    }

    fun cancelCurrentOperation() {
        activeJob?.cancel()
        activeJob = null
        _uiState.update { it.copy(isBusy = false, progressText = null) }
        appendLog("[⏹] Operation stopped by user.")
    }

    private fun launchOperation(block: suspend () -> Unit) {
        if (activeJob?.isActive == true) {
            appendLog("[!] An operation is already running.")
            return
        }
        activeJob = viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progressText = "Starting...") }
            try {
                block()
            } catch (_: CancellationException) {
                appendLog("[⏹] Cancelled.")
            } catch (e: Exception) {
                appendLog("[!] Error: ${e.localizedMessage ?: e.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isBusy = false, progressText = null) }
            }
        }
    }

    fun dismissDryRunPlan() {
        _uiState.update { it.copy(activeDryRunPlan = null) }
        appendLog("[⏹] Cancelled after Dry-Run preview.")
    }

    fun confirmDryRunPlan() {
        val plan = _uiState.value.activeDryRunPlan ?: return
        _uiState.update { it.copy(activeDryRunPlan = null) }
        launchOperation { plan.executeOnConfirm() }
    }

    private suspend fun presentOrRunPlan(plan: DryRunPlan) {
        if (_uiState.value.dryRunEnabled) {
            _uiState.update { it.copy(activeDryRunPlan = plan, isBusy = false, progressText = null) }
        } else {
            plan.executeOnConfirm()
        }
    }

    private suspend fun recordUndoBatch(operationName: String, moves: List<UndoMoveRecord>) {
        if (moves.isEmpty()) return
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
        val batch = UndoBatch(
            id = UUID.randomUUID().toString(),
            timestamp = stamp,
            operationName = operationName,
            moves = moves
        )
        val updated = listOf(batch) + _uiState.value.undoBatches
        prefsRepo.saveUndoBatches(updated)
    }

    fun restoreUndoBatch(batch: UndoBatch) {
        _uiState.update { it.copy(showUndoDialog = false) }
        launchOperation {
            var restored = 0
            for (entry in batch.moves.reversed()) {
                val movedUri = Uri.parse(entry.movedFileUri)
                val currentParent = Uri.parse(entry.currentParentUri)
                val originalParent = Uri.parse(entry.originalParentUri)
                val res = safEngine.moveDocumentSaf(movedUri, currentParent, originalParent, entry.fileName, null)
                if (res != null) restored++
            }
            val remaining = _uiState.value.undoBatches.filterNot { it.id == batch.id }
            prefsRepo.saveUndoBatches(remaining)
            appendLog("[↩️] Restored $restored/${batch.moves.size} files from '${batch.operationName}'.")
        }
    }

    // -----------------------------------------------------------------------
    // 1. Deduplication (Exact SHA-256 + Visual dHash)
    // -----------------------------------------------------------------------
    fun runDeduplication() {
        val roots = _uiState.value.folders.map { it.uri }
        if (roots.isEmpty()) {
            appendLog("[-] Please add at least one folder first.")
            _uiState.update { it.copy(showSafGuideDialog = true) }
            return
        }
        val mode = _uiState.value.dedupMode
        val recursive = _uiState.value.includeSubfolders
        val cleanEmpty = _uiState.value.cleanEmptyAfter

        launchOperation {
            _uiState.update { it.copy(progressText = "Scanning files...") }
            val files = safEngine.scanFiles(roots, recursive)
            appendLog("[✓] Scanned ${files.size} files.")

            if (mode == DedupMode.EXACT_HASH) {
                runExactHashDedup(files, roots, cleanEmpty)
            } else {
                runVisualDHashDedup(files, roots, cleanEmpty)
            }
        }
    }

    fun runVisualDedupOnPickedPhotos(photoUris: List<Uri>) {
        if (photoUris.size < 2) {
            appendLog("[-] Pick at least 2 photos to compare.")
            return
        }
        launchOperation {
            val scanned = photoUris.map { uri ->
                val info = safEngine.describePickedFile(uri)
                ScannedFile(
                    uri = uri,
                    parentUri = uri,
                    rootUri = uri,
                    name = info.displayName,
                    relativePath = info.displayName,
                    sizeBytes = info.sizeBytes,
                    mimeType = "image/*"
                )
            }
            runVisualDHashDedup(scanned, emptyList(), cleanEmpty = false, readOnlyPreview = true)
        }
    }

    private suspend fun runExactHashDedup(
        files: List<ScannedFile>,
        roots: List<Uri>,
        cleanEmpty: Boolean
    ) {
        val bySize = files.filter { it.sizeBytes > 0 }.groupBy { it.sizeBytes }.values.filter { it.size > 1 }.flatten()
        if (bySize.isEmpty()) {
            appendLog("[✓] No exact duplicate files found.")
            return
        }

        val sem = Semaphore(4)
        _uiState.update { it.copy(progressText = "Quick hashing ${bySize.size} candidates...") }
        val partials = coroutineScope {
            bySize.map { f ->
                async { sem.withPermit { f to safEngine.computePartialHash(f.uri, f.sizeBytes) } }
            }.awaitAll()
        }
        val fullCandidates = partials.filter { it.second != null }
            .groupBy { it.second!! }
            .values
            .filter { it.size > 1 }
            .flatten()
            .map { it.first }

        if (fullCandidates.isEmpty()) {
            appendLog("[✓] No exact duplicates after partial check.")
            return
        }

        _uiState.update { it.copy(progressText = "SHA-256 verifying ${fullCandidates.size} files...") }
        val fullHashes = coroutineScope {
            fullCandidates.map { f ->
                async { sem.withPermit { f to safEngine.computeFullSha256(f.uri) } }
            }.awaitAll()
        }

        val duplicates = mutableListOf<ScannedFile>()
        fullHashes.filter { it.second != null }
            .groupBy { it.second!! }
            .values
            .forEach { group ->
                if (group.size > 1) {
                    val sorted = group.map { it.first }.sortedWith(compareBy({ it.relativePath.length }, { it.relativePath }))
                    duplicates.addAll(sorted.drop(1))
                }
            }

        if (duplicates.isEmpty()) {
            appendLog("[✓] No content-identical duplicates found.")
            return
        }

        val totalMb = duplicates.sumOf { it.sizeBytes } / (1024.0 * 1024.0)
        presentOrRunPlan(
            DryRunPlan(
                title = "Exact Duplicates (SHA-256)",
                summary = "${duplicates.size} duplicate files (${String.format(Locale.US, "%.2f", totalMb)} MB reclaimable)",
                lines = duplicates.map { PlannedLine("DELETE", it.relativePath, "Trash / Remove") },
                isDestructive = true
            ) {
                var deleted = 0
                duplicates.forEach { dup ->
                    if (safEngine.deleteDocument(dup.uri)) {
                        deleted++
                        appendLog("[-] Deleted duplicate: ${dup.name}")
                    }
                }
                appendLog("[🎉] Removed $deleted duplicate files (${String.format(Locale.US, "%.2f", totalMb)} MB freed).")
                if (cleanEmpty) {
                    val emptyRemoved = roots.sumOf { safEngine.deleteEmptySubfolders(it) }
                    if (emptyRemoved > 0) appendLog("[🧹] Removed $emptyRemoved empty folders.")
                }
            }
        )
    }

    private suspend fun runVisualDHashDedup(
        files: List<ScannedFile>,
        roots: List<Uri>,
        cleanEmpty: Boolean,
        readOnlyPreview: Boolean = false
    ) {
        val images = files.filter { safEngine.isImageFile(it.name, it.mimeType) }
        if (images.size < 2) {
            appendLog("[✓] Found ${images.size} images — not enough to compare.")
            return
        }
        val sem = Semaphore(4)
        _uiState.update { it.copy(progressText = "Computing dHash for ${images.size} photos...") }
        val samples = coroutineScope {
            images.map { f -> async { sem.withPermit { safEngine.computeImageDHash(f) } } }
                .awaitAll()
                .filterNotNull()
                .sortedWith(
                    compareByDescending<ImageDHashSample> { it.width.toLong() * it.height.toLong() }
                        .thenByDescending { it.file.sizeBytes }
                        .thenBy { it.file.relativePath.length }
                )
        }

        val maxDist = _uiState.value.similarityThreshold.maxHammingDistance
        val assigned = BooleanArray(samples.size)
        val groups = mutableListOf<SimilarImageGroup>()

        for (i in samples.indices) {
            if (assigned[i]) continue
            val anchor = samples[i]
            val members = mutableListOf<SimilarImageItem>()
            for (j in i until samples.size) {
                if (assigned[j]) continue
                val candidate = samples[j]
                val dist = safEngine.hammingDistance(anchor.dhash, candidate.dhash)
                if (dist <= maxDist) {
                    assigned[j] = true
                    val simPct = (((64 - dist) / 64.0) * 100).toInt()
                    val isOrig = members.isEmpty()
                    members.add(
                        SimilarImageItem(
                            uri = candidate.file.uri,
                            parentUri = candidate.file.parentUri,
                            name = candidate.file.name,
                            relativePath = candidate.file.relativePath,
                            width = candidate.width,
                            height = candidate.height,
                            sizeBytes = candidate.file.sizeBytes,
                            similarityPercent = simPct,
                            isOriginal = isOrig,
                            selectedForDeletion = !isOrig && !readOnlyPreview
                        )
                    )
                }
            }
            if (members.size > 1) {
                groups.add(SimilarImageGroup(groupIndex = groups.size + 1, items = members))
            }
        }

        if (groups.isEmpty()) {
            appendLog("[✓] No visually similar photos detected at current threshold.")
            return
        }

        if (readOnlyPreview) {
            appendLog("[🖼️] Found ${groups.size} visually similar photo groups via Photo Picker.")
        }
        _uiState.update { it.copy(visualReviewGroups = groups) }
    }

    fun toggleVisualItemSelection(groupIndex: Int, uri: Uri) {
        val current = _uiState.value.visualReviewGroups ?: return
        val updated = current.map { group ->
            if (group.groupIndex != groupIndex) group
            else group.copy(
                items = group.items.map { item ->
                    if (item.uri == uri && !item.isOriginal) {
                        item.copy(selectedForDeletion = !item.selectedForDeletion)
                    } else item
                }
            )
        }
        _uiState.update { it.copy(visualReviewGroups = updated) }
    }

    fun dismissVisualReview() {
        _uiState.update { it.copy(visualReviewGroups = null) }
    }

    fun confirmVisualReviewDeletion() {
        val groups = _uiState.value.visualReviewGroups ?: return
        val toDelete = groups.flatMap { it.items }.filter { it.selectedForDeletion }
        _uiState.update { it.copy(visualReviewGroups = null) }
        if (toDelete.isEmpty()) {
            appendLog("[⏹] No photos selected for deletion.")
            return
        }
        val roots = _uiState.value.folders.map { it.uri }
        val cleanEmpty = _uiState.value.cleanEmptyAfter
        val mb = toDelete.sumOf { it.sizeBytes } / (1024.0 * 1024.0)

        launchOperation {
            presentOrRunPlan(
                DryRunPlan(
                    title = "Visual Duplicate Photos",
                    summary = "Delete ${toDelete.size} similar photos (${String.format(Locale.US, "%.2f", mb)} MB)",
                    lines = toDelete.map { PlannedLine("DELETE", "${it.name} (${it.similarityPercent}%)", "${it.width}x${it.height}") },
                    isDestructive = true
                ) {
                    var deleted = 0
                    toDelete.forEach { item ->
                        if (safEngine.deleteDocument(item.uri)) {
                            deleted++
                            appendLog("[-] Deleted similar photo: ${item.name}")
                        }
                    }
                    appendLog("[🎉] Deleted $deleted/${toDelete.size} visual duplicates.")
                    if (cleanEmpty && roots.isNotEmpty()) {
                        val empty = roots.sumOf { safEngine.deleteEmptySubfolders(it) }
                        if (empty > 0) appendLog("[🧹] Removed $empty empty folders.")
                    }
                }
            )
        }
    }

    // -----------------------------------------------------------------------
    // 2. Smart Categorization
    // -----------------------------------------------------------------------
    fun runSmartSort() {
        val roots = _uiState.value.folders.map { it.uri }
        if (roots.isEmpty()) {
            appendLog("[-] Please add at least one folder first.")
            _uiState.update { it.copy(showSafGuideDialog = true) }
            return
        }
        val recursive = _uiState.value.includeSubfolders
        val cleanEmpty = _uiState.value.cleanEmptyAfter
        val protectedDirs = setOf("Legal_and_IDs", "Media_and_Scans", "General_Files")

        launchOperation {
            _uiState.update { it.copy(progressText = "Analyzing files...") }
            val files = safEngine.scanFiles(roots, recursive)
            val plannedMoves = files.mapNotNull { file ->
                val topDir = file.relativePath.substringBefore('/', "")
                if (file.relativePath.contains('/') && topDir in protectedDirs) return@mapNotNull null
                val destFolder = safEngine.categorizeFile(file.name, file.mimeType)
                Triple(file, destFolder, "${destFolder}/")
            }

            if (plannedMoves.isEmpty()) {
                appendLog("[✓] All files are already categorized.")
                return@launchOperation
            }

            presentOrRunPlan(
                DryRunPlan(
                    title = "Smart Categorization",
                    summary = "Move ${plannedMoves.size} files into Legal_and_IDs, Media_and_Scans, and General_Files",
                    lines = plannedMoves.map { (f, dest, _) -> PlannedLine("MOVE", f.name, "$dest/") },
                    isDestructive = false
                ) {
                    val undoRecords = mutableListOf<UndoMoveRecord>()
                    val folderCache = mutableMapOf<Pair<Uri, String>, Uri>()
                    plannedMoves.forEachIndexed { idx, (file, destFolder, _) ->
                        _uiState.update { it.copy(progressText = "Moving ${idx + 1}/${plannedMoves.size}") }
                        val targetUri = folderCache.getOrPut(file.rootUri to destFolder) {
                            safEngine.ensureSubfolder(file.rootUri, destFolder) ?: return@forEachIndexed
                        }
                        val rec = safEngine.moveDocumentSaf(file.uri, file.parentUri, targetUri, file.name, file.mimeType)
                        if (rec != null) undoRecords.add(rec)
                    }
                    recordUndoBatch("Smart Categorization", undoRecords)
                    appendLog("[✓] Sorted ${undoRecords.size} files.")
                    if (cleanEmpty) {
                        val empty = roots.sumOf { safEngine.deleteEmptySubfolders(it, protectedDirs) }
                        if (empty > 0) appendLog("[🧹] Removed $empty empty folders.")
                    }
                }
            )
        }
    }

    // -----------------------------------------------------------------------
    // 3. PDF Merge & Text Extraction
    // -----------------------------------------------------------------------
    fun runPdfMerge() {
        val pickedPdfs = _uiState.value.individualPdfs
        val roots = _uiState.value.folders.map { it.uri }
        if (pickedPdfs.isEmpty() && roots.isEmpty()) {
            appendLog("[-] Add at least 2 PDF files or a folder containing PDFs.")
            return
        }
        val recursive = _uiState.value.includeSubfolders

        launchOperation {
            val folderGroups = if (roots.isNotEmpty()) {
                safEngine.scanFiles(roots, recursive)
                    .filter { it.name.endsWith(".pdf", ignoreCase = true) && !it.name.endsWith("_مدمج.pdf") }
                    .groupBy { it.parentUri to it.rootUri }
                    .filter { it.value.size > 1 }
            } else emptyMap()

            val hasPickedMerge = pickedPdfs.size >= 2
            if (folderGroups.isEmpty() && !hasPickedMerge) {
                appendLog("[-] Need at least 2 PDFs (individually or inside a folder) to merge.")
                return@launchOperation
            }

            val lines = mutableListOf<PlannedLine>()
            folderGroups.forEach { (_, list) ->
                lines.add(PlannedLine("MERGE", "${list.size} PDFs in folder", "TidyBoxHub_Merged.pdf"))
            }
            if (hasPickedMerge) {
                lines.add(PlannedLine("MERGE", "${pickedPdfs.size} picked PDFs", "TidyBoxHub_Merged.pdf"))
            }

            presentOrRunPlan(
                DryRunPlan(
                    title = "Merge PDFs Locally",
                    summary = "Create ${lines.size} merged PDF document(s) offline",
                    lines = lines,
                    isDestructive = false
                ) {
                    var mergedCount = 0
                    folderGroups.forEach { (parentAndRoot, list) ->
                        val (parentUri, _) = parentAndRoot
                        val sorted = list.sortedBy { it.name.lowercase() }
                        val outUri = safEngine.createDocumentInFolder(parentUri, "application/pdf", "TidyBoxHub_Merged.pdf")
                        if (outUri != null && safEngine.mergePdfs(sorted.map { it.uri }, outUri)) {
                            mergedCount++
                            appendLog("[✓] Merged ${sorted.size} PDFs -> TidyBoxHub_Merged.pdf")
                        }
                    }
                    if (hasPickedMerge) {
                        val firstFolder = roots.firstOrNull()
                        if (firstFolder != null) {
                            val outUri = safEngine.createDocumentInFolder(firstFolder, "application/pdf", "TidyBoxHub_Merged.pdf")
                            if (outUri != null && safEngine.mergePdfs(pickedPdfs.map { it.uri }, outUri)) {
                                mergedCount++
                                appendLog("[✓] Merged ${pickedPdfs.size} picked PDFs into folder.")
                            }
                        } else {
                            // Prompt CreateDocument launcher so user can save anywhere (Downloads/Drive)
                            _uiState.update { it.copy(pendingExportMergeUris = pickedPdfs.map { p -> p.uri }) }
                            appendLog("[📄] Choose where to save TidyBoxHub_Merged.pdf...")
                        }
                    }
                    if (mergedCount > 0) appendLog("[🎉] PDF merge completed ($mergedCount file(s)).")
                }
            )
        }
    }

    fun completePendingMergeSave(outputUri: Uri) {
        val uris = _uiState.value.pendingExportMergeUris ?: return
        _uiState.update { it.copy(pendingExportMergeUris = null) }
        launchOperation {
            _uiState.update { it.copy(progressText = "Merging ${uris.size} PDFs...") }
            if (safEngine.mergePdfs(uris, outputUri)) {
                appendLog("[✓] Saved merged PDF successfully.")
            } else {
                appendLog("[!] Failed to merge selected PDFs.")
            }
        }
    }

    fun runPdfExtractText() {
        val pickedPdfs = _uiState.value.individualPdfs
        val roots = _uiState.value.folders.map { it.uri }
        if (pickedPdfs.isEmpty() && roots.isEmpty()) {
            appendLog("[-] Add at least 1 PDF file or folder containing PDFs.")
            return
        }
        val recursive = _uiState.value.includeSubfolders

        launchOperation {
            val folderPdfs = if (roots.isNotEmpty()) {
                safEngine.scanFiles(roots, recursive).filter { it.name.endsWith(".pdf", ignoreCase = true) }
            } else emptyList()

            val totalCount = pickedPdfs.size + folderPdfs.size
            if (totalCount == 0) {
                appendLog("[✓] No PDF files found.")
                return@launchOperation
            }

            // If user picked individual PDF(s) without folders, extract and show instant preview + Save TXT!
            if (pickedPdfs.isNotEmpty() && folderPdfs.isEmpty()) {
                val combined = StringBuilder()
                for (pdf in pickedPdfs) {
                    _uiState.update { it.copy(progressText = "Extracting ${pdf.displayName}...") }
                    val txt = safEngine.extractPdfText(pdf.uri).orEmpty()
                    if (pickedPdfs.size > 1) combined.append("=== ${pdf.displayName} ===\n")
                    combined.append(txt.ifBlank { "(No selectable text layer found — scanned image PDF)" })
                    combined.append("\n\n")
                }
                val resultText = combined.toString().trim()
                val outName = pickedPdfs.first().displayName.substringBeforeLast('.') + ".txt"
                _uiState.update {
                    it.copy(extractedPreview = ExtractedPdfOutput(outName, resultText))
                }
                appendLog("[✓] Extracted text from ${pickedPdfs.size} PDF(s).")
                return@launchOperation
            }

            // Folder batch extraction with Dry-Run
            presentOrRunPlan(
                DryRunPlan(
                    title = "Extract PDF Text (UTF-8)",
                    summary = "Extract text from $totalCount PDF(s) into .txt files",
                    lines = folderPdfs.map { PlannedLine("TXT", it.name, it.name.substringBeforeLast('.') + ".txt") },
                    isDestructive = false
                ) {
                    var converted = 0
                    for (pdf in folderPdfs) {
                        _uiState.update { it.copy(progressText = "Extracting ${pdf.name}...") }
                        val text = safEngine.extractPdfText(pdf.uri) ?: continue
                        val txtName = pdf.name.substringBeforeLast('.') + ".txt"
                        val outUri = safEngine.createDocumentInFolder(pdf.parentUri, "text/plain", txtName)
                        if (outUri != null && safEngine.writeTextToUri(outUri, text)) {
                            converted++
                            appendLog("[✓] Extracted: $txtName")
                        }
                    }
                    appendLog("[🎉] Extracted $converted/${folderPdfs.size} PDFs to UTF-8 .txt.")
                }
            )
        }
    }

    fun requestSaveExtractedTxt(fileName: String, content: String) {
        _uiState.update { it.copy(pendingExportTxtContent = fileName to content) }
    }

    fun completePendingTxtSave(outputUri: Uri) {
        val pair = _uiState.value.pendingExportTxtContent ?: return
        _uiState.update { it.copy(pendingExportTxtContent = null) }
        launchOperation {
            if (safEngine.writeTextToUri(outputUri, pair.second)) {
                appendLog("[✓] Saved ${pair.first}")
            } else {
                appendLog("[!] Could not write ${pair.first}")
            }
        }
    }

    // -----------------------------------------------------------------------
    // 4. Cleanup & Flattening
    // -----------------------------------------------------------------------
    fun runFlattenFolders() {
        val roots = _uiState.value.folders.map { it.uri }
        if (roots.isEmpty()) {
            appendLog("[-] Please add at least one folder first.")
            _uiState.update { it.copy(showSafGuideDialog = true) }
            return
        }
        val cleanEmpty = _uiState.value.cleanEmptyAfter

        launchOperation {
            val allFiles = safEngine.scanFiles(roots, recursive = true)
            val nested = allFiles.filter { it.relativePath.contains('/') }
            if (nested.isEmpty()) {
                appendLog("[✓] No nested files to flatten.")
                return@launchOperation
            }
            presentOrRunPlan(
                DryRunPlan(
                    title = "Flatten Subfolders",
                    summary = "Pull ${nested.size} nested files up to root folders",
                    lines = nested.map { PlannedLine("PULL", it.relativePath, it.name) },
                    isDestructive = false
                ) {
                    val undoRecords = mutableListOf<UndoMoveRecord>()
                    nested.forEachIndexed { idx, file ->
                        _uiState.update { it.copy(progressText = "Flattening ${idx + 1}/${nested.size}") }
                        val rec = safEngine.moveDocumentSaf(file.uri, file.parentUri, file.rootUri, file.name, file.mimeType)
                        if (rec != null) undoRecords.add(rec)
                    }
                    recordUndoBatch("Flatten Subfolders", undoRecords)
                    appendLog("[✓] Flattened ${undoRecords.size} files.")
                    if (cleanEmpty) {
                        val empty = roots.sumOf { safEngine.deleteEmptySubfolders(it) }
                        if (empty > 0) appendLog("[🧹] Removed $empty empty folders.")
                    }
                }
            )
        }
    }

    fun runRemoveEmptyFolders() {
        val roots = _uiState.value.folders.map { it.uri }
        if (roots.isEmpty()) {
            appendLog("[-] Please add at least one folder first.")
            return
        }
        launchOperation {
            val removed = roots.sumOf { safEngine.deleteEmptySubfolders(it) }
            appendLog("[✓] Removed $removed empty subfolder(s).")
        }
    }

    // -----------------------------------------------------------------------
    // 5. Custom Sorting Rules + Cloud Sync + JSON Import/Export
    // -----------------------------------------------------------------------
    fun addLocalRule(ruleType: RuleType, rawValue: String, targetFolder: String) {
        val cleanVal = rawValue.trim().take(500)
        val cleanTarget = targetFolder.trim().take(80)
        if (cleanVal.isEmpty() || cleanTarget.isEmpty()) {
            appendLog("[!] Enter both rule values and target folder.")
            return
        }
        val updated = _uiState.value.localRules + LocalSortingRule(
            id = UUID.randomUUID().toString(),
            ruleType = ruleType,
            rawValue = cleanVal,
            targetFolder = cleanTarget
        )
        viewModelScope.launch { prefsRepo.saveLocalRules(updated) }
        appendLog("[+] Added rule: $cleanVal -> $cleanTarget")
    }

    fun removeLocalRule(ruleId: String) {
        val updated = _uiState.value.localRules.filterNot { it.id == ruleId }
        viewModelScope.launch { prefsRepo.saveLocalRules(updated) }
    }

    fun moveLocalRule(index: Int, offset: Int) {
        val list = _uiState.value.localRules.toMutableList()
        val newIdx = index + offset
        if (index !in list.indices || newIdx !in list.indices) return
        val item = list.removeAt(index)
        list.add(newIdx, item)
        viewModelScope.launch { prefsRepo.saveLocalRules(list) }
    }

    fun requestExportRulesJson() {
        val rules = _uiState.value.localRules
        if (rules.isEmpty()) {
            appendLog("[!] No rules to export.")
            return
        }
        _uiState.update { it.copy(pendingExportRulesJson = LocalPrefsRepository.serializeRulesJson(rules)) }
    }

    fun completeRulesJsonExport(outputUri: Uri) {
        val json = _uiState.value.pendingExportRulesJson ?: return
        _uiState.update { it.copy(pendingExportRulesJson = null) }
        launchOperation {
            if (safEngine.writeTextToUri(outputUri, json)) {
                appendLog("[✓] Exported rules to JSON.")
            } else {
                appendLog("[!] Failed to export rules JSON.")
            }
        }
    }

    fun importRulesFromJsonUri(uri: Uri) {
        launchOperation {
            val raw = safEngine.readTextFromUri(uri)
            val parsed = LocalPrefsRepository.parseRulesJson(raw)
            if (parsed.isEmpty()) {
                appendLog("[!] No valid rules found in JSON file.")
                return@launchOperation
            }
            val merged = _uiState.value.localRules + parsed
            prefsRepo.saveLocalRules(merged)
            appendLog("[✓] Imported ${parsed.size} rules from JSON.")
        }
    }

    fun pushRulesToCloud() {
        val rules = _uiState.value.localRules
        launchOperation {
            val res = cloudRepo.pushRulesToCloud(rules)
            if (res.isSuccess) {
                appendLog("[☁️] Synced ${rules.size} rule(s) to cloud.")
            } else {
                appendLog("[!] Cloud sync error: ${res.exceptionOrNull()?.localizedMessage}")
            }
        }
    }

    fun pullRulesFromCloud() {
        val cloudState = cloudRulesState.value
        if (cloudState !is UiState.Success) {
            appendLog("[!] Cloud rules are still loading or unavailable.")
            return
        }
        val mapped = cloudState.data.map { c ->
            LocalSortingRule(
                id = c.id.ifBlank { UUID.randomUUID().toString() },
                ruleType = RuleType.fromDesktopOrEnum(c.ruleType) ?: RuleType.FILENAME_KEYWORDS,
                rawValue = c.rawValue,
                targetFolder = c.targetFolder
            )
        }
        viewModelScope.launch { prefsRepo.saveLocalRules(mapped) }
        appendLog("[☁️] Pulled ${mapped.size} rule(s) from cloud.")
    }

    fun runCustomRulesSort() {
        val roots = _uiState.value.folders.map { it.uri }
        val rules = _uiState.value.localRules
        if (roots.isEmpty()) {
            appendLog("[-] Please add at least one folder first.")
            _uiState.update { it.copy(showSafGuideDialog = true) }
            return
        }
        if (rules.isEmpty()) {
            appendLog("[-] Add at least one sorting rule first.")
            return
        }
        val recursive = _uiState.value.includeSubfolders
        val cleanEmpty = _uiState.value.cleanEmptyAfter
        val moveUnmatched = _uiState.value.unmatchedAction == UnmatchedAction.MOVE_TO_OTHER
        val keepTopNames = rules.map { it.targetFolder.substringBefore('/') }.toMutableSet().apply {
            if (moveUnmatched) add("Other_Files")
        }

        launchOperation {
            val files = safEngine.scanFiles(roots, recursive)
            val planned = files.mapNotNull { file ->
                val top = file.relativePath.substringBefore('/', "")
                if (file.relativePath.contains('/') && top in keepTopNames) return@mapNotNull null
                val target = rules.firstOrNull { safEngine.ruleMatches(it.ruleType, it.rawValue, file) }?.targetFolder
                    ?: if (moveUnmatched) "Other_Files" else null
                if (target != null) file to target else null
            }

            if (planned.isEmpty()) {
                appendLog("[✓] No files matched your custom rules.")
                return@launchOperation
            }

            presentOrRunPlan(
                DryRunPlan(
                    title = "Custom Rules Sort",
                    summary = "Sort ${planned.size} file(s) using ${rules.size} priority rule(s)",
                    lines = planned.map { (f, target) -> PlannedLine("RULE", f.name, "$target/") },
                    isDestructive = false
                ) {
                    val undoRecords = mutableListOf<UndoMoveRecord>()
                    val folderCache = mutableMapOf<Pair<Uri, String>, Uri>()
                    planned.forEachIndexed { idx, (file, targetFolder) ->
                        _uiState.update { it.copy(progressText = "Sorting ${idx + 1}/${planned.size}") }
                        val targetUri = folderCache.getOrPut(file.rootUri to targetFolder) {
                            safEngine.ensureSubfolder(file.rootUri, targetFolder) ?: return@forEachIndexed
                        }
                        val rec = safEngine.moveDocumentSaf(file.uri, file.parentUri, targetUri, file.name, file.mimeType)
                        if (rec != null) undoRecords.add(rec)
                    }
                    recordUndoBatch("Custom Rules Sort", undoRecords)
                    appendLog("[✓] Sorted ${undoRecords.size} files using custom rules.")
                    if (cleanEmpty) {
                        val empty = roots.sumOf { safEngine.deleteEmptySubfolders(it, keepTopNames) }
                        if (empty > 0) appendLog("[🧹] Removed $empty empty folders.")
                    }
                }
            )
        }
    }

    fun removeCloudDevice(deviceId: String) {
        viewModelScope.launch {
            val res = cloudRepo.removeDevice(deviceId)
            if (res.isSuccess) appendLog("[✓] Removed linked device.")
        }
    }

    fun refreshDeviceRegistration() {
        viewModelScope.launch {
            val res = cloudRepo.registerCurrentDevice()
            if (res.isSuccess) appendLog("[☁️] Synced this Android device.")
        }
    }

    companion object {
        private const val TAG = "TidyBoxVM"
    }
}
