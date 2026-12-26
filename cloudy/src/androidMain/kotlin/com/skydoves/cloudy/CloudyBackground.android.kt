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

import android.os.Build
import android.util.Log
import androidx.annotation.IntRange
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import com.skydoves.cloudy.internal.BlurStrategy
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.SkyModifierElement
import com.skydoves.cloudy.internal.blurEffect

private const val TAG = "CloudyBackground"

/**
 * Android implementation of [Modifier.sky].
 *
 * Captures content to a layer and stores it in [Sky.backgroundLayer].
 */
@Composable
public actual fun Modifier.sky(sky: Sky): Modifier = this.then(SkyModifierElement(sky = sky))

/**
 * Android implementation of [Modifier.cloudy] for background blur, on the unified [EffectElement]
 * spine. API 31+ runs a GPU RenderEffect; API < 31 with [cpuBlurEnabled] runs the CPU legacy blur;
 * otherwise a scrim — all routed through BlurStrategy's
 * [BlurTier][com.skydoves.cloudy.internal.BlurTier].
 */
@Composable
public actual fun Modifier.cloudy(
  sky: Sky,
  @IntRange(from = 0) radius: Int,
  progressive: CloudyProgressive,
  tint: Color,
  light: LiquidGlassLight?,
  enabled: Boolean,
  cpuBlurEnabled: Boolean,
  shape: Shape,
  onStateChanged: (CloudyState) -> Unit,
): Modifier {
  require(radius >= 0) { "Blur radius must be non-negative, but was $radius" }

  if (!enabled) {
    return this
  }

  LaunchedEffect(cpuBlurEnabled) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && cpuBlurEnabled) {
      Log.w(
        TAG,
        "cloudy(sky) on API ${Build.VERSION.SDK_INT} uses CPU-based blur. " +
          "Performance may be degraded for large blur radii or frequent updates.",
      )
    }
  }

  // A cpuBlurEnabled / scrim-tint change must recreate the effect (they are its constructor state);
  // the effectKey below makes such a change an element-inequality that adopts a fresh effect.
  val effect =
    remember(cpuBlurEnabled, tint) { BlurStrategy(cpuBlurEnabled = cpuBlurEnabled, tint = tint) }
  return blurEffect(
    effect = effect,
    radius = radius,
    onStateChanged = onStateChanged,
    sky = sky,
    progressive = progressive,
    postProcess = PostProcess(shape, tint, light),
    effectKey = BlurStrategyKey(cpuBlurEnabled, tint),
  )
}

/** Value key for the backdrop [BlurStrategy]: a change here recreates the effect via the element. */
private data class BlurStrategyKey(val cpuBlurEnabled: Boolean, val tint: Color)
