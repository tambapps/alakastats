package com.tambapps.pokemon.alakastats.ui.composables

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.tambapps.pokemon.alakastats.infrastructure.repository.METAROLL_URL
import com.tambapps.pokemon.alakastats.ui.theme.isDarkThemeEnabled
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Instant

/** The season the data is from, and when it was read from the game */
@Composable
fun MetaRollSubtitle(season: String?, capturedAt: Instant) {
    val parts = listOfNotNull(
        season?.let { "Season $it" },
        "Updated ${timeAgo(capturedAt, Clock.System.now())}",
    )
    Text(
        parts.joinToString(" · "),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/** The credit MetaRoll asks for wherever its data is shown */
@Composable
fun PoweredByMetaRoll() {
    val linkColor = if (isDarkThemeEnabled()) Color(0xFF90CAF9) else Color(0xFF1565C0)
    Text(
        buildAnnotatedString {
            append("Powered by ")
            withLink(LinkAnnotation.Url(METAROLL_URL)) {
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append("metaroll.app")
                }
            }
        },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** @param shownInstead what is shown despite the error, e.g. the ladder, null when nothing is */
@Composable
fun MetaRollError(error: String, shownInstead: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (shownInstead != null) "$error. Showing $shownInstead downloaded before." else error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRetry) { Text("Retry") }
    }
}

@Composable
fun MetaRollLoading(modifier: Modifier = Modifier) {
    Box(modifier.padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/** With at most one decimal, e.g. 80.9, 68 */
internal fun formatTenths(value: Double): String {
    val tenths = (value * 10).roundToLong()
    val decimal = tenths % 10
    return if (decimal == 0L) "${tenths / 10}" else "${tenths / 10}.$decimal"
}

/** e.g. 25 min ago */
internal fun timeAgo(instant: Instant, now: Instant): String {
    val elapsed = now - instant
    return when {
        elapsed.inWholeMinutes < 1 -> "just now"
        elapsed.inWholeHours < 1 -> "${elapsed.inWholeMinutes} min ago"
        elapsed.inWholeDays < 1 -> "${elapsed.inWholeHours} h ago"
        elapsed.inWholeDays == 1L -> "1 day ago"
        else -> "${elapsed.inWholeDays} days ago"
    }
}
