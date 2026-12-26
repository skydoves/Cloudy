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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.LiquidGlassLight
import com.skydoves.cloudy.LiquidGlassSpecular
import com.skydoves.cloudy.liquidGlass
import com.skydoves.cloudy.mirage
import demo.component.Dial
import demo.component.GlowingParticles
import demo.component.Plate
import demo.component.Recipe
import demo.shader.BubbleFilm
import demo.shader.MAX_BUBBLES
import demo.shader.MAX_RIPPLES
import demo.shader.ReefWater
import demo.stage.FrameLoop
import demo.stage.Particle
import demo.stage.Particles
import demo.stage.Stage
import demo.stage.chance
import demo.stage.paintsShaders
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private class Bubble(private val index: Int) {
  var center by mutableStateOf(Offset(-1000f, -1000f))
  var radius by mutableFloatStateOf(1f)
  var velocity = Offset.Zero
  var held = false

  fun respawn(size: Size, y: Float = size.height * 1.12f) {
    val unit = plateScale(size)
    radius = unit * (0.17f + 0.055f * ((index * 2) % 3) + chance.nextFloat() * 0.05f)
    center =
      Offset(size.width * (0.20f + 0.60f * ((index * 0.41f + chance.nextFloat() * 0.3f) % 1f)), y)
    velocity = Offset.Zero
  }
}

private class Lagoon {
  val ripples = FloatArray(MAX_RIPPLES * 4)
  val bubbles = List(MAX_BUBBLES) { Bubble(it) }
  val lenses = FloatArray(MAX_BUBBLES * 4)
  val foam = Particles(500)
  var frame by mutableIntStateOf(0)
    private set
  var size = Size.Zero
    set(value) {
      if (field == value || value.minDimension <= 0f) return
      field = value
      bubbles.forEachIndexed { index, bubble ->
        bubble.respawn(
          value,
          value.height * (0.28f + 0.24f * index),
        )
      }
    }
  private var slot = 0
  private var clock = 0f

  fun ripple(position: Offset, strength: Float) {
    ripples[slot * 4] = position.x
    ripples[slot * 4 + 1] = position.y
    ripples[slot * 4 + 2] = 0f
    ripples[slot * 4 + 3] = strength
    slot = (slot + 1) % MAX_RIPPLES
  }

  fun bubbleAt(position: Offset): Bubble? =
    bubbles.lastOrNull { (it.center - position).getDistance() < it.radius * 1.15f }

  fun pop(bubble: Bubble) {
    ripple(bubble.center, 1.5f)
    val unit = plateScale(size)
    repeat(46) {
      val angle = chance.nextFloat() * 2f * PI.toFloat()
      foam(
        bubble.center + Offset(cos(angle), sin(angle)) * bubble.radius,
        Offset(cos(angle), sin(angle)) * unit * chance.nextFloat() * 0.5f,
        unit,
      )
    }
    bubble.respawn(size)
  }

  private fun foam(position: Offset, velocity: Offset, unit: Float) = foam.add(
    Particle(
      position = position,
      velocity = velocity,
      color = Color(0xFFB9FFF4),
      radius = unit * (0.005f + chance.nextFloat() * 0.009f),
      lifetime = 1.2f + chance.nextFloat() * 2.4f,
      gravity = -unit * 0.16f,
      drag = 1.4f,
    ),
  )

  fun advance(delta: Float) {
    if (size.minDimension <= 0f) return
    clock += delta
    val unit = plateScale(size)
    for (index in 0 until MAX_RIPPLES) ripples[index * 4 + 2] += delta
    if (chance.nextFloat() < delta * 5f) {
      foam(
        Offset(
          size.width * (0.2f + 0.6f * chance.nextFloat()),
          size.height * (0.70f + 0.25f * chance.nextFloat()),
        ),
        Offset.Zero,
        unit,
      )
    }
    bubbles.forEachIndexed { index, bubble ->
      if (bubble.held) return@forEachIndexed
      val rise = Offset(
        sin(clock * 0.9f + index * 2f) * unit * 0.035f,
        -unit * (0.052f + index * 0.012f),
      )
      bubble.velocity = bubble.velocity * exp(-delta * 1.5f)
      bubble.center += (bubble.velocity + rise) * delta
      if (bubble.center.y < -bubble.radius * 1.3f) bubble.respawn(size)
    }
    bubbles.forEachIndexed { index, bubble ->
      lenses[index * 4] = bubble.center.x
      lenses[index * 4 + 1] = bubble.center.y
      lenses[index * 4 + 2] = bubble.radius
    }
    foam.advance(delta)
    frame++
  }
}

