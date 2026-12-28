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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky
import stage.Covers
import stage.PlayerBar
import stage.Props

@OptIn(ExperimentalMirage::class)
@Composable
fun ReededBlur(props: Props) {
  // docs:start
  val sky = rememberSky()

  Box(contentAlignment = Alignment.BottomCenter) {
    Covers(Modifier.sky(sky))
    Box(Modifier.padding(16.dp)) {
      Box(
        Modifier
          .matchParentSize()
          .clip(RoundedCornerShape(24.dp))
          .mirage { filter(CloudyTextures.Reeded) { softness(0.dp) } }
          .cloudy(sky = sky, radius = props.number("radius", 8f, 0f..40f).dp)
          .background(Color.White.copy(alpha = 0.5f)),
      )
      PlayerBar()
    }
  }
  // docs:end
}
