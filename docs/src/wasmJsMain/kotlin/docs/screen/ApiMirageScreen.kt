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
import docs.component.Callout
import docs.component.CalloutType
import docs.component.CodeBlock
import docs.theme.DocsTheme

@Composable
fun ApiMirageScreen() {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(32.dp),
  ) {
    Text(
      text = "Mirage",
      style = DocsTheme.typography.h1,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = "Mirage applies an open shader-effect pipeline to any content through a single " +
        "modifier. One Modifier.mirage { } block declares an ordered list of shaders — a " +
        "shader pairs an AGSL (Android) / SKSL (Skia) kernel with the uniforms it reads. The " +
        "cloudy-shaders package has ready-made ones, and you can author your own through the " +
        "same public API with no library change.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(24.dp))

    // Experimental opt-in
    Callout(
      text = "Mirage is experimental. Opt in with @OptIn(ExperimentalMirage::class) or propagate " +
        "the annotation. It is excluded from the stable ABI and may change between releases.",
      type = CalloutType.NOTE,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Signatures
    Text(
      text = "Signatures",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        // Applies an ordered shader pipeline to the content it modifies. Node-based (not @Composable):
        // the pipeline block runs once to fix the stages; each stage's uniforms block re-runs per draw.
        @ExperimentalMirage
        fun Modifier.mirage(
          clock: MirageClock = MirageClock.Auto,
          enabled: Boolean = true,
          fallback: MirageFallback = MirageFallback.None,
          pipeline: MirageScope.() -> Unit,
        ): Modifier

        // Applies the pipeline to the backdrop captured by Modifier.sky(sky) instead. The node's own
        // content is drawn on top.
        @ExperimentalMirage
        fun Modifier.mirage(
          sky: Sky,
          clock: MirageClock = MirageClock.Auto,
          enabled: Boolean = true,
          fallback: MirageFallback = MirageFallback.None,
          pipeline: MirageScope.() -> Unit,
        ): Modifier

        // Declared inside the pipeline block:
        sealed interface MirageScope {
          // Content-transforming stage; chains in declared order (content -> f1 -> f2 -> screen).
          fun <P : ShaderUniforms> filter(shader: FilterShader<P>, uniforms: (P.() -> Unit)? = null)

          // Overlay drawn over the filtered result; composites in declared order.
          fun <P : ShaderUniforms> overlay(
            shader: GeneratorShader<P>,
            blendMode: BlendMode = BlendMode.SrcOver,
            uniforms: (P.() -> Unit)? = null,
          )
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Quick start
    Text(
      text = "Quick start",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "Declare one filter stage with a shader, here Duotone from the cloudy-shaders " +
        "package. The uniforms block runs per draw, so reading snapshot state inside it " +
        "invalidates only the draw — never a recomposition. The uniforms of a lens shader " +
        "extend MirageLensUniforms: lensCenter defaults to the node center and lensSize to " +
        "the node size. The shader itself has to limit its effect to that lens, as the " +
        "ThinFilm example does.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        @OptIn(ExperimentalMirage::class)
        @Composable
        fun DuotonePoster(image: Painter) {
          Box(
            modifier = Modifier.mirage {
              filter(CloudyTextures.Duotone) {
                shadow(Color(0xFF1B1B3A))
                highlight(Color(0xFFFFE8C7))
              }
            },
          ) {
            Image(painter = image, contentDescription = null)
          }
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Ready-made shaders
    Text(
      text = "Ready-made shaders",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    PresetTable()

    Spacer(modifier = Modifier.height(12.dp))

    Callout(
      text = "CloudyTextures is in the separate package com.github.skydoves:cloudy-shaders. Use " +
        "the same version as cloudy. Modifier.cloudy(sky, texture) makes a panel out of " +
        "one, with a shape, a tint and a fallback color.",
      type = CalloutType.INFO,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Clock
    Text(
      text = "Clock",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "The clock drives the standard mirageTime uniform (seconds since attach). The " +
        "pipeline owns a single frame loop, so every time-driven stage advances off one clock. " +
        "Auto only spins the loop when some stage's kernel actually references mirageTime.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        // Default: drives mirageTime; the loop runs only if a stage references it.
        Modifier.mirage(clock = MirageClock.Auto) { /* ... */ }

        // Freezes time at its last value; no frame loop runs.
        Modifier.mirage(clock = MirageClock.Paused) { /* ... */ }

        // A constant mirageTime with no loop — deterministic, for screenshot tests of animated shaders.
        Modifier.mirage(clock = MirageClock.Fixed(seconds = 1.5f)) { /* ... */ }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Overlays
    Text(
      text = "Overlays",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "A filter transforms the content; an overlay (a generator, which does not read the " +
        "content) is drawn over the filtered result. Filters chain in declared order, then " +
        "overlays composite over them in declared order under blendMode. The pipeline " +
        "orders them correctly regardless of which you declare first.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        class VignetteUniforms : ShaderUniforms() {
          val amount by uniform(0.6f)
        }

        val Vignette = MirageShader.generate("vignette", ::VignetteUniforms) { xy ->
          val d = distance(xy / mirageResolution, float2(0.5f, 0.5f))
          half4(half3(0f), half(smoothstep(0.4f, 0.75f, d) * amount))
        }

        @OptIn(ExperimentalMirage::class)
        @Composable
        fun ChainedPoster() {
          Box(
            modifier = Modifier.mirage {
              // Grade the content, then darken its corners.
              filter(CloudyTextures.Duotone)
              overlay(Vignette)
            },
          ) { /* ... */ }
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Fallback
    Text(
      text = "Fallback",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "When no stage can render on the device, the content passes through unchanged. Pass " +
        "MirageFallback.Content to apply another modifier in place of the pipeline. It is " +
        "ignored if any stage renders. MirageFallback.Solid fills the node with a color " +
        "instead. Over a sky it also shows while the effect is not ready, so use it with an " +
        "opaque color for an effect that has to hide the backdrop.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        Modifier.mirage(
          fallback = MirageFallback.Content(Modifier.background(Color.White.copy(alpha = 0.2f))),
        ) {
          filter(MyLens)
        }

        Modifier.mirage(sky = sky, fallback = MirageFallback.Solid(Color.DarkGray)) {
          filter(CloudyTextures.Mosaic)
        }
      """,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Author your own shader
    Text(
      text = "Author your own shader",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text = "A shader is a kernel plus a ShaderUniforms subclass. Declare uniforms with by " +
        "uniform(...) / by uniformColor(...) — the property name is the shader uniform " +
        "identifier, and declaration order is the binding order. MirageShader.imageFilter " +
        "authors a full half4 main(float2 xy) that samples the content through the " +
        "auto-declared content shader (content.eval(xy)); MirageShader.colorFilter authors only " +
        "half4 kernel(float2 p, half4 src) and codegen wraps the content sampling for you.",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        @OptIn(ExperimentalMirage::class)
        class TintVignetteUniforms : ShaderUniforms() {
          // Property name == shader uniform identifier; declaration order == binding order.
          val tint: UniformColor by uniformColor(Color(0xFF5C6BC0))
          val amount: UniformFloat by uniform(0.4f)
          val vignette: UniformFloat by uniform(0.6f)
        }

        // An image filter authors the whole main() and can sample the content anywhere with content.eval.
        // The standard uniform mirageResolution is auto-declared when referenced by name.
        @OptIn(ExperimentalMirage::class)
        val TintVignette = MirageShader.imageFilter(
          name = "tint-vignette",
          uniformsFactory = ::TintVignetteUniforms,
          agsl = TINT_VIGNETTE_KERNEL,
        )
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        // Same source compiles as AGSL (Android) and SKSL (Skia). No derivatives, no preprocessor,
        // no raw frag-coord — the runtime hands coordinates in via main's `xy` argument.
        private const val TINT_VIGNETTE_KERNEL = ""${'"'}
          half4 main(float2 xy) {
            half4 src = content.eval(xy);
            // Mix a flat tint into the content.
            half3 tinted = mix(src.rgb, tint.rgb, half(amount));
            // Radial darkening toward the edges of the pane.
            float2 uv = xy / mirageResolution;
            float d = distance(uv, float2(0.5));
            float v = 1.0 - vignette * smoothstep(0.3, 0.75, d);
            return half4(tinted * half(v), src.a);
          }
        ""${'"'}
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        // Apply the authored shader exactly like a ready-made one.
        Modifier.mirage {
          filter(TintVignette) {
            tint(Color(0xFF7E57C2))
            amount(0.5f)
          }
        }
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Text(
      text =
      "content.eval reads transparent outside the content on every platform, and possibly in " +
        "the parts that a parent clips away. To repeat the color of the edge instead, limit the " +
        "coordinates to the centers of the outermost pixels:",
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(12.dp))

    CodeBlock(
      code = """
        half4 color = content.eval(clamp(p, float2(0.5), mirageResolution - 0.5));
      """,
    )

    Spacer(modifier = Modifier.height(12.dp))

    Callout(
      text = "Lint constraints: a kernel must not use derivative functions (fwidth / dFdx / " +
        "dFdy), any preprocessor directive (#), or the raw sk_FragCoord builtin — none compile " +
        "as a runtime shader. A color filter kernel reaches content only through its src " +
        "argument; an overlay kernel must not reference content at all.",
      type = CalloutType.WARNING,
    )

    Spacer(modifier = Modifier.height(32.dp))

    // Notes
    Text(
      text = "Notes",
      style = DocsTheme.typography.h2,
      color = DocsTheme.colors.onBackground,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Text(
      text = """
        • Android API 33+ and Skia targets (iOS, macOS, Desktop, Web) run the full effect.
        • Android API 29-32 renders one filter on the sky overload, and filters with a color matrix, such as Duotone, on the content. It skips overlays, raw shaders, and shaders that read mirageTime or a texture other than the content.
        • Android API 23-28 renders filters with a color matrix only.
        • The pipeline block runs once (its stage list is the node's equality key); each stage's uniforms block runs per draw.
        • Compiled programs are cached process-wide by shader source, so reusing a shader or toggling enabled never recompiles.
        • Defaults live in the uniforms, not as shader constants, so every value is animatable and changing one never recompiles.
        • enabled = false bypasses the whole pipeline and passes the content through unmodified.
      """.trimIndent(),
      style = DocsTheme.typography.body,
      color = DocsTheme.colors.onSurfaceVariant,
    )

    Spacer(modifier = Modifier.height(48.dp))
  }
}

@Composable
private fun PresetTable() {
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
        text = "Shader",
        style = DocsTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = DocsTheme.colors.onSurface,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "Family",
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

    PresetRow(
      "Reeded",
      "Image filter",
      "Reeded or fluted glass: ribs that split the backdrop into stripes.",
    )
    PresetRow(
      "Frosted",
      "Image filter",
      "Sand-blasted glass: a blur that keeps a fine grain.",
    )
    PresetRow(
      "Mosaic",
      "Image filter",
      "Flat cells that hide the detail of the backdrop. This is not a security feature.",
    )
    PresetRow(
      "Duotone",
      "Color filter",
      "Two colors in place of all others. It also draws on Android 6 to 9.",
    )
  }
}

@Composable
private fun PresetRow(name: String, family: String, description: String) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(DocsTheme.colors.surface)
      .padding(12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "CloudyTextures.$name",
      style = DocsTheme.typography.code,
      color = DocsTheme.colors.primary,
      modifier = Modifier.weight(1f),
    )
    Text(
      text = family,
      style = DocsTheme.typography.bodySmall,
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
