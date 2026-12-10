package com.example.model

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppLanguage {
    ARABIC,
    ENGLISH;

    companion object {
        fun safeParse(raw: String?): AppLanguage =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

enum class PlanTier {
    FREE,
    PRO_MONTHLY,
    PRO_ANNUAL,
    LIFETIME,
    TEAM;

    companion object {
        fun safeParse(raw: String?): PlanTier =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class DevicePlatform {
    ANDROID,
    MACOS,
    WINDOWS,
    WEB;

    companion object {
        fun safeParse(raw: String?): DevicePlatform =
            entries.firstOrNull { it.name == raw } ?: ANDROID
    }
}

enum class RuleType(val desktopLabelAr: String) {
    FILENAME_KEYWORDS("كلمات مفتاحية في الاسم"),
    FILE_EXTENSIONS("امتدادات الملفات"),
    PATH_FRAGMENT("جزء من المسار");

    companion object {
        fun fromDesktopOrEnum(raw: String): RuleType? {
            val trimmed = raw.trim()
            return entries.firstOrNull {
                it.name.equals(trimmed, ignoreCase = true) || it.desktopLabelAr == trimmed
            }
        }
    }
}

enum class UnmatchedAction {
    KEEP_IN_PLACE,
    MOVE_TO_OTHER
}

enum class DedupMode {
    EXACT_HASH,
    VISUAL_DHASH
}

enum class SimilarityThreshold(
    val maxHammingDistance: Int,
    val labelEn: String,
    val labelAr: String
) {
    STRICT_98(1, "98%+ (Near Identical)", "98%+ (تطابق بصري شبه تام)"),
    RECOMMENDED_95(3, "95%+ (Recommended — Compressed)", "95%+ (موصى به — صور مضغوطة)"),
    CLOSE_90(6, "90%+ (Close Variants)", "90%+ (صور متقاربة)"),
    BROAD_85(10, "85%+ (Broad Match)", "85%+ (تشابه واسع)")
}

enum class WorkspaceTab {
    DEDUP,
    SORT,
    PDF,
    CLEANUP,
    RULES
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

// ---------------------------------------------------------------------------
// Firestore Domain Entities (1:1 parity with firebase-blueprint.json & rules)
// ---------------------------------------------------------------------------

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val planTier: String = PlanTier.FREE.name,
    val preferredLanguage: String = AppLanguage.ENGLISH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserDevice(
    @DocumentId val id: String = "",
    val deviceName: String = "",
    val platform: String = DevicePlatform.ANDROID.name,
    val appVersion: String = "1.0",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudSortingRule(
    @DocumentId val id: String = "",
    val ruleType: String = RuleType.FILENAME_KEYWORDS.name,
    val rawValue: String = "",
    val targetFolder: String = "",
    val priorityOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// ---------------------------------------------------------------------------
// Local File Engineering & SAF Models
// ---------------------------------------------------------------------------

data class PickedFolder(
    val uri: Uri,
    val displayName: String,
    val subtitle: String
)

data class PickedFile(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

data class ScannedFile(
    val uri: Uri,
    val parentUri: Uri,
    val rootUri: Uri,
    val name: String,
    val relativePath: String,
    val sizeBytes: Long,
    val mimeType: String?
)

data class SimilarImageItem(
    val uri: Uri,
    val parentUri: Uri,
    val name: String,
    val relativePath: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val similarityPercent: Int,
    val isOriginal: Boolean,
    val selectedForDeletion: Boolean
)

data class SimilarImageGroup(
    val groupIndex: Int,
    val items: List<SimilarImageItem>
)

data class PlannedLine(
    val actionTag: String,
    val sourceLabel: String,
    val targetLabel: String
)

data class DryRunPlan(
    val title: String,
    val summary: String,
    val lines: List<PlannedLine>,
    val isDestructive: Boolean,
    val executeOnConfirm: suspend () -> Unit
)

data class UndoMoveRecord(
    val fileName: String,
    val originalParentUri: String,
    val movedFileUri: String,
    val currentParentUri: String
)

data class UndoBatch(
    val id: String,
    val timestamp: String,
    val operationName: String,
    val moves: List<UndoMoveRecord>
)

data class LocalSortingRule(
    val id: String,
    val ruleType: RuleType,
    val rawValue: String,
    val targetFolder: String
)

data class ExtractedPdfOutput(
    val sourceName: String,
    val textContent: String
)
