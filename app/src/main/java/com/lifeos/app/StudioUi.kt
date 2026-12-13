@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.lifeos.app

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Building blocks of the approved design. Sizes follow the design's build notes:
// buttons 48 dp (small 40), chips 38, icon tiles 40 with a 20 dp icon, card padding 16.

private val ButtonShape = RoundedCornerShape(14.dp)
private fun buttonPadding(small: Boolean) = PaddingValues(horizontal = 16.dp, vertical = if (small) 8.dp else 12.dp)
private fun Modifier.buttonHeight(small: Boolean) = defaultMinSize(minHeight = if (small) 40.dp else 48.dp)

@Composable internal fun StudioButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, modifier = modifier.buttonHeight(small), enabled = enabled, shape = ButtonShape,
        contentPadding = buttonPadding(small), content = content)
}

@Composable internal fun StudioSecondary(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, modifier = modifier.buttonHeight(small), enabled = enabled, shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer),
        contentPadding = buttonPadding(small), content = content)
}

/** The apricot button: for the one action that moves money or needs you now. */
@Composable internal fun StudioAccent(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false, content: @Composable RowScope.() -> Unit) {
    Button(onClick = onClick, modifier = modifier.buttonHeight(small), enabled = enabled, shape = ButtonShape,
        colors = ButtonDefaults.buttonColors(containerColor = Life.tones.gold, contentColor = Life.tones.onGold),
        contentPadding = buttonPadding(small), content = content)
}

@Composable internal fun StudioOutline(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, small: Boolean = false, content: @Composable RowScope.() -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.buttonHeight(small), enabled = enabled, shape = ButtonShape,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        contentPadding = buttonPadding(small), content = content)
}

@Composable internal fun StudioChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, count: Int = 0) {
    FilterChip(selected = selected, onClick = onClick, label = label, modifier = modifier.heightIn(min = 38.dp), enabled = enabled,
        shape = RoundedCornerShape(19.dp),
        trailingIcon = if (count > 0) { { CountBadge(count, onAccent = selected) } } else null,
        border = FilterChipDefaults.filterChipBorder(enabled = enabled, selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant, selectedBorderColor = Color.Transparent),
        colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary))
}

/** The rose count used on the Tasks tab, the Shared chip and the Captured chip. */
@Composable internal fun CountBadge(count: Int, modifier: Modifier = Modifier, onAccent: Boolean = false) {
    val text = if (count > 99) "99+" else count.toString()
    Box(modifier.defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
        .background(if (onAccent) MaterialTheme.colorScheme.onPrimary else Life.tones.lotus, CircleShape)
        .padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelSmall,
            color = if (onAccent) MaterialTheme.colorScheme.primary else Life.tones.onLotus, maxLines = 1)
    }
}

@Composable private fun cardBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable internal fun StudioCard(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(20.dp),
    colors: CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border: BorderStroke? = cardBorder(), content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = modifier, shape = shape, colors = colors, border = border, elevation = CardDefaults.cardElevation(0.dp), content = content)
}

@Composable internal fun StudioCard(onClick: () -> Unit, modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(20.dp),
    colors: CardColors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border: BorderStroke? = cardBorder(), enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Card(onClick = onClick, modifier = modifier, enabled = enabled, shape = shape, colors = colors, border = border,
        elevation = CardDefaults.cardElevation(0.dp), content = content)
}

@Composable internal fun StudioIcon(id: Int, modifier: Modifier = Modifier, size: Int = 40, tone: Tone = Tone.PRIMARY) {
    Box(modifier.size(size.dp).background(tone.soft(), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
        Icon(painterResource(id), contentDescription = null, tint = tone.ink(), modifier = Modifier.size((size / 2).dp))
    }
}

/** Amounts in rows: Gabarito with tabular figures, at row-title size. */
internal val MoneyText: TextStyle
    @Composable get() = MoneyStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize, lineHeight = MaterialTheme.typography.titleMedium.lineHeight)

@Composable internal fun StudioRow(title: String, detail: String, value: String = "", icon: Int = R.drawable.nav_wallet, modifier: Modifier = Modifier,
    tone: Tone = Tone.PRIMARY, valueColor: Color = Color.Unspecified) {
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        StudioIcon(icon, tone = tone)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value.isNotEmpty()) Text(value, style = MoneyText,
            color = if (valueColor == Color.Unspecified) MaterialTheme.colorScheme.onSurface else valueColor)
    }
}

