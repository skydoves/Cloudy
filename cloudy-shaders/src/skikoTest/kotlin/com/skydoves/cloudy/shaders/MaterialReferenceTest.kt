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

import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals

/** The PNG file of the reference [name], or `null` when this run records it instead. */
internal expect fun referencePng(name: String): ByteArray?

/** Writes [png] as the reference [name]. Only the desktop test can record. */
internal expect fun recordReference(name: String, png: ByteArray)

/** Draws every material with Skia and compares it with the references, which the desktop test records. */
internal class MaterialReferenceTest {

  @Test
  fun drawsTheReferences() {
    val mistakes = materialCases.mapNotNull { case ->
      val drawn = render { MaterialScene(panel = case.panel) }
      val reference = referencePng(case.name)
      if (reference == null) {
        recordReference(case.name, checkNotNull(drawn.encodeToData()).bytes)
        null
      } else {
        mismatch(drawn.pixels(), Image.makeFromEncoded(reference).pixels())
          ?.let { "${case.name} $it" }
      }
    }
    assertEquals(emptyList(), mistakes)
  }
}

/** The last of a few frames: the first one has no position for the panel yet. */
internal fun render(
  width: Int = SCENE_WIDTH,
  height: Int = SCENE_HEIGHT,
  density: Density = SCENE_DENSITY,
  frames: Int = 3,
  content: @Composable () -> Unit,
): Image = ImageComposeScene(width, height, density, content = content).use { scene ->
  repeat(frames - 1) { scene.render(it * FRAME_NANOS).close() }
  scene.render(frames * FRAME_NANOS)
}

private const val FRAME_NANOS = 16_000_000L

/** The ARGB pixels, row by row. */
internal fun Image.pixels(): IntArray {
  val bitmap = Bitmap()
  bitmap.allocN32Pixels(width, height)
  check(readPixels(bitmap)) { "no pixels" }
  return IntArray(width * height) { bitmap.getColor(it % width, it / width) }
}
