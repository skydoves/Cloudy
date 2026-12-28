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

package examples

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.abs
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.edsl.x
import com.skydoves.cloudy.edsl.y
import com.skydoves.cloudy.mirage
import stage.Covers
import stage.Props

// docs:start
class GlintUniforms : ShaderUniforms() {
  val at by uniform(0.5f)
  val spread by uniform(0.2f)
}

val Glint = MirageShader.generate("glint", ::GlintUniforms) { xy ->
  val along = (xy.x + xy.y) / (mirageResolution.x + mirageResolution.y)
  val light = 1f - smoothstep(0f, spread, abs(along - at))
  half4(light * 0.8f) // White, premultiplied
}
// docs:end

@Composable
fun Glint(props: Props) {
  // docs:start
  Covers(
    Modifier.mirage {
      filter(TwoInks)
      overlay(Glint) {
        at(props.number("position", 0.5f, 0f..1f))
        spread(props.number("spread", 0.2f, 0.02f..0.5f))
      }
    },
  )
  // docs:end
}
