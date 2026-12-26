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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.internal.BlurStrategyFactory
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.PostProcess
import com.skydoves.cloudy.internal.SkyModifierElement
import com.skydoves.cloudy.internal.blurEffect
import com.skydoves.cloudy.internal.requireBlurRadius

private const val TAG = "CloudyBackground"

/** The warning is about the device, so one per process is enough. */
private var warned = false

/**
 * Android implementation of [Modifier.sky].
 *
 * Captures content to a layer and stores it in [Sky.backgroundLayer].
 */
public actual fun Modifier.sky(sky: Sky): Modifier = this.then(SkyModifierElement(sky = sky))

/**
 * Android implementation of [Modifier.cloudy] for background blur, on the unified [EffectElement]
 * spine. API 31+ runs a GPU RenderEffect; API < 31 with [BlurFallback.CpuBlur] runs the CPU legacy blur;
 * otherwise a scrim — all routed through BlurStrategy's
 * [BlurTier][com.skydoves.cloudy.internal.BlurTier].
 */
public actual fun Modifier.cloudy(
  sky: Sky,
  radius: Dp,
  progressive: CloudyProgressive,
  tint: Color,
  light: LiquidGlassLight?,
  enabled: Boolean,
  fallback: BlurFallback,
  shape: Shape,
  onStateChanged: (CloudyState) -> Unit,
): Modifier {
  requireBlurRadius(radius)

  if (!enabled) {
    return this
  }

  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && fallback == BlurFallback.CpuBlur &&
    !warned
  ) {
    warned = true
    Log.w(
      TAG,
      "cloudy(sky) on API ${Build.VERSION.SDK_INT} uses CPU-based blur. " +
        "Performance may be degraded for large blur radii or frequent updates.",
    )
  }

  return blurEffect(
    effectFactory = BlurStrategyFactory(fallback, tint),
    radius = radius,
    onStateChanged = onStateChanged,
    sky = sky,
    progressive = progressive,
    postProcess = PostProcess(shape, tint, light),
  )
}
