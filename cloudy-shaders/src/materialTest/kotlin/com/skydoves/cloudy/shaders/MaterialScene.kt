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
@file:OptIn(ExperimentalMirage::class)

package com.skydoves.cloudy.shaders

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.cloudy
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import kotlin.math.abs
import kotlin.math.sin

/** The scene in px. Every platform draws it at [SCENE_DENSITY]. */
internal const val SCENE_WIDTH = 160
internal const val SCENE_HEIGHT = 120
internal val SCENE_DENSITY = Density(2f)

/**
 * One material whose picture has to be the same everywhere. Its reference is `<name>.png`.
 *
 * Android 6 to 9 only draws it when it has a color matrix, see [hasMatrix].
 */
internal class MaterialCase(
  val name: String,
  val hasMatrix: Boolean = false,
  val panel: (Sky) -> Modifier,
) {
  override fun toString(): String = name
}

internal val materialCases: List<MaterialCase> = listOf(
  MaterialCase("reeded") { sky ->
    Modifier.mirage(sky = sky) { filter(CloudyTextures.Reeded) { ribWidth(12.dp) } }
  },
  MaterialCase("reeded_turned") { sky ->
    Modifier.mirage(sky = sky) {
      filter(CloudyTextures.Reeded) {
        ribWidth(8.dp)
        angle(30f)
        softness(4.dp)
        amount(0.7f)
      }
    }
  },
  MaterialCase("frosted") { sky ->
    Modifier.mirage(sky = sky) { filter(CloudyTextures.Frosted) { softness(8.dp) } }
  },
  MaterialCase("mosaic") { sky ->
    Modifier.mirage(sky = sky) { filter(CloudyTextures.Mosaic) { cellSize(9.dp) } }
  },
  MaterialCase("duotone", hasMatrix = true) { sky ->
    Modifier.mirage(sky = sky) { filter(CloudyTextures.Duotone) }
  },
  MaterialCase("mosaic_panel") { sky ->
    Modifier.cloudy(
      sky = sky,
      texture = CloudyTextures.Mosaic {
        cellSize(12.dp)
        amount(0.8f)
      },
      tint = Color.Black.copy(alpha = 0.4f),
      shape = CutCornerShape(12.dp),
    )
  },
)

/**
 * The backdrop with a panel over it that [panel] fills. The panel leaves a border of plain backdrop.
 *
 * Without [recording] the sky never gets a picture of the backdrop. Without an [opaqueSky] a parent paints
 * the white background, and the sky only records black stripes, moved by [scroll] px. The panel is below
 * that many graphics [layers].
 */
@Composable
internal fun MaterialScene(
  panelSize: DpSize = DpSize(60.dp, 40.dp),
  recording: Boolean = true,
  opaqueSky: Boolean = true,
  scroll: Int = 0,
  layers: Int = 0,
  panel: (Sky) -> Modifier,
) {
  val sky = rememberSky()
  val scene = Modifier.background(Color.White).size((SCENE_WIDTH / 2).dp, (SCENE_HEIGHT / 2).dp)
  Box(if (recording) scene.sky(sky) else scene) {
    Canvas(Modifier.fillMaxSize()) { if (opaqueSky) backdrop() else stripes(scroll) }
    InLayers(layers) {
      Box(Modifier.offset(PANEL_OFFSET, PANEL_OFFSET).size(panelSize).then(panel(sky)))
    }
  }
}

@Composable
private fun InLayers(count: Int, content: @Composable () -> Unit) {
  if (count == 0) return content()
  Box(Modifier.graphicsLayer()) { InLayers(count - 1, content) }
}

/** Squares of one color on whole pixels, which every renderer draws exactly alike, unlike gradients and text. */
private fun DrawScope.backdrop() {
  val cell = 4f
  for (row in 0 until (size.height / cell).toInt()) {
    for (column in 0 until (size.width / cell).toInt()) {
      val wave = (sin(column * 0.45f + row * 0.2f) + 1f) / 2f
      val light = if ((column * 7 + row * 5) % 11 == 0) 0.35f else 0f
      drawRect(
        color = Color(
          red = (0.15f + 0.6f * wave + light).coerceAtMost(1f),
          green = (0.2f + 0.02f * row + light).coerceAtMost(1f),
          blue = (0.75f - 0.5f * wave + light).coerceAtMost(1f),
        ),
        topLeft = Offset(column * cell, row * cell),
        size = Size(cell, cell),
      )
    }
  }
}

/**
 * Stripes that are much narrower than a cell of [hidingPanel], as text would be. They are wider in every
 * other cell, so that the cells differ in their mean.
 */
