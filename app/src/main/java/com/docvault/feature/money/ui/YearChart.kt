package com.docvault.feature.money.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.Dimens
import com.docvault.core.designsystem.tabularNumbers
import com.docvault.feature.money.domain.MoneyReports
import com.docvault.feature.money.domain.MonthBar
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private val ChartHeight = 140.dp
private val BarWidth = 8.dp

/**
 * The colors of In and Out, checked for color-blind readers on both backgrounds. Not the theme's:
 * wallpaper colors would undo that. Red, orange and yellow stay for what is urgent.
 */
private data class ChartColors(val moneyIn: Color, val moneyOut: Color)

private val LightChartColors = ChartColors(moneyIn = Color(0xFF00A37F), moneyOut = Color(0xFF1D4ED8))
private val DarkChartColors = ChartColors(moneyIn = Color(0xFF12B5A0), moneyOut = Color(0xFF4F86E8))

/**
 * In and Out of each month of a year as a pair of bars. Tap a month for its numbers under the chart, and
 * from there to its report.
 * @param months the twelve months; at least one has income or spending.
 */
@Composable
fun YearChart(months: List<MonthBar>, today: LocalDate, currencyCode: String, onOpenMonth: (YearMonth) -> Unit, modifier: Modifier = Modifier) {
    val colors = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) DarkChartColors else LightChartColors
    val top = MoneyReports.chartTop(months.maxOf { maxOf(it.incomeMinor, it.expenseMinor) })
    var selected by rememberSaveable(months.first().month.year) {
        mutableIntStateOf(months.indexOfLast { it.incomeMinor > 0 || it.expenseMinor > 0 }.coerceAtLeast(0))
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.space16)) {
            LegendEntry(stringResource(R.string.money_in), colors.moneyIn)
            LegendEntry(stringResource(R.string.money_out), colors.moneyOut)
        }
        // The value of the top line; each month says its own numbers.
        Text(
            MoneyText.amount(top, currencyCode),
            style = MaterialTheme.typography.labelSmall.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Dimens.space4).clearAndSetSemantics {},
        )
        Box {
            Column(Modifier.fillMaxWidth().height(ChartHeight), verticalArrangement = Arrangement.SpaceBetween) {
                repeat(3) { HorizontalDivider(thickness = Dimens.hairline, color = MaterialTheme.colorScheme.outlineVariant) }
            }
            Row(Modifier.fillMaxWidth()) {
                months.forEachIndexed { index, bar ->
                    MonthColumn(
                        bar = bar,
                        top = top,
                        colors = colors,
                        currencyCode = currencyCode,
                        selected = index == selected,
                        enabled = bar.month <= YearMonth.from(today),
                        onClick = { selected = index },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        SelectedMonth(months[selected], currencyCode, onOpenMonth)
    }
}

@Composable
private fun LegendEntry(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Dimens.space8)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MonthColumn(
    bar: MonthBar,
    top: Long,
    colors: ChartColors,
    currencyCode: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spoken = stringResource(
        R.string.report_month_spoken,
        MoneyText.month(bar.month),
        MoneyText.amount(bar.incomeMinor, currencyCode),
        MoneyText.amount(bar.expenseMinor, currencyCode),
    )
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent)
            .selectable(selected = selected, enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.height(ChartHeight), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
            Bar(bar.incomeMinor, top, colors.moneyIn)
            Bar(bar.expenseMinor, top, colors.moneyOut)
        }
        Text(
            bar.month.month.getDisplayName(TextStyle.NARROW_STANDALONE, Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(vertical = Dimens.space8).clearAndSetSemantics {},
        )
    }
}

/** An amount too small for the scale still shows as a sliver; 0 shows nothing. */
@Composable
private fun Bar(minor: Long, top: Long, color: Color) {
    Box(
        Modifier
            .width(BarWidth)
            .then(if (minor > 0) Modifier.heightIn(min = 2.dp).fillMaxHeight(minor.toFloat() / top) else Modifier.height(0.dp))
            .background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
    )
}

@Composable
private fun SelectedMonth(bar: MonthBar, currencyCode: String, onOpenMonth: (YearMonth) -> Unit) {
    val amounts = stringResource(
        R.string.report_month_amounts,
        MoneyText.amount(bar.incomeMinor, currencyCode),
        MoneyText.amount(bar.expenseMinor, currencyCode),
    )
    val texts: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier.semantics(mergeDescendants = true) {}) {
            Text(MoneyText.month(bar.month), style = MaterialTheme.typography.bodyMedium)
            Text(amounts, style = MaterialTheme.typography.bodySmall.tabularNumbers(), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val open: @Composable () -> Unit = {
        TextButton(onClick = { onOpenMonth(bar.month) }) { Text(stringResource(R.string.report_open_month, MoneyText.monthName(bar.month))) }
    }
    if (LocalDensity.current.fontScale >= STACKED_FONT_SCALE) {
        Column(Modifier.fillMaxWidth()) {
            texts(Modifier)
            open()
        }
    } else {
        Row(Modifier.fillMaxWidth().heightIn(min = Dimens.minTouchTarget), verticalAlignment = Alignment.CenterVertically) {
            texts(Modifier.weight(1f))
            open()
        }
    }
}
