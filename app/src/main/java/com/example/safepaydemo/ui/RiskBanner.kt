package com.example.safepaydemo.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.safepaydemo.R
import com.example.safepaydemo.model.RiskLevel

/**
 * Full-width verdict banner: green "Safe", amber "Yellow Warning" or red "Red Alert".
 * It extends behind the status bar; its content is inset so nothing is hidden.
 * Marked as a polite live region so screen readers announce tier changes.
 */
@Composable
fun RiskBanner(
    level: RiskLevel,
    statusText: String,
    modifier: Modifier = Modifier,
) {
    val container by animateColorAsState(
        targetValue = colorResource(level.containerColorRes),
        label = "bannerContainer",
    )
    val content by animateColorAsState(
        targetValue = colorResource(level.contentColorRes),
        label = "bannerContent",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(container)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.labelLarge,
                color = content.copy(alpha = 0.75f),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(level.labelRes),
                style = MaterialTheme.typography.displayMedium,
                color = content,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyLarge,
                color = content.copy(alpha = 0.9f),
            )
        }
    }
}
