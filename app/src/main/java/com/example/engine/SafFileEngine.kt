package com.example.engine

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.result.contract.ActivityResultContracts
import androidx.documentfile.provider.DocumentFile
import com.example.model.PickedFile
import com.example.model.PickedFolder
import com.example.model.RuleType
import com.example.model.ScannedFile
import com.example.model.UndoMoveRecord
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Custom OpenDocumentTree contract that hints the picker to start inside Documents on API 26+
 * so users are less likely to get stuck on the restricted device root ("Can't use this folder").
 */
class SmartOpenDocumentTree : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        val intent = super.createIntent(context, input)
        intent.addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        )
        if (input == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val hintUri = Uri.parse(
                "content://com.android.externalstorage.documents/document/primary%3ADocuments"
            )
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, hintUri)
        }
        return intent
    }
}

data class ImageDHashSample(
    val file: ScannedFile,
    val dhash: Long,
    val width: Int,
    val height: Int
)

class SafFileEngine(private val context: Context) {

    init {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    private val resolver = context.contentResolver

    fun describePickedFolder(treeUri: Uri): PickedFolder {
        val doc = DocumentFile.fromTreeUri(context, treeUri)
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        val displayName = doc?.name?.takeIf { it.isNotBlank() }
            ?: docId.substringAfterLast('/').substringAfterLast(':').ifBlank { "Folder" }
        val subtitle = docId.ifBlank { treeUri.lastPathSegment ?: treeUri.toString() }
        return PickedFolder(uri = treeUri, displayName = displayName, subtitle = subtitle)
    }

    fun describePickedFile(uri: Uri): PickedFile {
        var name = "document"
        var size = 0L
        resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return PickedFile(uri = uri, displayName = name, sizeBytes = size)
    }

    suspend fun scanFiles(
        roots: List<Uri>,
        recursive: Boolean
    ): List<ScannedFile> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ScannedFile>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )

        for (rootTreeUri in roots) {
            coroutineContext.ensureActive()
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(rootTreeUri) }.getOrNull()
                ?: continue
            val rootDocUri = DocumentsContract.buildDocumentUriUsingTree(rootTreeUri, rootDocId)
            val queue = ArrayDeque<Triple<String, Uri, String>>()
            queue.add(Triple(rootDocId, rootDocUri, ""))

            while (queue.isNotEmpty()) {
                coroutineContext.ensureActive()
                val (parentDocId, parentUri, relPrefix) = queue.removeFirst()
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootTreeUri, parentDocId)
                runCatching {
                    resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                        val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                        val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                        val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)

