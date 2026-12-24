package com.chessmind.ai.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.chessmind.ai.core.ai.AiConfig
import com.chessmind.ai.core.ai.AiProvider
import com.chessmind.ai.core.ai.KeystoreVault
import com.chessmind.ai.core.chess.model.Side
import com.chessmind.ai.core.engine.model.EngineConfig
import com.chessmind.ai.core.vision.model.BoardThemePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chessMindDataStore: DataStore<Preferences> by preferencesDataStore(name = "chessmind_settings")

enum class AppVisualTheme(val id: String, val displayName: String, val subtitle: String) {
    NEON_OBSIDIAN("neon_obsidian", "Neon Obsidian", "Pure black & electric emerald"),
    EMERALD_VOID("emerald_void", "Emerald Void", "Deep charcoal & soft mint"),
    TACTICAL_SLATE("tactical_slate", "Tactical Slate", "Graphite & cyan-green accents"),
    HIGH_CONTRAST("high_contrast", "High Contrast", "Maximum clarity & sharp borders");

    companion object {
        fun fromId(id: String): AppVisualTheme = entries.firstOrNull { it.id == id } ?: NEON_OBSIDIAN
    }
}

data class OverlayPreferences(
    val widthDp: Int = 276,
    val opacity: Float = 0.94f,
    val snapToEdge: Boolean = true,
    val autoMinimizeAfterCapture: Boolean = false,
)

