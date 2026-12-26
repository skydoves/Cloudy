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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import com.skydoves.cloudy.mirage
import demo.component.Dial
import demo.component.GlowingParticles
import demo.component.Plate
import demo.component.Recipe
import demo.shader.FireworkLight
import demo.shader.MAX_BURSTS
import demo.stage.FrameLoop
import demo.stage.Particle
import demo.stage.Particles
import demo.stage.Stage
import demo.stage.chance
import demo.stage.pause
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

private class Rocket(val start: Offset, val target: Offset, val color: Color) {
  var age = 0f
}

/** Rockets, bursts, and stardust, plus the light each burst throws on the castle. */
private class FireworkShow {
  val particles = Particles()
  val bursts = FloatArray(MAX_BURSTS * 4)
  val tints = FloatArray(MAX_BURSTS * 3)
  var size = Size.Zero
  private val rockets = ArrayList<Rocket>()
  private var slot = 0

  fun launch(target: Offset) {
    if (size.minDimension <= 0f) return
    val dock = platePoint(Offset(0.5f + (chance.nextFloat() - 0.5f) * 0.34f, 0.79f), size)
    rockets += Rocket(dock, target, COLORS.random(chance))
  }

  fun dust(position: Offset, travel: Offset) {
    val unit = plateScale(size)
    repeat(5) {
      val angle = chance.nextFloat() * 2f * PI.toFloat()
      val speed = unit * (0.02f + chance.nextFloat() * 0.13f)
      particles.add(
        Particle(
          position = position - travel * chance.nextFloat(),
          velocity = Offset(cos(angle), sin(angle)) * speed + travel * 2.4f,
          color = if (chance.nextInt(4) == 0) Color(0xFFFFF6DC) else Color(0xFFFFC25A),
          radius = unit * (0.004f + chance.nextFloat() * 0.006f),
          lifetime = 0.7f + chance.nextFloat() * 1.3f,
          gravity = unit * 0.16f,
          drag = 2.2f,
          twinkle = 16f + chance.nextFloat() * 18f,
        ),
      )
    }
  }

  fun advance(delta: Float) {
    val unit = plateScale(size)
    val iterator = rockets.iterator()
    while (iterator.hasNext()) {
      val rocket = iterator.next()
      rocket.age += delta
      val progress = (rocket.age / ROCKET_SECONDS).coerceAtMost(1f)
      val eased = 1f - (1f - progress) * (1f - progress)
      val position = rocket.start + (rocket.target - rocket.start) * eased
      repeat(2) {
        particles.add(
          Particle(
            position = position,
            velocity = Offset((chance.nextFloat() - 0.5f) * unit * 0.05f, unit * 0.12f),
            color = Color(0xFFFFB65C),
            radius = unit * 0.006f,
            lifetime = 0.45f,
          ),
        )
      }
      if (progress >= 1f) {
        iterator.remove()
        explode(rocket.target, rocket.color, unit)
      }
    }
    for (index in 0 until MAX_BURSTS) bursts[index * 4 + 2] *= exp(-delta * 1.5f)
    particles.advance(delta)
  }

  private fun explode(center: Offset, color: Color, unit: Float) {
    bursts[slot * 4] = center.x
    bursts[slot * 4 + 1] = center.y
    bursts[slot * 4 + 2] = 1f
    tints[slot * 3] = color.red
    tints[slot * 3 + 1] = color.green
    tints[slot * 3 + 2] = color.blue
    slot = (slot + 1) % MAX_BURSTS
    val count = 118
    val willow = chance.nextInt(3) == 0
    for (index in 0 until count) {
      // Points spread evenly on a sphere, projected flat, read as a round shell instead of a disc.
      val height = 1f - 2f * (index + 0.5f) / count
      val ring = sqrt(1f - height * height)
      val angle = index * 2.39996f
      val speed = unit * (if (willow) 0.78f else 0.98f) * (0.92f + chance.nextFloat() * 0.16f)
      particles.add(
        Particle(
          position = center,
          velocity = Offset(cos(angle) * ring, height) * speed,
          color = if (index % 5 == 0) Color(0xFFFFE9B8) else color,
          radius = unit * 0.0085f,
          lifetime = (if (willow) 2.3f else 1.5f) + chance.nextFloat() * 0.5f,
          gravity = unit * (if (willow) 0.34f else 0.20f),
          drag = 1.9f,
          twinkle = if (willow) 26f else 0f,
        ),
      )
    }
  }

  private companion object {
    const val ROCKET_SECONDS = 0.72f
    val COLORS = listOf(
      Color(0xFFFF5C8A),
      Color(0xFF5CC8FF),
      Color(0xFFFFB03A),
      Color(0xFFB07CFF),
      Color(0xFF5CFFB8),
      Color(0xFFFF7A4D),
    )
  }
}

@Composable
fun CastleWorld(art: WorldArt, stage: Stage, publish: (Recipe) -> Unit) {
  val show = remember { FireworkShow() }
  var glow by remember { mutableFloatStateOf(0.55f) }
  var mist by remember { mutableFloatStateOf(0.6f) }
  FrameLoop(show::advance)

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "Every burst is a light. One shader reads the depth and surface of the " +
          "painting and relights it.",
        code = """
          Modifier.mirage {
            filter(FireworkLight) {
              geometry(depthAndNormals)
              bursts(show.bursts)
            }
          }
          Canvas(Modifier.cloudy(radius = 7.dp))
        """.trimIndent(),
        dials = listOf(
          Dial("Firework light", { glow }) { glow = it },
          Dial("Lake mist", { mist }) { mist = it },
        ),
      ),
    )
    pause(0.35f)
    while (true) {
      show.launch(
        platePoint(
          Offset(
            0.18f + chance.nextFloat() * 0.64f,
            0.10f + chance.nextFloat() * 0.20f,
          ),
          show.size,
        ),
      )
      pause(2.4f + chance.nextFloat() * 2.2f)
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { show.size = Size(it.width.toFloat(), it.height.toFloat()) }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown()
          var travelled = 0f
          while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            val travel = change.positionChange()
            travelled += travel.getDistance()
            if (travelled > viewConfiguration.touchSlop &&
              travel != Offset.Zero
            ) {
              show.dust(change.position, travel)
            }
            if (!change.pressed) break
          }
          if (travelled <= viewConfiguration.touchSlop) show.launch(down.position)
        }
      },
  ) {
    Plate(
      art.plate,
      Modifier.mirage {
        filter(FireworkLight) {
          show.particles.frame
          geometry(art.geometry)
          tilt(stage.tilt)
          bursts(show.bursts)
          tints(show.tints)
          glow(glow * 1.8f)
          mist(mist)
        }
      },
    )
    Canvas(Modifier.fillMaxSize().graphicsLayer { blendMode = BlendMode.Plus }) {
      val waterline = platePoint(Offset(0.5f, 0.772f), size).y
      clipRect(top = waterline) {
        scale(1f, -0.62f, Offset(size.width / 2, waterline)) {
          show.particles.draw(this, glow = 2.2f, opacity = 0.30f)
        }
      }
    }
    GlowingParticles(show.particles)
  }
}
