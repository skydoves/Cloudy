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

import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.LiquidGlassDefaults
import com.skydoves.cloudy.liquidGlass
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
internal fun LiquidGlassDemo() {
  var lensCenter by remember { mutableStateOf(Offset.Zero) }
  var cornerRadius by remember { mutableFloatStateOf(20f) }
  var refractionHeight by remember { mutableFloatStateOf(0.25f) }
  var refractionAmount by remember { mutableFloatStateOf(0.25f) }
  var dispersion by remember { mutableFloatStateOf(0f) }
  var rimWidth by remember { mutableFloatStateOf(1.5f) }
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
            text = "Corner Radius: ${cornerRadius.toInt()}.dp",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = cornerRadius,
            onValueChange = { cornerRadius = it },
            valueRange = 0f..50f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Refraction Height Slider
          Text(
            text = "Refraction height: ${refractionHeight.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = refractionHeight,
            onValueChange = { refractionHeight = it },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
              thumbColor = DocsTheme.colors.primary,
              activeTrackColor = DocsTheme.colors.primary,
            ),
          )

          Spacer(modifier = Modifier.height(8.dp))

          // Refraction Amount Slider
          Text(
            text = "Refraction amount: ${refractionAmount.format()}",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = refractionAmount,
            onValueChange = { refractionAmount = it },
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

          // Rim Width Slider
          Text(
            text = "Rim width: ${rimWidth.format()}.dp",
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurface,
          )
          Slider(
            value = rimWidth,
            onValueChange = { rimWidth = it },
            valueRange = 0f..16f,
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
              lensCenter = if (lensCenter == Offset.Zero) {
                Offset(size.width / 2f, size.height / 2f)
              } else {
                lensCenter.coerceIn(size)
              }
            }
            .pointerInput(Unit) {
              detectDragGestures { change, dragAmount ->
                lensCenter = (lensCenter + dragAmount).coerceIn(size)
                change.consume()
              }
            }
            .liquidGlass(
              lensCenter = lensCenter,
              lensSize = DpSize(100.dp, 100.dp),
              cornerRadius = cornerRadius.dp,
              refractionHeight = refractionHeight,
              refractionAmount = refractionAmount,
              dispersion = dispersion,
              rimWidth = rimWidth.dp,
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
        append("    .onSizeChanged { size ->\n")
        append("      if (lensCenter == Offset.Zero) {\n")
        append("        lensCenter = Offset(size.width / 2f, size.height / 2f)\n")
        append("      }\n")
        append("    }\n")
        append("    .pointerInput(Unit) {\n")
        append("      detectDragGestures { change, dragAmount ->\n")
        append("        lensCenter += dragAmount\n")
        append("        change.consume()\n")
        append("      }\n")
        append("    }\n")
        append("    .liquidGlass(\n")
        append("      lensCenter = lensCenter,\n")
        append("      lensSize = DpSize(100.dp, 100.dp),\n")
        if (cornerRadius != LiquidGlassDefaults.CornerRadius.value) {
          append("      cornerRadius = ${cornerRadius.toInt()}.dp,\n")
        }
        if (refractionHeight != LiquidGlassDefaults.REFRACTION_HEIGHT) {
          append("      refractionHeight = ${refractionHeight.format()}f,\n")
        }
        if (refractionAmount != LiquidGlassDefaults.REFRACTION_AMOUNT) {
          append("      refractionAmount = ${refractionAmount.format()}f,\n")
        }
        if (dispersion != LiquidGlassDefaults.DISPERSION) {
          append("      dispersion = ${dispersion.format()}f,\n")
        }
        if (rimWidth != LiquidGlassDefaults.RimWidth.value) {
          append("      rimWidth = ${rimWidth.format()}.dp,\n")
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

private fun Offset.coerceIn(size: IntSize): Offset =
  Offset(x.coerceIn(0f, size.width.toFloat()), y.coerceIn(0f, size.height.toFloat()))