@Composable
fun ReefWorld(art: WorldArt, stage: Stage, publish: (Recipe) -> Unit) {
  val lagoon = remember { Lagoon() }
  val haptics = LocalHapticFeedback.current
  var caustics by remember { mutableFloatStateOf(0.6f) }
  var refraction by remember { mutableFloatStateOf(0.55f) }
  FrameLoop(lagoon::advance)

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "The bubbles are liquid glass over a live water shader. Tap one to pop it, or " +
          "throw it.",
        code = """
          Modifier
            .liquidGlass(
              lensCenter = bubble.center,
              refractionHeight = 0.5f, dispersion = 0.3f)
            .mirage {
              filter(BubbleFilm)
            }
        """.trimIndent(),
        dials = listOf(
          Dial("Caustics", { caustics }) { caustics = it },
          Dial("Glass refraction", { refraction }) { refraction = it },
        ),
      ),
    )
  }

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { lagoon.size = Size(it.width.toFloat(), it.height.toFloat()) }
      .pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown()
          val bubble = lagoon.bubbleAt(down.position)
          bubble?.held = true
          if (bubble == null) lagoon.ripple(down.position, 1f)
          var travelled = 0f
          var sinceRipple = 0f
          try {
            while (true) {
              val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
              val travel = change.positionChange()
              travelled += travel.getDistance()
              sinceRipple += travel.getDistance()
              if (bubble != null) {
                bubble.center += travel
                val elapsed =
                  (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1L) / 1000f
                if (travel !=
                  Offset.Zero
                ) {
                  bubble.velocity = bubble.velocity * 0.6f + travel / elapsed * 0.4f
                }
              } else if (sinceRipple > size.width * 0.07f) {
                sinceRipple = 0f
                lagoon.ripple(change.position, 0.5f)
              }
              if (!change.pressed) break
            }
          } finally {
            bubble?.held = false
          }
          if (bubble != null) {
            if (travelled <= viewConfiguration.touchSlop) {
              haptics.performHapticFeedback(HapticFeedbackType.LongPress)
              lagoon.pop(bubble)
            }
          }
        }
      },
  ) {
    GlassBubbles(lagoon, { refraction }) {
      Plate(
        art.plate,
        Modifier.mirage {
          filter(ReefWater) {
            lagoon.frame
            geometry(art.geometry)
            tilt(stage.tilt)
            ripples(lagoon.ripples)
            caustics(caustics)
            swell(0.55f)
          }
        },
      )
      GlowingParticles(lagoon.foam, bloomRadius = 10)
    }
    if (!paintsShaders) Canvas(Modifier.fillMaxSize()) { paintBubbles(lagoon) }
  }
}

/** Bubble positions are read while composing, so this scope alone recomposes on every frame. */
@Composable
private fun GlassBubbles(lagoon: Lagoon, refraction: () -> Float, content: @Composable () -> Unit) {
  var glass = Modifier.mirage {
    filter(BubbleFilm) {
      lagoon.frame
      bubbles(lagoon.lenses)
    }
  }
  for (bubble in lagoon.bubbles) glass = glass.bubble(bubble, refraction())
  Box(Modifier.fillMaxSize().then(glass)) { content() }
}

private val BubbleLight = LiquidGlassLight(Offset(-0.7f, -1f))
private val BubbleSpecular = LiquidGlassSpecular(intensity = 0.85f, sharpness = 7f)

@Composable
private fun Modifier.bubble(bubble: Bubble, refraction: Float): Modifier {
  val radius = with(LocalDensity.current) { bubble.radius.toDp() }
  return liquidGlass(
    lensCenter = bubble.center,
    lensSize = DpSize(radius * 2f, radius * 2f),
    cornerRadius = radius,
    refractionHeight = 0.10f + refraction * 0.75f,
    refractionAmount = 0.55f,
    dispersion = 0.30f,
    rimWidth = 5.dp,
    light = BubbleLight,
    specular = BubbleSpecular,
  )
}

/** Bubbles and ripples as plain gradients, where the shaders cannot run. */
private fun DrawScope.paintBubbles(lagoon: Lagoon) {
  lagoon.frame
  for (index in 0 until MAX_RIPPLES) {
    val age = lagoon.ripples[index * 4 + 2]
    val strength = lagoon.ripples[index * 4 + 3] * (1f - age / 1.6f)
    if (strength <= 0f) continue
    drawCircle(
      Color.White.copy(alpha = (strength * 0.5f).coerceAtMost(0.6f)),
      size.minDimension * 0.42f * age,
      Offset(lagoon.ripples[index * 4], lagoon.ripples[index * 4 + 1]),
      style = Stroke(2.dp.toPx()),
    )
  }
  for (bubble in lagoon.bubbles) {
    val radius = bubble.radius.coerceAtLeast(1f)
    val glint = bubble.center + Offset(-0.42f, -0.48f) * radius
    drawCircle(
      Brush.radialGradient(
        0.60f to Color.Transparent,
        0.86f to Color(0x5578F0FF),
        0.96f to Color(0x99E0B0FF),
        1f to Color(0xCCFFFFFF),
        center = bubble.center,
        radius = radius,
      ),
      radius,
      bubble.center,
    )
    drawCircle(
      Brush.radialGradient(listOf(Color(0xD9FFFFFF), Color.Transparent), glint, radius * 0.24f),
      radius * 0.24f,
      glint,
    )
  }
}
