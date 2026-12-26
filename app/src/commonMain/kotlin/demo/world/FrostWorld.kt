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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import demo.component.DepthPlateImage
import demo.component.Dial
import demo.component.Downsampled
import demo.component.GlowingParticles
import demo.component.Recipe
import demo.component.pxToDp
import demo.shader.FrostPane
import demo.stage.FrameLoop
import demo.stage.Particle
import demo.stage.Particles
import demo.stage.Stage
import demo.stage.chance
import kotlin.math.exp

private class Wipe(val position: Offset, val radius: Float) {
  var warmth = 1f
}

/** The finger's warm trail. Each touch cools down over [regrowSeconds] and the ice closes over it. */
private class WarmTrail {
  private val wipes = ArrayDeque<Wipe>()
  var frame by mutableIntStateOf(0)
    private set
  var regrowSeconds = 9f
  private var last: Offset? = null

  fun touch(position: Offset, radius: Float) {
    val previous = last
    if (previous != null && (position - previous).getDistance() < radius * 0.22f) return
    last = position
    wipes += Wipe(position, radius * (0.88f + chance.nextFloat() * 0.24f))
    while (wipes.size > MAX_WIPES) wipes.removeFirst()
  }

  fun lift() {
    last = null
  }

  fun advance(delta: Float) {
    if (wipes.isEmpty()) return
    for (wipe in wipes) wipe.warmth -= delta / regrowSeconds
    while (wipes.isNotEmpty() && wipes.first().warmth <= 0f) wipes.removeFirst()
    frame++
  }

  fun forEach(action: (Wipe) -> Unit) = wipes.forEach(action)

  private companion object {
    const val MAX_WIPES = 260
  }
}

@Composable
fun FrostWorld(art: WorldArt, frost: ImageBitmap, stage: Stage, publish: (Recipe) -> Unit) {
  val trail = remember { WarmTrail() }
  val snow = remember { Particles(260) }
  var growth by remember { mutableFloatStateOf(0f) }
  var thickness by remember { mutableFloatStateOf(0.52f) }
  var warmth by remember { mutableFloatStateOf(0.30f) }
  val size = remember { arrayOf(Offset(1f, 1f)) }

  val advance: (Float) -> Unit = remember {
    { delta ->
      trail.regrowSeconds = 2f + warmth * 14f
      trail.advance(delta)
      growth += (thickness - growth) * (1f - exp(-delta * 0.9f))
      val area = size[0]
      if (chance.nextFloat() < delta * 34f) {
        snow.add(
          Particle(
            position = Offset(chance.nextFloat() * area.x * 1.2f, -10f),
            velocity = Offset(
              -area.x * (0.02f + chance.nextFloat() * 0.08f),
              area.y * (0.05f + chance.nextFloat() * 0.09f),
            ),
            color = Color(0xFFD5EDFF),
            radius = area.x * (0.004f + chance.nextFloat() * 0.007f),
            lifetime = 12f,
          ),
        )
      }
      snow.advance(delta)
    }
  }
  FrameLoop(advance)

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "The pane blurs its own copy of the view. A frost shader turns that blur into " +
          "ice and regrows it along the crystals.",
        code = """
          Box(Modifier.mirage {
            filter(FrostPane) { frost(crystals) }
          }) {
            Image(Modifier.cloudy(radius = 11.dp))
            WarmTrail(BlendMode.DstOut)
          }
        """.trimIndent(),
        dials = listOf(
          Dial("Ice", { thickness }) { thickness = it },
          Dial("Warmth of your hand", { warmth }) { warmth = it },
        ),
      ),
    )
  }

  Box(
    Modifier.fillMaxSize().onSizeChanged {
      size[0] = Offset(it.width.toFloat(), it.height.toFloat())
    }.pointerInput(Unit) {
      awaitEachGesture {
        val down = awaitFirstDown()
        val radius = plateScale(Size(size[0].x, size[0].y)) * 0.20f
        trail.touch(down.position, radius)
        while (true) {
          val event = awaitPointerEvent()
          for (change in event.changes) if (change.pressed) trail.touch(change.position, radius)
          if (event.changes.none { it.pressed }) break
        }
        trail.lift()
      }
    },
  ) {
    DepthPlateImage(art, { stage.tilt })
    GlowingParticles(snow, bloomRadius = 8)
    Box(
      // Where the shader cannot run there is no layer, and wiping would erase the scene behind too.
      Modifier.fillMaxSize().graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
      }.mirage {
        filter(FrostPane) {
          frost(frost)
          growth(growth)
          sun(Offset(0.5f + stage.tilt.x * 0.3f, 0.30f + stage.tilt.y * 0.2f))
        }
      },
    ) {
      Downsampled({
        4f
      }) { DepthPlateImage(art, { stage.tilt }, Modifier.cloudy(radius = 7.pxToDp())) }
      Canvas(Modifier.fillMaxSize()) {
        trail.frame
        trail.forEach { wipe ->
          val heat = (wipe.warmth * 1.25f).coerceIn(0f, 1f)
          drawCircle(
            Brush.radialGradient(
              0f to Color.Black.copy(alpha = heat),
              0.55f to Color.Black.copy(alpha = heat * 0.75f),
              1f to Color.Transparent,
              center = wipe.position,
              radius = wipe.radius,
            ),
            wipe.radius,
            wipe.position,
            blendMode = BlendMode.DstOut,
          )
        }
      }
    }
  }
}
