/*
 * Designed and developed by 2022 skydoves (Jaewoong Eum)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package docs.screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import docs.component.CodeBlock
import docs.theme.DocsTheme
import kotlin.math.roundToInt

private fun Float.format(decimals: Int = 2): String {
  val multiplier = when (decimals) {
    1 -> 10
    2 -> 100
    3 -> 1000
    else -> 100
  }
  val rounded = (this * multiplier).roundToInt() / multiplier.toFloat()
  return rounded.toString()
}

@Composable
fun PlaygroundScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "Interactive Playground",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Adjust parameters and see every surface effect in real-time. " +
        "The code snippet updates automatically.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    Spacer(modifier = Modifier.height(48.dp))

    // Basic Blur Demo
    BasicBlurDemo()

    Spacer(modifier = Modifier.height(48.dp))

    // Background Blur Demo
    BackgroundBlurDemo()

    Spacer(modifier = Modifier.height(48.dp))

    // Liquid Glass Demo
    LiquidGlassDemo()

    Spacer(modifier = Modifier.height(48.dp))

    // Mirage Demo
    MirageDemo()

    Spacer(modifier = Modifier.height(48.dp))
  }
}

@Composable
private fun BasicBlurDemo() {
  var radius by remember { mutableFloatStateOf(15f) }
  var enabled by remember { mutableStateOf(true) }

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = DocsTheme.colors.surface),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.padding(24.dp)) {
      Text(
        text = "Basic Blur (Modifier.cloudy)",
        style = DocsTheme.typography.h2,
        color = DocsTheme.colors.onBackground,
      )

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        // Controls
        Column(modifier = Modifier.weight(1f)) {
          // Radius Slider
          Text(
            text = "Radius: ${radius.toInt()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = radius,
            onValueChange = { radius = it },
            valueRange = 0f..100f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(16.dp))

          // Enabled Toggle
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = enabled,
              onCheckedChange = { enabled = it },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Enabled",
              style = DocsTheme.typography.bodySmall,
              color = DocsTheme.colors.onSurface,
            )
          }
        }

        // Preview
        Box(
          modifier = Modifier
            .size(200.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, DocsTheme.colors.divider, RoundedCornerShape(12.dp)),
          contentAlignment = Alignment.Center,
        ) {
          // Sample gradient background with blur
          Box(
            modifier = Modifier
              .fillMaxSize()
              .cloudy(
                radius = radius.toInt(),
                enabled = enabled,
              ),
          ) {
            GradientBackground()
          }

          // Label
          Text(
            text = if (enabled) "radius = ${radius.toInt()}" else "disabled",
            style = DocsTheme.typography.caption,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Generated Code
      Text(
        text = "Generated Code",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
      )

      Spacer(modifier = Modifier.height(8.dp))

      val basicBlurCode = buildString {
        append("Box(\n")
        append("  modifier = Modifier.cloudy(\n")
        append("    radius = ${radius.toInt()},\n")
        if (!enabled) {
          append("    enabled = false,\n")
        }
        append("  )\n")
        append(") {\n")
        append("  // Your content here\n")
        append("}")
      }

      CodeBlock(code = basicBlurCode)
    }
  }
}

@Composable
private fun LiquidGlassDemo() {
  var lensCenter by remember { mutableStateOf(Offset.Zero) }
  var cornerRadius by remember { mutableFloatStateOf(50f) }
  var refraction by remember { mutableFloatStateOf(0.25f) }
  var curve by remember { mutableFloatStateOf(0.25f) }
  var dispersion by remember { mutableFloatStateOf(0f) }
  var edge by remember { mutableFloatStateOf(0.2f) }
  var saturation by remember { mutableFloatStateOf(1f) }
  var enabled by remember { mutableStateOf(true) }

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = DocsTheme.colors.surface),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.padding(24.dp)) {
      Text(
        text = "Liquid Glass (Modifier.liquidGlass)",
        style = DocsTheme.typography.h2,
        color = DocsTheme.colors.onBackground,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "Drag on the preview to move the glass lens",
        style = DocsTheme.typography.bodySmall,
        color = DocsTheme.colors.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        // Controls
        Column(modifier = Modifier.weight(1f)) {
          // Corner Radius Slider
          Text(
            text = "Corner Radius: ${cornerRadius.toInt()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = cornerRadius,
            onValueChange = { cornerRadius = it },
            valueRange = 0f..175f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Refraction Slider
          Text(
            text = "Refraction: ${refraction.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = refraction,
            onValueChange = { refraction = it },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Curve Slider
          Text(
            text = "Curve: ${curve.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = curve,
            onValueChange = { curve = it },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Dispersion Slider
          Text(
            text = "Dispersion: ${dispersion.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = dispersion,
            onValueChange = { dispersion = it },
            valueRange = 0f..2f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Edge Slider
          Text(
            text = "Edge: ${edge.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = edge,
            onValueChange = { edge = it },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Saturation Slider
          Text(
            text = "Saturation: ${saturation.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = saturation,
            onValueChange = { saturation = it },
            valueRange = 0f..2f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(16.dp))

          // Enabled Toggle
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = enabled,
              onCheckedChange = { enabled = it },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Enabled",
              style = DocsTheme.typography.bodySmall,
              color = DocsTheme.colors.onSurface,
            )
          }
        }

        // Preview
        Box(
          modifier = Modifier
            .size(280.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, DocsTheme.colors.divider, RoundedCornerShape(12.dp))
            .onSizeChanged { size ->
              if (lensCenter == Offset.Zero) {
                lensCenter = Offset(size.width / 2f, size.height / 2f)
              }
            }
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                lensCenter += dragAmount
                change.consume()
              }
            }
            .liquidGlass(
              lensCenter = lensCenter,
              lensSize = Size(200f, 200f),
              cornerRadius = cornerRadius,
              refraction = refraction,
              curve = curve,
              dispersion = dispersion,
              edge = edge,
              saturation = saturation,
              enabled = enabled,
            ),
          contentAlignment = Alignment.Center,
        ) {
          // Sample gradient background
          GradientBackground()

          // Label
          Text(
            text = if (enabled) "Drag to move lens" else "disabled",
            style = DocsTheme.typography.caption,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Generated Code
      Text(
        text = "Generated Code",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
      )

      Spacer(modifier = Modifier.height(8.dp))

      val liquidGlassCode = buildString {
        append("var lensCenter by remember { mutableStateOf(Offset.Zero) }\n\n")
        append("Box(\n")
        append("  modifier = Modifier\n")
        append("    .pointerInput(Unit) {\n")
        append("      detectDragGestures { change, dragAmount ->\n")
        append("        lensCenter += dragAmount\n")
        append("        change.consume()\n")
        append("      }\n")
        append("    }\n")
        append("    .liquidGlass(\n")
        append("      lensCenter = lensCenter,\n")
        append("      lensSize = Size(200f, 200f),\n")
        if (cornerRadius != LiquidGlassDefaults.CORNER_RADIUS) {
          append("      cornerRadius = ${cornerRadius.toInt()}f,\n")
        }
        if (refraction != LiquidGlassDefaults.REFRACTION) {
          append("      refraction = ${refraction.format()}f,\n")
        }
        if (curve != LiquidGlassDefaults.CURVE) {
          append("      curve = ${curve.format()}f,\n")
        }
        if (dispersion != LiquidGlassDefaults.DISPERSION) {
          append("      dispersion = ${dispersion.format()}f,\n")
        }
        if (edge != LiquidGlassDefaults.EDGE) {
          append("      edge = ${edge.format()}f,\n")
        }
        if (saturation != LiquidGlassDefaults.SATURATION) {
          append("      saturation = ${saturation.format()}f,\n")
        }
        if (!enabled) {
          append("      enabled = false,\n")
        }
        append("    )\n")
        append(") {\n")
        append("  // Your content here\n")
        append("}")
      }

      CodeBlock(code = liquidGlassCode)
    }
  }
}

private enum class MiragePresetOption(val displayName: String) {
  Specular("Specular"),
  Chromatic("Chromatic"),
  OilSlick("OilSlick"),
  SoapBubble("SoapBubble"),
  MetallicFoil("MetallicFoil"),
  Pearl("Pearl"),
}

@OptIn(ExperimentalMirage::class)
@Composable
private fun MirageDemo() {
  var lensCenter by remember { mutableStateOf(Offset.Zero) }
  var preset by remember { mutableStateOf(MiragePresetOption.Chromatic) }
  var dropdownExpanded by remember { mutableStateOf(false) }
  var enabled by remember { mutableStateOf(true) }

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = DocsTheme.colors.surface),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.padding(24.dp)) {
      Text(
        text = "Mirage (Modifier.mirage)",
        style = DocsTheme.typography.h2,
        color = DocsTheme.colors.onBackground,
      )

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = "Drag on the preview to move the shader's lens. Experimental — behind " +
          "@OptIn(ExperimentalMirage::class). Foil (an overlay) and Duotone (no lens) " +
          "aren't lens-driven presets, so they're left out of this drag demo — see the " +
          "Mirage reference for the full gallery.",
        style = DocsTheme.typography.bodySmall,
        color = DocsTheme.colors.onSurfaceVariant,
      )

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        // Controls
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Preset",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Spacer(modifier = Modifier.height(4.dp))

          Box {
            OutlinedButton(onClick = { dropdownExpanded = true }) {
              Text(preset.displayName)
            }

            DropdownMenu(
              expanded = dropdownExpanded,
              onDismissRequest = { dropdownExpanded = false },
            ) {
              MiragePresetOption.entries.forEach { option ->
                DropdownMenuItem(
                  text = { Text(option.displayName) },
                  onClick = {
                    preset = option
                    dropdownExpanded = false
                  },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Enabled Toggle
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
              checked = enabled,
              onCheckedChange = { enabled = it },
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = "Enabled",
              style = DocsTheme.typography.bodySmall,
              color = DocsTheme.colors.onSurface,
            )
          }
        }

        // Preview
        Box(
          modifier = Modifier
            .size(200.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, DocsTheme.colors.divider, RoundedCornerShape(12.dp))
            .onSizeChanged { size ->
              lensCenter = Offset(size.width / 2f, size.height / 2f)
            }
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                lensCenter += dragAmount
                change.consume()
              }
            }
            .mirage(enabled = enabled) {
              // Each preset carries its own MirageLensUniforms subclass, so the filter() call
              // (and its type-inferred uniforms block) must be repeated per branch rather than
              // hoisted behind a shared `val shader = when (...) { ... }`.
              when (preset) {
                MiragePresetOption.Specular -> filter(MirageShaders.Specular) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }

                MiragePresetOption.Chromatic -> filter(MirageShaders.Chromatic) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }

                MiragePresetOption.OilSlick -> filter(MirageShaders.OilSlick) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }

                MiragePresetOption.SoapBubble -> filter(MirageShaders.SoapBubble) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }

                MiragePresetOption.MetallicFoil -> filter(MirageShaders.MetallicFoil) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }

                MiragePresetOption.Pearl -> filter(MirageShaders.Pearl) {
                  lensCenter(lensCenter)
                  lensSize(Size(180f, 180f))
                  cornerRadius(40f)
                }
              }
            },
          contentAlignment = Alignment.Center,
        ) {
          GradientBackground()

          Text(
            text = if (enabled) "Drag to move lens" else "disabled",
            style = DocsTheme.typography.caption,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Generated Code
      Text(
        text = "Generated Code",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
      )

      Spacer(modifier = Modifier.height(8.dp))

      val mirageCode = buildString {
        append("var lensCenter by remember { mutableStateOf(Offset.Zero) }\n\n")
        append("@OptIn(ExperimentalMirage::class)\n")
        append("Box(\n")
        append("  modifier = Modifier\n")
        append("    .onSizeChanged { lensCenter = Offset(it.width / 2f, it.height / 2f) }\n")
        append("    .pointerInput(Unit) {\n")
        append("      detectDragGestures { change, dragAmount ->\n")
        append("        lensCenter += dragAmount\n")
        append("        change.consume()\n")
        append("      }\n")
        append("    }\n")
        append(if (enabled) "    .mirage {\n" else "    .mirage(enabled = false) {\n")
        append("      filter(MirageShaders.${preset.displayName}) {\n")
        append("        lensCenter(lensCenter)\n")
        append("        lensSize(Size(180f, 180f))\n")
        append("        cornerRadius(40f)\n")
        append("      }\n")
        append("    },\n")
        append(") {\n")
        append("  // Your content here\n")
        append("}")
      }

      CodeBlock(code = mirageCode)
    }
  }
}

@Composable
private fun BackgroundBlurDemo() {
  val sky = rememberSky()
  var radius by remember { mutableFloatStateOf(20f) }
  var progressiveType by remember { mutableStateOf(ProgressiveTypeOption.None) }
  var topToBottom by remember { mutableStateOf(CloudyProgressive.TopToBottom()) }
  var bottomToTop by remember { mutableStateOf(CloudyProgressive.BottomToTop()) }
  var fadeDistance by remember { mutableFloatStateOf(0.2f) }
  var tintAlpha by remember { mutableFloatStateOf(0f) }
  var dropdownExpanded by remember { mutableStateOf(false) }

  val progressive = when (progressiveType) {
    ProgressiveTypeOption.None -> CloudyProgressive.None

    ProgressiveTypeOption.TopToBottom -> topToBottom

    ProgressiveTypeOption.BottomToTop -> bottomToTop

    ProgressiveTypeOption.Edges -> CloudyProgressive.Edges(
      fadeDistance = fadeDistance,
    )
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = DocsTheme.colors.surface),
    shape = RoundedCornerShape(16.dp),
  ) {
    Column(modifier = Modifier.padding(24.dp)) {
      Text(
        text = "Background Blur (Glassmorphism)",
        style = DocsTheme.typography.h2,
        color = DocsTheme.colors.onBackground,
      )

      Spacer(modifier = Modifier.height(24.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp),
      ) {
        // Controls
        Column(modifier = Modifier.weight(1f)) {
          // Radius Slider
          Text(
            text = "Radius: ${radius.toInt()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = radius,
            onValueChange = { radius = it },
            valueRange = 0f..50f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(16.dp))

          // Progressive Type Dropdown
          Text(
            text = "Progressive Type",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Spacer(modifier = Modifier.height(4.dp))

          Box {
            OutlinedButton(onClick = { dropdownExpanded = true }) {
              Text(progressiveType.displayName)
            }

            DropdownMenu(
              expanded = dropdownExpanded,
              onDismissRequest = { dropdownExpanded = false },
            ) {
              ProgressiveTypeOption.entries.forEach { option ->
                DropdownMenuItem(
                  text = { Text(option.displayName) },
                  onClick = {
                    progressiveType = option
                    dropdownExpanded = false
                  },
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Progressive parameters based on type
          when (progressiveType) {
            ProgressiveTypeOption.TopToBottom -> {
              val (start, end) = topToBottom
              Text("Start: ${start.format()}")
              Slider(
                value = start,
                onValueChange = {
                  topToBottom = topToBottom.copy(start = it.coerceIn(0f, end - MIN_FADE_LENGTH))
                },
                valueRange = 0f..0.99f,
              )
              Text("End: ${end.format()}")
              Slider(
                value = end,
                onValueChange = {
                  topToBottom = topToBottom.copy(end = it.coerceIn(start + MIN_FADE_LENGTH, 1f))
                },
                valueRange = 0.01f..1f,
              )
            }

            ProgressiveTypeOption.BottomToTop -> {
              val (start, end) = bottomToTop
              Text("Start: ${start.format()}")
              Slider(
                value = start,
                onValueChange = {
                  bottomToTop = bottomToTop.copy(start = it.coerceIn(end + MIN_FADE_LENGTH, 1f))
                },
                valueRange = 0.5f..1f,
              )
              Text("End: ${end.format()}")
              Slider(
                value = end,
                onValueChange = {
                  bottomToTop = bottomToTop.copy(end = it.coerceIn(0f, start - MIN_FADE_LENGTH))
                },
                valueRange = 0f..0.5f,
              )
            }

            ProgressiveTypeOption.Edges -> {
              Text("Fade Distance: ${fadeDistance.format()}")
              Slider(
                value = fadeDistance,
                onValueChange = { fadeDistance = it },
                valueRange = 0.05f..0.5f,
              )
            }

            ProgressiveTypeOption.None -> {
              // No additional parameters
            }
          }

          Spacer(modifier = Modifier.height(16.dp))

          // Tint Alpha
          Text(
            text = "Tint Alpha: ${tintAlpha.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = tintAlpha,
            onValueChange = { tintAlpha = it },
            valueRange = 0f..0.5f,
          )
        }

        // Preview with real background blur
        Box(
          modifier = Modifier
            .size(280.dp)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, DocsTheme.colors.divider, RoundedCornerShape(12.dp))
            .sky(sky),
          contentAlignment = Alignment.Center,
        ) {
          // Background
          GradientBackground()

          // Glass card with real blur
          Box(
            modifier = Modifier
              .size(180.dp, 120.dp)
              .clip(RoundedCornerShape(16.dp))
              .cloudy(
                sky = sky,
                radius = radius.toInt(),
                progressive = progressive,
                tint = Color.White.copy(alpha = tintAlpha),
              )
              .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = "Glass Card",
                style = DocsTheme.typography.body,
                fontWeight = FontWeight.Bold,
                color = Color.White,
              )
              Text(
                text = "radius = ${radius.toInt()}",
                style = DocsTheme.typography.caption,
                color = Color.White.copy(alpha = 0.8f),
              )
            }
          }
        }
      }

      Spacer(modifier = Modifier.height(24.dp))

      // Generated Code
      Row(
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Generated Code",
          style = DocsTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          color = DocsTheme.colors.onSurface,
          modifier = Modifier.weight(1f),
        )

        IconButton(onClick = { /* Copy to clipboard - WASM limitation */ }) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = "Copy",
            tint = DocsTheme.colors.onSurfaceVariant,
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))

      val backgroundBlurCode = buildBackgroundBlurCode(
        radius = radius.toInt(),
        progressive = progressive,
        tintAlpha = tintAlpha,
      )

      CodeBlock(code = backgroundBlurCode)
    }
  }
}

