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

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/** Runs the AGSL shader on the GPU and looks for creases across the middle of the highlight. */
@RunWith(AndroidJUnit4::class)
internal class LiquidGlassSeamTest {
  @get:Rule
  val composeTestRule = createComposeRule()

  private class Lens(val name: String, val size: Size, val cornerRadius: Float)

  @Test
  fun highlight_hasNoCreaseInsideTheLens() {
    assumeTrue("The shader needs API 33", Build.VERSION.SDK_INT >= 33)
    val lenses = listOf(
      Lens("square", Size(240f, 240f), 50f),
      Lens("wide", Size(440f, 200f), 40f),
      Lens("pill", Size(440f, 200f), 100f),
      Lens("square_corners", Size(240f, 240f), 0f),
    )
    var lens by mutableStateOf(lenses.first())
    composeTestRule.setContent {
      val side = with(LocalDensity.current) { SCENE_SIZE.toDp() }
      Box(
        Modifier
          .testTag("lens")
          .size(side)
          .liquidGlass(
            lensCenter = Offset(SCENE_SIZE / 2f, SCENE_SIZE / 2f),
            lensSize = lens.size,
            cornerRadius = lens.cornerRadius,
          )
          .background(Color.Black),
      )
    }
    for (current in lenses) {
      composeTestRule.runOnIdle { lens = current }
      composeTestRule.waitForIdle()
      val image = composeTestRule.onNodeWithTag("lens").captureToImage().asAndroidBitmap()
        .copy(Bitmap.Config.ARGB_8888, false)
      save(image, current.name)
      val bend = largestBend(image, current)
      assertTrue("${current.name}: the slope changes by $bend levels", bend < 15)
    }
  }

  /** Largest change of slope over 8 pixels, along the rows and columns away from the corners. */
  private fun largestBend(image: Bitmap, lens: Lens): Int {
    val halfWidth = lens.size.width.toInt() / 2 - 20
    val halfHeight = lens.size.height.toInt() / 2 - 20
    val center = SCENE_SIZE / 2
    fun level(x: Int, y: Int) = image.getPixel(x, y) and 0xFF
    var largest = 0
    var brightest = 0
    for (y in center - halfHeight until center + halfHeight) {
      for (x in center - halfWidth until center + halfWidth) {
        val outsideCorner = abs(x - center) > halfWidth - lens.cornerRadius &&
          abs(y - center) > halfHeight - lens.cornerRadius
        if (outsideCorner) continue
        val middle = 2 * level(x, y)
        brightest = maxOf(brightest, level(x, y))
        largest = maxOf(largest, abs(level(x - 4, y) - middle + level(x + 4, y)))
        largest = maxOf(largest, abs(level(x, y - 4) - middle + level(x, y + 4)))
      }
    }
    assertTrue("The highlight must be visible", brightest > 100)
    return largest
  }

  private fun save(image: Bitmap, name: String) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "liquid-glass-seam")
    check(directory.isDirectory || directory.mkdirs())
    File(directory, "$name.png").outputStream().use { output ->
      check(image.compress(Bitmap.CompressFormat.PNG, 100, output))
    }
  }

  private companion object {
    const val SCENE_SIZE = 480
  }
}
