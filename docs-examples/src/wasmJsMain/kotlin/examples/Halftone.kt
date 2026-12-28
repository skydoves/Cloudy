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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.luma
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mix
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.mirage
import stage.Covers
import stage.Props

// docs:start
class TwoInksUniforms : ShaderUniforms() {
  val ink by uniformColor(Color(0xFF1A0A3C))
  val paper by uniformColor(Color(0xFFF3EFE4))
  val amount by uniform(1f)
}

val TwoInks = MirageShader.colorFilter("two-inks", ::TwoInksUniforms) { src ->
  val printed = ink.rgb * src.a + (paper.rgb - ink.rgb) * luma(src.rgb)
  half4(mix(src.rgb, printed, amount), src.a)
}
// docs:end

@Composable
fun Halftone(props: Props) {
  // docs:start
  Covers(
    Modifier.mirage {
      filter(TwoInks) {
        ink(props.color("ink", 0xFF1A0A3C))
        paper(props.color("paper", 0xFFF3EFE4))
        amount(props.number("amount", 1f, 0f..1f))
      }
      dots(props.number("cell", 11f, 2f..32f).dp)
    },
  )
  // docs:end
}
