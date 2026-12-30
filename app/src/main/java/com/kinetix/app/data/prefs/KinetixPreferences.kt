package com.kinetix.app.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kinetix.app.ai.AiProvider
import com.kinetix.app.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.kinetixDataStore: DataStore<Preferences> by preferencesDataStore(name = "kinetix_prefs")

data class KinetixSettings(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiModel: String = "gemini-3.5-flash-lite",
    val groqModel: String = "openai/gpt-oss-120b",
    val wakeWordEnabled: Boolean = false,
    val wakePhrase: String = "hey kinetix",
    val speechLanguage: String = "en-IN",
    val maxSteps: Int = 10,
    val audioChimeEnabled: Boolean = true,
    val floatingPillEnabled: Boolean = true,
    val floatingGestureTabEnabled: Boolean = false,
    val lowRamLiteMode: Boolean = true,
    val gestureFpsCap: Int = 15,
    val pinchThreshold: Float = 0.055f,
    val scrollSensitivity: Float = 1.0f,
    val pinchTapEnabled: Boolean = true,
    val pinchHoldEnabled: Boolean = true,
    val twoFingerScrollEnabled: Boolean = true,
    val openPalmBackEnabled: Boolean = true,
    val fistPlayPauseEnabled: Boolean = true,
    val indexCursorEnabled: Boolean = true,
    val miniTabX: Int = -1,
    val miniTabY: Int = -1,
    val miniTabWidthDp: Float = 140f,
    val miniTabHeightDp: Float = 185f,
    val pillX: Int = -1,
    val pillY: Int = 48,
    val themeMode: ThemeMode = ThemeMode.DARK
) {
    val activeModel: String
        get() = if (provider == AiProvider.GEMINI) geminiModel else groqModel
}

class KinetixPreferences(private val context: Context) {

    private object Keys {
        val PROVIDER = stringPreferencesKey("provider")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GROQ_MODEL = stringPreferencesKey("groq_model")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val MAX_STEPS = intPreferencesKey("max_steps")
        val AUDIO_CHIME = booleanPreferencesKey("audio_chime")
        val FLOATING_PILL = booleanPreferencesKey("floating_pill")
        val FLOATING_GESTURE_TAB = booleanPreferencesKey("floating_gesture_tab")
        val LOW_RAM_LITE = booleanPreferencesKey("low_ram_lite")
        val GESTURE_FPS_CAP = intPreferencesKey("gesture_fps_cap")
        val PINCH_THRESHOLD = floatPreferencesKey("pinch_threshold")
        val SCROLL_SENSITIVITY = floatPreferencesKey("scroll_sensitivity")
        val PINCH_TAP = booleanPreferencesKey("pinch_tap")
        val PINCH_HOLD = booleanPreferencesKey("pinch_hold")
        val TWO_FINGER_SCROLL = booleanPreferencesKey("two_finger_scroll")
        val OPEN_PALM_BACK = booleanPreferencesKey("open_palm_back")
        val FIST_PLAY_PAUSE = booleanPreferencesKey("fist_play_pause")
        val INDEX_CURSOR = booleanPreferencesKey("index_cursor")
        val MINI_TAB_X = intPreferencesKey("mini_tab_x")
        val MINI_TAB_Y = intPreferencesKey("mini_tab_y")
        val MINI_TAB_W = floatPreferencesKey("mini_tab_w")
        val MINI_TAB_H = floatPreferencesKey("mini_tab_h")
        val PILL_X = intPreferencesKey("pill_x")
        val PILL_Y = intPreferencesKey("pill_y")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    private fun migrateGeminiModel(stored: String?): String {
        return when (stored?.trim()) {
            null, "", "gemini-2.5-pro", "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash" ->
                "gemini-3.5-flash-lite"
            else -> stored.trim()
        }
    }

