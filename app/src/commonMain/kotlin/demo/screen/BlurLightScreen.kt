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
@file:OptIn(com.skydoves.cloudy.ExperimentalLiquidGlassMotion::class)

package demo.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.rememberTransformLightSource
import com.skydoves.cloudy.sky
import demo.component.DemoCard
import demo.component.DemoDescription
import demo.component.LabeledSlider
import demo.component.PosterImage
import demo.component.ScrollingDemoScreen
import demo.component.SectionLabel
import demo.model.MockUtil
import demo.theme.Dimens
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Demo screen for the **blur lighting** effect: a moving liquid-glass specular pool that rides the
 * *blurred backdrop* of a `Modifier.cloudy(sky = …)` surface. The pool's position is driven by a
 * deterministic [rememberTransformLightSource] (no gyroscope) — the same `rotationX` / `rotationY`
 * that you set with the sliders or by dragging the glass card sweep the highlight across the blur.
 *
 * Layout mirrors the sibling test screens: a hero `Box` stacks a `sky(sky)`-captured background image
 * behind a centered glass card carrying `cloudy(sky = …, light = …)`, so the card has real blurred
 * content to light. Lowering `radius` to 0 removes the blurred backdrop, and the highlight disappears
 * with it — the documented behavior.
 *
 * @param onBackClick Callback when the back button is pressed.
 */
@Composable
fun BlurLightScreen(onBackClick: () -> Unit) {
  // A deterministically dark, high-contrast backdrop (Coco — Land of the Dead) so the warm specular
  // pool reads clearly. getMockPoster() is randomized, which can land on a bright poster where the
  // SrcOver pool blends in; pick the dark one explicitly for this lighting demo.
  val poster = remember { MockUtil.getMockPosters()[5] }
  val sky = rememberSky()

  // Drives BOTH the specular light direction and the card drag. Read only through deferred lambdas
  // below — never at composable scope — so a rotation change invalidates the draw without
  // recomposing this screen.
  var rotationX by remember { mutableFloatStateOf(0f) }
  var rotationY by remember { mutableFloatStateOf(0f) }
  var gain by remember { mutableFloatStateOf(1.2f) }
  var radius by remember { mutableIntStateOf(10) }

  // Deferred reads keep the holder identity stable: per-frame rotation updates re-emit through
  // snapshotFlow inside the factory without recomposing here.
  val light = rememberTransformLightSource(
    rotationX = { rotationX },
    rotationY = { rotationY },
    gain = gain,
  )

  ScrollingDemoScreen(
    title = "Blur Lighting",
    onBackClick = onBackClick,
  ) {
    DemoDescription(
      text = "Drag the glass card — or use the sliders. A liquid-glass specular pool " +
        "rides the blurred backdrop and sweeps with the light direction (no gyroscope). " +
        "Lower the radius to 0 and the highlight fades with the blur, since there is no " +
        "blurred backdrop to light.",
    )

    // Hero: the sky-captured background sits BEHIND the cloudy child within the same Box, so the
    // child has real content to blur. The child is drag-rotatable; the same rx/ry feed the light.
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(360.dp)
        .clip(RoundedCornerShape(Dimens.itemSpacing)),
      contentAlignment = Alignment.Center,
    ) {
      // Background image captured by sky — the content the glass card blurs.
      PosterImage(
        poster = poster,
        modifier = Modifier
          .matchParentSize()
          .sky(sky),
      )

      // Centered glass card: blurred backdrop + moving specular highlight appear inside this.
      Box(
        modifier = Modifier
          .align(Alignment.Center)
          .fillMaxWidth(0.7f)
          .aspectRatio(1f)
          .clip(RoundedCornerShape(Dimens.itemSpacing))
          .pointerInput(Unit) {
            detectDragGestures { _, dragAmount ->
              // Horizontal drag yaws (rotationY), vertical drag pitches (rotationX). Clamp to a
              // readable range so the highlight stays on the card.
              rotationY = (rotationY + dragAmount.x * 0.3f).coerceIn(-60f, 60f)
              rotationX = (rotationX - dragAmount.y * 0.3f).coerceIn(-60f, 60f)
            }
          }
          .cloudy(
            sky = sky,
            radius = radius.dp,
            light = light,
          ),
      )
    }

    DemoCard {
      SectionLabel("Light direction (degrees)")
      LabeledSlider(
        label = "rotationX (pitch) — sweeps the pool up/down",
        value = rotationX,
        onValueChange = { rotationX = it },
        valueRange = -60f..60f,
      )
      LabeledSlider(
        label = "rotationY (yaw) — sweeps the pool left/right",
        value = rotationY,
        onValueChange = { rotationY = it },
        valueRange = -60f..60f,
      )

      SectionLabel("Light")
      LabeledSlider(
        label = "Gain (sweep strength)",
        value = gain,
        onValueChange = { gain = it },
        valueRange = 0.2f..3f,
      )

      SectionLabel("Backdrop blur")
      LabeledSlider(
        label = "radius (0 = no blurred backdrop, no highlight) — $radius",
        value = radius.toFloat(),
        onValueChange = { radius = it.roundToInt() },
        valueRange = 0f..25f,
      )

      Spacer(modifier = Modifier.height(8.dp))
      Button(
        modifier = Modifier.fillMaxWidth(),
        enabled = abs(rotationX) > 0.001f || abs(rotationY) > 0.001f,
        onClick = {
          rotationX = 0f
          rotationY = 0f
        },
      ) {
        Text("Reset to flat")
      }
    }
  }
}
