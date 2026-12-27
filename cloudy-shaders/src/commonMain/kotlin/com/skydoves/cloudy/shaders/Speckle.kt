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

package com.skydoves.cloudy.shaders

import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.edsl.Float1
import com.skydoves.cloudy.edsl.Float2
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.fract
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.shaderFunction
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y

/**
 * A random value in `0..1` for each pixel, the same in every frame.
 *
 * It repeats every 256 px. That is too far apart to see, and it keeps the numbers small: a large position
 * leaves few bits for the fraction, and GPUs then disagree about it. It avoids `sin` for the same reason.
 *
 * The first two factors are `1/p` and `1/p^2` for the plastic number `p`, which spread the pixels evenly over
 * `0..1`. The two products after that break up the lattice they leave behind.
 */
internal val speckle by shaderFunction(Float2, Float1) { position ->
  val cell = fract(floor(position) / 256f) * 256f
  val h = fract(cell * float2(0.75487767f, 0.56984029f))
  val k = fract((h.x + 1.37f) * (h.y + 2.11f) * 91.7f)
  fract((k + h.x) * (k + h.y + 0.73f) * 57.3f)
}
