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
import androidx.compose.foundation.layout.RowScope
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
import docs.component.Callout
import docs.component.CalloutType
import docs.theme.DocsTheme

@Composable
fun PlatformSupportScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "Platform Support",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Cloudy's blur, Liquid Glass, and Mirage effects all support every Kotlin " +
        "Multiplatform target, with platform-optimized implementations.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Platform Table
    Text(
      text = "Implementation Details",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    PlatformTable()

    Spacer(modifier = Modifier.height(32.dp))

    // Android Details
    Text(
      text = "Android Implementation",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = """
        Android uses different implementations based on API level:

        • API 31+: RenderEffect.createBlurEffect() for GPU-accelerated blur
        • API 23-30: Native C++ with NEON/SIMD optimizations for CPU-based blur

        Progressive (gradient) blur works with both. See the Progressive Blur Support table below.

        Liquid Glass's lens refraction and Mirage run on AGSL RuntimeShader, so they need API 33+
        for the full effect. See the Liquid Glass & Mirage Support table below.
      """.trimIndent(),
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Callout(
      text = "Android API 30 and below: Background blur (Modifier.cloudy(sky:)) draws the " +
        "backdrop sharp under a color by default. To blur it on the CPU instead, pass " +
        "fallback = BlurFallback.CpuBlur. Self blur (Modifier.cloudy(radius:)) always uses " +
        "the CPU. Note that CPU blur may impact performance on lower-end devices.",
      type = CalloutType.WARNING,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Progressive Blur Support
    Text(
      text = "Progressive Blur Support",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    ProgressiveBlurTable()

    Spacer(modifier = Modifier.height(32.dp))

    // Liquid Glass & Mirage Support
    Text(
      text = "Liquid Glass & Mirage Support",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Both effects run on a runtime shader, so they need Android API 33+ for the " +
        "full effect. Below it, Liquid Glass uses a shader-free fallback and Mirage renders " +
        "only what the table lists. Unsupported Mirage stages leave the content unchanged.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(16.dp))

    ShaderEffectSupportTable()

    Spacer(modifier = Modifier.height(48.dp))
  }
}

@Composable
private fun PlatformTable() {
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
      TableCell("Platform", weight = 1f, isHeader = true)
      TableCell("Implementation", weight = 1.5f, isHeader = true)
    }

    // Rows
    TableRow("Android 31+", "RenderEffect (GPU)")
    TableRow("Android 23-30", "Native C++ (CPU)")
    TableRow("iOS", "Skia")
    TableRow("macOS", "Skia")
    TableRow("Desktop (JVM)", "Skia")
    TableRow("Web (WASM)", "Skia")
  }
}

@Composable
private fun ProgressiveBlurTable() {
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
      TableCell("Platform", weight = 1f, isHeader = true)
      TableCell("Progressive Support", weight = 1f, isHeader = true)
      TableCell("Notes", weight = 1.5f, isHeader = true)
    }

    // Rows
    ProgressiveRow("Android 31+", "Full", "GPU blur")
    ProgressiveRow(
      "Android 23-30",
      "With CPU blur",
      "Requires fallback = BlurFallback.CpuBlur",
    )
    ProgressiveRow("iOS/macOS/Desktop/WASM", "Full", "GPU blur")
  }
}

@Composable
private fun ShaderEffectSupportTable() {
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
      TableCell("Platform", weight = 1f, isHeader = true)
      TableCell("Liquid Glass", weight = 1f, isHeader = true)
      TableCell("Mirage", weight = 1.5f, isHeader = true)
    }

    // Rows
    ShaderEffectRow("Android 33+", "Full effect", "Full effect")
    ShaderEffectRow(
      "Android 29-32",
      "Fallback (zoom + tint + rim, no refraction)",
      "mirage(sky = ...): one filter, no overlays, raw shaders, mirageTime, or extra textures. " +
        "mirage { }: filters with a color matrix",
    )
    ShaderEffectRow(
      "Android 23-28",
      "Fallback (zoom + tint + rim, no refraction)",
      "Filters with a color matrix, such as Duotone",
    )
    ShaderEffectRow("iOS/macOS/Desktop/WASM", "Full effect", "Full effect")
  }
}

@Composable
private fun ShaderEffectRow(platform: String, liquidGlass: String, mirage: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(DocsTheme.colors.surface)
      .padding(12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    TableCell(platform, weight = 1f)
    TableCell(liquidGlass, weight = 1f)
    TableCell(mirage, weight = 1.5f)
  }
}

@Composable
private fun TableRow(platform: String, implementation: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(DocsTheme.colors.surface)
      .padding(12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    TableCell(platform, weight = 1f)
    TableCell(implementation, weight = 1.5f)
  }
}

@Composable
private fun ProgressiveRow(platform: String, support: String, notes: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(DocsTheme.colors.surface)
      .padding(12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    TableCell(platform, weight = 1f)
    TableCell(support, weight = 1f)
    TableCell(notes, weight = 1.5f)
  }
}

@Composable
private fun RowScope.TableCell(text: String, weight: Float, isHeader: Boolean = false) {
  Text(
    text = text,
    style = DocsTheme.typography.bodySmall,
    fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
    color = if (isHeader) DocsTheme.colors.onSurface else DocsTheme.colors.onSurfaceVariant,
    modifier = Modifier.weight(weight),
  )
}
