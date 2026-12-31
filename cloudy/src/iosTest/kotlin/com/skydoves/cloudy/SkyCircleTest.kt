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
@file:OptIn(InternalComposeUiApi::class)

package com.skydoves.cloudy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The same as on desktop: skies that show each other neither end the process nor keep it drawing. */
internal class SkyCircleTest {

  private fun circle(count: Int, layered: Boolean) {
    var gray by mutableIntStateOf(100)
    val layer = if (layered) Modifier.graphicsLayer() else Modifier
    val surface = Surface.makeRasterN32Premul(PART, PART * count)
    val scene = CanvasLayersComposeScene(Density(1f), size = IntSize(PART, PART * count))
    scene.setContent {
      val skies = List(count) { rememberSky() }
      fun Modifier.glassOf(sky: Int, top: Int) =
        offset((PART / 2).dp, (PART * top).dp).size((PART / 2).dp, PART.dp).then(layer)
          .cloudy(sky = skies[sky], radius = 4.dp, tint = Color.Red.copy(alpha = 0.25f))
      Box(Modifier.fillMaxSize()) {
        for (sky in 0 until count) {
          Box(Modifier.fillMaxSize().sky(skies[sky])) {
            Canvas(Modifier.offset(y = (PART * sky).dp).size(PART.dp).then(layer)) {
              val level = (gray + 40 * sky) / 255f
              drawRect(Color(level, level, level))
            }
            Box(Modifier.glassOf((sky + 1) % count, top = (sky + 1) % count))
          }
        }
        Box(Modifier.glassOf(0, top = 1))
      }
    }
    var frame = 0L
    fun render(): Bitmap {
      surface.canvas.clear(0)
      scene.render(surface.canvas.asComposeCanvas(), ++frame * 16_000_000L)
      return Bitmap.makeFromImage(surface.makeImageSnapshot())
    }
    fun Bitmap.green(x: Int, y: Int) = getColor(x, y) shr 8 and 255

    repeat(30) { step ->
      gray = 60 + 3 * step
      render()
    }
    repeat(20) { render() }
    val last = render()
    val once = last.green(75, PART / 2)
    val twice = last.green(75, PART + PART / 2)
    val name = "$count skies, layered=$layered: $once and $twice for $gray"
    println("CIRCLE $name, more=${scene.hasInvalidations()}")
    assertTrue(once - gray * 0.75f in -2f..2f, name)
    assertTrue(twice - (gray + 40) * 0.5625f in -2f..2f, name)
    assertFalse(scene.hasInvalidations(), "$name keeps drawing")
    scene.close()
  }

  @Test
  fun skiesThatShowEachOther() {
    for (count in 2..4) for (layered in listOf(false, true)) circle(count, layered)
  }

  /** One glass is inside the other one, and leaves and returns with its sky. */
  @Test
  fun skiesInsideGlasses() {
    var isInside by mutableStateOf(true)
    var gray by mutableIntStateOf(60)
    val surface = Surface.makeRasterN32Premul(PART, PART)
    val scene = CanvasLayersComposeScene(Density(1f), size = IntSize(PART, PART))
    scene.setContent {
      val outer = rememberSky()
      val middle = rememberSky()
      val inner = rememberSky()
      Box(Modifier.fillMaxSize().sky(outer).cloudy(sky = middle, radius = 4.dp)) {
        Canvas(Modifier.fillMaxSize()) { drawRect(Color(gray, gray, gray)) }
        Box(Modifier.size(80.dp).sky(middle).cloudy(sky = outer, radius = 4.dp)) {
          if (isInside) Box(Modifier.size(40.dp).sky(inner).cloudy(sky = middle, radius = 4.dp))
        }
      }
    }
    var frame = 0L
    repeat(40) { step ->
      isInside = step % 8 < 4
      gray += 2
      scene.render(surface.canvas.asComposeCanvas(), ++frame * 16_000_000L)
    }
    repeat(20) { scene.render(surface.canvas.asComposeCanvas(), ++frame * 16_000_000L) }
    assertFalse(scene.hasInvalidations(), "keeps drawing")
    scene.close()
  }

  private companion object {
    const val PART = 100
  }
}
