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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.mirage
import com.skydoves.cloudy.rememberSky
import com.skydoves.cloudy.sky
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class ReededTest {

  /** Over an even backdrop only the shading shows, so a dark groove marks every edge between two ribs. */
  private fun groovesOf(width: Int, density: Float): List<Int> {
    val image = render(width, 40, Density(density)) {
      val sky = rememberSky()
      Box(Modifier.fillMaxSize().sky(sky)) {
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Gray) }
        Box(
          Modifier.fillMaxSize().mirage(sky = sky) {
            filter(CloudyTextures.Reeded) { ribWidth(20.dp) }
          },
        )
      }
    }
    val row = image.pixels().copyOfRange(20 * width, 21 * width).map { it and 0xFF }
    val darkest = row.min()
    return row.indices.filter { it > 0 && row[it] <= darkest + 1 && row[it - 1] > darkest + 1 }
  }

  @Test
  fun aRibIsAsWideOnEveryScreen() {
    for ((width, density) in listOf(200 to 1f, 800 to 1f, 400 to 2f, 600 to 3f)) {
      val grooves = groovesOf(width, density)
      val steps = grooves.zipWithNext { a, b -> b - a }
      assertTrue(grooves.size >= 5, "$width px at density $density has grooves at $grooves")
      assertTrue(steps.all { abs(it - 20 * density) <= 1 }, "$width px at density $density: $steps")
    }
  }

  @Test
  fun isThePlainBackdropWithoutAnAmount() {
    val plain = render { MaterialScene { Modifier } }
    val none = render {
      MaterialScene { sky ->
        Modifier.mirage(sky = sky) { filter(CloudyTextures.Reeded) { amount(0f) } }
      }
    }
    assertNull(mismatch(none.pixels(), plain.pixels()))
  }
}