                        while (cursor.moveToNext()) {
                            coroutineContext.ensureActive()
                            val docId = if (idIdx >= 0) cursor.getString(idIdx) else continue
                            val name = if (nameIdx >= 0 && !cursor.isNull(nameIdx)) cursor.getString(nameIdx) else continue
                            val mime = if (mimeIdx >= 0 && !cursor.isNull(mimeIdx)) cursor.getString(mimeIdx) else null
                            val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(rootTreeUri, docId)
                            val rel = if (relPrefix.isEmpty()) name else "$relPrefix/$name"

                            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                                if (recursive && !name.startsWith(".")) {
                                    queue.add(Triple(docId, docUri, rel))
                                }
                            } else {
                                result.add(
                                    ScannedFile(
                                        uri = docUri,
                                        parentUri = parentUri,
                                        rootUri = rootTreeUri,
                                        name = name,
                                        relativePath = rel,
                                        sizeBytes = size,
                                        mimeType = mime
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
        result
    }

    suspend fun computePartialHash(uri: Uri, knownSize: Long): String? = withContext(Dispatchers.IO) {
        runCatching {
            val md = MessageDigest.getInstance("MD5")
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(8192)
                val read = stream.read(buf)
                if (read > 0) md.update(buf, 0, read)
            } ?: return@runCatching null
            md.update(knownSize.toString().toByteArray())
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    suspend fun computeFullSha256(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            resolver.openInputStream(uri)?.use { stream ->
                val buf = ByteArray(262144)
                while (true) {
                    coroutineContext.ensureActive()
                    val n = stream.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            } ?: return@runCatching null
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    suspend fun computeImageDHash(file: ScannedFile): ImageDHashSample? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(file.uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val origW = bounds.outWidth
            val origH = bounds.outHeight
            if (origW <= 0 || origH <= 0) return@runCatching null

            var sample = 1
            while (origW / sample > 256 && origH / sample > 256) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = resolver.openInputStream(file.uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return@runCatching null

            val scaled = Bitmap.createScaledBitmap(bmp, 9, 8, true)
            if (scaled != bmp) bmp.recycle()

            val luma = IntArray(72)
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = scaled.getPixel(x, y)
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    luma[y * 9 + x] = (299 * r + 587 * g + 114 * b) / 1000
                }
            }
            scaled.recycle()

            var hash = 0L
            var bit = 0
            for (y in 0 until 8) {
                val off = y * 9
                for (x in 0 until 8) {
                    if (luma[off + x] > luma[off + x + 1]) {
                        hash = hash or (1L shl bit)
                    }
                    bit++
                }
            }
            ImageDHashSample(file = file, dhash = hash, width = origW, height = origH)
        }.getOrNull()
    }

    fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun isImageFile(name: String, mimeType: String?): Boolean {
        if (mimeType?.startsWith("image/") == true) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in IMAGE_EXTENSIONS
    }

    fun categorizeFile(name: String, mimeType: String?): String {
        val lower = name.lowercase()
        val ext = lower.substringAfterLast('.', "")
        if (LEGAL_KEYWORDS.any { lower.contains(it) }) return "Legal_and_IDs"
        if (ext in MEDIA_EXTENSIONS || mimeType?.startsWith("image/") == true ||
            mimeType?.startsWith("video/") == true || mimeType?.startsWith("audio/") == true ||
            lower.contains("scan") || lower.contains("صورة")
        ) {
            return "Media_and_Scans"
        }
        return "General_Files"
    }

    fun ruleMatches(ruleType: RuleType, rawValue: String, file: ScannedFile): Boolean {
        val tokens = rawValue.replace("،", ",").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return false
        return when (ruleType) {
            RuleType.FILE_EXTENSIONS -> {
                val ext = "." + file.name.substringAfterLast('.', "").lowercase()
                tokens.any { tok ->
                    val normalized = if (tok.startsWith(".")) tok.lowercase() else ".${tok.lowercase()}"
                    ext == normalized
                }
            }
            RuleType.PATH_FRAGMENT -> {
                val normPath = file.relativePath.replace("\\", "/").lowercase()
                tokens.any { frag -> normPath.contains(frag.replace("\\", "/").lowercase()) }
            }
            RuleType.FILENAME_KEYWORDS -> {
                val lowerName = file.name.lowercase()
                tokens.any { kw -> lowerName.contains(kw.lowercase()) }
            }
        }
    }

    suspend fun ensureSubfolder(rootTreeUri: Uri, relativeFolder: String): Uri? = withContext(Dispatchers.IO) {
        var current = DocumentFile.fromTreeUri(context, rootTreeUri) ?: return@withContext null
        val segments = relativeFolder.replace("\\", "/").split("/").map { it.trim() }.filter { it.isNotEmpty() }
        for (segment in segments) {
            val existing = current.findFile(segment)
            current = if (existing != null && existing.isDirectory) {
                existing
            } else {
                current.createDirectory(segment) ?: return@withContext null
            }
        }
        current.uri
    }

    suspend fun moveDocumentSaf(
        fileUri: Uri,
        sourceParentUri: Uri,
        targetFolderUri: Uri,
        displayName: String,
        mimeType: String?
    ): UndoMoveRecord? = withContext(Dispatchers.IO) {
        if (sourceParentUri == targetFolderUri) return@withContext null
        val targetDir = DocumentFile.fromTreeUri(context, targetFolderUri) ?: DocumentFile.fromSingleUri(context, targetFolderUri)
        val existingCollision = targetDir?.findFile(displayName)
        val safeTargetName = if (existingCollision != null) {
            val dot = displayName.lastIndexOf('.')
            val suffix = (System.currentTimeMillis() % 100000).toString()
            if (dot > 0) "${displayName.substring(0, dot)}_$suffix${displayName.substring(dot)}"
            else "${displayName}_$suffix"
        } else {
            displayName
        }

        // Attempt native DocumentsContract.moveDocument first when safeTargetName == displayName
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && safeTargetName == displayName) {
            val moved = runCatching {
                DocumentsContract.moveDocument(resolver, fileUri, sourceParentUri, targetFolderUri)
            }.getOrNull()
            if (moved != null) {
                return@withContext UndoMoveRecord(
                    fileName = safeTargetName,
                    originalParentUri = sourceParentUri.toString(),
                    movedFileUri = moved.toString(),
                    currentParentUri = targetFolderUri.toString()
                )
            }
        }

        // Stream copy + delete fallback across providers/collisions
        val resolvedMime = mimeType ?: resolver.getType(fileUri) ?: "application/octet-stream"
        val createdDoc = targetDir?.createFile(resolvedMime, safeTargetName) ?: return@withContext null
        val copied = runCatching {
            resolver.openInputStream(fileUri)?.use { input ->
                resolver.openOutputStream(createdDoc.uri)?.use { output ->
                    input.copyTo(output, bufferSize = 65536)
                }
            }
            true
        }.getOrDefault(false)

        if (!copied) {
            createdDoc.delete()
            return@withContext null
        }
        runCatching { DocumentsContract.deleteDocument(resolver, fileUri) }
        UndoMoveRecord(
            fileName = safeTargetName,
            originalParentUri = sourceParentUri.toString(),
            movedFileUri = createdDoc.uri.toString(),
            currentParentUri = targetFolderUri.toString()
        )
    }

    suspend fun deleteDocument(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { DocumentsContract.deleteDocument(resolver, uri) }.getOrDefault(false)
    }

    suspend fun deleteEmptySubfolders(
        rootTreeUri: Uri,
        protectedTopNames: Set<String> = emptySet()
    ): Int = withContext(Dispatchers.IO) {
        val rootDoc = DocumentFile.fromTreeUri(context, rootTreeUri) ?: return@withContext 0
        fun recurse(dir: DocumentFile, depth: Int): Int {
            var deleted = 0
            val children = dir.listFiles()
            for (child in children) {
                if (child.isDirectory) {
                    deleted += recurse(child, depth + 1)
                    val name = child.name ?: ""
                    if (depth >= 1 && !(depth == 1 && name in protectedTopNames)) {
                        if (child.listFiles().isEmpty()) {
                            if (child.delete()) deleted++
                        }
                    }
                }
            }
            return deleted
        }
        recurse(rootDoc, depth = 1)
    }

    suspend fun createDocumentInFolder(
        folderUri: Uri,
        mimeType: String,
        fileName: String
    ): Uri? = withContext(Dispatchers.IO) {
        val dir = DocumentFile.fromTreeUri(context, folderUri) ?: return@withContext null
        dir.findFile(fileName)?.delete()
        dir.createFile(mimeType, fileName)?.uri
    }

    suspend fun mergePdfs(pdfUris: List<Uri>, outputUri: Uri): Boolean = withContext(Dispatchers.IO) {
        val streams = mutableListOf<InputStream>()
        runCatching {
            val merger = PDFMergerUtility()
            pdfUris.forEach { uri ->
                val s = resolver.openInputStream(uri)
                if (s != null) {
                    streams.add(s)
                    merger.addSource(s)
                }
            }
            resolver.openOutputStream(outputUri)?.use { out ->
                merger.destinationStream = out
                merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly())
            } ?: return@runCatching false
            true
        }.also {
            streams.forEach { runCatching { it.close() } }
        }.getOrDefault(false)
    }

    suspend fun extractPdfText(pdfUri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(pdfUri)?.use { input ->
                PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    PDFTextStripper().getText(doc).trim()
                }
            }
        }.getOrNull()
    }

    suspend fun writeTextToUri(uri: Uri, content: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
            } != null
        }.getOrDefault(false)
    }

    suspend fun readTextFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            resolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
        }.getOrNull()
    }

    companion object {
        private val LEGAL_KEYWORDS = listOf(
            "حكم", "طعن", "قضية", "استئناف", "نقض", "دعوى", "عقد", "هوية", "جواز", "توكيل", "مذكرة",
            "contract", "affidavit", "passport", "id", "legal", "invoice", "court"
        )
        private val MEDIA_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "tif", "tiff", "mp4", "mp3", "wav"
        )
        private val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "png", "webp", "bmp", "gif", "heic", "heif", "tif", "tiff"
        )
    }
}
