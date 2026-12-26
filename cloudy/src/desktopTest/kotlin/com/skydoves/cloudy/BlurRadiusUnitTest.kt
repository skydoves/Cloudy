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
package com.skydoves.cloudy

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.jetbrains.skia.EncodedImageFormat

/** Blur radii are in Dp: they follow the density, and a call without a radius resolves to them. */
internal class BlurRadiusUnitTest :
  FunSpec({

    test("a backdrop radius in Dp follows the density") {
      val dp = render(density = 2f) { Backdrop { Modifier.cloudy(it, 10.dp) } }
      dp shouldBe render(density = 2f) { Backdrop { Modifier.cloudyPx(it, 20) } }
      dp shouldNotBe render(density = 2f) { Backdrop { Modifier.cloudyPx(it, 10) } }
    }

    test("a content radius in Dp follows the density") {
      val dp = render(density = 2f) { Stripes(Modifier.cloudy(10.dp)) }
      dp shouldBe render(density = 2f) { Stripes(Modifier.cloudyPx(20)) }
      dp shouldNotBe render(density = 2f) { Stripes(Modifier.cloudyPx(10)) }
    }

    test("a call without a radius takes the default in Dp") {
      render(density = 2f) { Backdrop { Modifier.cloudy(sky = it) } } shouldBe
        render(density = 2f) { Backdrop { Modifier.cloudyPx(it, 16) } }
      render(density = 2f) { Stripes(Modifier.cloudy()) } shouldBe
        render(density = 2f) { Stripes(Modifier.cloudyPx(8)) }
    }
  })

@Suppress("DEPRECATION")
@Composable
private fun Modifier.cloudyPx(sky: Sky, radius: Int): Modifier = cloudy(sky, radius)

@Suppress("DEPRECATION")
@Composable
private fun Modifier.cloudyPx(radius: Int): Modifier = cloudy(radius)

@Composable
private fun Backdrop(overlay: @Composable (Sky) -> Modifier) {
  val sky = rememberSky()
  Box(Modifier.fillMaxSize().sky(sky)) {
    Stripes(Modifier)
    Box(overlay(sky).size(80.dp))
  }
}

@Composable
private fun Stripes(modifier: Modifier) = Canvas(modifier.fillMaxSize()) {
  drawRect(Color.Black)
  for (i in 0..5) drawRect(Color.White, Offset(0f, i * 40f), Size(size.width, 20f))
}

/** The third frame: the overlay needs the sky's bounds from the first layout. */
private fun render(density: Float, content: @Composable () -> Unit): List<Byte> =
  ImageComposeScene(200, 200, Density(density), content = content).use { scene ->
    repeat(2) { scene.render(it * 16_000_000L).close() }
    checkNotNull(scene.render(48_000_000L).encodeToData(EncodedImageFormat.PNG)).bytes.toList()
  }
