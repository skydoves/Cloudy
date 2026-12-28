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
package demo.world

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntSize
import com.skydoves.cloudydemo.resources.Res
import demo.stage.paintsShaders
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.max

/** The painted color plate of a world and its matching depth + normal map. */
@Immutable
class WorldArt(val plate: ImageBitmap, val geometry: ImageBitmap)

@Immutable
class Artwork(
  val worlds: Map<World, WorldArt>,
  val globeBase: ImageBitmap,
  /** The same picture at halving sizes, largest first. */
  val lantern: List<ImageBitmap>,
  val frost: ImageBitmap,
  /** The lost city in plain light for the shader, or by day where no shader runs. */
  val city: ImageBitmap,
  /** The shadows that the ruins of the lost city throw. */
  val cityShadows: ImageBitmap,
)

/** Decodes all artwork once, or returns null while it is still loading. */
@Composable
fun rememberArtwork(): Artwork? {
  val artwork by produceState<Artwork?>(null) {
    value = Artwork(
      worlds = World.entries.associateWith { world ->
        WorldArt(load("${world.asset}.webp"), load("${world.asset}_geometry.webp"))
      },
      globeBase = load("globe_base.webp"),
      lantern = load("lantern.webp").halvings(),
      frost = load("frost.webp"),
      city = load(if (paintsShaders) "city_plain.webp" else "city_day.webp"),
      cityShadows = load("city_shadows.webp"),
    )
  }
  return artwork
}

// Raw bytes rather than drawables: drawables are rescaled by screen density, which would break the
// fixed texel size the kernels rely on.
private suspend fun load(name: String): ImageBitmap =
  Res.readBytes("files/art/$name").decodeToImageBitmap()

/** Smaller copies to draw from: shrinking a picture more than twofold in one go makes it flicker. */
private fun ImageBitmap.halvings(): List<ImageBitmap> =
  generateSequence(this) { it.halved() }.takeWhile { it.height >= SMALLEST_COPY }.toList()

private fun ImageBitmap.halved(): ImageBitmap {
  val half = ImageBitmap(width / 2, height / 2)
  Canvas(half).drawImageRect(
    image = this,
    dstSize = IntSize(half.width, half.height),
    paint = Paint().apply { filterQuality = FilterQuality.Low },
  )
  return half
}

/** Converts a normalized plate position to screen pixels for a cropped, centered 2:3 plate. */
fun platePoint(point: Offset, size: Size): Offset {
  val scale = plateScale(size)
  val overscanned = Offset((point.x - 0.5f) * 2f * scale, (point.y - 0.5f) * 3f * scale) / OVERSCAN
  return Offset(size.width / 2f + overscanned.x, size.height / 2f + overscanned.y)
}

fun plateScale(size: Size): Float = max(size.width / 2f, size.height / 3f)

private const val OVERSCAN = 0.93f
private const val SMALLEST_COPY = 16
