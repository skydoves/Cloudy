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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.Sky
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import kotlin.math.abs
import kotlin.math.sin

/** The scene in px. Every platform draws it at [SCENE_DENSITY]. */
internal const val SCENE_WIDTH = 160
internal const val SCENE_HEIGHT = 120
internal val SCENE_DENSITY = Density(2f)

/** One material whose picture has to be the same everywhere. Its reference is `<name>.png`. */
internal class MaterialCase(val name: String, val panel: (Sky) -> Modifier) {
  override fun toString(): String = name
}

internal val materialCases: List<MaterialCase> = listOf(
  MaterialCase("reeded") { sky ->
    Modifier.mirage(sky = sky) { filter(CloudyShaders.Reeded) { ribWidth(12.dp) } }
  },
  MaterialCase("reeded_turned") { sky ->
    Modifier.mirage(sky = sky) {
      filter(CloudyShaders.Reeded) {
        ribWidth(8.dp)
        angle(30f)
        softness(4.dp)
        amount(0.7f)
      }
    }
  },
)

/** The backdrop with a panel over it that [panel] fills. The panel leaves a border of plain backdrop. */
@Composable
internal fun MaterialScene(panel: (Sky) -> Modifier) {
  val sky = rememberSky()
  Box(Modifier.size((SCENE_WIDTH / 2).dp, (SCENE_HEIGHT / 2).dp).sky(sky)) {
    Canvas(Modifier.fillMaxSize()) { backdrop() }
    Box(Modifier.offset(10.dp, 10.dp).size(60.dp, 40.dp).then(panel(sky)))
  }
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
