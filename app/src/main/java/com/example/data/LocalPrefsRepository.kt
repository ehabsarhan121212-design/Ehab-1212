package com.example.data

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppLanguage
import com.example.model.LocalSortingRule
import com.example.model.RuleType
import com.example.model.UndoBatch
import com.example.model.UndoMoveRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tidyboxhub_prefs")

class LocalPrefsRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val DRY_RUN = booleanPreferencesKey("dry_run_enabled")
        val LOCAL_RULES_JSON = stringPreferencesKey("local_rules_json")
        val UNDO_JOURNAL_JSON = stringPreferencesKey("undo_journal_json")
        val FOLDER_URIS_JSON = stringPreferencesKey("folder_uris_json")
    }

    val languageFlow: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        AppLanguage.safeParse(prefs[Keys.LANGUAGE])
    }

    val dryRunFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.DRY_RUN] ?: true
    }

    val localRulesFlow: Flow<List<LocalSortingRule>> = context.dataStore.data.map { prefs ->
        parseRulesJson(prefs[Keys.LOCAL_RULES_JSON])
    }

    val undoJournalFlow: Flow<List<UndoBatch>> = context.dataStore.data.map { prefs ->
        parseUndoJson(prefs[Keys.UNDO_JOURNAL_JSON])
    }

    val savedFolderUrisFlow: Flow<List<Uri>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.FOLDER_URIS_JSON] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val str = arr.optString(i)
                    if (str.isNotBlank()) add(Uri.parse(str))
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setDryRun(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DRY_RUN] = enabled }
    }

    suspend fun saveLocalRules(rules: List<LocalSortingRule>) {
        context.dataStore.edit { it[Keys.LOCAL_RULES_JSON] = serializeRulesJson(rules) }
    }

    suspend fun saveFolderUris(uris: List<Uri>) {
        val arr = JSONArray()
        uris.forEach { arr.put(it.toString()) }
        context.dataStore.edit { it[Keys.FOLDER_URIS_JSON] = arr.toString() }
    }

    suspend fun saveUndoBatches(batches: List<UndoBatch>) {
        val trimmed = batches.take(20)
        val arr = JSONArray()
        trimmed.forEach { b ->
            val movesArr = JSONArray()
            b.moves.forEach { m ->
                movesArr.put(
                    JSONObject().apply {
                        put("fileName", m.fileName)
                        put("originalParentUri", m.originalParentUri)
                        put("movedFileUri", m.movedFileUri)
                        put("currentParentUri", m.currentParentUri)
                    }
                )
            }
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("timestamp", b.timestamp)
                    put("operationName", b.operationName)
                    put("moves", movesArr)
                }
            )
        }
        context.dataStore.edit { it[Keys.UNDO_JOURNAL_JSON] = arr.toString() }
    }

    companion object {
        fun serializeRulesJson(rules: List<LocalSortingRule>): String {
            val arr = JSONArray()
            rules.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("type", r.ruleType.desktopLabelAr)
                        put("ruleType", r.ruleType.name)
                        put("value", r.rawValue)
                        put("target", r.targetFolder)
                    }
                )
            }
            return arr.toString(2)
        }

        fun parseRulesJson(raw: String?): List<LocalSortingRule> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val typeStr = obj.optString("ruleType").ifBlank { obj.optString("type") }
                        val ruleType = RuleType.fromDesktopOrEnum(typeStr) ?: continue
                        val value = obj.optString("value").trim()
                        val target = obj.optString("target").trim()
                        if (value.isNotEmpty() && target.isNotEmpty()) {
                            add(
                                LocalSortingRule(
                                    id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                    ruleType = ruleType,
                                    rawValue = value,
                                    targetFolder = target
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun parseUndoJson(raw: String?): List<UndoBatch> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val movesArr = obj.optJSONArray("moves") ?: JSONArray()
                        val moves = buildList {
                            for (j in 0 until movesArr.length()) {
                                val m = movesArr.optJSONObject(j) ?: continue
                                add(
                                    UndoMoveRecord(
                                        fileName = m.optString("fileName"),
                                        originalParentUri = m.optString("originalParentUri"),
                                        movedFileUri = m.optString("movedFileUri"),
                                        currentParentUri = m.optString("currentParentUri")
                                    )
                                )
                            }
                        }
                        add(
                            UndoBatch(
                                id = obj.optString("id"),
                                timestamp = obj.optString("timestamp"),
                                operationName = obj.optString("operationName"),
                                moves = moves
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
