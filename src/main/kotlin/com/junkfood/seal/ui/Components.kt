package com.junkfood.seal.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.junkfood.seal.util.DARK_THEME_VALUE
import com.junkfood.seal.util.DYNAMIC_COLOR
import com.junkfood.seal.util.HIGH_CONTRAST
import com.junkfood.seal.util.PALETTE_STYLE
import com.junkfood.seal.util.Prefs
import com.junkfood.seal.util.THEME_COLOR
import com.junkfood.seal.util.THEME_DARK
import com.junkfood.seal.util.THEME_SYSTEM
import com.junkfood.seal.util.UI_SCALE
import com.junkfood.seal.util.str
import com.kyant.monet.LocalTonalPalettes
import com.kyant.monet.PaletteStyle
import com.kyant.monet.TonalPalettes.Companion.toTonalPalettes
import com.kyant.monet.dynamicColorScheme

/** True inside the portrait layout, where shared rows and headers take Android's sizes. */
val LocalPhone = staticCompositionLocalOf { false }

val paletteStyles = listOf(
    PaletteStyle.TonalSpot, PaletteStyle.Spritz, PaletteStyle.FruitSalad,
    PaletteStyle.Vibrant, PaletteStyle.Monochrome
)

/** Seal's theme. "Dynamic color" follows the Windows accent colour instead of the Android wallpaper. */
@Composable
fun SealTheme(scale: Int = Prefs.int(UI_SCALE), content: @Composable () -> Unit) {
    val dark = when (Prefs.int(DARK_THEME_VALUE)) {
        THEME_SYSTEM -> isSystemInDarkTheme()
        THEME_DARK -> true
        else -> false
    }
    val accent = remember { Windows.accentColor() }
    val seed = accent?.takeIf { Prefs.bool(DYNAMIC_COLOR) } ?: Prefs.int(THEME_COLOR)
    val style = paletteStyles.getOrElse(Prefs.int(PALETTE_STYLE)) { PaletteStyle.TonalSpot }
    val palettes = remember(seed, style) { Color(seed).toTonalPalettes(style) }
    val density = LocalDensity.current
    val scaled = Density(density.density * scale.coerceIn(50, 300) / 100f, density.fontScale)
    CompositionLocalProvider(LocalTonalPalettes provides palettes, LocalDensity provides scaled) {
        val scheme = dynamicColorScheme(!dark).let {
            if (dark && Prefs.bool(HIGH_CONTRAST)) it.copy(surface = Color.Black, background = Color.Black) else it
        }
        MaterialTheme(colorScheme = scheme) {
            Surface(color = MaterialTheme.colorScheme.background, content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(onClick = onClick, enabled = enabled) { Icon(icon, contentDescription = label) }
    }
}

@Composable
fun Thumbnail(url: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.small)) {
        Surface(Modifier.matchParentSize(), color = MaterialTheme.colorScheme.surfaceVariant) {}
        if (url.isNotEmpty()) AsyncImage(
            model = url, contentDescription = null,
            modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun PageHeader(title: String, navigation: (@Composable () -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (navigation == null) 24.dp else 12.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        navigation?.invoke()
        Text(
            title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = if (LocalPhone.current) MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp) else MaterialTheme.typography.headlineMedium
        )
        actions()
    }
}

@Composable
fun ErrorCard(title: String, report: String, onDismiss: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.large) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Error, null, tint = MaterialTheme.colorScheme.error)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            SelectionContainer(Modifier.padding(vertical = 12.dp)) {
                Text(report, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), maxLines = 12)
            }
            Row(Modifier.align(Alignment.End)) {
                val colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer)
                TextButton(onClick = { Windows.copy(report) }, colors = colors) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                    Text(str("copy_error_report"), Modifier.padding(start = 8.dp))
                }
                TextButton(onClick = onDismiss, colors = colors) { Text(str("close")) }
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) = Text(
    text, if (LocalPhone.current) Modifier.padding(start = 20.dp, top = 24.dp, bottom = 12.dp) else Modifier.padding(start = 24.dp, top = 24.dp, bottom = 8.dp),
    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary
)

@Composable
private fun SettingRow(
    title: String, description: String, icon: ImageVector?, enabled: Boolean, modifier: Modifier, trailing: @Composable () -> Unit = {},
) {
    val phone = LocalPhone.current
    Row(
        modifier.alpha(if (enabled) 1f else 0.5f).padding(horizontal = if (phone) 8.dp else 24.dp, vertical = if (phone) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (phone && icon != null) Icon(icon, null, Modifier.padding(start = 8.dp, end = 16.dp).size(24.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f).padding(start = if (phone && icon == null) 12.dp else 0.dp, end = 16.dp)) {
            Text(title, style = if (phone) TextStyle(fontSize = 20.sp, lineHeight = 24.sp) else MaterialTheme.typography.titleMedium)
            if (description.isNotEmpty()) Text(
                description, Modifier.padding(top = if (phone) 2.dp else 0.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable
fun SwitchSetting(title: String, description: String, key: String, enabled: Boolean = true, onChange: (Boolean) -> Unit = {}) {
    val checked = Prefs.bool(key)
    SettingRow(
        title, description, settingIcons[key], enabled,
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = Role.Switch) { Prefs.set(key, it); onChange(it) }
    ) {
        Switch(
            checked, onCheckedChange = null, enabled = enabled,
            thumbContent = if (checked && LocalPhone.current) ({ Icon(Icons.Outlined.Check, null, Modifier.size(SwitchDefaults.IconSize)) }) else null
        )
    }
}

@Composable
fun ActionSetting(title: String, description: String, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    SettingRow(title, description, icon, enabled, Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick))

/** A setting that opens a radio list. [options] pairs each stored value with its label. */
@Composable
fun ChoiceSetting(title: String, key: String, options: List<Pair<Int, String>>, enabled: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    val current = Prefs.int(key)
    ActionSetting(title, options.firstOrNull { it.first == current }?.second ?: options.first().second, enabled, settingIcons[key]) { open = true }
    if (open) ChoiceDialog(title, options, current, { open = false }) { Prefs.set(key, it) }
}

@Composable
fun ChoiceDialog(title: String, options: List<Pair<Int, String>>, current: Int, onDismiss: () -> Unit, onChoose: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .selectable(value == current, role = Role.RadioButton) { onChoose(value); onDismiss() }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(value == current, onClick = null)
                        Text(label, Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(str("dismiss")) } }
    )
}

@Composable
fun TextSetting(
    title: String, key: String, enabled: Boolean = true, description: String = "",
    isValid: (String) -> Boolean = { true },
) {
    var open by remember { mutableStateOf(false) }
    ActionSetting(title, Prefs.string(key).ifEmpty { description }, enabled, settingIcons[key]) { open = true }
    if (open) TextDialog(title, Prefs.string(key), description, isValid, { open = false }) {
        Prefs.set(key, it)
        open = false
    }
}

@Composable
fun TextDialog(
    title: String, initial: String, description: String = "", isValid: (String) -> Boolean = { true },
    onDismiss: () -> Unit, onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.widthIn(min = 360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (description.isNotEmpty()) Text(description)
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), isError = !isValid(text), singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text.trim()) }, enabled = isValid(text.trim())) { Text(str("confirm")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(str("dismiss")) } }
    )
}
