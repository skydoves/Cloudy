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
import com.skydoves.cloudy.internal.MiragePipelineBuilder
import com.skydoves.cloudy.internal.MirageProgramCache
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.currentDialect
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import io.kotest.matchers.types.shouldNotBeSameInstanceAs
import javax.swing.SwingUtilities

private const val FRAMES = 5

private class CountedUniforms : ShaderUniforms() {
  val amount by uniform(0f)
}

/** Redrawing with new uniform values must neither mint uniforms nor lower a shader again. */
internal class MirageProgramResolutionTest :
  FunSpec({

    test("redrawing a filter and an overlay does not mint their uniforms again") {
      var minted = 0
      var draws = 0
      var amount by mutableFloatStateOf(0f)
      val factory = {
        minted++
        CountedUniforms()
      }
      val filterKernel = "half4 kernel(float2 p, half4 src) { return src * half(amount); }"
      val overlayKernel = "half4 main(float2 xy) { return half4(half(amount)); }"
      val filter = MirageShader.colorFilter("counted-filter", factory, filterKernel, filterKernel)
      val overlay = MirageShader.generate("counted-overlay", factory, overlayKernel, overlayKernel)

      var redraws = 0
      var mintedAgain = 0
      // Compose also delivers state changes on the Swing thread. From another thread, that delivery
      // can still be running when render() looks for work, and the frame is then not redrawn.
      SwingUtilities.invokeAndWait {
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
          redraws = draws - firstDraws
          mintedAgain = minted - afterFirstFrame
        }
      }
      redraws shouldBe FRAMES
      mintedAgain shouldBe 0
    }

    // Every lowering returns a new CachedProgram, so the same instance means it was not lowered again.
    test("a stage lowers its shader once however often the draw path reads its program") {
      val kernel = "half4 kernel(float2 p, half4 src) { return src * half(amount); }"
      val generator = "half4 main(float2 xy) { return half4(half(amount)); }"
      val stages = MiragePipelineBuilder().apply {
        filter(MirageShader.colorFilter("once-filter", ::CountedUniforms, kernel, kernel))
        overlay(MirageShader.generate("once-overlay", ::CountedUniforms, generator, generator))
      }.stages

      for (stage in stages) {
        stage as Stage.Program
        val first = stage.program.shouldNotBeNull()
        stage.program shouldBeSameInstanceAs first
        val loweredAgain =
          MirageProgramCache.obtain(stage.shader, currentDialect(), first.compiled.schema)
        loweredAgain shouldNotBeSameInstanceAs first
      }
    }
  })
