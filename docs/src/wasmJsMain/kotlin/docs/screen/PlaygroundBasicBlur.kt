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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.cloudy
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
internal fun BasicBlurDemo() {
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
            text = "Radius: ${radius.toInt()}.dp",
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
                radius = radius.toInt().dp,
                enabled = enabled,
              ),
          ) {
            GradientBackground()
          }

          // Label
          Text(
            text = if (enabled) "radius = ${radius.toInt()}.dp" else "disabled",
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
        append("    radius = ${radius.toInt()}.dp,\n")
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
