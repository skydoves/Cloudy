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
package com.skydoves.cloudy

import androidx.annotation.IntRange
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.skydoves.cloudy.internal.BlurStrategy
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.SkyModifierElement
import com.skydoves.cloudy.internal.blurEffect

/**
 * Skiko implementation of [Modifier.sky].
 *
 * Captures content to a layer and stores it in [Sky.backgroundLayer].
 * This implementation is shared across iOS, macOS, JVM Desktop, and WASM platforms.
 */
@Composable
public actual fun Modifier.sky(sky: Sky): Modifier = this.then(SkyModifierElement(sky = sky))

/**
 * Skiko implementation of [Modifier.cloudy] for background blur, on the unified [EffectElement]
 * spine. Skia's `BlurEffect` is always available, so this is always the Gpu path; [cpuBlurEnabled]
 * is ignored (kept for API parity with Android). This implementation is shared across iOS, macOS, JVM
 * Desktop, and WASM platforms.
 */
@Composable
public actual fun Modifier.cloudy(
  sky: Sky,
  @IntRange(from = 0) radius: Int,
  progressive: CloudyProgressive,
  tint: Color,
  light: LiquidGlassLight?,
  enabled: Boolean,
  @Suppress("UNUSED_PARAMETER") cpuBlurEnabled: Boolean,
  shape: Shape,
  onStateChanged: (CloudyState) -> Unit,
): Modifier {
  require(radius >= 0) { "Blur radius must be non-negative, but was $radius" }

  if (!enabled) {
    return this
  }

  val effect = remember { BlurStrategy() }
  return blurEffect(
    effect = effect,
    radius = radius,
    onStateChanged = onStateChanged,
    sky = sky,
    progressive = progressive,
    postProcess = PostProcess(shape, tint, light),
  )
}
