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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The overscroll of iOS goes back by itself, and no scroll event tells of that. */
internal class SkyOverscrollTest {

  @Test
  fun aGlassBelowALayerFollowsTheReboundOfAList() {
    val surface = Surface.makeRasterN32Premul(SIZE, SIZE)
    val scene = CanvasLayersComposeScene(Density(1f), size = IntSize(SIZE, SIZE))
    scene.setContent {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
          repeat(100) {
            val level = it * 2 / 255f
            Box(Modifier.fillMaxWidth().height(4.dp).background(Color(level, level, level)))
          }
        }
        Box(Modifier.offset(100.dp, 80.dp).graphicsLayer()) {
          Box(Modifier.size(60.dp).cloudy(sky = sky, radius = 2.dp))
        }
      }
    }
    var frame = 0L
    fun render(): Bitmap {
      Snapshot.sendApplyNotifications()
      surface.canvas.clear(0)
      scene.render(surface.canvas.asComposeCanvas(), ++frame * 16_000_000L)
      return Bitmap.makeFromImage(surface.makeImageSnapshot())
    }
    fun Bitmap.green(x: Int) = getColor(x, 110) shr 8 and 255
    fun touch(type: PointerEventType, y: Float) = scene.sendPointerEvent(
      type,
      Offset(20f, y),
      timeMillis = frame * 16,
      type = PointerType.Touch,
    )

    repeat(5) { render() }
    val start = render().green(50)
    touch(PointerEventType.Press, 40f)
    for (step in 1..10) {
      touch(PointerEventType.Move, 40f + 12 * step)
      render()
    }
    repeat(20) {
      touch(PointerEventType.Move, 160f)
      render()
    }
    val pulled = render().green(50)
    touch(PointerEventType.Release, 160f)
    var worst = 0
    repeat(60) {
      val pixels = render()
      worst = maxOf(worst, abs(pixels.green(130) - pixels.green(50)))
    }
    val last = render()
    val name = "from $start, pulled to $pulled, back to ${last.green(50)}, " +
      "glass ${last.green(130)}, at most $worst apart"
    println("OVERSCROLL $name")
    assertTrue(start - pulled > 10, "The list did not stretch: $name")
    assertTrue(abs(last.green(50) - start) <= 1, "The list did not go back: $name")
    assertTrue(worst <= 8, "The glass did not follow: $name")
    assertTrue(abs(last.green(130) - last.green(50)) <= 2, name)
    assertFalse(scene.hasInvalidations(), "keeps drawing: $name")
    scene.close()
  }

  private companion object {
    const val SIZE = 200
  }
}
