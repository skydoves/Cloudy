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

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.b
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.g
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.mirageTime
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.r
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.times

// 1. 배경의 색을 정해진 식으로 바꾸는 필터: 배경 * gain, 빨강에는 lift를 더함
internal class MarkUniforms : ShaderUniforms() {
  val gain by uniform(0.5f)
  val lift by uniform(0.25f)
}

internal val Mark = MirageShader.imageFilter("mark", ::MarkUniforms) { content, xy ->
  val src = content.eval(xy)
  half4(src.r * gain + lift, src.g * gain, src.b * gain, src.a)
}

internal fun Modifier.marked(sky: Sky, gain: Float = 0.5f): Modifier =
  mirage(sky = sky) { filter(Mark) { gain(gain) } }

// 2. 같은 셰이더를 텍스처로
internal fun Modifier.markedTexture(sky: Sky): Modifier =
  cloudy(sky = sky, texture = Mark { gain(0.5f) }, fallback = Color.Magenta)

// 3. 시간이 흐르면 바뀌는 셰이더 (Android 13 이상과 다른 플랫폼)
internal class PulseUniforms : ShaderUniforms()

internal val Pulse = MirageShader.imageFilter("pulse", ::PulseUniforms) { content, xy ->
  val src = content.eval(xy)
  half4(src.rgb * fract(mirageTime), src.a)
}

internal fun Modifier.pulsing(sky: Sky): Modifier = mirage(sky = sky) { filter(Pulse) }

// 4. 흐림의 설정
internal fun Modifier.fading(sky: Sky): Modifier = cloudy(
  sky = sky,
  radius = 12.dp,
  progressive = CloudyProgressive.TopToBottom(start = 0f, end = 0.5f),
  tint = Color.Red.copy(alpha = 0.25f),
  fallback = BlurFallback.CpuBlur,
)

// 5. 셰이더가 돌지 않는 곳에서 보일 색
internal fun Modifier.markedOr(sky: Sky): Modifier =
  mirage(sky = sky, fallback = MirageFallback.Solid(Color.Magenta)) { filter(Mark) }

// 6. 빛
internal fun Modifier.lit(sky: Sky, x: Float): Modifier = cloudy(
  sky = sky,
  radius = 12.dp,
  light = LiquidGlassLight(androidx.compose.ui.geometry.Offset(x, 0.5f)),
)
