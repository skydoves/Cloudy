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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.internal.BlurStrategyFactory
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.blurEffect
import com.skydoves.cloudy.internal.contentProbe
import com.skydoves.cloudy.internal.requireBlurRadius

/**
 * Android implementation of the foreground [Modifier.cloudy] on the unified [EffectElement] spine.
 * API 31+ runs a GPU RenderEffect; API < 31 always runs the CPU legacy blur (the foreground has no
 * scrim fallback), both routed through BlurStrategy's [BlurTier][com.skydoves.cloudy.internal.BlurTier].
 * A preview draws the content unblurred there, because it has no native library.
 */
public actual fun Modifier.cloudy(
  radius: Dp,
  enabled: Boolean,
  onStateChanged: (CloudyState) -> Unit,
): Modifier {
  requireBlurRadius(radius)

  if (!enabled) {
    return this
  }

  // Foreground always has a CPU path below API 31, so the fallback is always a blur (no scrim tier).
  val blurred = blurEffect(BlurStrategyFactory(BlurFallback.CpuBlur), radius, onStateChanged)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return blurred
  // The CPU blur draws a cached bitmap, so it has to be told when the content below it changes.
  return blurred.then(contentProbe())
}
