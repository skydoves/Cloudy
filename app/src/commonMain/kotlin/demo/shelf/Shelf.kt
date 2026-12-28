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
package demo.shelf

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import demo.component.Downsampled
import demo.component.Plate
import demo.component.pxToDp
import demo.shader.SnowGlobe
import demo.stage.FrameLoop
import demo.stage.Stage
import demo.stage.aimsCamera
import demo.stage.paintsShaders
import demo.theme.LocalLettering
import demo.theme.Palette
import demo.world.Artwork
import demo.world.World
import demo.world.plateScale
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** How the snow inside the globes is stirred: dragging spins it, and it settles over a few seconds. */
private class Storm {
  var swirl by mutableFloatStateOf(0f)
    private set
  var strength by mutableFloatStateOf(0f)
    private set
  private var spin = 0f

  fun stir(amount: Float) {
    spin = (spin + amount).coerceIn(-7f, 7f)
    strength = (strength + abs(amount) * 0.45f).coerceAtMost(1f)
  }

  fun advance(delta: Float) {
    swirl += spin * delta
    spin *= exp(-delta * 0.9f)
    strength *= exp(-delta * 0.42f)
  }
}

@Composable
fun Shelf(
  artwork: Artwork,
  stage: Stage,
  carousel: Animatable<Float, AnimationVector1D>,
  opening: () -> Float,
  enabled: Boolean,
  onEnter: (World) -> Unit,
  onTiltLight: () -> Unit,
) {
  val worlds = World.entries
  val scope = rememberCoroutineScope()
  val storm = remember { Storm() }
  FrameLoop(storm::advance)
  val interactive by rememberUpdatedState(enabled)
  val nearest by remember {
    derivedStateOf { carousel.value.roundToInt().coerceIn(worlds.indices) }
  }

  BoxWithConstraints(
    Modifier.fillMaxSize().aimsCamera(stage).pointerInput(Unit) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!interactive) return@awaitEachGesture
        val tracker = VelocityTracker()
        val step = min(size.width.toFloat(), size.height * 0.62f) * SPACING
        val origin = carousel.targetValue.roundToInt()
        fun slide(pixels: Float) {
          val next = (carousel.value - pixels / step).coerceIn(-0.35f, worlds.lastIndex + 0.35f)
          storm.stir(pixels / step * 1.6f)
          scope.launch { carousel.snapTo(next) }
        }
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
          change.consume()
          slide(over)
        } ?: return@awaitEachGesture
        horizontalDrag(start.id) { change ->
          tracker.addPosition(change.uptimeMillis, change.position)
          slide(change.positionChange().x)
          change.consume()
        }
        val velocity = -tracker.calculateVelocity().x / step
        val target = (carousel.value + velocity * 0.18f).roundToInt()
          .coerceIn(origin - 1, origin + 1).coerceIn(worlds.indices)
        scope.launch {
          carousel.animateTo(target.toFloat(), spring(0.72f, Spring.StiffnessLow), velocity)
        }
      }
    },
  ) {
    val width = constraints.maxWidth.toFloat()
    val height = constraints.maxHeight.toFloat()
    val captions = with(LocalDensity.current) { CAPTION_HEIGHT.toPx() }
    val globe = minOf(width * 0.415f, height * 0.255f, (height * 0.575f - captions) / 1.52f)
      .coerceAtLeast(height * 0.18f).coerceAtLeast(1f)
    val step = min(width, height * 0.62f) * SPACING
    val center = Offset(width / 2, height * 0.425f)

    Backdrop(artwork, { carousel.value }, opening)

    val visible = worlds.indices.filter {
      abs(it - carousel.value) < 1.6f
    }.sortedByDescending { abs(it - carousel.value) }
    for (index in visible) {
      val distance = { index - carousel.value }
      val art = artwork.worlds.getValue(worlds[index])
      val open = { if (index == nearest) opening() else 0f }
      val world = worlds[index]
      val middle = {
        val away = distance()
        Offset(
          center.x + away * step,
          center.y + abs(away).coerceAtMost(1f) * globe * 0.24f +
            (height / 2 - center.y) * open(),
        )
      }
      val size = {
        val shrunk = globe * (1f - 0.30f * abs(distance()).coerceAtMost(1f))
        shrunk + (hypot(width, height) * 0.62f - shrunk) * open() * open()
      }
      Pedestal(artwork, center, globe, step, distance, opening)
      Plate(
        art.plate,
        Modifier
          .graphicsLayer {
            alpha =
              if (index == nearest) 1f else 1f - (opening() * 2.4f).coerceIn(0f, 1f)
          }
          .then(if (paintsShaders) Modifier else Modifier.paintedGlobe(world, middle, size, open))
          .mirage {
            filter(SnowGlobe) {
              geometry(art.geometry)
              tilt(stage.tilt)
              center(middle())
              radius(size())
              opening(open())
              focus(world.focus)
              span(world.span)
              swirl(storm.swirl)
              flurry((0.10f + storm.strength * 0.62f).coerceAtMost(0.8f))
              rise(world.rise)
              dust(world.dust)
            }
          },
      )
    }

    val world = worlds[nearest]
    val diameter = with(LocalDensity.current) { (globe * 2).toDp() }
    Box(
      Modifier
        .offset { IntOffset((center.x - globe).roundToInt(), (center.y - globe).roundToInt()) }
        .size(diameter)
        .clip(CircleShape)
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = { onEnter(world) },
        )
        .semantics { contentDescription = "Enter ${world.title}" },
    )

    Titles(carousel = { carousel.value }, opening = opening, top = center.y + globe * 1.52f)
    TiltLightButton(
      onClick = onTiltLight,
      enabled = enabled,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .statusBarsPadding()
        .padding(horizontal = 20.dp, vertical = 14.dp)
        .graphicsLayer { alpha = 1f - (opening() * 3f).coerceIn(0f, 1f) },
    )
  }
}

