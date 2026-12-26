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

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.io.File

/** Draws every material through the path of the running Android version and compares it with Skia's picture. */
@SdkSuppress(minSdkVersion = 29)
@RunWith(Parameterized::class)
internal class MaterialReferenceDeviceTest(private val case: MaterialCase) {

  @get:Rule
  val rule = createComposeRule()

  @Test
  fun drawsTheReference() {
    val reference = checkNotNull(javaClass.getResourceAsStream("/${case.name}.png"))
      .use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })
      }!!
      .pixels()
    rule.setContent {
      CompositionLocalProvider(LocalDensity provides SCENE_DENSITY) {
        Box(Modifier.testTag("scene")) { MaterialScene(case.panel) }
      }
    }

    // Android 10 to 12L draws the material a few frames later.
    val deadline = System.currentTimeMillis() + TIMEOUT_MS
    var drawn = capture()
    while (mismatch(drawn.pixels(), reference) != null && System.currentTimeMillis() < deadline) {
      rule.mainClock.advanceTimeByFrame()
      drawn = capture()
    }
    write(drawn)
    assertNull(mismatch(drawn.pixels(), reference))
  }

  private fun capture(): Bitmap {
    rule.waitForIdle()
    return rule.onNodeWithTag("scene").captureToImage().asAndroidBitmap()
      .copy(Bitmap.Config.ARGB_8888, false)
  }

  /** The name is what CI matches between two runs. */
  private fun write(image: Bitmap) {
    val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    val file = File(dir, "band_api${Build.VERSION.SDK_INT}_material_${case.name}_actual.png")
    file.parentFile?.mkdirs()
    file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
  }

  internal companion object {
    private const val TIMEOUT_MS = 10_000L

    @JvmStatic
    @Parameterized.Parameters(name = "{0}")
    fun cases(): List<MaterialCase> = materialCases
  }
}

private fun Bitmap.pixels(): IntArray =
  IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
