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
import androidx.compose.ui.graphics.ImageBitmap
import com.skydoves.cloudydemo.resources.Res
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.max

/** The painted color plate of a world and its matching depth + normal map. */
@Immutable
class WorldArt(val plate: ImageBitmap, val geometry: ImageBitmap)

@Immutable
class Artwork(
  val worlds: Map<World, WorldArt>,
  val globeBase: ImageBitmap,
  val lantern: ImageBitmap,
  val frost: ImageBitmap,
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
      lantern = load("lantern.webp"),
      frost = load("frost.webp"),
    )
  }
  return artwork
}

// Raw bytes rather than drawables: drawables are rescaled by screen density, which would break the
// fixed texel size the kernels rely on.
private suspend fun load(name: String): ImageBitmap =
  Res.readBytes("files/art/$name").decodeToImageBitmap()

/** Converts a normalized plate position to screen pixels for a cropped, centered 2:3 plate. */
fun platePoint(point: Offset, size: Size): Offset {
  val scale = plateScale(size)
  val overscanned = Offset((point.x - 0.5f) * 2f * scale, (point.y - 0.5f) * 3f * scale) / OVERSCAN
  return Offset(size.width / 2f + overscanned.x, size.height / 2f + overscanned.y)
}

fun plateScale(size: Size): Float = max(size.width / 2f, size.height / 3f)

private const val OVERSCAN = 0.93f