@Composable
private fun GradientBackground() {
  Canvas(modifier = Modifier.fillMaxSize()) {
    // Create a colorful gradient background
    drawRect(
      brush = Brush.linearGradient(
        colors = listOf(
          Color(0xFF6200EE),
          Color(0xFF03DAC6),
          Color(0xFFBB86FC),
          Color(0xFF018786),
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
      ),
    )

    // Add some circles for visual interest
    drawCircle(
      color = Color.White.copy(alpha = 0.3f),
      radius = size.minDimension * 0.3f,
      center = Offset(size.width * 0.2f, size.height * 0.3f),
    )
    drawCircle(
      color = Color.White.copy(alpha = 0.2f),
      radius = size.minDimension * 0.4f,
      center = Offset(size.width * 0.8f, size.height * 0.7f),
    )
    drawCircle(
      color = Color(0xFFBB86FC).copy(alpha = 0.4f),
      radius = size.minDimension * 0.25f,
      center = Offset(size.width * 0.6f, size.height * 0.2f),
    )
  }
}

private fun buildBackgroundBlurCode(
  radius: Int,
  progressive: CloudyProgressive,
  tintAlpha: Float,
): String = buildString {
  append("val sky = rememberSky()\n\n")
  append("Box(modifier = Modifier.sky(sky)) {\n")
  append("  // Background content\n")
  append("  Image(painter = backgroundPainter, contentDescription = null)\n\n")
  append("  // Glass card\n")
  append("  Box(\n")
  append("    modifier = Modifier.cloudy(\n")
  append("      sky = sky,\n")
  append("      radius = $radius,\n")

  when (progressive) {
    CloudyProgressive.None -> {
      // Default, no need to specify
    }

    is CloudyProgressive.TopToBottom -> {
      append("      progressive = CloudyProgressive.TopToBottom(\n")
      append("        start = ${progressive.start.format()}f,\n")
      append("        end = ${progressive.end.format()}f,\n")
      append("      ),\n")
    }

    is CloudyProgressive.BottomToTop -> {
      append("      progressive = CloudyProgressive.BottomToTop(\n")
      append("        start = ${progressive.start.format()}f,\n")
      append("        end = ${progressive.end.format()}f,\n")
      append("      ),\n")
    }

    is CloudyProgressive.Edges -> {
      append("      progressive = CloudyProgressive.Edges(\n")
      append("        fadeDistance = ${progressive.fadeDistance.format()}f,\n")
      append("      ),\n")
    }
  }

  if (tintAlpha > 0.01f) {
    append("      tint = Color.White.copy(alpha = ${tintAlpha.format()}f),\n")
  }

  append("    )\n")
  append("  ) {\n")
  append("    Text(\"Glass Card\")\n")
  append("  }\n")
  append("}")
}

/** Shortest fade the sliders allow; [CloudyProgressive] rejects a start equal to its end. */
private const val MIN_FADE_LENGTH = 0.01f

private enum class ProgressiveTypeOption(val displayName: String) {
  None("None (Uniform)"),
  TopToBottom("TopToBottom"),
  BottomToTop("BottomToTop"),
  Edges("Edges (Vignette)"),
}
