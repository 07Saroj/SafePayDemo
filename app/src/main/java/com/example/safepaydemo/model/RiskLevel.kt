package com.example.safepaydemo.model

import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import com.example.safepaydemo.R

/**
 * The three-tier risk scheme:
 *
 *  - probability < 0.30          -> [SAFE]    (green)
 *  - 0.30 <= probability <= 0.70 -> [WARNING] (yellow / amber)
 *  - probability > 0.70          -> [ALERT]   (red)
 *
 * Colours live in res/values/colors.xml; each tier has a background colour and a
 * matching foreground colour so text stays readable on the banner.
 */
enum class RiskLevel(
    @StringRes val labelRes: Int,
    @ColorRes val containerColorRes: Int,
    @ColorRes val contentColorRes: Int,
) {
    SAFE(R.string.risk_safe, R.color.risk_safe, R.color.risk_safe_on),
    WARNING(R.string.risk_warning, R.color.risk_warning, R.color.risk_warning_on),
    ALERT(R.string.risk_alert, R.color.risk_alert, R.color.risk_alert_on);

    companion object {
        const val WARNING_THRESHOLD = 0.30f
        const val ALERT_THRESHOLD = 0.70f

        fun fromProbability(probability: Float): RiskLevel = when {
            probability < WARNING_THRESHOLD -> SAFE
            probability <= ALERT_THRESHOLD -> WARNING
            else -> ALERT
        }
    }
}
