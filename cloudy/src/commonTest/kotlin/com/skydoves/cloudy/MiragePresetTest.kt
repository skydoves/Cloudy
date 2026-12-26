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

package com.skydoves.cloudy

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/**
 * Pins the [MirageShaders] preset defaults.
 *
 * Each preset's look lives entirely in its uniforms' declared defaults, so these are the values a visual
 * regression would move. This test mints a fresh uniforms instance from each shader's `uniformsFactory` and
 * asserts the handle defaults in lockstep over the typed schema.
 */
internal class MiragePresetTest :
  FunSpec({

    context("shared lens framing defaults (auto: node-framed at bind time)") {
      // Every lens-shaped preset starts unframed: Unspecified lens geometry resolves to the node's
      // center / full size when bound (see bindUniforms), so a bare preset covers the node it is
      // attached to. A fixed default would pin the lens at the origin and leave the rest of the node
      // as kernel passthrough. cornerRadius / lightDir keep the built-in liquid-glass values.
      fun assertLensDefaults(uniforms: MirageLensUniforms) {
        uniforms.lensCenter.value.shouldBe(Offset.Unspecified)
        uniforms.lensSize.value.shouldBe(Size.Unspecified)
        uniforms.cornerRadius.value.shouldBe(50f)
        uniforms.lightDir.value.shouldBe(Offset(-1f, -1f))
      }

      test("ThinFilm / Foil share the auto lens framing defaults") {
        assertLensDefaults(MirageShaders.ThinFilm.uniformsFactory())
        assertLensDefaults(MirageShaders.Foil.uniformsFactory())
      }
    }

    test("ThinFilm keeps the values of the former default look") {
      val uniforms = MirageShaders.ThinFilm.uniformsFactory()
      uniforms.thinFilmIntensity.value.shouldBe(0.6f)
      uniforms.thinFilmGain.value.shouldBe(3.0f)
      uniforms.thinFilmKRGB.value.toList().shouldBe(listOf(1f, 1.18f, 1.42f, 0f))
      uniforms.thinFilmFloor.value.shouldBe(0.12f)
      uniforms.thinFilmWashout.value.shouldBe(0.16f)
      uniforms.thinFilmModulate.value.shouldBe(1f)
      uniforms.thinFilmRimBoost.value.shouldBe(0f)
      uniforms.thinFilmPoolFrac.value.shouldBe(0.7f)
    }

    context("Foil overlay defaults carry the recipe-era values") {
      test("the 5 foil/sparkle defaults are in lockstep") {
        val p = MirageShaders.Foil.uniformsFactory()
        p.foilBands.value.shouldBe(5f)
        p.foilPhase.value.shouldBe(0f)
        p.thinFilmGain.value.shouldBe(3.6f)
        p.sparkleDensity.value.shouldBe(16f)
        p.sparkleAmplitude.value.shouldBe(0.3f)
      }
    }
  })
