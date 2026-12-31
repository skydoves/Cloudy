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

import com.skydoves.cloudy.internal.AndroidBackend
import com.skydoves.cloudy.internal.Stage
import com.skydoves.cloudy.internal.mirageElement
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
internal class MirageReenableTest {
  @Test
  @Config(sdk = [34])
  fun reenableSharesTheCachedRuntimeShader() {
    val body = "half4 main(float2 p) { return half4(0.375); }"
    val shader = MirageShader.imageFilter("toggle", { object : ShaderUniforms() {} }, body)
    fun element(on: Boolean) = mirageElement(null, MirageClock.Paused, on) { filter(shader) }
    fun runtime(stage: Stage) = (
      checkNotNull(
        (stage as Stage.ProgramFilter).program,
      ).backend.backend as AndroidBackend.Agsl
      ).shader

    val node = element(true).create()
    val first = runtime(node.stages.single())
    element(false).update(node)
    element(true).update(node)
    assertSame(first, runtime(node.stages.single()))
    assertSame(first, runtime(element(true).create().stages.single()))
  }
}
