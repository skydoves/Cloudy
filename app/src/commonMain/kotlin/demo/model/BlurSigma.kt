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
package demo.model

import kotlin.math.roundToInt

/**
 * The Gaussian sigma the platform derives from a blur [radius], as a one-decimal label
 * (HWUI: sigma = 0.57735 * radius + 0.5).
 */
internal fun blurSigmaLabel(radius: Int): String {
  val sigma = 0.57735f * radius + 0.5f
  return "Sigma: ${(sigma * 10).roundToInt() / 10f}"
}
