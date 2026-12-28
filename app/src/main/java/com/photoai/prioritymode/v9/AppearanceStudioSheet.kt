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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceStudioScreen(
    config: AppearanceConfig,
    onUpdate: (AppearanceConfig) -> Unit,
    onClose: () -> Unit
) {
    val c = LocalPmColors.current
    var hexInput by remember(config.accentArgb) {
        mutableStateOf(String.format("#%06X", config.accentArgb and 0xFFFFFFL))
    }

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
                Text("APPEARANCE STUDIO", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp, color = c.muted)
                Text("Customize Everything", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.text)
            }
            IconButton(onClick = {
                val p = AppearanceCatalog.presets[Random.nextInt(AppearanceCatalog.presets.size)]
                val a = AppearanceCatalog.accents[Random.nextInt(AppearanceCatalog.accents.size)]
                val d = DialStyle.entries[Random.nextInt(DialStyle.entries.size)]
                val cs = CardStyle.entries[Random.nextInt(CardStyle.entries.size)]
                val h = HeaderStyle.entries[Random.nextInt(HeaderStyle.entries.size)]
                val f = FontStyle.entries[Random.nextInt(FontStyle.entries.size)]
                onUpdate(config.copy(presetId = p.id, accentArgb = a.argb, dialStyle = d, cardStyle = cs, headerStyle = h, fontStyle = f))
            }) { Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = c.text) }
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
                    Text("LIVE PREVIEW · ${config.preset.name.uppercase()}", fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = c.muted)
                    Spacer(Modifier.height(8.dp))
                    FocusDial(
                        timeText = "25:00",
                        subtitle = "${config.fontStyle.label} · ${config.cardStyle.label}",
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
                                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accent else Color(preset.border)),
                                    onClick = { onUpdate(config.withPreset(preset)) }
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(16.dp).clip(CircleShape).background(Color(preset.surface)).border(1.dp, Color(preset.border), CircleShape))
                                            Spacer(Modifier.width(6.dp))
                                            Box(Modifier.size(12.dp).clip(CircleShape).background(Color(preset.defaultAccent)))
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(preset.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(preset.text))
                                        Text(preset.tag, fontSize = 11.sp, color = Color(preset.muted))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Accent Color + Custom Hex Input
            item {
                SectionLabel("ACCENT COLOR & CUSTOM HEX")
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppearanceCatalog.accents.forEach { sw ->
                        val active = config.accentArgb == sw.argb
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) c.surfaceSoft else c.surface,
                            border = BorderStroke(if (active) 2.dp else 1.dp, if (active) c.accent else c.border),
                            onClick = { onUpdate(config.copy(accentArgb = sw.argb)) }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(14.dp).clip(CircleShape).background(Color(sw.argb)).border(1.dp, c.border, CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text(sw.name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = c.text)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { hexInput = it },
                        label = { Text("Custom #RRGGBB") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = c.accent, unfocusedBorderColor = c.border, focusedTextColor = c.text, unfocusedTextColor = c.text)
                    )
                    Button(
                        onClick = {
                            AppearanceCatalog.parseHexColor(hexInput)?.let { onUpdate(config.copy(accentArgb = it)) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                    ) { Text("Apply", fontWeight = FontWeight.Bold) }
                }
            }

            // Typography & Currency
            item {
                SectionLabel("TYPOGRAPHY")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FontStyle.entries.forEach { fs ->
                        ChoicePill(fs.label, config.fontStyle == fs, Modifier.weight(1f)) {
                            onUpdate(config.copy(fontStyle = fs))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionLabel("CURRENCY SYMBOL")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CURRENCY_OPTIONS.forEach { sym ->
                        ChoicePill(sym, config.safeCurrency == sym, Modifier.weight(1f)) {
                            onUpdate(config.copy(currencySymbol = sym))
                        }
                    }
                }
            }

            // Dial, Card, Header
            item {
                SectionLabel("FOCUS DIAL STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DialStyle.entries.forEach { ds ->
                        ChoicePill(ds.label, config.dialStyle == ds, Modifier.weight(1f)) {
                            onUpdate(config.copy(dialStyle = ds))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionLabel("CARD & SURFACE STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardStyle.entries.forEach { cs ->
                        ChoicePill(cs.label, config.cardStyle == cs, Modifier.weight(1f)) {
                            onUpdate(config.copy(cardStyle = cs))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                SectionLabel("HOME HEADER STYLE")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeaderStyle.entries.forEach { hs ->
                        ChoicePill(hs.label, config.headerStyle == hs, Modifier.weight(1f)) {
                            onUpdate(config.copy(headerStyle = hs))
                        }
                    }
                }
            }

            // Corner Roundness
            item {
                PmCard(padding = PaddingValues(16.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Corner roundness", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("${config.clampedRadiusDp} dp", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = c.accent)
                    }
                    Slider(
                        value = config.clampedRadiusDp.toFloat(),
                        onValueChange = { onUpdate(config.copy(cornerRadiusDp = it.toInt())) },
                        valueRange = 4f..28f,
                        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.border)
                    )
                }
            }

            // Smart Behavior Toggles
            item {
                SectionLabel("SMART APPEARANCE & FEEL")
                Spacer(Modifier.height(8.dp))
                PmCard(padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    ModuleToggleRow("Monochrome dock & drawer icons", config.monoIcons) { onUpdate(config.copy(monoIcons = it)) }
                    ModuleToggleRow("Hide Money balances (privacy)", config.hideBalances) { onUpdate(config.copy(hideBalances = it)) }
                    ModuleToggleRow("Auto-switch theme by Focus mode", config.autoThemeByMode) { onUpdate(config.copy(autoThemeByMode = it)) }
                    ModuleToggleRow("Follow system Light / Dark", config.followSystemDark) { onUpdate(config.copy(followSystemDark = it)) }
                    ModuleToggleRow("Tactile haptic feedback", config.hapticsEnabled) { onUpdate(config.copy(hapticsEnabled = it)) }
                }
            }

            // Reorderable Home Modules + Toggles
            item {
                SectionLabel("HOME MODULES & ORDER")
                Spacer(Modifier.height(8.dp))
                PmCard(padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                    val order = config.normalizedModuleOrder
                    val labels = mapOf(
                        "focus" to "Focus dial widget",
                        "metrics" to "Money & streak strip",
                        "tasks" to "Today's priority tasks",
                        "habits" to "Habit check-off pills",
                        "dock" to "Essential app dock"
                    )
                    order.forEachIndexed { idx, key ->
                        val checked = when (key) {
                            "focus" -> config.showFocus
                            "metrics" -> config.showMetrics
                            "tasks" -> config.showTasks
                            "habits" -> config.showHabits
                            else -> config.showDock
                        }
                        val onToggle: (Boolean) -> Unit = { v ->
                            onUpdate(
                                when (key) {
                                    "focus" -> config.copy(showFocus = v)
                                    "metrics" -> config.copy(showMetrics = v)
                                    "tasks" -> config.copy(showTasks = v)
                                    "habits" -> config.copy(showHabits = v)
                                    else -> config.copy(showDock = v)
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onUpdate(config.moveModule(key, -1)) }, enabled = idx > 0, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (idx > 0) c.text else c.border, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { onUpdate(config.moveModule(key, 1)) }, enabled = idx < order.lastIndex, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (idx < order.lastIndex) c.text else c.border, modifier = Modifier.size(16.dp))
                            }
                            Text(labels[key] ?: key, fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f).padding(start = 6.dp))
                            Switch(
                                checked = checked,
                                onCheckedChange = onToggle,
                                colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent, uncheckedTrackColor = c.surfaceSoft, uncheckedBorderColor = c.border)
                            )
                        }
                    }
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
        Box(modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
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
        modifier = Modifier.fillMaxWidth().clickable { onToggle(!checked) }.padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedThumbColor = c.onAccent, checkedTrackColor = c.accent, uncheckedTrackColor = c.surfaceSoft, uncheckedBorderColor = c.border)
        )
    }
}