    val settings: Flow<KinetixSettings> = context.kinetixDataStore.data.map { p ->
        val provider = runCatching {
            AiProvider.valueOf(p[Keys.PROVIDER] ?: AiProvider.GEMINI.name)
        }.getOrDefault(AiProvider.GEMINI)
        val theme = runCatching {
            ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)
        KinetixSettings(
            provider = provider,
            geminiModel = migrateGeminiModel(p[Keys.GEMINI_MODEL]),
            groqModel = p[Keys.GROQ_MODEL] ?: "openai/gpt-oss-120b",
            wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
            wakePhrase = p[Keys.WAKE_PHRASE] ?: "hey kinetix",
            speechLanguage = p[Keys.SPEECH_LANGUAGE] ?: "en-IN",
            maxSteps = (p[Keys.MAX_STEPS] ?: 10).coerceIn(5, 15),
            audioChimeEnabled = p[Keys.AUDIO_CHIME] ?: true,
            floatingPillEnabled = p[Keys.FLOATING_PILL] ?: true,
            floatingGestureTabEnabled = p[Keys.FLOATING_GESTURE_TAB] ?: false,
            lowRamLiteMode = p[Keys.LOW_RAM_LITE] ?: true,
            gestureFpsCap = p[Keys.GESTURE_FPS_CAP] ?: 15,
            pinchThreshold = (p[Keys.PINCH_THRESHOLD] ?: 0.055f).coerceIn(0.03f, 0.11f),
            scrollSensitivity = (p[Keys.SCROLL_SENSITIVITY] ?: 1.0f).coerceIn(0.4f, 2.0f),
            pinchTapEnabled = p[Keys.PINCH_TAP] ?: true,
            pinchHoldEnabled = p[Keys.PINCH_HOLD] ?: true,
            twoFingerScrollEnabled = p[Keys.TWO_FINGER_SCROLL] ?: true,
            openPalmBackEnabled = p[Keys.OPEN_PALM_BACK] ?: true,
            fistPlayPauseEnabled = p[Keys.FIST_PLAY_PAUSE] ?: true,
            indexCursorEnabled = p[Keys.INDEX_CURSOR] ?: true,
            miniTabX = p[Keys.MINI_TAB_X] ?: -1,
            miniTabY = p[Keys.MINI_TAB_Y] ?: -1,
            miniTabWidthDp = (p[Keys.MINI_TAB_W] ?: 140f).coerceIn(110f, 220f),
            miniTabHeightDp = (p[Keys.MINI_TAB_H] ?: 185f).coerceIn(145f, 290f),
            pillX = p[Keys.PILL_X] ?: -1,
            pillY = p[Keys.PILL_Y] ?: 48,
            themeMode = theme
        )
    }

