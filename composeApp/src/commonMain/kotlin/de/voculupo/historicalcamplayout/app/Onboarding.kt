package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.formatMeters
import de.voculupo.historicalcamplayout.features.properties.parsePositive
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_tent
import lagerplaner.composeapp.generated.resources.app_icon
import lagerplaner.composeapp.generated.resources.auto_setup
import lagerplaner.composeapp.generated.resources.depth_m
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_auto_setup
import lagerplaner.composeapp.generated.resources.ic_calendar
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_copy
import lagerplaner.composeapp.generated.resources.ic_measure
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.ic_upload
import lagerplaner.composeapp.generated.resources.ic_warning
import lagerplaner.composeapp.generated.resources.intro_auto
import lagerplaner.composeapp.generated.resources.intro_auto_text
import lagerplaner.composeapp.generated.resources.intro_begin
import lagerplaner.composeapp.generated.resources.intro_camps
import lagerplaner.composeapp.generated.resources.intro_camps_short
import lagerplaner.composeapp.generated.resources.intro_camps_text
import lagerplaner.composeapp.generated.resources.intro_check
import lagerplaner.composeapp.generated.resources.intro_check_text
import lagerplaner.composeapp.generated.resources.intro_headline
import lagerplaner.composeapp.generated.resources.intro_measure
import lagerplaner.composeapp.generated.resources.intro_measure_text
import lagerplaner.composeapp.generated.resources.intro_share
import lagerplaner.composeapp.generated.resources.intro_share_text
import lagerplaner.composeapp.generated.resources.intro_start
import lagerplaner.composeapp.generated.resources.intro_subtitle
import lagerplaner.composeapp.generated.resources.intro_tents
import lagerplaner.composeapp.generated.resources.intro_tents_text
import lagerplaner.composeapp.generated.resources.intro_title
import lagerplaner.composeapp.generated.resources.invalid_size
import lagerplaner.composeapp.generated.resources.no_tents_yet
import lagerplaner.composeapp.generated.resources.plan_take
import lagerplaner.composeapp.generated.resources.plan_take_hint
import lagerplaner.composeapp.generated.resources.plan_view_only_empty
import lagerplaner.composeapp.generated.resources.project_name
import lagerplaner.composeapp.generated.resources.start_add_details
import lagerplaner.composeapp.generated.resources.start_text
import lagerplaner.composeapp.generated.resources.start_text_new
import lagerplaner.composeapp.generated.resources.width_m
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal val WideIntroWidth = 840.dp

/** The window size at which the wide intro is drawn at its natural size. */
private val WideIntroDesignWidth = 1280.dp
private val WideIntroDesignHeight = 780.dp

private val features: List<Triple<DrawableResource, StringResource, StringResource>> =
    listOf(
        Triple(Res.drawable.ic_tent, Res.string.intro_tents, Res.string.intro_tents_text),
        Triple(Res.drawable.ic_auto_setup, Res.string.intro_auto, Res.string.intro_auto_text),
        Triple(Res.drawable.ic_warning, Res.string.intro_check, Res.string.intro_check_text),
        Triple(Res.drawable.ic_measure, Res.string.intro_measure, Res.string.intro_measure_text),
        Triple(Res.drawable.ic_calendar, Res.string.intro_camps, Res.string.intro_camps_text),
        Triple(Res.drawable.ic_upload, Res.string.intro_share, Res.string.intro_share_text),
    )

/** The four that matter most; the example camp next to them shows the rest. */
private val wideFeatures: List<Triple<DrawableResource, StringResource, StringResource>> =
    features.take(3) + Triple(Res.drawable.ic_calendar, Res.string.intro_camps, Res.string.intro_camps_short)

/** First start only: what the app can do, on one screen. */
@Composable
internal fun IntroScreen(onDone: () -> Unit) {
    PlatformBackHandler(enabled = true, onBack = onDone)
    // A Surface swallows pointer input, so nothing behind it reacts.
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainer) {
        BoxWithConstraints(modifier = Modifier.safeDrawingPadding().fillMaxSize()) {
            if (maxWidth >= WideIntroWidth) {
                // Text, card and camp grow and shrink with the window together, so the picture keeps its proportions.
                val scale = minOf(maxWidth / WideIntroDesignWidth, maxHeight / WideIntroDesignHeight).coerceIn(0.75f, 2f)
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
                    WideIntro(onDone)
                }
            } else {
                CompactIntro(onDone)
            }
        }
    }
}

/** Phone and narrow window: one column, the button at the bottom edge. */
@Composable
private fun BoxScope.CompactIntro(onDone: () -> Unit) {
    Column(
        modifier =
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .padding(24.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            IntroHeader()
            features.forEach { (icon, title, text) -> Feature(icon, title, text) }
        }
        Button(onClick = onDone, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(Res.string.intro_start))
        }
    }
}

