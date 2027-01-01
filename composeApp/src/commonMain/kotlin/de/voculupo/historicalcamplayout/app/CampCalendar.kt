package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.voculupo.historicalcamplayout.CalendarBar
import de.voculupo.historicalcamplayout.CalendarWeek
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CampSchedule
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerProject
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_open
import lagerplaner.composeapp.generated.resources.camp_settled
import lagerplaner.composeapp.generated.resources.camps_month_empty
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.months
import lagerplaner.composeapp.generated.resources.weekdays
import lagerplaner.composeapp.generated.resources.year_next
import lagerplaner.composeapp.generated.resources.year_previous
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

private val BarHeight = 28.dp

/** A month touches at most this many weeks. */
private const val MAX_WEEKS = 6

/** Drafts are dashed everywhere, settled camps are filled. */
internal fun Modifier.dashedBorder(color: Color): Modifier =
    drawBehind {
        val stroke = 1.5.dp.toPx()
        drawRoundRect(
            color = color,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            cornerRadius = CornerRadius(size.height / 2),
            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
        )
    }

/** A camp that won't happen steps back behind the others. */
internal val CampStatus.color: Color
    @Composable get() =
        if (this == CampStatus.DECLINED) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary

// The date picker ends here too.
private val LastMonth = LocalDate(2100, 12, 1)

/**
 * A year at a glance, and the camps of one month as bars; a swipe turns to the next month.
 * It goes back as far as there are camps. [listMonth] repeats the month's camps below as larger targets.
 */
@Composable
internal fun CampCalendar(
    camps: List<PlannerProject>,
    today: LocalDate,
    onOpen: (id: String) -> Unit,
    listMonth: Boolean,
    crew: List<CrewMember> = emptyList(),
) {
    val people = remember(camps, crew) { calendarPeople(camps, crew) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    val person = people.firstOrNull { it.id == personId }
    val firstMonth = remember(camps, today) { CampSchedule.firstMonth(camps, today) }
    // Opens where the next camp is, not on an empty month. In months since year 0, as pages shift with the oldest camp.
    var shown by rememberSaveable { mutableStateOf((CampSchedule.overview(camps, today).next?.startDate ?: today).monthNumber()) }
    val pager =
        key(firstMonth) {
            rememberPagerState(initialPage = (shown - firstMonth.monthNumber()).coerceAtLeast(0)) {
                (LastMonth.monthNumber() - firstMonth.monthNumber()).coerceAtLeast(0) + 1
            }
        }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { shown = firstMonth.monthNumber() + it } }
    val scope = rememberCoroutineScope()
    val goTo = { month: LocalDate ->
        scope.launch { pager.animateScrollToPage((month.monthNumber() - firstMonth.monthNumber()).coerceIn(0, pager.pageCount - 1)) }
        Unit
    }
    val month = firstMonth.plus(pager.targetPage, DateTimeUnit.MONTH)
    val monthNames = stringArrayResource(Res.array.months)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { goTo(month.minus(1, DateTimeUnit.YEAR)) }, enabled = month.year > firstMonth.year) {
                Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.year_previous), Modifier.rotate(180f))
            }
            Text(
                month.year.toString(),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { goTo(month.plus(1, DateTimeUnit.YEAR)) }, enabled = month.year < LastMonth.year) {
                Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.year_next))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (row in (1..12).chunked(if (listMonth) 6 else 12)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { m ->
                        val first = LocalDate(month.year, m, 1)
                        MonthButton(
                            name = monthNames.name(first),
                            camps = CampSchedule.inMonth(camps, first).filter { person == null || person.isAt(it) },
                            selected = first == month,
                            enabled = first >= firstMonth,
                            onClick = { goTo(first) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            // Level with the title of the month, which turns with the page.
            if (people.isNotEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp, end = 6.dp).zIndex(1f), contentAlignment = Alignment.TopEnd) {
                    PersonPicker(people, person, onPick = { personId = it })
                }
            }
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 16.dp)) {
                // All months are as high as six weeks. One with even more camps makes the content below glide, not jump.
                HorizontalPager(pager, modifier = Modifier.animateContentSize(), verticalAlignment = Alignment.Top) { page ->
                    val shownMonth = firstMonth.plus(page, DateTimeUnit.MONTH)
                    MonthPage(camps, shownMonth, today, onOpen, person, minWeekHeight = if (listMonth) 60.dp else 92.dp)
                }
                Legend()
            }
        }
        if (listMonth) {
            AnimatedContent(month, transitionSpec = { Motion.step(forward = targetState > initialState) }) { listed ->
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MonthList(CampSchedule.inMonth(camps, listed), person, onOpen)
                }
            }
        }
    }
}

private fun LocalDate.monthNumber() = year * 12 + month.ordinal

