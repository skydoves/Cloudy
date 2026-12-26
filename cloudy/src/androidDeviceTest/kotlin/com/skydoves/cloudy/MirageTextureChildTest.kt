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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.filters.SdkSuppress
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A `RuntimeShader` keeps the child it was last given, and every node shares one per kernel. */
@SdkSuppress(minSdkVersion = 33)
internal class MirageTextureChildTest {

  @get:Rule
  val rule = createComposeRule()

  private class MaskUniforms : ShaderUniforms() {
    val mask by texture()
  }

  private val shader = MirageShader.generate("mask-child", ::MaskUniforms, MASK_MAIN, MASK_MAIN)

  private var image by mutableStateOf<ImageBitmap?>(null)

  @Test
  fun clearingATextureStopsDrawingIt() {
    rule.setContent {
      Box(
        Modifier
          .testTag("node")
          .size(40.dp)
          .mirage { overlay(shader) { mask(image) } }
          .background(Color.Black),
      )
    }
    assertCenter("never bound", Color.Black)
    image = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
      .apply { eraseColor(Color.Red.toArgb()) }
      .asImageBitmap()
    assertCenter("bound", Color.Red)
    image = null
    assertCenter("cleared", Color.Black)
  }

  private fun assertCenter(label: String, expected: Color) {
    rule.waitForIdle()
    val node = rule.onNodeWithTag("node").captureToImage().asAndroidBitmap()
    val actual = node.getPixel(node.width / 2, node.height / 2)
    assertEquals(label, Integer.toHexString(expected.toArgb()), Integer.toHexString(actual))
  }

  private companion object {
    const val MASK_MAIN = "half4 main(float2 xy) { return mask.eval(xy); }"
  }
}