    suspend fun update(block: (KinetixSettings) -> KinetixSettings) {
        context.kinetixDataStore.edit { p ->
            val cur = KinetixSettings(
                provider = runCatching { AiProvider.valueOf(p[Keys.PROVIDER] ?: AiProvider.GEMINI.name) }.getOrDefault(AiProvider.GEMINI),
                geminiModel = migrateGeminiModel(p[Keys.GEMINI_MODEL]),
                groqModel = p[Keys.GROQ_MODEL] ?: "openai/gpt-oss-120b",
                wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
                wakePhrase = p[Keys.WAKE_PHRASE] ?: "hey kinetix",
                speechLanguage = p[Keys.SPEECH_LANGUAGE] ?: "en-IN",
                maxSteps = (p[Keys.MAX_STEPS] ?: 10).coerceIn(5, 15),
                audioChimeEnabled = p[Keys.AUDIO_CHIME] ?: true,
                floatingPillEnabled = p[Keys.FLOATING_PILL] ?: true,
                floatingGestureTabEnabled = p[Keys.FLOATING_GESTURE_TAB] ?: false,
                lowRamLiteMode = p[Keys.LOW_RAM_LITE] ?: true,
                gestureFpsCap = p[Keys.GESTURE_FPS_CAP] ?: 15,
                pinchThreshold = p[Keys.PINCH_THRESHOLD] ?: 0.055f,
                scrollSensitivity = p[Keys.SCROLL_SENSITIVITY] ?: 1.0f,
                pinchTapEnabled = p[Keys.PINCH_TAP] ?: true,
                pinchHoldEnabled = p[Keys.PINCH_HOLD] ?: true,
                twoFingerScrollEnabled = p[Keys.TWO_FINGER_SCROLL] ?: true,
                openPalmBackEnabled = p[Keys.OPEN_PALM_BACK] ?: true,
                fistPlayPauseEnabled = p[Keys.FIST_PLAY_PAUSE] ?: true,
                indexCursorEnabled = p[Keys.INDEX_CURSOR] ?: true,
                miniTabX = p[Keys.MINI_TAB_X] ?: -1,
                miniTabY = p[Keys.MINI_TAB_Y] ?: -1,
                miniTabWidthDp = p[Keys.MINI_TAB_W] ?: 140f,
                miniTabHeightDp = p[Keys.MINI_TAB_H] ?: 185f,
                pillX = p[Keys.PILL_X] ?: -1,
                pillY = p[Keys.PILL_Y] ?: 48,
                themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }.getOrDefault(ThemeMode.DARK)
            )
            val next = block(cur)
            p[Keys.PROVIDER] = next.provider.name
            p[Keys.GEMINI_MODEL] = next.geminiModel
            p[Keys.GROQ_MODEL] = next.groqModel
            p[Keys.WAKE_WORD_ENABLED] = next.wakeWordEnabled
            p[Keys.WAKE_PHRASE] = next.wakePhrase.trim().lowercase().ifEmpty { "hey kinetix" }
            p[Keys.SPEECH_LANGUAGE] = next.speechLanguage
            p[Keys.MAX_STEPS] = next.maxSteps.coerceIn(5, 15)
            p[Keys.AUDIO_CHIME] = next.audioChimeEnabled
            p[Keys.FLOATING_PILL] = next.floatingPillEnabled
            p[Keys.FLOATING_GESTURE_TAB] = next.floatingGestureTabEnabled
            p[Keys.LOW_RAM_LITE] = next.lowRamLiteMode
            p[Keys.GESTURE_FPS_CAP] = next.gestureFpsCap
            p[Keys.PINCH_THRESHOLD] = next.pinchThreshold.coerceIn(0.03f, 0.11f)
            p[Keys.SCROLL_SENSITIVITY] = next.scrollSensitivity.coerceIn(0.4f, 2.0f)
            p[Keys.PINCH_TAP] = next.pinchTapEnabled
            p[Keys.PINCH_HOLD] = next.pinchHoldEnabled
            p[Keys.TWO_FINGER_SCROLL] = next.twoFingerScrollEnabled
            p[Keys.OPEN_PALM_BACK] = next.openPalmBackEnabled
            p[Keys.FIST_PLAY_PAUSE] = next.fistPlayPauseEnabled
            p[Keys.INDEX_CURSOR] = next.indexCursorEnabled
            p[Keys.MINI_TAB_X] = next.miniTabX
            p[Keys.MINI_TAB_Y] = next.miniTabY
            p[Keys.MINI_TAB_W] = next.miniTabWidthDp.coerceIn(110f, 220f)
            p[Keys.MINI_TAB_H] = next.miniTabHeightDp.coerceIn(145f, 290f)
            p[Keys.PILL_X] = next.pillX
            p[Keys.PILL_Y] = next.pillY
            p[Keys.THEME_MODE] = next.themeMode.name
        }
    }

    suspend fun saveMiniTabBounds(x: Int, y: Int, widthDp: Float, heightDp: Float) {
        context.kinetixDataStore.edit { p ->
            p[Keys.MINI_TAB_X] = x
            p[Keys.MINI_TAB_Y] = y
            p[Keys.MINI_TAB_W] = widthDp.coerceIn(110f, 220f)
            p[Keys.MINI_TAB_H] = heightDp.coerceIn(145f, 290f)
        }
    }

    suspend fun resetMiniTabBounds() {
        context.kinetixDataStore.edit { p ->
            p[Keys.MINI_TAB_X] = -1
            p[Keys.MINI_TAB_Y] = -1
            p[Keys.MINI_TAB_W] = 140f
            p[Keys.MINI_TAB_H] = 185f
        }
    }

    suspend fun savePillPosition(x: Int, y: Int) {
        context.kinetixDataStore.edit { p ->
            p[Keys.PILL_X] = x
            p[Keys.PILL_Y] = y
        }
    }
}
