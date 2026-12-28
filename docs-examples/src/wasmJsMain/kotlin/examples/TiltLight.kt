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
@file:OptIn(ExperimentalLiquidGlassMotion::class)

package examples

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.center
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import com.skydoves.cloudy.ExperimentalLiquidGlassMotion
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.rememberTransformLightSource
import stage.Covers
import stage.Props

@Composable
fun TiltLight(props: Props) {
  // docs:start
  var size by remember { mutableStateOf(IntSize.Zero) }
  val turnX by rememberUpdatedState(props.number("rotationX", 12f, -40f..40f))
  val turnY by rememberUpdatedState(props.number("rotationY", -18f, -40f..40f))
  val light = rememberTransformLightSource(
    rotationX = { turnX },
    rotationY = { turnY },
  )

  Box(contentAlignment = Alignment.Center) {
    Covers(
      Modifier
        .onSizeChanged { size = it }
        .graphicsLayer {
          rotationX = turnX
          rotationY = turnY
          cameraDistance = 12f * density
        }
        .liquidGlass(
          lensCenter = size.center.toOffset(),
          lensSize = DpSize(220.dp, 140.dp),
          cornerRadius = 48.dp,
          rimWidth = 3.dp,
          light = light,
          specular = LiquidGlassSpecular(intensity = 1f),
        ),
    )
  }
  // docs:end
}
