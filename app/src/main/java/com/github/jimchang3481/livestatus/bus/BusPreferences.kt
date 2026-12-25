package com.github.jimchang3481.livestatus.bus

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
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

enum class LiveIconStyle(val prefValue: String) {
    BUS("bus"),
    APP("app"),
    CUSTOM("custom");

    companion object {
        fun fromPref(value: String?): LiveIconStyle =
            entries.firstOrNull { it.prefValue == value } ?: BUS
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
    const val KEY_LIVE_ICON_STYLE = "live_icon_style"
    const val KEY_CUSTOM_ICON_VERSION = "custom_icon_version"
    const val KEY_SHOW_PROGRESS_BAR = "show_progress_bar"
    const val KEY_INCLUDE_ROUTE_APPROACHING = "include_route_when_approaching"
    const val KEY_DIAGNOSTIC_LOG_ENABLED = "diagnostic_log_enabled"

    private val LIVE_REFRESH_KEYS = setOf(
        KEY_CAPSULE_STYLE,
        KEY_LIVE_ICON_STYLE,
        KEY_CUSTOM_ICON_VERSION,
        KEY_SHOW_PROGRESS_BAR,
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

    fun getLiveIconStyle(context: Context): LiveIconStyle =
        LiveIconStyle.fromPref(prefs(context).getString(KEY_LIVE_ICON_STYLE, LiveIconStyle.BUS.prefValue))

    fun setLiveIconStyle(context: Context, style: LiveIconStyle) {
        prefs(context).edit { putString(KEY_LIVE_ICON_STYLE, style.prefValue) }
    }

    fun getCustomIconVersion(context: Context): Int =
        prefs(context).getInt(KEY_CUSTOM_ICON_VERSION, 0)

    fun bumpCustomIconVersion(context: Context) {
        val next = getCustomIconVersion(context) + 1
        prefs(context).edit { putInt(KEY_CUSTOM_ICON_VERSION, next) }
    }

    fun isShowProgressBar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SHOW_PROGRESS_BAR, true)

    fun setShowProgressBar(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_SHOW_PROGRESS_BAR, enabled) }
    }

    fun isIncludeRouteWhenApproaching(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INCLUDE_ROUTE_APPROACHING, true)

    fun setIncludeRouteWhenApproaching(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_INCLUDE_ROUTE_APPROACHING, enabled) }
    }

    fun isDiagnosticLogEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_DIAGNOSTIC_LOG_ENABLED, false)

    fun setDiagnosticLogEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_DIAGNOSTIC_LOG_ENABLED, enabled) }
        if (!enabled) {
            BusDiagnosticLog.clear()
        }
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

    /**
     * Creates a ConfigurationContext for instant zero-flicker Compose string lookup without
     * recreating the Activity window.
     */
    fun createLocalizedContext(baseContext: Context, language: AppLanguage): Context {
        val targetLocales = if (language == AppLanguage.SYSTEM) {
            runCatching {
                baseContext.getSystemService(LocaleManager::class.java).systemLocales
            }.getOrNull()?.takeIf { !it.isEmpty } ?: LocaleList.getDefault()
        } else {
            LocaleList.forLanguageTags(language.tag)
        }
        val config = Configuration(baseContext.resources.configuration).apply {
            setLocales(targetLocales)
        }
        return baseContext.createConfigurationContext(config)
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
