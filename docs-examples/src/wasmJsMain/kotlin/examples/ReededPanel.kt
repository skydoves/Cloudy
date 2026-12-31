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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.shaders.CloudyTextures
import com.skydoves.cloudy.sky
import stage.Props

@Composable
fun ReededPanel(props: Props) {
  // docs:start
  @OptIn(ExperimentalMirage::class)
  @Composable
  fun GlassPanel() {
    val sky = rememberSky()
    val paint = Brush.linearGradient(
      listOf(
        Color(0xFF252052),
        Color(0xFFFF805C),
        Color(0xFFFFEB96),
      ),
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Box(Modifier.matchParentSize().sky(sky).background(paint))
      Box(
        Modifier
          .size(240.dp, 160.dp)
          .cloudy(
            sky = sky,
            texture = CloudyTextures.Reeded {
              ribWidth(props.number("ribWidth", 24f, 8f..64f).dp)
            },
            shape = RoundedCornerShape(24.dp),
          ),
      )
    }
  }
  // docs:end

  GlassPanel()
}
