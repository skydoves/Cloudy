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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import com.skydoves.cloudy.mirage
import demo.component.Dial
import demo.component.GlowingParticles
import demo.component.Plate
import demo.component.Recipe
import demo.shader.FlameLight
import demo.shader.FlameSprite
import demo.shader.GenieSmoke
import demo.stage.FrameLoop
import demo.stage.Particle
import demo.stage.Particles
import demo.stage.Stage
import demo.stage.chance
import demo.stage.paintsShaders
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.sin

/** The flame follows the finger with some weight, and wanders over the gold when left alone. */
private class Torch {
  var position by mutableStateOf(Offset.Zero)
    private set
  var lean by mutableStateOf(Offset.Zero)
    private set
  val embers = Particles(260)
  var size = Size.Zero
    set(value) {
      if (field == Size.Zero &&
        value.minDimension > 0f
      ) {
        position = platePoint(Offset(0.32f, 0.55f), value)
      }
      field = value
    }
  var finger: Offset? = null

  /** Pixels rubbed over the lamp. Fades, so only a continuous rub wakes the genie. */
  var rubbed = 0f
  private var clock = 0f
  private var idle = 10f

  fun advance(delta: Float) {
    if (size.minDimension <= 0f) return
    clock += delta
    rubbed *= exp(-delta * 0.7f)
    val held = finger
    idle = if (held != null) 0f else idle + delta
    val unit = plateScale(size)
    val target = when {
      held != null -> held - Offset(0f, unit * 0.07f)

      idle > 2.5f -> platePoint(
        Offset(
          0.5f + 0.30f * sin(clock * 0.42f),
          0.60f + 0.12f * sin(clock * 0.67f + 1f),
        ),
        size,
      )

      else -> position
    }
    val ease = 1f - exp(-delta * (if (held != null) 13f else 1.3f))
    val step = (target - position) * ease
    position += step
    val pull = Offset(-step.x / (unit * delta.coerceAtLeast(0.001f)), 0f) * 0.9f
    lean += (Offset(pull.x.coerceIn(-3f, 3f), 0f) - lean) * (1f - exp(-delta * 7f))
    if (chance.nextFloat() < delta * 22f) {
      embers.add(
        Particle(
          position = position + Offset((chance.nextFloat() - 0.5f) * unit * 0.05f, -unit * 0.05f),
          velocity = Offset(
            (chance.nextFloat() - 0.5f) * unit * 0.12f + lean.x * unit * 0.03f,
            -unit * (0.12f + chance.nextFloat() * 0.22f),
          ),
          color = Color(0xFFFF9A3C),
          radius = unit * (0.004f + chance.nextFloat() * 0.005f),
          lifetime = 0.8f + chance.nextFloat() * 1.4f,
          drag = 0.7f,
          twinkle = 22f,
        ),
      )
    }
    embers.advance(delta)
  }
}

@Composable
fun TreasureWorld(art: WorldArt, stage: Stage, publish: (Recipe) -> Unit) {
  val torch = remember { Torch() }
  val genie = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()
  val haptics = LocalHapticFeedback.current
  var reach by remember { mutableFloatStateOf(0.5f) }
  var glitter by remember { mutableFloatStateOf(0.6f) }
  FrameLoop(torch::advance)

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "Your finger is the only lamp. The shader marches the depth map for shadows " +
          "and lights each coin by its own slope. The loupe magnifies the sky behind it.",
        code = """
          Modifier.mirage {
            filter(FlameLight) {
              geometry(depthAndNormals)
              flame(finger)
            }
            overlay(GenieSmoke)
            overlay(FlameSprite, BlendMode.Plus)
          }
          Modifier.mirage(sky) { filter(Loupe) }
        """.trimIndent(),
        dials = listOf(
          Dial("Reach of the light", { reach }) { reach = it },
          Dial("Glitter", { glitter }) { glitter = it },
        ),
      ),
    )
  }

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { torch.size = Size(it.width.toFloat(), it.height.toFloat()) }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown()
          torch.finger = down.position
          try {
            while (true) {
              val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
              torch.finger = change.position
              val area = Size(size.width.toFloat(), size.height.toFloat())
              if ((change.position - platePoint(LAMP, area)).getDistance() <
                plateScale(area) * 0.34f
              ) {
                torch.rubbed += change.positionChange().getDistance()
              }
              if (torch.rubbed > plateScale(area) * RUB_DISTANCE && !genie.isRunning &&
                genie.value == 0f
              ) {
                torch.rubbed = 0f
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                scope.launch {
                  genie.animateTo(
                    0f,
                    keyframes {
                      durationMillis = 8600
                      1f at 2600
                      1f at 6400
                    },
                  )
                }
              }
              if (!change.pressed) break
            }
          } finally {
            torch.finger = null
          }
        }
      },
  ) {
    Plate(
      art.plate,
      Modifier.mirage {
        filter(FlameLight) {
          geometry(art.geometry)
          tilt(stage.tilt)
          flame(torch.position)
          reach(reach)
          glitter(glitter)
          magic(genie.value)
        }
        overlay(GenieSmoke) {
          source(platePoint(SPOUT, torch.size) - stage.tilt * plateScale(torch.size) * 0.014f)
          amount(genie.value)
        }
        overlay(FlameSprite, BlendMode.Plus) {
          flame(torch.position)
          lean(torch.lean)
        }
      },
    )
    if (!paintsShaders) {
      Canvas(Modifier.fillMaxSize()) { paintFlame(torch.position, torch.lean.x, genie.value) }
    }
    GlowingParticles(torch.embers, bloomRadius = 12)
  }
}

private val LAMP = Offset(0.5f, 0.52f)
private val SPOUT = Offset(0.662f, 0.455f)
private const val RUB_DISTANCE = 1.1f

/** The torch and the genie as plain gradients, where the shaders cannot run. */
private fun DrawScope.paintFlame(flame: Offset, lean: Float, genie: Float) {
  val unit = plateScale(size)
  drawRect(
    Brush.radialGradient(
      0f to Color.Transparent,
      1f to Color(0xFF050208).copy(alpha = 0.86f),
      center = flame,
      radius = unit * 1.3f,
    ),
  )
  fun glow(at: Offset, radius: Float, color: Color) = drawCircle(
    Brush.radialGradient(listOf(color, Color.Transparent), at, radius),
    radius,
    at,
    blendMode = BlendMode.Plus,
  )
  glow(flame, unit * 0.75f, Color(0x66FF8A2B))
  for (step in 0..6) {
    val rise = step / 6f
    glow(
      flame + Offset(lean * rise * unit * 0.03f, -rise * unit * 0.17f),
      unit * (0.055f - 0.040f * rise),
      Color(0xFFFFC46B).copy(alpha = 0.75f),
    )
  }
  if (genie <= 0f) return
  val spout = platePoint(SPOUT, size)
  for (step in 0..26) {
    val rise = step / 26f * genie
    glow(
      spout + Offset(sin(rise * 8f) * rise * 0.22f - rise * 0.25f, -rise * 1.5f) * unit,
      unit * (0.04f + 0.34f * rise),
      (if (step % 2 == 0) Color(0xFF7A4DFF) else Color(0xFF2FA8FF)).copy(alpha = 0.34f * genie),
    )
  }
}