data class AppSettings(
    val engineConfig: EngineConfig = EngineConfig(),
    val aiConfig: AiConfig = AiConfig(),
    val visualTheme: AppVisualTheme = AppVisualTheme.NEON_OBSIDIAN,
    val boardThemePreset: BoardThemePreset = BoardThemePreset.AUTO,
    val confidenceWarningThreshold: Float = 0.62f,
    val overlay: OverlayPreferences = OverlayPreferences(),
    val lastSelectedSide: Side = Side.WHITE,
    val practiceModeAcknowledged: Boolean = false,
    val showCandidateArrows: Boolean = true,
    val showThreatArrows: Boolean = true,
    val autoSaveHistory: Boolean = false,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEPTH = intPreferencesKey("engine_depth")
        val MULTI_PV = intPreferencesKey("engine_multipv")
        val THREADS = intPreferencesKey("engine_threads")
        val HASH_MB = intPreferencesKey("engine_hash_mb")
        val MOVE_TIME_MS = intPreferencesKey("engine_movetime_ms")
        val USE_NNUE = booleanPreferencesKey("engine_use_nnue")

        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val AI_PROVIDER = stringPreferencesKey("ai_provider")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_MODEL = stringPreferencesKey("ai_model")
        val AI_KEY_ENCRYPTED = stringPreferencesKey("ai_key_enc")
        val AI_TEMPERATURE = floatPreferencesKey("ai_temperature")

        val VISUAL_THEME = stringPreferencesKey("visual_theme")
        val BOARD_THEME = stringPreferencesKey("board_theme")
        val CONF_THRESHOLD = floatPreferencesKey("vision_conf_threshold")

        val OVERLAY_WIDTH_DP = intPreferencesKey("overlay_width_dp")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_SNAP = booleanPreferencesKey("overlay_snap")
        val OVERLAY_AUTO_MIN = booleanPreferencesKey("overlay_auto_min")

        val LAST_SIDE = stringPreferencesKey("last_selected_side")
        val PRACTICE_ACK = booleanPreferencesKey("practice_mode_ack")
        val SHOW_CANDIDATE_ARROWS = booleanPreferencesKey("show_candidate_arrows")
        val SHOW_THREAT_ARROWS = booleanPreferencesKey("show_threat_arrows")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_history")
    }

    val settings: Flow<AppSettings> = context.chessMindDataStore.data.map { prefs ->
        val provider = AiProvider.fromId(prefs[Keys.AI_PROVIDER] ?: AiProvider.GEMINI.id)
        val encryptedKey = prefs[Keys.AI_KEY_ENCRYPTED].orEmpty()
        val maxCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        AppSettings(
            engineConfig = EngineConfig(
                depth = prefs[Keys.DEPTH] ?: 16,
                multiPv = prefs[Keys.MULTI_PV] ?: 3,
                threads = (prefs[Keys.THREADS] ?: minOf(2, maxCores)).coerceIn(1, maxCores),
                hashMb = prefs[Keys.HASH_MB] ?: 64,
                moveTimeMs = prefs[Keys.MOVE_TIME_MS] ?: 0,
                useNnue = prefs[Keys.USE_NNUE] ?: true,
            ),
            aiConfig = AiConfig(
                enabled = prefs[Keys.AI_ENABLED] ?: false,
                provider = provider,
                baseUrl = prefs[Keys.AI_BASE_URL] ?: provider.defaultBaseUrl,
                model = prefs[Keys.AI_MODEL] ?: provider.defaultModel,
                apiKey = KeystoreVault.decrypt(encryptedKey),
                temperature = prefs[Keys.AI_TEMPERATURE] ?: 0.25f,
            ),
            visualTheme = AppVisualTheme.fromId(prefs[Keys.VISUAL_THEME] ?: AppVisualTheme.NEON_OBSIDIAN.id),
            boardThemePreset = BoardThemePreset.fromId(prefs[Keys.BOARD_THEME] ?: BoardThemePreset.AUTO.id),
            confidenceWarningThreshold = prefs[Keys.CONF_THRESHOLD] ?: 0.62f,
            overlay = OverlayPreferences(
                widthDp = (prefs[Keys.OVERLAY_WIDTH_DP] ?: 276).coerceIn(220, 360),
                opacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.45f, 1.0f),
                snapToEdge = prefs[Keys.OVERLAY_SNAP] ?: true,
                autoMinimizeAfterCapture = prefs[Keys.OVERLAY_AUTO_MIN] ?: false,
            ),
            lastSelectedSide = runCatching { Side.valueOf(prefs[Keys.LAST_SIDE] ?: Side.WHITE.name) }.getOrDefault(Side.WHITE),
            practiceModeAcknowledged = prefs[Keys.PRACTICE_ACK] ?: false,
            showCandidateArrows = prefs[Keys.SHOW_CANDIDATE_ARROWS] ?: true,
            showThreatArrows = prefs[Keys.SHOW_THREAT_ARROWS] ?: true,
            autoSaveHistory = prefs[Keys.AUTO_SAVE] ?: false,
        )
    }

    suspend fun updateEngineConfig(config: EngineConfig) {
        val c = config.clamped()
        context.chessMindDataStore.edit { prefs ->
            prefs[Keys.DEPTH] = c.depth
            prefs[Keys.MULTI_PV] = c.multiPv
            prefs[Keys.THREADS] = c.threads
            prefs[Keys.HASH_MB] = c.hashMb
            prefs[Keys.MOVE_TIME_MS] = c.moveTimeMs
            prefs[Keys.USE_NNUE] = c.useNnue
        }
    }

    suspend fun updateAiConfig(config: AiConfig) {
        context.chessMindDataStore.edit { prefs ->
            prefs[Keys.AI_ENABLED] = config.enabled
            prefs[Keys.AI_PROVIDER] = config.provider.id
            prefs[Keys.AI_BASE_URL] = config.baseUrl.trim()
            prefs[Keys.AI_MODEL] = config.model.trim()
            prefs[Keys.AI_TEMPERATURE] = config.temperature.coerceIn(0f, 1.2f)
            prefs[Keys.AI_KEY_ENCRYPTED] = if (config.apiKey.isBlank()) {
                ""
            } else {
                KeystoreVault.encrypt(config.apiKey.trim())
            }
        }
    }

    suspend fun clearAiApiKey() {
        context.chessMindDataStore.edit { prefs ->
            prefs[Keys.AI_KEY_ENCRYPTED] = ""
            prefs[Keys.AI_ENABLED] = false
        }
    }

    suspend fun updateVisualTheme(theme: AppVisualTheme) {
        context.chessMindDataStore.edit { it[Keys.VISUAL_THEME] = theme.id }
    }

    suspend fun updateBoardTheme(preset: BoardThemePreset) {
        context.chessMindDataStore.edit { it[Keys.BOARD_THEME] = preset.id }
    }

    suspend fun updateConfidenceThreshold(threshold: Float) {
        context.chessMindDataStore.edit { it[Keys.CONF_THRESHOLD] = threshold.coerceIn(0.35f, 0.90f) }
    }

    suspend fun updateOverlay(overlay: OverlayPreferences) {
        context.chessMindDataStore.edit { prefs ->
            prefs[Keys.OVERLAY_WIDTH_DP] = overlay.widthDp.coerceIn(220, 360)
            prefs[Keys.OVERLAY_OPACITY] = overlay.opacity.coerceIn(0.45f, 1.0f)
            prefs[Keys.OVERLAY_SNAP] = overlay.snapToEdge
            prefs[Keys.OVERLAY_AUTO_MIN] = overlay.autoMinimizeAfterCapture
        }
    }

    suspend fun updateLastSelectedSide(side: Side) {
        context.chessMindDataStore.edit { it[Keys.LAST_SIDE] = side.name }
    }

    suspend fun acknowledgePracticeMode() {
        context.chessMindDataStore.edit { it[Keys.PRACTICE_ACK] = true }
    }

    suspend fun updateArrowVisibility(candidate: Boolean, threats: Boolean) {
        context.chessMindDataStore.edit { prefs ->
            prefs[Keys.SHOW_CANDIDATE_ARROWS] = candidate
            prefs[Keys.SHOW_THREAT_ARROWS] = threats
        }
    }

    suspend fun updateAutoSave(enabled: Boolean) {
        context.chessMindDataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }
}
