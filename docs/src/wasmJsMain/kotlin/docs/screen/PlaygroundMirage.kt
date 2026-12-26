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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShaders
import com.skydoves.cloudy.mirage
import docs.component.CodeBlock
import docs.theme.DocsTheme

@OptIn(ExperimentalMirage::class)
@Composable
internal fun MirageDemo() {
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

private enum class MiragePresetOption(val displayName: String) {
  Specular("Specular"),
  Chromatic("Chromatic"),
  OilSlick("OilSlick"),
  SoapBubble("SoapBubble"),
  MetallicFoil("MetallicFoil"),
  Pearl("Pearl"),
}
