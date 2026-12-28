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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.internal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.DuotoneTestUniforms
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.FilterShader
import com.skydoves.cloudy.MirageClock
import com.skydoves.cloudy.MirageScope
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.TestShaders
import com.skydoves.cloudy.ThinFilmLooks
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private class InlineUniforms(gain: Float, weight: Float, tileMode: TileMode) : ShaderUniforms() {
  val gain by uniform(gain)
  val weights by uniform(floatArrayOf(weight, 0f))
  val mask by texture(tileMode = tileMode)
}

/** Builds the shader the way an inline call site does: a new shader and factory lambda each time. */
private fun inlineShader(
  gain: Float,
  weight: Float,
  tileMode: TileMode = TileMode.Clamp,
): FilterShader<InlineUniforms> {
  val kernel = "half4 kernel(float2 p, half4 src) { return src; }"
  return MirageShader.colorFilter("inline", {
    InlineUniforms(gain, weight, tileMode)
  }, kernel, kernel)
}

private fun inlineStages(tileMode: TileMode): List<Stage> = MiragePipelineBuilder()
  .apply { filter(inlineShader(gain = 1f, weight = 2f, tileMode)) }
  .stages

private fun <P : ShaderUniforms> elementOf(
  shader: FilterShader<P>,
  block: (P.() -> Unit)?,
): EffectElement = mirageElement(sky = null, MirageClock.Auto, enabled = true) {
  filter(shader, block)
}

/**
 * [EffectElement] equality must include the per-stage uniforms-block identity, so a recomposition that
 * re-creates the block (e.g. to feed a freshly measured lens center or an animated uniform) produces
 * an *unequal* element and Compose calls `update()` to adopt it. If equality excluded the blocks, the
 * node would freeze on whatever block it first captured and never see a later-seeded lens center.
 *
 * This tests the equality contract directly (pure logic, no GraphicsContext); the "cheap update()
 * path when only blocks changed" lives in [EffectNode.update] and is covered by the desktop raster /
 * cache tests plus the on-device screenshot specs.
 */
