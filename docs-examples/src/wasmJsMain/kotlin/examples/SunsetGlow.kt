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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage
import stage.Props

@Composable
fun SunsetGlow(props: Props) {
  // docs:start
  @OptIn(ExperimentalMirage::class)
  @Composable
  fun SunsetSky() {
    Box(
      Modifier
        .fillMaxSize()
        .mirage {
          overlay {
            val p = xy / resolution.y
            val wide = resolution.x / resolution.y
            val sunX = uniform { props.number("sunX", 0.75f, 0f..1f) }
            val at = float2(sunX * wide, 0.35f)
            val glow = exp(-length(p - at) * 2.6f)
            val sky = mix(
              float3(0.10f, 0.15f, 0.28f),
              float3(0.85f, 0.40f, 0.19f),
              smoothstep(-0.15f, 0.45f, p.y),
            )
            val light = mix(sky, float3(1f, 0.95f, 0.65f), glow)
            half4(half3(light), 1f)
          }
        },
    )
  }
  // docs:end

  SunsetSky()
}
