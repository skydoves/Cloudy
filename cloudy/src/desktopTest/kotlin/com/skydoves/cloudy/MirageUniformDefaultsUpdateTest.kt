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
package com.skydoves.cloudy

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.assertions.withClue
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import org.jetbrains.skia.Image

private const val SCENE_PX = 96

/** A color fill whose only input is the declared default of its single uniform. */
private class FillUniforms(fill: Color) : ShaderUniforms() {
  val fill by uniformColor(fill)
}

private const val FILL_OVERLAY = "half4 main(float2 xy) { return half4(fill); }"

private fun fillOverlay(color: Color) =
  MirageShader.generate("fill", { FillUniforms(color) }, agsl = FILL_OVERLAY, sksl = FILL_OVERLAY)

/**
 * Drives `Modifier.mirage` through a real composition and swaps the shader for one that shares its
 * kernel but declares different uniform defaults. The swapped node must draw what a node created with
 * the second shader draws.
 */
internal class MirageUniformDefaultsUpdateTest :
  FunSpec({

    test("switching presets under one retained uniforms block redraws with the new preset") {
      val block: ThinFilmTestUniforms.() -> Unit = { thinFilmIntensity(0.9f) }
      assertSwapMatchesFresh(ThinFilmLooks.Saturated, ThinFilmLooks.Pale) { filter(it, block) }
    }

    test("writing a preset that shares a kernel to a state holder redraws with it") {
      var look by mutableStateOf(ThinFilmLooks.Saturated)
      val swapped = renderAcross({ look = ThinFilmLooks.Pale }, { look }) { filter(it) }
      val pale = scene({ ThinFilmLooks.Pale }) { filter(it) }.use { pixels(it.render(0L)) }

      swapped.contentEquals(pale) shouldBe true
    }

    test("switching an overlay to a new default redraws with that default") {
      assertSwapMatchesFresh(fillOverlay(Color.Red), fillOverlay(Color.Blue)) { overlay(it) }
    }
  })

private fun <S> assertSwapMatchesFresh(first: S, second: S, stage: MirageScope.(S) -> Unit) {
  var useSecond by mutableStateOf(false)
  val swapped = renderAcross({ useSecond = true }, { if (useSecond) second else first }, stage)
  val freshFirst = scene({ first }, stage).use { pixels(it.render(0L)) }
  val freshSecond = scene({ second }, stage).use { pixels(it.render(0L)) }

  withClue("the two shaders must be distinguishable") {
    freshFirst.contentEquals(freshSecond) shouldBe false
  }
  withClue("still draws the first shader") { swapped.contentEquals(freshFirst) shouldBe false }
  withClue("draws the second shader") { swapped.contentEquals(freshSecond) shouldBe true }
}

/** Renders one frame, runs [change], and returns the pixels once the change has settled. */
private fun <S> renderAcross(
  change: () -> Unit,
  shader: () -> S,
  stage: MirageScope.(S) -> Unit,
): ByteArray {
  var compositions = 0
  val after = onSwingThread {
    scene({ shader().also { compositions++ } }, stage).use { scene ->
      scene.render(0L)
      change()
      Snapshot.sendApplyNotifications()
      scene.render(16_000_000L)
      pixels(scene.render(32_000_000L))
    }
  }
  withClue("the change must recompose") { compositions shouldBe 2 }
  return after
}

private fun <S> scene(shader: () -> S, stage: MirageScope.(S) -> Unit): ImageComposeScene =
  ImageComposeScene(SCENE_PX, SCENE_PX, Density(1f)) {
    val current = shader()
    Box(Modifier.size(SCENE_PX.dp).mirage { stage(current) }.background(Color(0xFF8899AA)))
  }

private fun pixels(image: Image): ByteArray =
  requireNotNull(image.peekPixels()) { "raster scene image must expose its pixels" }.buffer.bytes
