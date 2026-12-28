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
package com.skydoves.cloudy.shaders

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage

/**
 * [captureToImage] with more attempts. It waits a fixed 2 s for a frame, but the first frame of a shader can
 * take longer on the software GPU in CI. Right after an activity appears, there may be no frame to copy
 * yet. A screen that stays stuck still fails.
 */
internal fun SemanticsNodeInteraction.captureFrame(): ImageBitmap {
  repeat(3) {
    try {
      return captureToImage()
    } catch (_: ComposeTimeoutException) {
      // It waited already.
    } catch (_: AssertionError) {
      Thread.sleep(200)
    }
  }
  return captureToImage()
}
