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
package demo.shader

import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.x

class LoupeUniforms : ShaderUniforms() {
  val zoom by uniform(1.9f)
}

/**
 * A round magnifying glass that fills its node. It reads neither the time nor a texture, so Android 10
 * to 12L run it over a sky too.
 */
val Loupe = MirageShader.imageFilter("loupe", ::LoupeUniforms) { content, xy ->
  val center = mirageResolution * 0.5f
  val ray = xy - center
  val reach = length(ray) / center.x
  // Straight in the middle and bent back to the scene at the rim, as a thick lens does.
  val bend = mix(1f / zoom, 1f, reach * reach * reach)
  val color = content.eval(center + ray * bend)
  val shade = 1f - 0.45f * smoothstep(0.72f, 1f, reach)
  half4(color.rgb * half(shade), color.a)
}
