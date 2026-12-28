package com.photoai.prioritymode.v9

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AppearanceStudioScreen(
    config: AppearanceConfig,
    onUpdate: (AppearanceConfig) -> Unit,
    onClose: () -> Unit
) {
    val c = LocalPmColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "APPEARANCE STUDIO",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = c.muted
                )
                Text(
                    "Customize Priority Mode",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text
                )
            }
            IconButton(onClick = {
                val p = AppearanceCatalog.presets[Random.nextInt(AppearanceCatalog.presets.size)]
                val a = AppearanceCatalog.accents[Random.nextInt(AppearanceCatalog.accents.size)]
                val d = DialStyle.entries[Random.nextInt(DialStyle.entries.size)]
                val cs = CardStyle.entries[Random.nextInt(CardStyle.entries.size)]
                val h = HeaderStyle.entries[Random.nextInt(HeaderStyle.entries.size)]
                onUpdate(config.copy(presetId = p.id, accentArgb = a.argb, dialStyle = d, cardStyle = cs, headerStyle = h))
            }) {
                Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle look", tint = c.text)
            }
            IconButton(onClick = { onUpdate(AppearanceConfig()) }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset", tint = c.text)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = c.text)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live miniature preview
            item {
                PmCard(softTint = true, padding = PaddingValues(16.dp)) {
                    Text(
                        "LIVE PREVIEW",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = c.muted
                    )
                    Spacer(Modifier.height(8.dp))
                    FocusDial(
                        timeText = "25:00",
                        subtitle = config.preset.name,
                        progressFraction = 0.72f,
                        active = false,
                        style = config.dialStyle,
                        diameter = 128.dp,
                        primaryLabel = "Try Look",
                        onPrimaryClick = {}
                    )
                }
            }

            // 8 Theme Presets
            item {
                SectionLabel("THEME PRESETS · 8 CURATED")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceCatalog.presets.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { preset ->
                                val selected = config.presetId == preset.id
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(preset.bg),
                                    border = BorderStroke(
                                        if (selected) 2.dp else 1.dp,
                                        if (selected) c.accent else Color(preset.border)
                                    ),
                                    onClick = { onUpdate(config.withPreset(preset)) }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(preset.surface))
                                                    .border(1.dp, Color(preset.border), CircleShape)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(preset.defaultAccent))
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            preset.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(preset.text)
                                        )
                                        Text(
                                            preset.tag,
                                            fontSize = 11.sp,
                                            color = Color(preset.muted)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Accent Color
            item {
                SectionLabel("ACCENT COLOR")
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppearanceCatalog.accents.forEach { sw ->
                        val active = config.accentArgb == sw.argb
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) c.surfaceSoft else c.surface,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) c.accent else c.border),
                            onClick = { onUpdate(config.copy(accentArgb = sw.argb)) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(sw.argb))
                                        .border(1.dp, c.border, CircleShape)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(sw.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.text)
                            }
                        }
                    }
                }
            }

            // Dial Style
            item {
                SectionLabel("FOCUS DIAL STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialStyle.entries.forEach { ds ->
                        val active = config.dialStyle == ds
                        ChoicePill(
                            label = ds.label,
                            active = active,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdate(config.copy(dialStyle = ds)) }
                        )
                    }
                }
            }

            // Card Style
            item {
                SectionLabel("CARD & SURFACE STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardStyle.entries.forEach { cs ->
                        ChoicePill(
                            label = cs.label,
                            active = config.cardStyle == cs,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdate(config.copy(cardStyle = cs)) }
                        )
                    }
                }
            }

            // Header Style
            item {
                SectionLabel("HOME HEADER STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderStyle.entries.forEach { hs ->
                        ChoicePill(
                            label = hs.label,
                            active = config.headerStyle == hs,
                            modifier = Modifier.weight(1f),
                            onClick = { onUpdate(config.copy(headerStyle = hs)) }
                        )
                    }
                }
            }

            // Corner Roundness
            item {
                PmCard(padding = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Corner roundness", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("${config.clampedRadiusDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.accent)
                    }
                    Slider(
                        value = config.clampedRadiusDp.toFloat(),
                        onValueChange = { onUpdate(config.copy(cornerRadiusDp = it.toInt())) },
                        valueRange = 4f..28f,
                        colors = SliderDefaults.colors(
                            thumbColor = c.accent,
                            activeTrackColor = c.accent,
                            inactiveTrackColor = c.border
                        )
                    )
                }
            }

            // Home Modules
            item {
                SectionLabel("HOME MODULES")
                Spacer(Modifier.height(8.dp))
                PmCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    ModuleToggleRow("Focus dial widget", config.showFocus) { onUpdate(config.copy(showFocus = it)) }
                    ModuleToggleRow("Today's priority tasks", config.showTasks) { onUpdate(config.copy(showTasks = it)) }
                    ModuleToggleRow("Money & streak strip", config.showMetrics) { onUpdate(config.copy(showMetrics = it)) }
                    ModuleToggleRow("Habit check-off pills", config.showHabits) { onUpdate(config.copy(showHabits = it)) }
                    ModuleToggleRow("Essential app dock", config.showDock) { onUpdate(config.copy(showDock = it)) }
                }
            }
        }
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp,
        color = LocalPmColors.current.muted
    )
}

@Composable
internal fun ChoicePill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val c = LocalPmColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (active) c.accent else c.surface,
        border = BorderStroke(1.dp, if (active) c.accent else c.border),
        onClick = onClick
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.substringBefore(" "),
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) c.onAccent else c.text,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ModuleToggleRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    val c = LocalPmColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp, color = c.text)
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.onAccent,
                checkedTrackColor = c.accent,
                uncheckedTrackColor = c.surfaceSoft,
                uncheckedBorderColor = c.border
            )
        )
    }
}