private const val SPACING = 0.69f

/** Room under the pedestal for the title, its line, and the page dots. */
private val CAPTION_HEIGHT = 185.dp

@Composable
private fun TiltLightButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
  Canvas(
    modifier
      .size(48.dp)
      .clip(CircleShape)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
      .semantics { contentDescription = "Tilt the light" }
      .padding(13.dp),
  ) {
    drawCircle(Palette.Gold, size.minDimension * 0.22f)
    for (ray in 0 until 8) {
      rotate(ray * 45f) {
        drawLine(
          Palette.Gold,
          Offset(center.x, size.height * 0.02f),
          Offset(center.x, size.height * 0.14f),
          1.6.dp.toPx(),
          StrokeCap.Round,
        )
      }
    }
  }
}

@Composable
private fun Backdrop(artwork: Artwork, position: () -> Float, opening: () -> Float) {
  for ((index, world) in World.entries.withIndex()) {
    if (abs(index - position()) >= 1f) continue
    Downsampled(
      { 7f },
      Modifier.graphicsLayer {
        alpha = 1f - abs(index - position()).coerceAtMost(1f)
        scaleX = 1.25f
        scaleY = 1.25f
      },
    ) {
      Plate(artwork.worlds.getValue(world).plate, Modifier.cloudy(radius = 10.pxToDp()))
    }
  }
  Canvas(Modifier.fillMaxSize()) {
    drawRect(Palette.Night.copy(alpha = 0.50f))
    drawRect(
      Brush.verticalGradient(
        0f to Palette.Night.copy(alpha = 0.70f),
        0.32f to Color.Transparent,
        0.62f to Palette.Night.copy(alpha = 0.55f),
        1f to Palette.Night,
      ),
    )
    drawRect(Palette.Night.copy(alpha = opening() * 0.5f))
  }
}

