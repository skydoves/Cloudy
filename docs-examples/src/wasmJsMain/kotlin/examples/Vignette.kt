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
package examples

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.mirage
import stage.Covers
import stage.Props

// docs:start
@OptIn(ExperimentalMirage::class)
class VignetteUniforms : ShaderUniforms() {
  val strength by uniform(0.6f)
}

@OptIn(ExperimentalMirage::class)
val Vignette = MirageShader.imageFilter("vignette", ::VignetteUniforms) { content, xy ->
  val src = content.eval(xy)
  val fromCenter = length(xy / mirageResolution - float2(0.5f, 0.5f))
  val shade = 1f - strength * smoothstep(0.3f, 0.75f, fromCenter)
  half4(src.rgb * half(shade), src.a)
}
// docs:end

@OptIn(ExperimentalMirage::class)
@Composable
fun Vignette(props: Props) {
  // docs:start
  Covers(
    Modifier.mirage {
      filter(Vignette) { strength(props.number("strength", 0.8f, 0f..1f)) }
    },
  )
  // docs:end
}
