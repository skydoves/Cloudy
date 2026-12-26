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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.jetbrains.skia.EncodedImageFormat
import javax.swing.SwingUtilities

private val Center = Offset(100f, 100f)

/** Lens lengths are in Dp, and the node draws the lens its modifier describes now. */
internal class LiquidGlassUnitTest :
  FunSpec({

    test("lens lengths in Dp follow the density") {
      val dp = render {
        Modifier.liquidGlass(Center, DpSize(60.dp, 60.dp), cornerRadius = 10.dp, rimWidth = 4.dp)
      }
      dp shouldBe render { Modifier.glassPx(Size(120f, 120f), cornerRadius = 20f, rimWidth = 8f) }
      dp shouldNotBe render { Modifier.glassPx(Size(60f, 60f), cornerRadius = 10f, rimWidth = 4f) }
    }

    test("a call without lengths takes the defaults in Dp") {
      render { Modifier.liquidGlass(Center) } shouldBe
        render { Modifier.glassPx(Size(260f, 260f), cornerRadius = 40f, rimWidth = 3f) }
    }

    test("equal arguments build equal modifiers, so a recomposition skips the node") {
      Modifier.liquidGlass(Center) shouldBe Modifier.liquidGlass(Center)
      Modifier.liquidGlass(Center) shouldNotBe Modifier.liquidGlass(Center, zoom = 2f)
    }

    test("two lenses do not take each other's arguments") {
      val small = DpSize(20.dp, 20.dp)
      val nested = render {
        Modifier.liquidGlass(Center, zoom = 1.5f).liquidGlass(Offset(40f, 40f), small)
      }
      val swapped = render {
        Modifier.liquidGlass(Offset(40f, 40f), small).liquidGlass(Center, zoom = 1.5f)
      }
      nested shouldNotBe render { Modifier.liquidGlass(Center, zoom = 1.5f) }
      swapped shouldNotBe nested
    }

    test("a moved lens is redrawn in the same frame") {
      // Off the UI thread, Compose may deliver the state change a frame late.
      SwingUtilities.invokeAndWait {
        var center by mutableStateOf(Offset(40f, 40f))
        ImageComposeScene(200, 200, Density(2f)) {
          Content(Modifier.liquidGlass(center, DpSize(20.dp, 20.dp)))
        }.use { scene ->
          val before = scene.frame(1)
          center = Center
          val after = scene.frame(2)
          after shouldNotBe before
          after shouldBe render { Modifier.liquidGlass(Center, DpSize(20.dp, 20.dp)) }
        }
      }
    }
  })

@Suppress("DEPRECATION")
@Composable
private fun Modifier.glassPx(size: Size, cornerRadius: Float, rimWidth: Float): Modifier =
  liquidGlass(Center, size, cornerRadius, rimWidth = rimWidth)

@Composable
private fun Content(modifier: Modifier) = Box(
  modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color.Red, Color.Blue))),
)

private fun render(modifier: @Composable () -> Modifier): List<Byte> =
  ImageComposeScene(200, 200, Density(2f)) { Content(modifier()) }.use { it.frame(1) }

private fun ImageComposeScene.frame(index: Int): List<Byte> =
  checkNotNull(render(index * 16_000_000L).encodeToData(EncodedImageFormat.PNG)).bytes.toList()
