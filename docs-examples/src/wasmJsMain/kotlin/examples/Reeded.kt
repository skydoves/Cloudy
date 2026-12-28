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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky
import stage.Covers
import stage.Props

@Composable
fun Reeded(props: Props) {
  // docs:start
  val sky = rememberSky()

  Box(contentAlignment = Alignment.Center) {
    Covers(Modifier.sky(sky))
    Box(
      Modifier
        .size(260.dp, 200.dp)
        .cloudy(
          sky = sky,
          texture = CloudyTextures.Reeded {
            ribWidth(props.number("ribWidth", 24f, 8f..64f).dp)
            angle(props.number("angle", 0f, -90f..90f))
            refraction(props.number("refraction", 1.6f, 0f..4f))
          },
          shape = RoundedCornerShape(24.dp),
        ),
    )
  }
  // docs:end
}
