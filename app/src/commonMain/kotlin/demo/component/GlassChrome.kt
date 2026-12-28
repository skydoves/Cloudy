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

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.LiquidGlassLight
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import demo.theme.LocalLettering
import demo.theme.Palette
import kotlin.math.roundToInt

/** A value the visitor can turn on the recipe card. */
@Immutable
class Dial(val label: String, val value: () -> Float, val onChange: (Float) -> Unit)

/** The Cloudy call behind a world, shown on its glass card. */
@Immutable
class Recipe(val summary: String, val code: String, val dials: List<Dial>)

private val PanelShape = RoundedCornerShape(30.dp)

private fun Modifier.glassEdge(shape: Shape) = border(
  width = 1.dp,
  brush = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.62f),
    0.42f to Color.White.copy(alpha = 0.10f),
    1f to Color.White.copy(alpha = 0.34f),
  ),
  shape = shape,
)

/**
 * Back button, recipe button, and the recipe card, all cut from glass over [sky].
 *
 * A [recipeShare] below 1 keeps the card in that share of the width at the end, beside its button.
 */
@Composable
fun BoxScope.GlassChrome(
  sky: Sky,
  light: LiquidGlassLight,
  recipe: Recipe,
  accent: Color,
  onBack: () -> Unit,
  recipeShare: Float = 1f,
) {
  var open by remember { mutableStateOf(false) }
  val lift by animateFloatAsState(if (open) 1f else 0f, spring(0.78f, Spring.StiffnessMediumLow))

  Row(
    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(
      horizontal = 20.dp,
      vertical = 14.dp,
    ),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    GlassButton(sky, light, "Back to the shelf", onBack) {
      Canvas(Modifier.size(18.dp)) {
        val chevron = Path().apply {
          moveTo(size.width * 0.66f, size.height * 0.10f)
          lineTo(size.width * 0.28f, size.height * 0.5f)
          lineTo(size.width * 0.66f, size.height * 0.90f)
        }
        drawPath(chevron, Palette.Parchment, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
      }
    }
    GlassButton(sky, light, if (open) "Close the recipe" else "Show the recipe", { open = !open }) {
      Canvas(Modifier.size(20.dp)) {
        for (line in 0..2) {
          val y = size.height * (0.22f + line * 0.28f)
          drawLine(
            Palette.Parchment,
            Offset(0f, y),
            Offset(size.width, y),
            1.6.dp.toPx(),
            StrokeCap.Round,
          )
          val knob = if (line == 1) 0.3f + 0.4f * lift else 0.7f - 0.4f * lift
          drawCircle(accent, 3.2.dp.toPx(), Offset(size.width * knob, y))
        }
      }
    }
  }

  if (lift > 0.01f) {
    RecipeCard(
      sky = sky,
      light = light,
      recipe = recipe,
      accent = accent,
      modifier = Modifier
        .align(if (recipeShare < 1f) Alignment.BottomEnd else Alignment.BottomCenter)
        .fillMaxWidth(recipeShare)
        .padding(end = if (recipeShare < 1f) 68.dp else 0.dp)
        .wrapContentWidth()
        .navigationBarsPadding()
        .padding(16.dp)
        .graphicsLayer {
          translationY = (1f - lift) * (size.height + 48.dp.toPx())
        },
    )
  }
}

@Composable
private fun GlassButton(
  sky: Sky,
  light: LiquidGlassLight,
  description: String,
  onClick: () -> Unit,
  icon: @Composable () -> Unit,
) {
  val interactions = remember { MutableInteractionSource() }
  val pressed by interactions.collectIsPressedAsState()
  val scale by animateFloatAsState(if (pressed) 1.16f else 1f, spring(0.42f, 420f))
  Box(
    modifier = Modifier
      .graphicsLayer {
        scaleX = scale
        scaleY = scale
      }
      .size(48.dp)
      .cloudy(
        sky = sky,
        radius = 5.dp,
        tint = Color.White.copy(alpha = 0.10f),
        light = light,
        shape = CircleShape,
      )
      .glassEdge(CircleShape)
      .clickable(interactions, indication = null, role = Role.Button, onClick = onClick)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) { icon() }
}

@Composable
private fun RecipeCard(
  sky: Sky,
  light: LiquidGlassLight,
  recipe: Recipe,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val lettering = LocalLettering.current
  Column(
    modifier = modifier
      .widthIn(max = 460.dp)
      .fillMaxWidth()
      .cloudy(
        sky = sky,
        radius = 13.dp,
        tint = Color(0x66080A18),
        light = light,
        shape = PanelShape,
      )
      .glassEdge(PanelShape)
      .pointerInput(Unit) {} // Keeps touches that miss a slider out of the scene behind.
      .padding(horizontal = 22.dp, vertical = 20.dp),
  ) {
    BasicText(recipe.summary, style = lettering.body)
    Spacer(Modifier.height(14.dp))
    BasicText(
      text = recipe.code,
      style = lettering.code,
      modifier = Modifier
        .fillMaxWidth()
        .background(Color.Black.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
        .padding(14.dp),
    )
    for (dial in recipe.dials) {
      Spacer(Modifier.height(12.dp))
      GlassSlider(dial, accent)
    }
  }
}

@Composable
private fun GlassSlider(dial: Dial, accent: Color) {
  val lettering = LocalLettering.current
  var held by remember { mutableStateOf(false) }
  val swell by animateFloatAsState(if (held) 1f else 0f, spring(0.5f, 500f))
  Column {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
      BasicText(dial.label, style = lettering.body.copy(color = Palette.Parchment))
      BasicText("${(dial.value() * 100).roundToInt()}", style = lettering.body)
    }
    Canvas(
      Modifier
        .fillMaxWidth()
        .height(44.dp)
        .progressSemantics(dial.value())
        .semantics {
          contentDescription = dial.label
          setProgress { target ->
            dial.onChange(target.coerceIn(0f, 1f))
            true
          }
        }
        .pointerInput(dial) {
          awaitEachGesture {
            val inset = 14.dp.toPx()
            fun report(x: Float) =
              dial.onChange(((x - inset) / (size.width - inset * 2)).coerceIn(0f, 1f))
            val down = awaitFirstDown()
            down.consume()
            held = true
            report(down.position.x)
            drag(down.id) {
              it.consume()
              report(it.position.x)
            }
            held = false
          }
        },
    ) {
      val inset = 14.dp.toPx()
      val middle = size.height / 2
      val thumb = inset + (size.width - inset * 2) * dial.value()
      val thickness = 6.dp.toPx() + 4.dp.toPx() * swell
      drawRoundRect(
        Color.White.copy(alpha = 0.16f),
        Offset(inset, middle - thickness / 2),
        Size(size.width - inset * 2, thickness),
        CornerRadius(thickness),
      )
      drawRoundRect(
        Brush.horizontalGradient(listOf(accent.copy(alpha = 0.35f), accent), endX = thumb),
        Offset(inset, middle - thickness / 2),
        Size(thumb - inset, thickness),
        CornerRadius(thickness),
      )
      val radius = 10.dp.toPx() + 4.dp.toPx() * swell
      drawCircle(accent.copy(alpha = 0.28f), radius * 1.6f, Offset(thumb, middle))
      drawCircle(Color.White, radius, Offset(thumb, middle))
      drawCircle(accent.copy(alpha = 0.55f), radius * 0.62f, Offset(thumb, middle))
    }
  }
}
