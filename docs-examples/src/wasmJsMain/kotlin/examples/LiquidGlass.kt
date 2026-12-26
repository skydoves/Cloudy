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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.liquidGlass
import stage.Covers
import stage.Props

@Composable
fun LiquidGlass(props: Props) {
  // docs:start
  var size by remember { mutableStateOf(IntSize.Zero) }

  Covers(
    Modifier
      .onSizeChanged { size = it }
      .liquidGlass(
        lensCenter = Offset(
          x = size.width * props.number("x", 0.4f, 0f..1f),
          y = size.height * props.number("y", 0.5f, 0f..1f),
        ),
        lensSize = DpSize(220.dp, 140.dp),
        cornerRadius = props.number("corner", 48f, 0f..70f).dp,
        refractionHeight = props.number("refractionHeight", 0.5f, 0f..1f),
        refractionAmount = props.number("refractionAmount", 0.5f, 0f..1f),
        dispersion = props.number("dispersion", 0.3f, 0f..1f),
      ),
  )
  // docs:end
}
