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
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import com.skydoves.cloudy.LiquidGlassLight
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberGyroLightSource
import com.skydoves.cloudy.rememberTransformLightSource
import demo.component.Dial
import demo.component.Plate
import demo.component.Recipe
import demo.shader.CITY_HOME
import demo.shader.CityLight
import demo.stage.FrameLoop
import demo.stage.Stage
import demo.stage.paintsShaders
import demo.stage.reducesMotion
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.round
import kotlin.math.tan

/**
 * The sun of the lost city. It stays at the world's up while the device turns, and a finger pushes it
 * around the horizon. Without a motion sensor the finger alone moves it. On its way home the day ends,
 * and the moon takes its place, so there are always shadows.
 */
internal class Sun(arrives: Boolean) {
  /** The way around the horizon in radians, 0 straight behind the city and right positive. */
  var turn by mutableFloatStateOf(if (arrives) CITY_HOME else 0f)
    private set

  /** How close the sun is to the one place that joins the shadows, 0..1. */
  var home by mutableFloatStateOf(if (arrives) 1f else 0f)
    private set

  /** The hour: 0 is day, 0.5 sunset and 1 night. Night falls on the way home and stays beyond it. */
  val night: Float get() = ((DUSK - turn) / (DUSK - NIGHTFALL)).coerceIn(0f, 1f)

  /** Whether the shadows make a city. It ends later than it starts, so an edge does not flicker. */
  var joined by mutableStateOf(arrives)
    private set
  private var held = false
  private var direction = 0f
  private var sensed = 0f
  private var pushed = 0f
  private var followsSensor = false

  /** A place set at once, and where the sensor stood then. A clear turn of the device ends it. */
  private var placed: Float? = null
  private var placedFrom = 0f

  // The shelf shows the joined shadows, so the scene opens on them and lets them fall apart.
  private var arrival = if (arrives) 0f else 1f

  fun grab() {
    held = true
    placed = null
    if (arrival < 1f) stayHere()
  }

  fun release() {
    held = false
  }

  fun push(amount: Float) {
    pushed = (sensed + pushed + amount).coerceIn(-REACH, REACH) - sensed
  }

  /** Puts the sun at [position] and keeps it there, for whoever cannot hold it with a finger. */
  fun moveTo(position: Float) {
    if (arrival < 1f) stayHere()
    placed = position.coerceIn(-REACH, REACH)
    placedFrom = direction
  }

  private fun stayHere() {
    arrival = 1f
    pushed = turn - sensed
  }

  /** [up] is the direction of the light on the screen, y down. */
  fun advance(delta: Float, up: Offset) {
    sense(up)
    placed?.let {
      val distance = abs(direction - placedFrom)
      val arc = minOf(distance, 2f * PI.toFloat() - distance)
      if (arc * SENSOR_SHARE > REACH / 4f) placed = null else pushed = it - sensed
    }
    if (followsSensor && !held && placed == null) pushed *= exp(-delta * 1.6f)
    arrival = (arrival + delta / ARRIVAL_SECONDS).coerceAtMost(1f)
    val leaving = ((arrival - 0.45f) / 0.55f).coerceIn(0f, 1f)
    val eased = leaving * leaving * (3f - 2f * leaving)
    val target = CITY_HOME + ((sensed + pushed).coerceIn(-REACH, REACH) - CITY_HOME) * eased
    turn += (target - turn) * (1f - exp(-delta * 12f))
    val near = (1f - (abs(turn - CITY_HOME) - HOME_WIDTH) / HOME_REACH).coerceIn(0f, 1f)
    home += (near * near - home) * (1f - exp(-delta * 7f))
    joined = home > (if (joined) 0.6f else 0.95f)
  }

  private fun sense(up: Offset) {
    direction = atan2(up.x, -up.y)
    var angle = direction
    // With the light straight below, both sides are as near. Stay on the one the sun is on.
    if (abs(angle) > ALMOST_BELOW && angle * sensed < 0f) angle = -angle
    if (angle != 0f) followsSensor = true
    sensed = (angle * SENSOR_SHARE).coerceIn(-REACH, REACH)
  }

  companion object {
    /** The farthest way around the horizon to each side. */
    const val REACH = 0.6f

    /** The city comes home when the device is turned by a little more than 20 degrees. */
    private const val SENSOR_SHARE = 0.75f
    private const val DUSK = -0.02f
    private const val NIGHTFALL = -0.23f
    private const val ALMOST_BELOW = 2.6f
    private const val HOME_WIDTH = 0.022f
    private const val HOME_REACH = 0.20f

    /** The first half holds the night, so that the title comes in over dark sand. */
    private const val ARRIVAL_SECONDS = 4.2f
  }
}

/** The light of the city: one sun for the painting and for the glass over it. */
@Composable
internal fun rememberCityLight(sun: Sun): LiquidGlassLight {
  val sensor = rememberGyroLightSource(base = Offset(0f, -1f), tiltGain = 6f)
  FrameLoop(remember(sun, sensor) { { delta -> sun.advance(delta, sensor.direction) } })
  // The sine of this rotation moves the light sideways, so a turn of the sun is its tangent.
  return rememberTransformLightSource(
    rotationX = { 0f },
    rotationY = { asinDegrees(tan(sun.turn)) },
    base = Offset(0f, -1f),
    gain = 1f,
  )
}

