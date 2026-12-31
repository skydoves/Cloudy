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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
fun ApiSkyScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "Backdrop Blur (Glassmorphism)",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Apply backdrop blur effects using Modifier.sky() " +
        "and Modifier.cloudy(sky:) for glassmorphism UI.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // rememberSky
    Text(
      text = "rememberSky()",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "By default, the backdrop follows content changes. On Android, pass followsContent = false " +
        "to keep the last capture until a scroll, a resize, a new backdrop or overlay, or a call " +
        "to sky.invalidate(). Live layers still update.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        @Composable
        fun rememberSky(): Sky

        @Composable
        fun rememberSky(followsContent: Boolean): Sky
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Modifier.sky()
    Text(
      text = "Modifier.sky()",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "Captures the content of this composable to a GraphicsLayer for background blur.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        fun Modifier.sky(sky: Sky): Modifier
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Modifier.cloudy(sky:)
    Text(
      text = "Modifier.cloudy(sky:)",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "Applies a background blur effect using the content captured by Modifier.sky().",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        fun Modifier.cloudy(
          sky: Sky,
          radius: Dp = CloudyDefaults.BackgroundBlurRadius,
          progressive: CloudyProgressive = CloudyProgressive.None,
          tint: Color = Color.Transparent,
          light: LiquidGlassLight? = null,
          enabled: Boolean = true,
          fallback: BlurFallback = BlurFallback.ColorOverlay(),
          shape: Shape = RectangleShape,
          onStateChanged: (CloudyState) -> Unit = {},
        ): Modifier
      """,
    )

    Spacer(modifier = Modifier.height(24.dp))

    // Parameters Table
    Text(
      text = "Parameters",
      style = DocsTheme.typography.h3,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    BackgroundBlurParameterTable()

    Spacer(modifier = Modifier.height(32.dp))

    // Usage Example
    Text(
      text = "Usage Example",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        val sky = rememberSky()

        Box(modifier = Modifier.sky(sky)) {
          // Background content
          AsyncImage(
            model = "background.jpg",
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
          )

          // Basic backdrop blur
          Card(
            modifier = Modifier
              .align(Alignment.Center)
              .cloudy(sky = sky, radius = 8.dp),
            // An opaque card would hide the blur, which is behind its content
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          ) {
            Text("Glass Card")
          }

          // Progressive blur (blurred at the bottom, clear toward the top)
          Box(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .height(100.dp)
              .cloudy(
                sky = sky,
                radius = 10.dp,
                progressive = CloudyProgressive.BottomToTop(),
                tint = Color.White.copy(alpha = 0.1f),
              )
          )
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Sky.invalidate()
    Text(
      text = "Sky.invalidate()",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "With automatic updates, call " +
        "invalidate() for a change that has no Compose state behind it, such as a View that " +
        "redraws, where only a render effect or a shadow changes, and for random drawing. " +
        "On Android 12L and earlier, call it if a late blur result leaves a nested overlay stale. " +
        "Also refresh after a draw block builds a dash effect or color matrix from a changed " +
        "parameter without reading Compose state. On other platforms, call it for a glass " +
        "inside the sky with a layer in between, where only scroll gestures refresh it.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        val sky = rememberSky()

        Box(modifier = Modifier.sky(sky)) {
          AndroidView(
            factory = ::ChartView,
            update = { it.onRedraw = { sky.invalidate() } } // A View redraws without a Compose state
          )

          Card(
            modifier = Modifier.cloudy(sky = sky, radius = 8.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
          ) {
            Text("Glass Card")
          }
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Sky.invalidate(durationMillis)
    Text(
      text = "Sky.invalidate(durationMillis)",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "Use this overload when such a change lasts longer. A plain invalidate() refreshes " +
        "only for a short time, so the blur would stop partway.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        val sky = rememberSky()

        // Refresh the blur while a View animates for 240 ms.
        sky.invalidate(durationMillis = 240L)
      """,
    )

    Spacer(modifier = Modifier.height(48.dp))
  }
}

@Composable
private fun BackgroundBlurParameterTable() {
  val shape = RoundedCornerShape(8.dp)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .border(1.dp, DocsTheme.colors.divider, shape),
  ) {
    // Header
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(DocsTheme.colors.surfaceVariant)
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Parameter",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "Default",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "Description",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
        modifier = Modifier.weight(2f),
      )
    }

    ParamRow("sky", "required", "Sky state holder from rememberSky()")
    ParamRow("radius", "8.dp", "Blur radius. CPU blur on Android 30- caps it at about 290 pixels")
    ParamRow("progressive", "None", "Progressive blur configuration. Ignored by a color overlay")
    ParamRow(
      "tint",
      "Transparent",
      "Color over the blurred background, and of the default fallback",
    )
    ParamRow(
      "light",
      "null",
      "Optional specular highlight over the blur; see Motion Light. Gyro motion needs API 33+",
    )
    ParamRow("enabled", "true", "If false, draws no backdrop, only the composable's own content")
    ParamRow(
      "fallback",
      "ColorOverlay()",
      "CpuBlur or a color overlay on Android 30-. ColorOverlay(color) replaces the tint; " +
        "ColorOverlay() draws the tint, or DefaultScrimColor without one",
    )
    ParamRow("shape", "RectangleShape", "Shape the blurred backdrop is clipped to")
    ParamRow("onStateChanged", "{}", "State change callback")
  }
}

@Composable
private fun ParamRow(name: String, defaultValue: String, description: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(DocsTheme.colors.surface)
      .padding(12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = name,
      style = DocsTheme.typography.code,
      color = DocsTheme.colors.primary,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = defaultValue,
      style = DocsTheme.typography.code,
      color = DocsTheme.colors.onSurfaceVariant,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = description,
      style = DocsTheme.typography.bodySmall,
      color = DocsTheme.colors.onSurfaceVariant,
      modifier = Modifier.weight(2f),
    )
  }
}
