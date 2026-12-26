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

/**
 * What a background blur shows on devices that cannot blur in the draw itself, which are those with
 * Android 30 and below. Other platforms always blur and ignore it.
 */
public enum class BlurFallback {

  /**
   * A translucent color over the sharp background: the tint, or [CloudyDefaults.DefaultScrimColor]
   * without one. It costs next to nothing.
   */
  Scrim,

  /**
   * A blurred copy of the background, made in the best way the device has. It costs more than a [Scrim],
   * the more so for large areas and radii, and can trail a moving background by a few frames.
   */
  Blur,
}
