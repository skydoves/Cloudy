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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import com.skydoves.cloudy.cloudy
import demo.component.DepthPlateImage
import demo.component.Dial
import demo.component.Downsampled
import demo.component.Recipe
import demo.component.pxToDp
import demo.stage.FrameLoop
import demo.stage.Stage
import demo.stage.chance
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/** One sheet of glass in the multiplane camera. Larger [depth] is closer to the lens. */
private enum class Plane(val depth: Float, val height: Float, val count: Int, val speed: Float) {
  Far(0.10f, 0.050f, 34, 0.020f),
  Middle(0.38f, 0.105f, 14, 0.034f),
  Near(0.68f, 0.235f, 6, 0.056f),
  Lens(1.00f, 0.56f, 3, 0.090f),
}

private class Lantern(var position: Offset, val phase: Float, val scale: Float) {
  var push = Offset.Zero
  var glow = 0f
}

private class LanternSky {
  var size = Size.Zero
    set(value) {
      if (field == value || value.minDimension <= 0f) return
      field = value
      populate()
    }
  val planes: Map<Plane, ArrayList<Lantern>> = Plane.entries.associateWith { ArrayList() }
  var frame by mutableIntStateOf(0)
    private set
  private var clock = 0f

  private fun populate() {
    for ((plane, lanterns) in planes) {
      lanterns.clear()
      repeat(plane.count) { index ->
        // A jittered grid: pure randomness clumps lanterns and leaves holes in a small set.
        val across = ((index * 0.618f) % 1f + (chance.nextFloat() - 0.5f) * 0.12f)
        val up = (index + chance.nextFloat()) / plane.count
        val x = if (plane == Plane.Lens) (if (index % 2 == 0) 0.02f else 0.98f) else across
        lanterns +=
          Lantern(
            Offset(x * size.width, up * size.height * plane.ceiling()),
            chance.nextFloat() * 6f,
            0.75f + chance.nextFloat() * 0.5f,
          )
            .apply { glow = 1f }
      }
    }
  }

  private fun Plane.ceiling() = if (this == Plane.Far) 0.62f else 1.05f

  fun release(position: Offset) {
    val lanterns = planes.getValue(Plane.Middle)
    if (lanterns.size > 40) lanterns.removeAt(0)
    lanterns += Lantern(position, chance.nextFloat() * 6f, 0.9f + chance.nextFloat() * 0.35f)
      .apply { push = Offset(0f, -size.height * 0.10f) }
  }

  fun blow(position: Offset, travel: Offset) {
    val reach = size.minDimension * 0.42f
    for ((plane, lanterns) in planes) {
      for (lantern in lanterns) {
        val away = (lantern.position - position).getDistance()
        val influence = exp(-(away * away) / (reach * reach))
        lantern.push += Offset(travel.x * 2.6f, travel.y * 0.5f) * influence * (0.25f + plane.depth)
      }
    }
  }

  fun advance(delta: Float) {
    clock += delta
    for ((plane, lanterns) in planes) {
      val tall = plane.height * plateScale(size)
      for (lantern in lanterns) {
        lantern.glow += (1f - lantern.glow) * delta * 1.6f
        lantern.push = lantern.push * exp(-delta * 1.1f)
        val drift = Offset(
          sin(clock * 0.5f + lantern.phase) * plane.speed * size.width * 0.22f,
          -plane.speed * size.height * (0.8f + 0.2f * lantern.scale),
        )
        var next = lantern.position + (drift + lantern.push) * delta
        if (next.y < -tall * 2) next = Offset(next.x, size.height * plane.ceiling() + tall * 1.5f)
        if (plane == Plane.Far && next.y > size.height * 0.63f) lantern.glow = 0f
        if (next.x < -tall) next = Offset(size.width + tall, next.y)
        if (next.x > size.width + tall) next = Offset(-tall, next.y)
        lantern.position = next
      }
    }
    frame++
  }

  fun draw(scope: DrawScope, plane: Plane, sprites: List<ImageBitmap>, tilt: Offset) = with(scope) {
    val size = this@LanternSky.size
    frame
    val waterline = platePoint(Offset(0.5f, 0.652f), size).y
    val slide = Offset(-tilt.x, -tilt.y * 0.5f) * plateScale(size) * 0.11f * plane.depth
    for (lantern in planes.getValue(plane)) {
      val tall = plane.height * plateScale(size) * lantern.scale
      val sprite = sprites.last { it.height >= tall || it === sprites.first() }
      val center = lantern.position + slide
      val flicker = lantern.glow * (0.90f + 0.10f * sin(clock * 7f + lantern.phase * 9f))
      if (center.y < waterline && plane != Plane.Lens) {
        val mirror = waterline + (waterline - center.y) * 0.62f
        clipRect(top = waterline) {
          scale(0.26f, 1f, Offset(center.x, mirror)) {
            halo(Offset(center.x, mirror), tall * 1.25f, 0.50f * flicker)
          }
        }
      }
      halo(center, tall * 1.7f, 0.44f * flicker)
      rotate(
        sin(clock * 0.8f + lantern.phase) * 4f +
          (lantern.push.x / size.width * 14f).coerceIn(-22f, 22f),
        center,
      ) {
        // Rounding to whole pixels would make slow lanterns stutter against their halos.
        withTransform({
          translate(center.x, center.y)
          scale(tall / sprite.height, tall / sprite.height, Offset.Zero)
          translate(-sprite.width / 2f, -sprite.height / 2f)
        }) {
          drawImage(
            sprite,
            dstSize = IntSize(sprite.width, sprite.height),
            alpha = lantern.glow.coerceIn(0f, 1f),
            filterQuality = FilterQuality.Medium,
          )
        }
      }
    }
  }

