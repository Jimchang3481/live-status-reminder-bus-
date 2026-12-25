package com.github.jimchang3481.livestatus.bus

import android.app.Notification
import android.content.Context
import android.os.Build
import android.os.Bundle
import io.github.d4viddf.hyperisland_kit.HyperIslandNotification
import io.github.d4viddf.hyperisland_kit.HyperPicture
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoLeft
import io.github.d4viddf.hyperisland_kit.models.ImageTextInfoRight
import io.github.d4viddf.hyperisland_kit.models.PicInfo
import io.github.d4viddf.hyperisland_kit.models.TextInfo
import java.util.Locale

object XiaomiHyperIslandRenderer {
    const val FOCUS_PARAM_EXTRA = "miui.focus.param"
    private const val ISLAND_TIMEOUT_MS = 15 * 60_000
    private const val COLOR_ON_THE_WAY = "#06C167"
    private const val COLOR_APPROACHING = "#FF5722"

    fun apply(
        context: Context,
        builder: Notification.Builder,
        payload: LiveStatusPayload,
        renderEngine: RenderEngine = RenderEngine.AUTO,
        enableFirstFloat: Boolean = true,
    ): Boolean {
        if (!shouldRender(renderEngine, Build.MANUFACTURER, Build.BRAND)) return false

        return runCatching {
            val iconKey = "live_status_${payload.id}_icon"
            val accentColor = if (payload.isApproaching) COLOR_APPROACHING else COLOR_ON_THE_WAY
            val islandBuilder = HyperIslandNotification.Builder(
                context = context,
                businessName = "live_status_${payload.id}",
                ticker = payload.criticalText,
            )
                .setLogEnabled(false)
                .setEnableFloat(enableFirstFloat || payload.isApproaching)
                .setIslandFirstFloat(enableFirstFloat || payload.isApproaching)
                .setShowNotification(true)
                .setIslandConfig(timeout = ISLAND_TIMEOUT_MS, dismissible = true, expandedTimeMs = 5_000)
                .addPicture(HyperPicture(iconKey, context, payload.leftIconRes))
                .setSmallIsland(iconKey)
                .setBigIslandInfo(
                    left = ImageTextInfoLeft(
                        type = 1,
                        picInfo = PicInfo(type = 1, pic = iconKey),
                        textInfo = TextInfo(title = payload.title),
                    ),
                    right = ImageTextInfoRight(
                        type = 2,
                        textInfo = TextInfo(title = payload.criticalText),
                    ),
                )
                .setChatInfo(
                    title = payload.title,
                    content = payload.contentText,
                    pictureKey = iconKey,
                    appPkg = context.packageName,
                )

            payload.progress?.let { progress ->
                islandBuilder.setProgressBar(progress.coerceIn(0, 100), accentColor)
            }

            builder.addExtras(islandBuilder.buildResourceBundle())
            builder.addExtras(
                Bundle().apply {
                    putString(FOCUS_PARAM_EXTRA, islandBuilder.buildJsonParam())
                },
            )
            true
        }.getOrDefault(false)
    }

    fun isXiaomiDevice(): Boolean = shouldRender(RenderEngine.AUTO, Build.MANUFACTURER, Build.BRAND)

    fun shouldRender(
        renderEngine: RenderEngine,
        manufacturer: String?,
        brand: String?,
    ): Boolean = when (renderEngine) {
        RenderEngine.ANDROID_NATIVE -> false
        RenderEngine.HYPER_ISLAND -> true
        RenderEngine.AUTO -> isXiaomiFamily(manufacturer) || isXiaomiFamily(brand)
    }

    fun shouldRender(manufacturer: String?, brand: String?): Boolean =
        shouldRender(RenderEngine.AUTO, manufacturer, brand)

    private fun isXiaomiFamily(value: String?): Boolean {
        val normalized = value?.lowercase(Locale.ROOT)?.trim().orEmpty()
        return normalized == "xiaomi" || normalized == "redmi" || normalized == "poco"
    }
}