/** Desktop and tablet: an example camp fills the window, the text floats over it on a card like the planner's panels. */
@Composable
private fun BoxScope.WideIntro(onDone: () -> Unit) {
    IntroCamp(start = 640.dp, modifier = Modifier.matchParentSize())
    Surface(
        modifier =
            Modifier
                .align(Alignment.CenterStart)
                .padding(32.dp)
                .width(520.dp)
                .heightIn(max = 800.dp)
                .fillMaxHeight(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.padding(32.dp)) {
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(painterResource(Res.drawable.app_icon), null, modifier = Modifier.size(56.dp))
                    Text("Lagerplaner", style = MaterialTheme.typography.titleLarge)
                }
                Text(stringResource(Res.string.intro_headline), style = MaterialTheme.typography.displaySmall)
                wideFeatures.forEach { (icon, title, text) -> Feature(icon, title, text) }
            }
            Button(onClick = onDone, modifier = Modifier.padding(top = 24.dp).fillMaxWidth().heightIn(min = 60.dp)) {
                Text(stringResource(Res.string.intro_begin), style = MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp))
                Spacer(Modifier.width(8.dp))
                Icon(painterResource(Res.drawable.ic_chevron_right), null)
            }
        }
    }
}

@Composable
private fun IntroHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text(stringResource(Res.string.intro_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(Res.string.intro_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Feature(
    icon: DrawableResource,
    title: StringResource,
    text: StringResource,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier =
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.shapes.extraSmall),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            Text(
                stringResource(text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** While the plan is empty: name and site size, then the ways to begin. [onTakePlan] is null while there is no other plan to take. */
@Composable
internal fun StartCard(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onAutoSetup: () -> Unit,
    onAddTent: () -> Unit,
    modifier: Modifier = Modifier,
    onTakePlan: (() -> Unit)? = null,
    onEditCamp: () -> Unit = {},
) {
    Surface(
        modifier = modifier.widthIn(max = 420.dp).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(Res.string.no_tents_yet), style = MaterialTheme.typography.headlineSmall)
            if (onTakePlan == null) StartText(Res.string.start_text)
            // Who came through the form for new camps has named it there.
            val asksName = rememberSaveable(state.project.id) { state.project.name == PlannerProject().name }
            if (asksName) CampNameField(state, viewModel)
            // The first camp starts without the form for new camps, so nobody asked for these yet.
            val camp = state.project
            if (!camp.template && camp.startDate == null && camp.place.isBlank()) {
                TextButton(onClick = onEditCamp) {
                    Icon(painterResource(Res.drawable.ic_calendar), null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(Res.string.start_add_details))
                }
            }
            if (onTakePlan != null) {
                StartText(Res.string.plan_take_hint)
                Button(onClick = onTakePlan, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(painterResource(Res.drawable.ic_copy), null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(Res.string.plan_take))
                }
                StartText(Res.string.start_text_new)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SizeField(
                    Res.string.width_m,
                    state.project.id,
                    state.project.parcel.widthMeters,
                    { viewModel.editStart(widthMeters = it) },
                    Modifier.weight(1f),
                )
                SizeField(
                    Res.string.depth_m,
                    state.project.id,
                    state.project.parcel.heightMeters,
                    { viewModel.editStart(heightMeters = it) },
                    Modifier.weight(1f),
                )
            }
            // One filled button only: the earlier plan when there is one.
            if (onTakePlan == null) {
                Button(onClick = onAutoSetup, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(painterResource(Res.drawable.ic_auto_setup), null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(Res.string.auto_setup))
                }
            } else {
                SecondaryStart(Res.drawable.ic_auto_setup, Res.string.auto_setup, onAutoSetup)
            }
            SecondaryStart(Res.drawable.ic_add, Res.string.add_tent, onAddTent)
        }
    }
}

@Composable
private fun CampNameField(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
) {
    // Another camp (import) starts over, even while the field has the focus.
    var name by remember(state.project.id) { mutableStateOf(state.project.name) }
    var typing by remember { mutableStateOf(false) }
    // Follows a rename in the camp's details. Not while typing: the plan lags behind fast input and would eat letters.
    LaunchedEffect(state.project.name, typing) { if (!typing) name = state.project.name }
    OutlinedTextField(
        value = name,
        onValueChange = {
            name = it
            viewModel.editStart(name = it)
        },
        singleLine = true,
        label = { Text(stringResource(Res.string.project_name)) },
        modifier = Modifier.fillMaxWidth().onFocusChanged { typing = it.isFocused },
    )
}

/** In place of the start card for somebody who may not begin the plan. */
@Composable
internal fun EmptyViewCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.widthIn(max = 420.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp,
    ) {
        Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.no_tents_yet), style = MaterialTheme.typography.headlineSmall)
            StartText(Res.string.plan_view_only_empty)
        }
    }
}

@Composable
private fun StartText(text: StringResource) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SecondaryStart(
    icon: DrawableResource,
    label: StringResource,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Icon(painterResource(icon), null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(label))
    }
}

/** A side of the site in metres; only a usable number reaches the plan. */
@Composable
private fun SizeField(
    label: StringResource,
    campId: String,
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(campId) { mutableStateOf(formatMeters(value)) }
    var typing by remember { mutableStateOf(false) }
    // Follows changes from elsewhere (project menu, import), but not while typing, like the name.
    LaunchedEffect(value, typing) { if (!typing && parsePositive(text) != value) text = formatMeters(value) }
    val number = parseSiteSide(text)
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            parsePositive(it)?.let(onChange)
        },
        singleLine = true,
        isError = number == null,
        supportingText = if (number == null) ({ Text(stringResource(Res.string.invalid_size)) }) else null,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier.onFocusChanged { typing = it.isFocused },
    )
}
