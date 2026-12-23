package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import de.voculupo.historicalcamplayout.app.interFontFamily

/** Measures the texts drawn on a plan in the app's font. Without one they get the system's and look different everywhere. */
internal class PlanText(
    private val measurer: TextMeasurer,
    private val fontFamily: FontFamily,
) {
    fun measure(
        text: String,
        style: TextStyle,
        maxLines: Int = Int.MAX_VALUE,
    ): TextLayoutResult = measurer.measure(AnnotatedString(text), style.copy(fontFamily = fontFamily), maxLines = maxLines)
}

@Composable
internal fun rememberPlanText(): PlanText {
    val measurer = rememberTextMeasurer()
    val fontFamily = interFontFamily()
    return remember(measurer, fontFamily) { PlanText(measurer, fontFamily) }
}