@Composable
private fun MonthPage(
    camps: List<PlannerProject>,
    firstOfMonth: LocalDate,
    today: LocalDate,
    onOpen: (id: String) -> Unit,
    person: CalendarPerson?,
    minWeekHeight: Dp,
) {
    Column {
        Text(
            "${stringArrayResource(Res.array.months).name(firstOfMonth)} ${firstOfMonth.year}",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 8.dp, bottom = 10.dp),
        )
        Row(modifier = Modifier.padding(bottom = 4.dp)) {
            stringArrayResource(Res.array.weekdays).forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // Shorter months spread their weeks, so nothing below moves when the month turns.
        Column(
            modifier = Modifier.heightIn(min = minWeekHeight * MAX_WEEKS + DividerDefaults.Thickness * (MAX_WEEKS + 1)),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            CampSchedule.weeks(camps, firstOfMonth).forEach { week ->
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Week(week, firstOfMonth.month.ordinal + 1, today, onOpen, person, minHeight = minWeekHeight)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun MonthButton(
    name: String,
    camps: List<PlannerProject>,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier =
            modifier.height(48.dp).alpha(if (enabled) 1f else 0.38f).semantics {
                this.selected = selected
                contentDescription = name
            },
        shape = MaterialTheme.shapes.extraSmall,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(name.take(3), style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Row(modifier = Modifier.height(9.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                // Four dots are "many"; more don't fit a phone.
                camps.take(4).forEach { Dot(it) }
            }
        }
    }
}

@Composable
private fun Dot(camp: PlannerProject) {
    val color = camp.status.color
    Box(
        Modifier
            .size(
                7.dp,
            ).then(if (camp.isDraft) Modifier.border(1.5.dp, color, CircleShape) else Modifier.background(color, CircleShape)),
    )
}

@Composable
private fun Week(
    week: CalendarWeek,
    month: Int,
    today: LocalDate,
    onOpen: (id: String) -> Unit,
    person: CalendarPerson?,
    minHeight: Dp,
) {
    Column(modifier = Modifier.heightIn(min = minHeight).padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row {
            for (i in 0..6) {
                val day = week.monday.plus(i, DateTimeUnit.DAY)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(
                        day.day.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            when {
                                day == today -> MaterialTheme.colorScheme.onSecondaryContainer
                                day.month.ordinal + 1 == month -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.outline
                            },
                        modifier =
                            Modifier
                                .background(
                                    if (day == today) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        Color.Transparent
                                    },
                                    CircleShape,
                                ).padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }
        }
        week.bars.groupBy { it.lane }.toList().sortedBy { it.first }.forEach { (_, bars) ->
            Row(modifier = Modifier.height(BarHeight)) {
                var column = 0
                bars.forEach { bar ->
                    if (bar.firstColumn > column) Spacer(Modifier.weight((bar.firstColumn - column).toFloat()))
                    Bar(bar, person, { onOpen(bar.camp.id) }, Modifier.weight((bar.lastColumn - bar.firstColumn + 1).toFloat()))
                    column = bar.lastColumn + 1
                }
                if (column < 7) Spacer(Modifier.weight((7 - column).toFloat()))
            }
        }
    }
}

@Composable
private fun Bar(
    bar: CalendarBar,
    person: CalendarPerson?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val left = if (bar.begins) BarHeight / 2 else 0.dp
    val right = if (bar.ends) BarHeight / 2 else 0.dp
    val shape = RoundedCornerShape(topStart = left, bottomStart = left, topEnd = right, bottomEnd = right)
    val away = person != null && !person.isAt(bar.camp)
    val color = if (away) MaterialTheme.colorScheme.outline else bar.camp.status.color
    val dashed = away || bar.camp.isDraft
    val count = CampPeople.coming(bar.camp).size
    Row(
        modifier =
            modifier
                .padding(horizontal = 1.dp)
                .height(BarHeight)
                .clip(shape)
                .clickable(onClick = onClick)
                .then(if (dashed) Modifier.dashedBorder(color) else Modifier.background(color))
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            bar.camp.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (dashed) color else MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        // A bar of one day is too short for more than the name.
        if (count > 0 && bar.ends && bar.lastColumn > bar.firstColumn) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = if (dashed) color else MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun Legend() {
    val color = MaterialTheme.colorScheme.primary
    val declined = CampStatus.DECLINED
    // Wraps on narrow phones, but never inside an entry.
    FlowRow(
        modifier = Modifier.padding(start = 8.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        listOf(
            Res.string.camp_settled to Modifier.background(color, CircleShape),
            Res.string.camp_open to Modifier.dashedBorder(color),
            declined.label to Modifier.dashedBorder(declined.color),
        ).forEach { (label, look) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(width = 20.dp, height = 11.dp).then(look))
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MonthList(
    camps: List<PlannerProject>,
    person: CalendarPerson?,
    onOpen: (id: String) -> Unit,
) {
    if (camps.isEmpty()) {
        Text(
            stringResource(Res.string.camps_month_empty),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
    camps.forEach { camp ->
        Surface(
            onClick = { onOpen(camp.id) },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp)) {
                Text(camp.name, style = MaterialTheme.typography.titleSmall)
                Text(campDates(camp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CampPeopleLines(camp, person)
            }
        }
    }
}
