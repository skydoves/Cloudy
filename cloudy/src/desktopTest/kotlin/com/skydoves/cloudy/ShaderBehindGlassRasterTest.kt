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

package com.skydoves.cloudy

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.edsl.half4
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.plus
import com.skydoves.cloudy.edsl.rgb
import com.skydoves.cloudy.edsl.times
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import kotlin.math.abs

/**
 * A glass draws only its own part of the sky. A shader in the sky may read far outside that part, and has to
 * find the content there.
 */
internal class ShaderBehindGlassRasterTest :
  FunSpec({

    // Each backdrop draws something else in the corners than the content that it reads there.
    val backdrops = mapOf<String, Modifier>(
      "a filter that reads elsewhere" to Modifier.mirage { filter(TowardsCenter) },
      "a filter written as a lambda" to Modifier.mirage {
        imageFilter {
          val center = resolution * 0.5f
          half4(content(center + (xy - center) * 0.7f).rgb, 1f)
        }
      },
      "a filter with a content blur" to Modifier.mirage { filter(BlurredTowardsCenter) },
      "a filter that reads outside" to Modifier.mirage { filter(AwayFromCenter) },
      "a filter that reads outside a content blur" to
        Modifier.mirage { filter(BlurredAwayFromCenter) },
      "two filters" to Modifier.mirage {
        filter(TowardsCenter)
        filter(TowardsCenter)
      },
      "a liquid glass" to Modifier.liquidGlass(
        lensCenter = Offset(SURFACE / 2f, SURFACE / 2f),
        lensSize = DpSize(SURFACE.dp, SURFACE.dp),
        cornerRadius = 0.dp,
        refractionHeight = 1f,
        refractionAmount = 1f,
      ),
    )

    // Every glass here shows the sky as it is.
    val glasses = mapOf<String, (Sky) -> Modifier>(
      "a blur of radius 0" to { Modifier.cloudy(it, 0.dp) },
      "a shader" to { sky -> Modifier.mirage(sky) { filter(Same) } },
      "a texture" to { Modifier.cloudy(it, Same) },
    )

    for ((backdropName, backdrop) in backdrops) {
      val whole = renderScene(frames = 4) { Scene(backdrop) }

      for ((glassName, glass) in glasses) {
        test("$glassName over $backdropName") {
          renderScene(frames = 4) { Scene(backdrop, glass = glass) } shouldLookLike whole
        }
        test("$glassName in a layer over $backdropName") {
          renderScene(frames = 4) {
            Scene(backdrop, Modifier.graphicsLayer(), glass)
          } shouldLookLike
            whole
        }
        test("$glassName in a layer inside the sky, over $backdropName") {
          renderScene(frames = 4) {
            Scene(backdrop, Modifier.graphicsLayer(), glass, inside = true)
          } shouldLookLike whole
        }
      }

      test("a clip around $backdropName") {
        renderScene(frames = 4) { ClippedCorners(backdrop) } shouldLookLike whole
      }

      test("a blur over $backdropName") {
        // The blur repeats the edge of its part of the sky, so only a blurred copy is a reference for it.
        val blurred = renderScene(frames = 4) {
          Scene(backdrop, glass = { Modifier.cloudy(it, 6.dp) })
        }
        cornersMeanAbsDiff(blurred, whole).shouldBeGreaterThan(1.0)
        CORNERS.forEach { (x, y) ->
          abs(brightness(blurred, x, y) - brightness(whole, x, y)).shouldBeLessThan(12.0)
        }
      }
    }

    test("a clip of the same size changes nothing for a filter that reads outside a content blur") {
      fun card(around: Modifier) = renderScene {
        Box(Modifier.size(SURFACE.dp), Alignment.Center) {
          Box(
            Modifier.size(CARD_W.dp, CARD_H.dp).then(around)
              .mirage { filter(BlurredAwayFromCenter) },
          ) { Stripes() }
        }
      }
      cardMeanAbsDiff(card(Modifier.clipToBounds()), card(Modifier)).shouldBeLessThan(0.5)
    }

    // Taller than the largest texture of a GPU. ClippedContentTest checks how much of it is drawn.
    for ((name, effect) in mapOf(
      "a filter" to Modifier.mirage { filter(Same) },
      "a liquid glass" to
        Modifier.liquidGlass(lensCenter = Offset.Zero, lensSize = DpSize(20.dp, 20.dp)),
    )) {
      test("$name over a long scrolled content shows the part in view") {
        renderScene { LongContent(effect) } shouldLookLike renderScene { LongContent(Modifier) }
      }
    }
  })