@Composable internal fun StudioSection(title: String, action: String = "", onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
        if (action.isNotEmpty() && onClick != null)
            TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) { Text(action, style = MaterialTheme.typography.labelLarge) }
    }
}

/** The violet-to-rose colour card for the month's money on Home and Finance. Its content is white. */
@Composable internal fun StudioHero(content: @Composable ColumnScope.() -> Unit) {
    val t = Life.tones
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(t.heroStart, t.heroMid, t.heroEnd)))) {
        CompositionLocalProvider(LocalContentColor provides t.onHero) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}

/** A soft apricot strip that asks for one action, such as reviewing captured payments. */
@Composable internal fun StudioBanner(title: String, detail: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val t = Life.tones
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(t.goldSoft).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = t.goldText)
            if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.bodySmall, color = t.goldText)
        }
        StudioAccent(onClick = onClick, enabled = enabled, small = true) { Text(action) }
    }
}

@Composable internal fun StudioTag(text: String, tone: Tone = Tone.PRIMARY, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(tone.soft()).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = tone.ink(), maxLines = 1)
    }
}

@Composable internal fun StudioProgress(progress: Float, modifier: Modifier = Modifier, tone: Tone = Tone.PRIMARY) {
    val color = tone.solid()
    val track = Life.tones.track
    val value = progress.coerceIn(0f, 1f)
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (value > 0f) drawRoundRect(color, size = Size(size.width * value, size.height), cornerRadius = r)
    }
}

@Composable internal fun StudioTimerRing(clock: String, caption: String, progress: Float, tone: Tone = Tone.GOLD) {
    val color = tone.solid()
    val track = Life.tones.track
    Box(Modifier.size(210.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clock, style = MaterialTheme.typography.displayLarge)
            Text(caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

internal data class RingValue(val label: String, val detail: String, val progress: Float, val tone: Tone)

/** True when the phone has animations turned off, so the Home rings appear without drawing in. */
@Composable internal fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** Concentric rings, outermost first (150 dp, stroke 11). They draw in once over 600 ms. */
@Composable internal fun LifeRings(rings: List<RingValue>, modifier: Modifier = Modifier, diameter: Dp = 150.dp) {
    val reduced = rememberReducedMotion()
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { if (!reduced) reveal.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    val colors = rings.map { it.tone.solid() }
    val track = Life.tones.track
    val description = "Today: " + rings.joinToString(", ") { it.label + " " + it.detail }
    Canvas(modifier.size(diameter).semantics { contentDescription = description }) {
        val stroke = 11.dp.toPx()
        val gap = 7.dp.toPx()
        rings.forEachIndexed { i, ring ->
            val inset = stroke / 2 + i * (stroke + gap)
            val d = size.minDimension - inset * 2
            if (d <= 0f) return@forEachIndexed
            val topLeft = Offset(inset, inset)
            val arc = Size(d, d)
            drawArc(track, 0f, 360f, false, topLeft = topLeft, size = arc, style = Stroke(stroke))
            val sweep = 360f * ring.progress.coerceIn(0f, 1f) * reveal.value
            if (sweep > 0f) drawArc(colors[i], -90f, sweep, false, topLeft = topLeft, size = arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}

private val DateLabel = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Formats an ISO date ("2026-12-16") for display, or returns it unchanged if it can't be read. */
internal fun displayDate(iso: String?): String =
    iso?.let { runCatching { LocalDate.parse(it).format(DateLabel) }.getOrDefault(it) } ?: ""

/**
 * A date chosen from Material's date picker instead of typed as YYYY-MM-DD.
 * [value] and [onChange] use ISO dates ("2026-12-16"); an empty string means no date.
 */
@Composable internal fun DateField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, optional: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    val parsed = remember(value) { runCatching { LocalDate.parse(value) }.getOrNull() }
    val interaction = remember { MutableInteractionSource() }
    val canOpen by rememberUpdatedState(enabled)
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Release && canOpen) open = true }
    }
    OutlinedTextField(value = parsed?.format(DateLabel) ?: "", onValueChange = {}, readOnly = true, enabled = enabled, singleLine = true,
        label = { Text(label) }, placeholder = { Text(if (optional) "No date" else "Pick a date") },
        trailingIcon = if (optional && parsed != null) { { TextButton(onClick = { onChange("") }, enabled = enabled) { Text("Clear") } } } else null,
        interactionSource = interaction, modifier = modifier.fillMaxWidth())
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (parsed ?: LocalDate.now()).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(onDismissRequest = { open = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { onChange(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString()) }
                    open = false
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }) {
            DatePicker(state = state)
        }
    }
}
