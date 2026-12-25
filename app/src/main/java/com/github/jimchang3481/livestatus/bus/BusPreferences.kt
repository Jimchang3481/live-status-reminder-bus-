package com.github.jimchang3481.livestatus.bus

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.core.content.edit
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CapsuleStyle(val prefValue: String) {
    MINIMAL("minimal"),
    CHINESE("chinese"),
    FULL("full"),
    COMPACT("compact"),
    ETA_ONLY("eta_only"),
    ROUTE_STATION("route_station");

    companion object {
        fun fromPref(value: String?): CapsuleStyle =
            entries.firstOrNull { it.prefValue == value } ?: MINIMAL
    }
}

enum class RenderEngine(val prefValue: String) {
    AUTO("auto"),
    HYPER_ISLAND("hyper_island"),
    ANDROID_NATIVE("android_native");

    companion object {
        fun fromPref(value: String?): RenderEngine =
            entries.firstOrNull { it.prefValue == value } ?: AUTO
    }
}

enum class AlertMode(val prefValue: String) {
    SILENT("silent"),
    APPROACHING_ONLY("approaching_only"),
    ALWAYS("always");

    companion object {
        fun fromPref(value: String?, legacySoundVibration: Boolean = false): AlertMode =
            entries.firstOrNull { it.prefValue == value }
                ?: if (legacySoundVibration) ALWAYS else SILENT
    }
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ZH_TW("zh-TW"),
    ZH_CN("zh-CN"),
    EN("en"),
    JA("ja");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val normalized = tag.replace('_', '-').lowercase(Locale.ROOT)
            return when {
                normalized.startsWith("zh-tw") || normalized.startsWith("zh-hant") || normalized.startsWith("zh-hk") -> ZH_TW
                normalized.startsWith("zh") -> ZH_CN
                normalized.startsWith("ja") -> JA
                normalized.startsWith("en") -> EN
                else -> SYSTEM
            }
        }
    }
}

object BusPreferences {
    const val PREFS_NAME = "app_reminder_preferences"
    const val THEME_PREFS_NAME = "app_theme_mode"
    const val KEY_THEME = "theme"
    const val KEY_CAPSULE_STYLE = "capsule_style"
    const val KEY_RENDER_ENGINE = "render_engine"
    const val KEY_ALERT_MODE = "alert_mode"
    const val KEY_LEGACY_SOUND_VIBRATION = "notification_sound_vibration"
    const val KEY_SHOW_PROGRESS_BAR = "show_progress_bar"
    const val KEY_HYPER_ISLAND_FIRST_FLOAT = "hyper_island_first_float"
    const val KEY_INCLUDE_ROUTE_APPROACHING = "include_route_when_approaching"

    private val LIVE_REFRESH_KEYS = setOf(
        KEY_CAPSULE_STYLE,
        KEY_RENDER_ENGINE,
        KEY_ALERT_MODE,
        KEY_LEGACY_SOUND_VIBRATION,
        KEY_SHOW_PROGRESS_BAR,
        KEY_HYPER_ISLAND_FIRST_FLOAT,
        KEY_INCLUDE_ROUTE_APPROACHING,
    )

    fun isLiveRefreshKey(key: String?): Boolean = key != null && key in LIVE_REFRESH_KEYS

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCapsuleStyle(context: Context): CapsuleStyle =
        CapsuleStyle.fromPref(prefs(context).getString(KEY_CAPSULE_STYLE, CapsuleStyle.MINIMAL.prefValue))

    fun setCapsuleStyle(context: Context, style: CapsuleStyle) {
        prefs(context).edit { putString(KEY_CAPSULE_STYLE, style.prefValue) }
    }

    fun getRenderEngine(context: Context): RenderEngine =
        RenderEngine.fromPref(prefs(context).getString(KEY_RENDER_ENGINE, RenderEngine.AUTO.prefValue))

    fun setRenderEngine(context: Context, engine: RenderEngine) {
        prefs(context).edit { putString(KEY_RENDER_ENGINE, engine.prefValue) }
    }

    fun getAlertMode(context: Context): AlertMode {
        val p = prefs(context)
        val raw = p.getString(KEY_ALERT_MODE, null)
        val legacy = p.getBoolean(KEY_LEGACY_SOUND_VIBRATION, false)
        return AlertMode.fromPref(raw, legacy)
    }

    fun setAlertMode(context: Context, mode: AlertMode) {
        prefs(context).edit {
            putString(KEY_ALERT_MODE, mode.prefValue)
            putBoolean(KEY_LEGACY_SOUND_VIBRATION, mode != AlertMode.SILENT)
        }
    }

    fun isShowProgressBar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_PROGRESS_BAR, true)

    fun setShowProgressBar(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_SHOW_PROGRESS_BAR, enabled) }
    }

    fun isHyperIslandFirstFloat(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HYPER_ISLAND_FIRST_FLOAT, true)

    fun setHyperIslandFirstFloat(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_HYPER_ISLAND_FIRST_FLOAT, enabled) }
    }

    fun isIncludeRouteWhenApproaching(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INCLUDE_ROUTE_APPROACHING, true)

    fun setIncludeRouteWhenApproaching(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_INCLUDE_ROUTE_APPROACHING, enabled) }
    }

    fun getAppLanguage(context: Context): AppLanguage =
        runCatching {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            if (locales.isEmpty) AppLanguage.SYSTEM else AppLanguage.fromTag(locales.get(0)?.toLanguageTag())
        }.getOrDefault(AppLanguage.SYSTEM)

    fun setAppLanguage(context: Context, language: AppLanguage) {
        runCatching {
            val manager = context.getSystemService(LocaleManager::class.java)
            val locales = if (language == AppLanguage.SYSTEM) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(language.tag)
            }
            manager.applicationLocales = locales
        }
    }
}

data class BusDiagnosticEntry(
    val timeText: String,
    val title: String,
    val text: String,
    val outcome: String,
)

object BusDiagnosticLog {
    private const val MAX_ENTRIES = 15
    private val entries = ArrayDeque<BusDiagnosticEntry>(MAX_ENTRIES)

    @Synchronized
    fun record(title: String?, text: String?, outcome: String) {
        val formatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val entry = BusDiagnosticEntry(
            timeText = formatter.format(Date()),
            title = title?.take(60).orEmpty(),
            text = text?.replace('\n', ' ')?.take(90).orEmpty(),
            outcome = outcome,
        )
        if (entries.size >= MAX_ENTRIES) {
            entries.removeLast()
        }
        entries.addFirst(entry)
    }

    @Synchronized
    fun snapshot(): List<BusDiagnosticEntry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