@Composable
private fun Pedestal(
  artwork: Artwork,
  center: Offset,
  globe: Float,
  step: Float,
  distance: () -> Float,
  opening: () -> Float,
) {
  Canvas(Modifier.fillMaxSize()) {
    val away = distance()
    val near = 1f - abs(away).coerceAtMost(1f)
    val shrink = 1f - 0.30f * (1f - near)
    val leaving = (opening() * 2.2f).coerceIn(0f, 1f)
    if (leaving >= 1f) return@Canvas
    val radius = globe * shrink
    val middle = Offset(center.x + away * step, center.y + (1f - near) * globe * 0.24f)
    val image = artwork.globeBase
    val wide = radius * 1.86f
    val tall = wide * image.height / image.width
    val top = middle.y + radius * 0.80f + leaving * globe
    val fade = (1f - leaving) * (0.45f + 0.55f * near)
    drawOval(
      Brush.radialGradient(
        listOf(Color.Black.copy(alpha = 0.75f * fade), Color.Transparent),
        Offset(middle.x, top + tall * 0.93f),
        wide * 0.60f,
      ),
      Offset(middle.x - wide * 0.66f, top + tall * 0.70f),
      Size(wide * 1.32f, tall * 0.52f),
    )
    fun base(alpha: Float) = drawImage(
      image,
      dstOffset = IntOffset((middle.x - wide / 2).roundToInt(), top.roundToInt()),
      dstSize = IntSize(wide.roundToInt(), tall.roundToInt()),
      alpha = alpha,
      filterQuality = FilterQuality.High,
    )
    scale(1f, -0.6f, Offset(middle.x, top + tall * 0.945f)) { base(fade * 0.13f) }
    base(fade)
  }
}

@Composable
private fun Titles(carousel: () -> Float, opening: () -> Float, top: Float) {
  val lettering = LocalLettering.current
  Box(
    Modifier.fillMaxSize().graphicsLayer {
      alpha = 1f - (opening() * 3f).coerceIn(0f, 1f)
      translationY = opening() * 60.dp.toPx()
    },
  ) {
    BasicText(
      "Cloudy",
      style = lettering.heading,
      modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 26.dp),
    )
    for ((index, world) in World.entries.withIndex()) {
      if (abs(index - carousel()) >= 0.75f) continue
      Column(
        Modifier
          .align(Alignment.TopCenter)
          .offset {
            IntOffset(((index - carousel()) * 150.dp.toPx()).roundToInt(), top.roundToInt())
          }
          .graphicsLayer { alpha = (1f - abs(index - carousel()) * 1.7f).coerceIn(0f, 1f) }
          .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        BasicText(world.title, style = lettering.title.copy(textAlign = TextAlign.Center))
        BasicText(
          world.invitation,
          style = lettering.body.copy(textAlign = TextAlign.Center),
          modifier = Modifier.padding(top = 8.dp),
        )
      }
    }
    Row(
      Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 30.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      for ((index, world) in World.entries.withIndex()) {
        Canvas(Modifier.size(9.dp)) {
          val near = 1f - abs(index - carousel()).coerceAtMost(1f)
          drawCircle(Palette.Parchment.copy(alpha = 0.28f), size.minDimension * 0.28f)
          drawCircle(world.accent.copy(alpha = near), size.minDimension * (0.28f + 0.22f * near))
        }
      }
    }
  }
}

/** The snow globe without its shader: the plate cut to a circle, with a painted rim and glint. */
private fun Modifier.paintedGlobe(
  world: World,
  center: () -> Offset,
  radius: () -> Float,
  opening: () -> Float,
): Modifier = drawWithContent {
  val middle = center()
  val round = radius()
  val open = opening()
  val plate = plateScale(size)
  val focus = Offset(
    size.width / 2f + (world.focus.x - 0.5f) * 2f * plate,
    size.height / 2f + (world.focus.y - 0.5f) * 3f * plate,
  )
  val zoom = round / (world.span * plate)
  val travel = open * open * (3f - 2f * open)
  clipPath(Path().apply { addOval(Rect(middle, round)) }) {
    withTransform({
      val shift = (middle - focus * zoom) * (1f - travel)
      translate(shift.x, shift.y)
      val scale = zoom + (1f - zoom) * travel
      scale(scale, scale, Offset.Zero)
    }) { this@drawWithContent.drawContent() }
    val glass = 1f - travel
    drawCircle(
      Brush.radialGradient(
        0.66f to Color.Transparent,
        0.95f to Color(0xFF05060F).copy(alpha = 0.55f * glass),
        1f to Color(0xFFB9C8FF).copy(alpha = 0.70f * glass),
        center = middle,
        radius = round,
      ),
      round,
      middle,
    )
    val glint = middle + Offset(-0.46f, -0.52f) * round
    drawCircle(
      Brush.radialGradient(
        listOf(Color.White.copy(alpha = 0.55f * glass), Color.Transparent),
        glint,
        round * 0.26f,
      ),
      round * 0.26f,
      glint,
    )
  }
}
