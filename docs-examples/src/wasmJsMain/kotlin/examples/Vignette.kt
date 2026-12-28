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
import com.skydoves.cloudy.mirage
import stage.Covers
import stage.Props

// docs:start
@OptIn(ExperimentalMirage::class)
fun Modifier.vignette(strength: () -> Float) = mirage {
  imageFilter {
    val fromCenter = length(xy / resolution - 0.5f)
    val shade = 1f - uniform(strength) * smoothstep(0.3f, 0.75f, fromCenter)
    val src = content(xy)
    src.copy(rgb = src.rgb * shade)
  }
}
// docs:end

@Composable
fun Vignette(props: Props) {
  // docs:start
  Covers(Modifier.vignette { props.number("strength", 0.8f, 0f..1f) })
  // docs:end
}
