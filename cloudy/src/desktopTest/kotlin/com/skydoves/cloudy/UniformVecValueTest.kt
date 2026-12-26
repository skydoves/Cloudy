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

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

private class VecUniforms : ShaderUniforms() {
  val three by uniform3(floatArrayOf(1f, 2f, 3f))
  val four by uniform4(floatArrayOf(1f, 2f, 3f, 4f))
}

internal class UniformVecValueTest :
  FunSpec({

    test("a direct write of the wrong length fails") {
      val uniforms = VecUniforms()
      shouldThrow<IllegalArgumentException> { uniforms.three.value = FloatArray(4) }
      shouldThrow<IllegalArgumentException> { uniforms.four.value = FloatArray(3) }
      uniforms.three.value shouldBe floatArrayOf(1f, 2f, 3f)
      uniforms.four.value shouldBe floatArrayOf(1f, 2f, 3f, 4f)
    }

    test("a direct write stores a copy") {
      val uniforms = VecUniforms()
      val three = floatArrayOf(4f, 5f, 6f)
      val four = floatArrayOf(4f, 5f, 6f, 7f)
      uniforms.three.value = three
      uniforms.four.value = four
      three[0] = 0f
      four[0] = 0f
      uniforms.three.value shouldBe floatArrayOf(4f, 5f, 6f)
      uniforms.four.value shouldBe floatArrayOf(4f, 5f, 6f, 7f)
    }
  })
