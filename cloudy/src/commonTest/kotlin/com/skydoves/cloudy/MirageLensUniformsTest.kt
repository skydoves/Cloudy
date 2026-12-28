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

internal class MirageLensUniformsTest :
  FunSpec({
    test("a lens covers the whole node by default") {
      val uniforms = GlowTestUniforms()
      uniforms.lensCenter.value.shouldBe(Offset.Unspecified)
      uniforms.lensSize.value.shouldBe(Size.Unspecified)
      uniforms.cornerRadius.value.shouldBe(50f)
      uniforms.lightDir.value.shouldBe(Offset(-1f, -1f))
    }
  })