private fun DrawScope.stripes(scroll: Int) {
  for (x in 0 until size.width.toInt() step 6) {
    val width = if (x / HIDING_CELL % 2 == 0) 2f else 4f
    drawRect(Color.Black, Offset((x + scroll).toFloat(), 0f), Size(width, size.height))
  }
}

/**
 * What is wrong with [actual], or `null` when it shows the picture of [reference]. Both hold the ARGB pixels
 * of the scene.
 *
 * GPUs round differently, so a pixel may be a little off. The mean stays far below what a mirrored,
 * shifted or missing effect gives.
 */
internal fun mismatch(actual: IntArray, reference: IntArray): String? {
  require(actual.size == reference.size) { "${actual.size} pixels instead of ${reference.size}" }
  var sum = 0L
  for (i in actual.indices) {
    for (shift in listOf(24, 16, 8, 0)) {
      sum += abs((actual[i] shr shift and 0xFF) - (reference[i] shr shift and 0xFF))
    }
  }
  val mean = sum / (actual.size * 4.0)
  return "differs from the reference by $mean per channel".takeIf { mean > MEAN_TOLERANCE }
}

private const val MEAN_TOLERANCE = 1.0

private val PANEL_OFFSET = 10.dp

/** A mosaic whose cells are [HIDING_CELL] px wide, as an app would use it to hide the backdrop. */
internal val hidingPanel: (Sky) -> Modifier = { sky ->
  Modifier.cloudy(sky, CloudyTextures.Mosaic { cellSize(10.dp) }, fallback = Color.White)
}

private const val HIDING_CELL = 20

/**
 * Where a panel of [width] by [height] px shows detail of the backdrop, or `null` when each cell of
 * [hidingPanel] has one color. The fallback has one color too. [pixels] are those of the whole scene.
 */
internal fun detailIn(pixels: IntArray, width: Int, height: Int): String? {
  val origin = with(SCENE_DENSITY) { PANEL_OFFSET.roundToPx() }
  for (y in 0 until height) {
    for (x in 0 until width) {
      val cellX = x / HIDING_CELL * HIDING_CELL
      val cellY = y / HIDING_CELL * HIDING_CELL
      val pixel = pixels[(origin + y) * SCENE_WIDTH + origin + x]
      val first = pixels[(origin + cellY) * SCENE_WIDTH + origin + cellX]
      val off = listOf(16, 8, 0).maxOf { abs((pixel shr it and 0xFF) - (first shr it and 0xFF)) }
      if (off > DETAIL_TOLERANCE) return "the pixel at $x, $y of the panel is $off off its cell"
    }
  }
  return null
}

/**
 * How far the cells of [hidingPanel] in [mosaic] are from the mean of what they cover in [plain], at most.
 * The panel is [width] by [height] px and holds whole cells.
 */
internal fun offTheMean(mosaic: IntArray, plain: IntArray, width: Int, height: Int): Int {
  val origin = with(SCENE_DENSITY) { PANEL_OFFSET.roundToPx() }
  var most = 0
  for (top in origin until origin + height step HIDING_CELL) {
    for (left in origin until origin + width step HIDING_CELL) {
      var sum = 0
      for (y in top until top + HIDING_CELL) {
        for (x in left until left + HIDING_CELL) sum += plain[y * SCENE_WIDTH + x] and 0xFF
      }
      val mean = sum / (HIDING_CELL * HIDING_CELL)
      most = maxOf(most, abs((mosaic[top * SCENE_WIDTH + left] and 0xFF) - mean))
    }
  }
  return most
}

/** Whether a panel of [width] by [height] px has one color, as a single cell and the fallback have. */
internal fun isOneColor(pixels: IntArray, width: Int, height: Int): Boolean {
  val origin = with(SCENE_DENSITY) { PANEL_OFFSET.roundToPx() }
  val first = pixels[origin * SCENE_WIDTH + origin]
  return (0 until height).all { y ->
    (0 until width).all { x ->
      val pixel = pixels[(origin + y) * SCENE_WIDTH + origin + x]
      listOf(16, 8, 0).all {
        abs((pixel shr it and 0xFF) - (first shr it and 0xFF)) <=
          DETAIL_TOLERANCE
      }
    }
  }
}

/** Whether the first two cells of [hidingPanel] differ, which they do not in its fallback. */
internal fun hasCells(pixels: IntArray): Boolean =
  pixels[30 * SCENE_WIDTH + 30] != pixels[30 * SCENE_WIDTH + 50]

private const val DETAIL_TOLERANCE = 6
