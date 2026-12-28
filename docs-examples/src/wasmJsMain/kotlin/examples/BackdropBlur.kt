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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.CloudyProgressive
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import stage.Covers
import stage.PlayerBar
import stage.Props

@Composable
fun BackdropBlur(props: Props) {
  // docs:start
  val sky = rememberSky()

  Box(contentAlignment = Alignment.BottomCenter) {
    Covers(Modifier.sky(sky))
    PlayerBar(
      Modifier
        .padding(16.dp)
        .cloudy(
          sky = sky,
          radius = props.number("radius", 14f, 0f..40f).dp,
          tint = Color.White.copy(alpha = props.number("tint", 0.45f, 0f..1f)),
          shape = RoundedCornerShape(props.number("corner", 24f, 0f..40f).dp),
          progressive = props.choice(
            "progressive",
            "CloudyProgressive.None" to CloudyProgressive.None,
            "CloudyProgressive.TopToBottom()" to CloudyProgressive.TopToBottom(),
            "CloudyProgressive.BottomToTop()" to CloudyProgressive.BottomToTop(),
            "CloudyProgressive.Edges()" to CloudyProgressive.Edges(),
          ),
        ),
    )
  }
  // docs:end
}
