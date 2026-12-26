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

import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
fun ApiProgressiveScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "CloudyProgressive",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Configuration for progressive (gradient) blur effects " +
        "that vary blur intensity based on position.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // None
    ProgressiveTypeSection(
      title = "CloudyProgressive.None",
      description = "Uniform blur across the entire region. This is the default behavior.",
      code = """
        Modifier.cloudy(
          sky = sky,
          progressive = CloudyProgressive.None
        )
      """,
      gradientColors = listOf(
        DocsTheme.colors.primary.copy(alpha = 0.5f),
        DocsTheme.colors.primary.copy(alpha = 0.5f),
      ),
    )

    Spacer(modifier = Modifier.height(32.dp))

    // TopToBottom
    ProgressiveTypeSection(
      title = "CloudyProgressive.TopToBottom",
      description = "Blur intensity decreases from top to bottom. Creates a 'fog lifting' effect.",
      code = """
        // Default: full blur at the top, clear from 50% down
        CloudyProgressive.TopToBottom()

        // Custom: full blur down to 20%, clear from 80% down
        CloudyProgressive.TopToBottom(
          start = 0.2f,
          end = 0.8f,
          easing = FastOutSlowInEasing
        )
      """,
      gradientColors = listOf(
        DocsTheme.colors.primary.copy(alpha = 0.8f),
        DocsTheme.colors.primary.copy(alpha = 0.1f),
      ),
      parameters = listOf(
        ParameterInfo(
          name = "start",
          type = "Float",
          default = "0f",
          description = "Starting position (0 = top). Blur is at full intensity at this position.",
        ),
        ParameterInfo(
          name = "end",
          type = "Float",
          default = "0.5f",
          description = "Ending position. Blur fades to zero intensity at this position.",
        ),
        ParameterInfo(
          name = "easing",
          type = "Easing",
          default = "FastOutSlowInEasing",
          description = "Easing function that controls the blur intensity transition curve.",
        ),
      ),
    )

    Spacer(modifier = Modifier.height(32.dp))

    // BottomToTop
    ProgressiveTypeSection(
      title = "CloudyProgressive.BottomToTop",
      description = "Blur intensity decreases from bottom to top. " +
        "Creates a 'rising from mist' effect.",
      code = """
        // Default: full blur at the bottom, clear from 50% up
        CloudyProgressive.BottomToTop()

        // Custom: full blur up to 80%, clear from 20% up
        CloudyProgressive.BottomToTop(
          start = 0.8f,
          end = 0.2f,
          easing = FastOutSlowInEasing
        )
      """,
      gradientColors = listOf(
        DocsTheme.colors.primary.copy(alpha = 0.1f),
        DocsTheme.colors.primary.copy(alpha = 0.8f),
      ),
      parameters = listOf(
        ParameterInfo(
          name = "start",
          type = "Float",
          default = "1f",
          description = "Starting position (1 = bottom). " +
            "Blur is at full intensity at this position.",
        ),
        ParameterInfo(
          name = "end",
          type = "Float",
          default = "0.5f",
          description = "Ending position. Blur fades to zero intensity at this position.",
        ),
        ParameterInfo(
          name = "easing",
          type = "Easing",
          default = "FastOutSlowInEasing",
          description = "Easing function that controls the blur intensity transition curve.",
        ),
      ),
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Edges
    ProgressiveTypeSection(
      title = "CloudyProgressive.Edges",
      description = "Blur at all four edges, clear in the center. Creates a vignette-like effect.",
      code = """
        // Default: 20% fade distance from each edge
        CloudyProgressive.Edges()

        // Custom: 30% fade distance
        CloudyProgressive.Edges(
          fadeDistance = 0.3f,
          easing = LinearEasing
        )
      """,
      gradientColors = listOf(
        DocsTheme.colors.primary.copy(alpha = 0.8f),
        DocsTheme.colors.primary.copy(alpha = 0.1f),
        DocsTheme.colors.primary.copy(alpha = 0.1f),
        DocsTheme.colors.primary.copy(alpha = 0.8f),
      ),
      parameters = listOf(
        ParameterInfo(
          name = "fadeDistance",
          type = "Float",
          default = "0.2f",
          description = "Distance from each edge where blur fades to center (range: 0..0.5).",
        ),
        ParameterInfo(
          name = "easing",
          type = "Easing",
          default = "FastOutSlowInEasing",
          description = "Easing function that controls the blur intensity transition curve.",
        ),
      ),
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Platform Support
    Text(
      text = "Platform Support",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = """
        • Android 31+: Supported (GPU)
        • Android 23-30: Supported with fallback = BlurFallback.CpuBlur. A color overlay ignores progressive
        • iOS/macOS/Desktop/WASM: Supported (GPU)
      """.trimIndent(),
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(48.dp))
  }
}

private data class ParameterInfo(
  val name: String,
  val type: String,
  val default: String,
  val description: String,
)

@Composable
private fun ProgressiveTypeSection(
  title: String,
  description: String,
  code: String,
  gradientColors: List<Color>,
  parameters: List<ParameterInfo>? = null,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(containerColor = DocsTheme.colors.surface),
    shape = RoundedCornerShape(12.dp),
  ) {
    Column(modifier = Modifier.padding(20.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        // Visual representation
        Box(
          modifier = Modifier
            .size(60.dp, 80.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
              Brush.verticalGradient(gradientColors),
            ),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = DocsTheme.typography.h3,
            color = DocsTheme.colors.primary,
          )

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            text = description,
            style = DocsTheme.typography.bodySmall,
            color = DocsTheme.colors.onSurfaceVariant,
          )
        }
      }

      if (parameters != null) {
        Spacer(modifier = Modifier.height(16.dp))

        Text(
          text = "Parameters:",
          style = DocsTheme.typography.bodySmall,
          color = DocsTheme.colors.onSurface,
        )

        Spacer(modifier = Modifier.height(8.dp))

        parameters.forEach { param ->
          Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = param.name,
                style = DocsTheme.typography.code,
                color = DocsTheme.colors.primary,
              )
              Text(
                text = ": ${param.type}",
                style = DocsTheme.typography.code,
                color = DocsTheme.colors.onSurfaceVariant,
              )
              Text(
                text = " = ${param.default}",
                style = DocsTheme.typography.code,
                color = DocsTheme.colors.secondary,
              )
            }
            Text(
              text = param.description,
              style = DocsTheme.typography.caption,
              color = DocsTheme.colors.onSurfaceVariant,
              modifier = Modifier.padding(start = 8.dp, top = 2.dp),
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      CodeBlock(code = code)
    }
  }
}
