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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private const val FRAMES = 5

private class CountedUniforms : ShaderUniforms() {
  val amount by uniform(0f)
}

/**
 * Lowering a shader mints a probe from its uniforms factory, so counting factory calls counts how often
 * the pipeline resolves a program. Redrawing with new uniform values must not resolve it again.
 */
internal class MirageProgramResolutionTest :
  FunSpec({

    test("redrawing a filter and an overlay does not lower their shaders again") {
      var minted = 0
      var draws = 0
      var amount by mutableFloatStateOf(0f)
      val factory = {
        minted++
        CountedUniforms()
      }
      val filterKernel = "half4 kernel(float2 p, half4 src) { return src * half(amount); }"
      val overlayKernel = "half4 main(float2 xy) { return half4(half(amount)); }"
      val filter = MirageShader.colorize("counted-filter", factory, filterKernel, filterKernel)
      val overlay = MirageShader.generate("counted-overlay", factory, overlayKernel, overlayKernel)

      ImageComposeScene(32, 32, Density(1f)) {
        Box(
          Modifier.size(32.dp).mirage {
            filter(filter) {
              draws++
              this.amount(amount)
            }
            overlay(overlay) { this.amount(amount) }
          }.background(Color.Gray),
        )
      }.use { scene ->
        scene.render(0L)
        val afterFirstFrame = minted
        val firstDraws = draws
        for (frame in 1..FRAMES) {
          amount = frame / 10f
          Snapshot.sendApplyNotifications()
          scene.render(frame * 16_000_000L)
        }
        draws - firstDraws shouldBe FRAMES
        minted - afterFirstFrame shouldBe 0
      }
    }
  })
