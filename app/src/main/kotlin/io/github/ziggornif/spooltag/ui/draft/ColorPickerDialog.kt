package io.github.ziggornif.spooltag.ui.draft

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.opt.spec.FieldValue
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.components.toSwatchColor

private val presets = listOf(
    R.string.color_white to Color.White,
    R.string.color_black to Color.Black,
    R.string.color_gray to Color(0xFF808080),
    R.string.color_silver to Color(0xFFC0C0C0),
    R.string.color_red to Color.Red,
    R.string.color_orange to Color(0xFFFF8000),
    R.string.color_yellow to Color.Yellow,
    R.string.color_green to Color(0xFF008000),
    R.string.color_blue to Color.Blue,
    R.string.color_purple to Color(0xFF800080),
    R.string.color_pink to Color(0xFFFF80B0),
    R.string.color_brown to Color(0xFF804020),
    R.string.color_beige to Color(0xFFE5D2AF),
    R.string.color_transparent_natural to Color(0x60F4E9CC),
)

private val pickerColorSaver = listSaver<PickerColor, Float>(
    save = { listOf(it.hue, it.saturation, it.brightness, it.opacity) },
    restore = { PickerColor(it[0], it[1], it[2], it[3]) },
)

@Composable
internal fun ColorPickerDialog(
    title: String,
    initial: FieldValue.Rgba?,
    onDismiss: () -> Unit,
    onChange: (FieldValue.Rgba?) -> Unit,
) {
    var color by rememberSaveable(stateSaver = pickerColorSaver) {
        mutableStateOf((initial?.toSwatchColor() ?: Color.White).toPickerColor())
    }
    val rgba = color.toRgba()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    for ((name, preset) in presets) {
                        val label = stringResource(name)
                        IconButton(
                            onClick = { color = preset.toPickerColor() },
                            modifier = Modifier.semantics { contentDescription = label },
                        ) {
                            SpoolSwatch(preset, size = 28.dp)
                        }
                    }
                }
                ColorSlider(stringResource(R.string.color_hue), color.hue, 0f..360f) {
                    color = color.copy(hue = it)
                }
                ColorSlider(stringResource(R.string.color_saturation), color.saturation) {
                    color = color.copy(saturation = it)
                }
                ColorSlider(stringResource(R.string.color_brightness), color.brightness) {
                    color = color.copy(brightness = it)
                }
                ColorSlider(stringResource(R.string.color_opacity), color.opacity) {
                    color = color.copy(opacity = it)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SpoolSwatch(rgba.toSwatchColor(), size = 32.dp)
                    Text(rgba.displayHex())
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.common_clear)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onChange(rgba) }) { Text(stringResource(R.string.color_ok)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    onChange: (Float) -> Unit,
) {
    val state = remember(range) { SliderState(value, trackRange = range) }
    SideEffect { state.value = value }
    Column {
        Text(label)
        Slider(
            state = state,
            onValueChange = onChange,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}
