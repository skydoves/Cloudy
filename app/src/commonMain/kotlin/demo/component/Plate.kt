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
package demo.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import demo.shader.DepthPlate
import demo.stage.Particles
import demo.world.WorldArt
import kotlin.math.ceil

/** A plate cropped to fill, the layout every plate kernel assumes. */
@Composable
fun Plate(image: ImageBitmap, modifier: Modifier = Modifier) {
  Image(
    bitmap = image,
    contentDescription = null,
    modifier = modifier.fillMaxSize(),
    contentScale = ContentScale.Crop,
    filterQuality = FilterQuality.High,
  )
}

/** The plate with depth parallax driven by [tilt]. */
@Composable
fun DepthPlateImage(art: WorldArt, tilt: () -> Offset, modifier: Modifier = Modifier) {
  Plate(
    art.plate,
    modifier.mirage {
      filter(DepthPlate) {
        geometry(art.geometry)
        tilt(tilt())
      }
    },
  )
}

/**
 * Lays [content] out at 1/[factor] of the size and scales it back up. A blur hides the lost detail and
 * touches factor² fewer pixels; divide its radius by the same factor.
 */
@Composable
fun Downsampled(
  factor: () -> Float,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Layout(content, modifier.fillMaxSize()) { measurables, constraints ->
    val scale = factor()
    val small = Constraints.fixed(
      ceil(constraints.maxWidth / scale).toInt(),
      ceil(constraints.maxHeight / scale).toInt(),
    )
    val placeables = measurables.map { it.measure(small) }
    layout(constraints.maxWidth, constraints.maxHeight) {
      for (placeable in placeables) {
        placeable.placeWithLayer(0, 0) {
          // Not `scale`: the small size is rounded, and the content would jump when the factor changes.
          scaleX = constraints.maxWidth / placeable.width.toFloat()
          scaleY = constraints.maxHeight / placeable.height.toFloat()
          transformOrigin = TransformOrigin(0f, 0f)
        }
      }
    }
  }
}

/** The scenes size their art in pixels of the window, so their blurs must not follow the density. */
@Composable
fun Int.pxToDp(): Dp = with(LocalDensity.current) { this@pxToDp.toDp() }

/** Particles with bloom: a sharp pass over a widened copy blurred by `Modifier.cloudy`. */
@Composable
fun GlowingParticles(particles: Particles, bloomRadius: Int = 18) {
  Box(Modifier.fillMaxSize().graphicsLayer { blendMode = BlendMode.Plus }) {
    Downsampled({ BLOOM_FACTOR.toFloat() }) {
      Canvas(Modifier.cloudy(radius = (bloomRadius / BLOOM_FACTOR).pxToDp())) {
        scale(1f / BLOOM_FACTOR, Offset.Zero) { particles.draw(this, glow = 4f, opacity = 0.55f) }
      }
    }
    Canvas(Modifier.fillMaxSize()) { particles.draw(this) }
  }
}

private const val BLOOM_FACTOR = 3
