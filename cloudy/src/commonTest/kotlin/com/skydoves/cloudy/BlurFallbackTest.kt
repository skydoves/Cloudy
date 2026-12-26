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

import androidx.compose.ui.graphics.Color
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

internal class BlurFallbackTest :
  FunSpec({

    test("fallbacks that show the same thing are equal") {
      BlurFallback.ColorOverlay(Color.Red) shouldBe BlurFallback.ColorOverlay(Color.Red)
      BlurFallback.ColorOverlay(Color.Red).hashCode() shouldBe
        BlurFallback.ColorOverlay(Color.Red).hashCode()
      BlurFallback.ColorOverlay() shouldBe BlurFallback.ColorOverlay(Color.Unspecified)
      BlurFallback.ColorOverlay(Color.Red) shouldNotBe BlurFallback.ColorOverlay(Color.Blue)
      BlurFallback.ColorOverlay() shouldNotBe BlurFallback.CpuBlur
    }

    test("a given color wins over the tint, even a transparent one") {
      BlurFallback.ColorOverlay(Color.Red).overlayColor(tint = Color.Blue) shouldBe Color.Red
      BlurFallback.ColorOverlay(Color.Transparent).overlayColor(tint = Color.Blue) shouldBe
        Color.Transparent
    }

    test("without a color the overlay is the tint, then the default") {
      BlurFallback.ColorOverlay().overlayColor(tint = Color.Blue) shouldBe Color.Blue
      BlurFallback.ColorOverlay().overlayColor(tint = Color.Transparent) shouldBe
        CloudyDefaults.DefaultScrimColor
    }
  })
