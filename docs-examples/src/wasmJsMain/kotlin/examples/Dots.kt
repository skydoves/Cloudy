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
import com.skydoves.cloudy.mirage
import stage.Lines
import stage.Props

// docs:start
// One dot for each cell.
// It is large where the content is opaque
@OptIn(ExperimentalMirage::class)
fun MirageScope.dots(cell: Dp) = imageFilter {
  val side = uniform(cell)
  val middle = (floor(xy / side) + 0.5f) * side
  val ink = content(middle)
  val reach = length(xy - middle) / side
  ink * (1f - smoothstep(-0.06f, 0.06f, reach - float1(ink.a) * 0.6f))
}
// docs:end

@OptIn(ExperimentalMirage::class)
@Composable
fun Dots(props: Props) {
  // docs:start
  Lines(Modifier.mirage { dots(props.number("cell", 11f, 2f..32f).dp) })
  // docs:end
}