  private fun DrawScope.halo(center: Offset, radius: Float, strength: Float) = drawCircle(
    Brush.radialGradient(
      0f to GLOW.copy(alpha = strength.coerceIn(0f, 1f)),
      0.25f to GLOW.copy(alpha = (strength * 0.48f).coerceIn(0f, 1f)),
      0.55f to GLOW.copy(alpha = (strength * 0.13f).coerceIn(0f, 1f)),
      1f to GLOW.copy(alpha = 0f),
      center = center,
      radius = radius,
    ),
    radius,
    center,
    blendMode = BlendMode.Plus,
  )

  private companion object {
    val GLOW = Color(0xFFFF8A2E)
  }
}

@Composable
fun LanternWorld(
  art: WorldArt,
  sprites: List<ImageBitmap>,
  stage: Stage,
  publish: (Recipe) -> Unit,
) {
  val lanterns = remember { LanternSky() }
  var focus by remember { mutableFloatStateOf(0.10f) }
  var aperture by remember { mutableFloatStateOf(0.55f) }
  FrameLoop(lanterns::advance)

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "A multiplane camera. Lanterns live on four sheets of glass and each sheet is " +
          "blurred by its distance from focus.",
        code = """
          for (plane in planes) {
            Canvas(Modifier.cloudy(
              radius = blur(plane.depth - focus)
            )) { draw(plane) }
          }
        """.trimIndent(),
        dials = listOf(
          Dial("Focus", { focus }) { focus = it },
          Dial("Aperture", { aperture }) { aperture = it },
        ),
      ),
    )
  }

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { lanterns.size = Size(it.width.toFloat(), it.height.toFloat()) }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown()
          var travelled = 0f
          while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            val travel = change.positionChange()
            travelled += travel.getDistance()
            if (travelled > viewConfiguration.touchSlop && travel != Offset.Zero) {
              lanterns.blow(change.position, travel)
              focus = (focus + travel.y / size.height * 1.5f).coerceIn(0f, 1f)
            }
            if (!change.pressed) break
          }
          if (travelled <= viewConfiguration.touchSlop) lanterns.release(down.position)
        }
      },
  ) {
    FocusPlane(0f, { focus }, { aperture }, opaque = true) { blur ->
      DepthPlateImage(art, { stage.tilt }, blur)
    }
    for (plane in Plane.entries) {
      FocusPlane(plane.depth, { focus }, { aperture }) { blur ->
        Canvas(blur.fillMaxSize()) {
          val shrink = Offset(size.width / lanterns.size.width, size.height / lanterns.size.height)
          scale(shrink.x, shrink.y, Offset.Zero) { lanterns.draw(this, plane, sprites, stage.tilt) }
        }
      }
    }
  }
}

/**
 * One sheet of glass. Defocused sheets render small, since the blur hides the difference.
 *
 * A blurred sheet composes in a layer of its own, but `cloudy` draws a radius of 0 without one. The
 * additive halos would then light the sheets below and flash as the sheet comes into focus, so a
 * sheet that is not [opaque] gets the layer back here.
 */
@Composable
private fun FocusPlane(
  depth: Float,
  focus: () -> Float,
  aperture: () -> Float,
  opaque: Boolean = false,
  content: @Composable (blur: Modifier) -> Unit,
) {
  val defocus by remember(depth) {
    derivedStateOf { defocus(abs(depth - focus()) * aperture() * MAX_DEFOCUS) }
  }
  Downsampled({ defocus.factor }) {
    val share = defocus.share
    val blurred = defocus.radius > 0 && share == 0f
    Box(if (opaque || blurred) Modifier else Modifier.offscreen()) {
      content(
        (if (opaque || share == 0f) Modifier else Modifier.offscreen(1f - share, BlendMode.Plus))
          .cloudy(radius = defocus.radius.pxToDp()),
      )
      if (share > 0f) {
        // Over an opaque sheet, SrcOver mixes exactly. Elsewhere only weights that add up do.
        content(
          Modifier.offscreen(share, if (opaque) BlendMode.SrcOver else BlendMode.Plus)
            .cloudy(radius = (defocus.radius + 1).pxToDp()),
        )
      }
    }
  }
}

private fun Modifier.offscreen(weight: Float = 1f, blend: BlendMode = BlendMode.SrcOver) =
  graphicsLayer {
    alpha = weight
    blendMode = blend
    compositingStrategy = CompositingStrategy.Offscreen
  }

/** Render at 1/[factor] of the size, blurred by [radius] mixed with [share] of the next radius. */
private data class Defocus(val factor: Float, val radius: Int, val share: Float)

/**
 * Splits a full-size [radius] so that sigma follows it without steps. Mixing costs a second blur, so
 * only nearly sharp sheets do it. The others keep a whole radius and scale the sheet instead.
 */
private fun defocus(radius: Float): Defocus {
  if (radius < SCALED_RADIUS) {
    val whole = floor(radius).toInt()
    return Defocus(1f, whole, radius - whole)
  }
  val sigma = sigma(radius)
  var small = SCALED_RADIUS
  while (sigma / sigma(small.toFloat()) > MAX_SHRINK) small++
  return Defocus(sigma / sigma(small.toFloat()), small, 0f)
}

/** The blur that `cloudy` makes of a [radius]. */
private fun sigma(radius: Float) = 0.57735f * radius + 0.5f

private const val MAX_DEFOCUS = 54f
private const val MAX_SHRINK = 3f
private const val SCALED_RADIUS = 4
