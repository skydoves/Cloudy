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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.internal.BlurStrategy
import com.skydoves.cloudy.internal.EffectElement
import com.skydoves.cloudy.internal.blurEffect
import com.skydoves.cloudy.internal.requireBlurRadius

/**
 * Skiko implementation of the foreground [Modifier.cloudy], shared across iOS, macOS, JVM Desktop, and
 * WASM. Runs the content-source blur through the unified [EffectElement] spine: Skia's `BlurEffect` is
 * always available, so this is always the Gpu path.
 */
@Composable
public actual fun Modifier.cloudy(
  radius: Dp,
  enabled: Boolean,
  onStateChanged: (CloudyState) -> Unit,
): Modifier {
  requireBlurRadius(radius)

  if (!enabled) {
    return this
  }

  return blurEffect(remember { BlurStrategy() }, radius, onStateChanged)
}
