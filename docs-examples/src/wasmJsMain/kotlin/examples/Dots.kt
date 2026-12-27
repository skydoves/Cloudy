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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageScope
import com.skydoves.cloudy.MirageShader
import com.skydoves.cloudy.ShaderUniforms
import com.skydoves.cloudy.edsl.a
import com.skydoves.cloudy.edsl.div
import com.skydoves.cloudy.edsl.float1
import com.skydoves.cloudy.edsl.floor
import com.skydoves.cloudy.edsl.half
import com.skydoves.cloudy.edsl.length
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageDensity
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.smoothstep
import com.skydoves.cloudy.edsl.times
import com.skydoves.cloudy.mirage
import stage.Lines
import stage.Props

// docs:start
@OptIn(ExperimentalMirage::class)
class DotUniforms : ShaderUniforms() {
  val cell by uniform(11f)
}

// One dot for each cell. It is large where the content is opaque
@OptIn(ExperimentalMirage::class)
val Dots = MirageShader.imageFilter("dots", ::DotUniforms) { content, xy ->
  val side = cell * mirageDensity
  val middle = (floor(xy / side) + 0.5f) * side
  val ink = content.eval(middle)
  val reach = length(xy - middle) / side
  ink * half(1f - smoothstep(-0.06f, 0.06f, reach - float1(ink.a) * 0.6f))
}

@OptIn(ExperimentalMirage::class)
fun MirageScope.dots(cell: Dp) = filter(Dots) { cell(cell.value) }
// docs:end

@OptIn(ExperimentalMirage::class)
@Composable
fun Dots(props: Props) {
  // docs:start
  Lines(Modifier.mirage { dots(props.number("cell", 11f, 2f..32f).dp) })
  // docs:end
}