private const val GLASS = 60
private const val MARGIN = 10
private const val FAR = SURFACE - MARGIN - GLASS

private val CORNERS = listOf(MARGIN to MARGIN, FAR to MARGIN, MARGIN to FAR, FAR to FAR)

@Composable
private fun Scene(
  backdrop: Modifier,
  around: Modifier = Modifier,
  glass: ((Sky) -> Modifier)? = null,
  inside: Boolean = false,
) {
  val sky = rememberSky()
  val glasses = @Composable {
    if (glass != null) {
      for ((x, y) in CORNERS) {
        Box(Modifier.offset(x.dp, y.dp).then(around)) {
          Box(Modifier.size(GLASS.dp).then(glass(sky)))
        }
      }
    }
  }
  Box(Modifier.size(SURFACE.dp)) {
    Box(Modifier.size(SURFACE.dp).sky(sky)) {
      Box(Modifier.size(SURFACE.dp).then(backdrop)) { Stripes() }
      if (inside) glasses()
    }
    if (!inside) glasses()
  }
}

/** The backdrop four times, each cut to one corner. */
@Composable
private fun ClippedCorners(backdrop: Modifier) {
  for ((x, y) in CORNERS) {
    Box(Modifier.offset(x.dp, y.dp).size(GLASS.dp).clipToBounds()) {
      Box(
        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
          .offset((-x).dp, (-y).dp)
          .requiredSize(SURFACE.dp)
          .then(backdrop),
      ) { Stripes() }
    }
  }
}

@Composable
private fun LongContent(effect: Modifier) {
  Box(Modifier.size(SURFACE.dp).verticalScroll(ScrollState(initial = LONG / 2))) {
    Column(Modifier.then(effect)) {
      repeat(LONG / SURFACE) { Box(Modifier.size(SURFACE.dp)) { Stripes() } }
    }
  }
}

private const val LONG = SURFACE * 84

private infix fun ByteArray.shouldLookLike(whole: ByteArray) =
  cornersMeanAbsDiff(this, whole).shouldBeLessThan(0.5)

private fun cornersMeanAbsDiff(a: ByteArray, b: ByteArray): Double = CORNERS.map { (left, top) ->
  var sum = 0L
  for (y in top until top + GLASS) {
    for (x in left until left + GLASS) {
      for (c in 0 until 4) {
        val i = (y * SURFACE + x) * 4 + c
        sum += abs((a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF))
      }
    }
  }
  sum.toDouble() / (GLASS * GLASS * 4)
}.max()

private fun brightness(bytes: ByteArray, left: Int, top: Int): Double {
  var sum = 0L
  for (y in top until top + GLASS) {
    for (x in left until left + GLASS) sum += bytes[(y * SURFACE + x) * 4].toInt() and 0xFF
  }
  return sum.toDouble() / (GLASS * GLASS)
}

private class BackdropUniforms : ShaderUniforms()

/** Shows in a corner what lies [scale] times as far from the center. Opaque everywhere. */
private fun around(scale: Float, contentBlur: Dp = 0.dp) = MirageShader.imageFilter(
  name = "around $scale",
  uniformsFactory = ::BackdropUniforms,
  agsl = """
    half4 main(float2 xy) {
      float2 center = mirageResolution * 0.5;
      return half4(content.eval(center + (xy - center) * $scale).rgb, 1.0);
    }
  """,
  contentBlur = { contentBlur },
)

private val TowardsCenter = around(0.7f)
private val BlurredTowardsCenter = around(0.7f, contentBlur = 2.dp)
private val AwayFromCenter = around(1.3f)
private val BlurredAwayFromCenter = around(1.3f, contentBlur = 2.dp)

private val Same = MirageShader.imageFilter(
  name = "same",
  uniformsFactory = ::BackdropUniforms,
  agsl = "half4 main(float2 xy) { return content.eval(xy); }",
)
