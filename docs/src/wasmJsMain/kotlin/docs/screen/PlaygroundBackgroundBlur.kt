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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
internal fun BackgroundBlurDemo() {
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
            text = "Radius: ${radius.toInt()}.dp",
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
                radius = radius.toInt().dp,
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
                text = "radius = ${radius.toInt()}.dp",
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
  append("      radius = $radius.dp,\n")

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