internal class MirageElementEqualityTest :
  FunSpec({

    fun element(block: (ShaderUniforms.() -> Unit)?): EffectElement =
      mirageElement(sky = null, MirageClock.Auto, enabled = true) {
        filter(ThinFilmLooks.Saturated, block)
      }

    test("same shader but different block instances are unequal (update runs on recomposition)") {
      // Two distinct lambda instances, as a recomposition would produce, over the same shader. The body
      // is irrelevant to equality — only the reference identity is compared.
      val first = element { }
      val second = element { }

      (first == second).shouldBe(false)
    }

    test("the same block instance yields equal elements (no needless update)") {
      val block: ShaderUniforms.() -> Unit = { }
      val first = element(block)
      val second = element(block)

      (first == second).shouldBe(true)
      first.hashCode().shouldBe(second.hashCode())
    }

    test("a null block equals another null block (uniforms-less pipelines reconcile)") {
      val first = element(null)
      val second = element(null)

      (first == second).shouldBe(true)
    }

    test(
      "presets that share a kernel but not their defaults are unequal (update runs on a look change)",
    ) {
      // Compose skips update() for an equal element, so the element has to carry the difference or the
      // node keeps drawing the first look.
      val block: ShaderUniforms.() -> Unit = { }

      (elementOf(ThinFilmLooks.Saturated, block) == elementOf(ThinFilmLooks.Pale, block))
        .shouldBe(false)
      (elementOf(ThinFilmLooks.Saturated, null) == elementOf(ThinFilmLooks.Pale, null))
        .shouldBe(false)
    }

    test("a look change keeps the pipeline structure, so programs are not rebuilt") {
      val saturated = MiragePipelineBuilder().apply { filter(ThinFilmLooks.Saturated) }.stages
      val pale = MiragePipelineBuilder().apply { filter(ThinFilmLooks.Pale) }.stages

      sameStructure(saturated, pale).shouldBe(true)
    }

    test("a new color matrix updates the node but keeps the pipeline structure") {
      // What an inline call site does on each recomposition: the lambda captures, so it is a new one.
      fun shader(scale: Float) = MirageShader.colorFilter(
        "graded",
        ::DuotoneTestUniforms,
        "half4 kernel(float2 p, half4 src) { return src; }",
        colorMatrix = { ColorMatrix().apply { setToScale(scale, scale, scale, 1f) } },
      )
      val first = shader(0.5f)
      val second = shader(0.6f)

      (first == second).shouldBe(false)
      (elementOf(first, null) == elementOf(second, null)).shouldBe(false)
      sameStructure(
        MiragePipelineBuilder().apply { filter(first) }.stages,
        MiragePipelineBuilder().apply { filter(second) }.stages,
      ).shouldBe(true)
    }

    test("a new content blur updates the node but keeps the pipeline structure") {
      fun shader(radius: Int) = MirageShader.imageFilter(
        "soft",
        ::DuotoneTestUniforms,
        contentBlur = { radius.dp },
      ) { content, xy -> content.eval(xy) }
      val first = shader(2)
      val second = shader(3)

      (first == second).shouldBe(false)
      (elementOf(first, null) == elementOf(second, null)).shouldBe(false)
      sameStructure(
        MiragePipelineBuilder().apply { filter(first) }.stages,
        MiragePipelineBuilder().apply { filter(second) }.stages,
      ).shouldBe(true)
    }

    test("a new cover color updates the node but keeps its effect") {
      val sky = Sky()
      fun covered(color: Color) =
        mirageElement(sky, MirageClock.Auto, true, emptyList(), mirageOnly.copy(cover = color))
      val first = covered(Color.Red)

      (first == covered(Color.Red)).shouldBe(true)
      (first == covered(Color.Blue)).shouldBe(false)
      first.create().effect.shouldBe(covered(Color.Blue).create().effect)
    }

    test("a pipeline whose captured default changes is unequal even when it reuses one shader") {
      var gain = 1f
      val kernel = "half4 kernel(float2 p, half4 src) { return src; }"
      val shader = MirageShader.colorFilter(
        "captured",
        { InlineUniforms(gain, 0f, TileMode.Clamp) },
        kernel,
        kernel,
      )
      val before = elementOf(shader, null)
      gain = 2f

      (before == elementOf(shader, null)).shouldBe(false)
    }

    test("shaders are equal by program and default values, not by factory identity") {
      (ThinFilmLooks.Saturated == ThinFilmLooks.Pale).shouldBe(false)
      ThinFilmLooks.Saturated.runsSameProgram(ThinFilmLooks.Pale).shouldBe(true)

      val first = inlineShader(gain = 1f, weight = 2f)
      val second = inlineShader(gain = 1f, weight = 2f)
      (first == second).shouldBe(true)
      first.hashCode().shouldBe(second.hashCode())
    }

    test("a shader rebuilt with a fresh uniforms factory is equal while its defaults are equal") {
      val first = elementOf(inlineShader(gain = 1f, weight = 2f), null)
      val second = elementOf(inlineShader(gain = 1f, weight = 2f), null)

      (first == second).shouldBe(true)
      first.hashCode().shouldBe(second.hashCode())
    }

    test("a changed scalar, array, or tile mode default makes the element unequal") {
      val base = elementOf(inlineShader(gain = 1f, weight = 2f), null)

      (base == elementOf(inlineShader(gain = 3f, weight = 2f), null)).shouldBe(false)
      (base == elementOf(inlineShader(gain = 1f, weight = 4f), null)).shouldBe(false)
      (base == elementOf(inlineShader(gain = 1f, weight = 2f, TileMode.Mirror), null))
        .shouldBe(false)
    }

    test("a tile mode written by a uniforms block does not change equality or the next draw") {
      val drawn = inlineStages(TileMode.Clamp)
      val uniforms = (drawn.single() as Stage.Program).uniforms
      (uniforms as InlineUniforms).mask.tileMode = TileMode.Repeated

      sameDefaults(uniforms, (inlineStages(TileMode.Clamp).single() as Stage.Program).uniforms)
        .shouldBe(true)
      sameDefaults(uniforms, (inlineStages(TileMode.Repeated).single() as Stage.Program).uniforms)
        .shouldBe(false)

      resetToDefaults(uniforms, UniformSchema(uniforms.schemaEntries))
      uniforms.mask.tileMode.shouldBe(TileMode.Clamp)
    }

    test("a content-source element is never equal to a backdrop element of the same pipeline") {
      // The merged node carries its stage-0 source in the equality key: a content-source pipeline (null
      // sky) must reconcile distinctly from an otherwise-identical backdrop pipeline, or Compose would keep the
      // wrong source. Backdrop carries a Sky, a content source carries none, so their keys differ.
      val block: ShaderUniforms.() -> Unit = { }
      val pipeline: MirageScope.() -> Unit = { filter(ThinFilmLooks.Saturated, block) }
      val contentSource = mirageElement(sky = null, MirageClock.Auto, enabled = true, pipeline)
      val backdrop = mirageElement(Sky(), MirageClock.Auto, enabled = true, pipeline)

      (contentSource == backdrop).shouldBe(false)
    }
  })