private fun asinDegrees(sine: Float): Float =
  (kotlin.math.asin(sine.coerceIn(-1f, 1f)) * 180f / PI).toFloat()

@Composable
internal fun rememberSun(): Sun = remember { Sun(arrives = !reducesMotion()) }

/** The glass over the city, in steps: a tint is not read while drawing, so every change recomposes. */
@Composable
internal fun rememberCityGlass(sun: Sun): Color {
  val hour by remember(sun) { derivedStateOf { round(sun.night * GLASS_STEPS) / GLASS_STEPS } }
  return if (hour < 0.5f) {
    lerp(DayGlass, SunsetGlass, hour * 2f)
  } else {
    lerp(SunsetGlass, NightGlass, hour * 2f - 1f)
  }
}

private const val GLASS_STEPS = 24f

// Dark by day, or the light icons would be lost in the bright sky.
private val DayGlass = Color(0x5712324A)
private val SunsetGlass = Color(0x383A1E2E)
private val NightGlass = Color(0x14BFD0E8)

@Composable
internal fun CityWorld(artwork: Artwork, sun: Sun, stage: Stage, publish: (Recipe) -> Unit) {
  val art = artwork.worlds.getValue(World.City)
  val haptics = LocalHapticFeedback.current
  var haze by remember { mutableFloatStateOf(0.5f) }
  var lamps by remember { mutableFloatStateOf(0.7f) }

  LaunchedEffect(Unit) {
    publish(
      Recipe(
        summary = "The sun stays at the world's up. Turn the phone, or push the sun with a " +
          "finger: day becomes night, and the shadows of the ruins join.",
        code = """
          val light = rememberGyroLightSource()
          Modifier.mirage {
            filter(CityLight) {
              geometry(depthAndNormals)
              turn(angleOf(light.direction))
              night(hour)
            }
          }
          Modifier.cloudy(sky, light = light)
        """.trimIndent(),
        dials = listOf(
          Dial("Dust in the air", { haze }) { haze = it },
          Dial("Lamps", { lamps }) { lamps = it },
        ),
      ),
    )
  }
  LaunchedEffect(sun) {
    if (!paintsShaders) return@LaunchedEffect
    // The first value is the opening, which nobody found.
    snapshotFlow { sun.joined }.drop(1).filter { it }.collect {
      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
  }

  Box(
    Modifier
      .fillMaxSize()
      .describesSun(sun)
      .pointerInput(sun) {
        awaitEachGesture {
          val down = awaitFirstDown()
          sun.grab()
          try {
            while (true) {
              val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
              sun.push(change.positionChange().x / size.width * 2f * Sun.REACH)
              if (!change.pressed) break
            }
          } finally {
            sun.release()
          }
        }
      },
  ) {
    if (paintsShaders) {
      Plate(
        artwork.city,
        Modifier.mirage {
          filter(CityLight) {
            geometry(art.geometry)
            shadows(artwork.cityShadows)
            tilt(stage.tilt)
            turn(sun.turn)
            home(sun.home)
            night(sun.night)
            haze(haze)
            lamps(lamps)
          }
        },
      )
    } else {
      PaintedCity(day = artwork.city, night = art.plate, sun)
    }
  }
}

@Composable
private fun Modifier.describesSun(sun: Sun): Modifier {
  // In steps, so that a screen reader is not told about every frame.
  val position by remember(sun) { derivedStateOf { round(sun.turn * 20f) / 20f } }
  val description by remember(sun) { derivedStateOf { sun.description(paintsShaders) } }
  return progressSemantics(position, -Sun.REACH..Sun.REACH).semantics {
    contentDescription = "The sun"
    stateDescription = description
    setProgress {
      sun.moveTo(it)
      true
    }
  }
}

internal fun Sun.description(shaders: Boolean): String {
  val hour = when {
    night < 0.25f -> "Day"
    night < 0.75f -> "Sunset"
    else -> "Night"
  }
  val together = when {
    shaders -> joined
    nightOpacity == 0f -> false
    nightOpacity == 1f -> true
    else -> return hour
  }
  return if (together) "$hour. The shadows join into a city" else "$hour. The shadows lie apart"
}

private val Sun.nightOpacity: Float get() = ((night - 0.45f) / 0.55f).coerceIn(0f, 1f)

/** Where the shaders cannot run, the painting of the day turns warm and gives way to the night. */
@Composable
private fun PaintedCity(day: ImageBitmap, night: ImageBitmap, sun: Sun) {
  Plate(day)
  Canvas(Modifier.fillMaxSize()) {
    val dusk = (sun.night / 0.5f).coerceAtMost(1f)
    drawRect(lerp(Color.White, Color(0xFFFF9C72), dusk), blendMode = BlendMode.Multiply)
    val unit = plateScale(size)
    val at = Offset(size.width / 2 + tan(sun.turn) * unit * 2f, -unit * 0.1f)
    drawRect(
      Brush.radialGradient(
        listOf(Color(0xFFFFE2B0).copy(alpha = 0.45f), Color.Transparent),
        at,
        unit * 1.5f,
      ),
    )
  }
  Plate(
    night,
    Modifier.graphicsLayer { alpha = sun.nightOpacity },
  )
}
