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

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

private val receiver: Modifier = Modifier.alpha(0.5f)

internal fun assertCloudyRejectsNegativeRadius() {
  for (radius in listOf((-1).dp, Dp.Unspecified, Dp.Infinity)) {
    assertRejects("radius") { receiver.cloudy(radius = radius) }
    assertRejects("radius") { receiver.cloudy(sky = Sky(), radius = radius) }
  }
}

internal fun assertCloudyAcceptsZeroRadius() {
  assertNotSame(receiver, receiver.cloudy(radius = 0.dp))
}

internal fun assertDisabledCloudyReturnsReceiver() {
  assertSame(receiver, receiver.cloudy(radius = 10.dp, enabled = false))
  assertSame(receiver, receiver.cloudy(sky = Sky(), radius = 10.dp, enabled = false))
}

internal fun assertLiquidGlassRejectsInvalidArguments() {
  assertRejects("lensSize.width") { glass(lensSize = DpSize(0.dp, 10.dp)) }
  assertRejects("lensSize.height") { glass(lensSize = DpSize(10.dp, 0.dp)) }
  assertRejects("cornerRadius") { glass(cornerRadius = (-1).dp) }
  assertRejects("refractionHeight") { glass(refractionHeight = -0.1f) }
  assertRejects("refractionAmount") { glass(refractionAmount = -0.1f) }
  assertRejects("dispersion") { glass(dispersion = -0.1f) }
  assertRejects("saturation") { glass(saturation = -0.1f) }
  assertRejects("contrast") { glass(contrast = -0.1f) }
  assertRejects("rimWidth") { glass(rimWidth = (-0.1).dp) }
  assertRejects("zoom") { glass(zoom = -1f) }
  for (length in listOf(Dp.Infinity, Dp.Unspecified)) {
    assertRejects("lensSize.width") { glass(lensSize = DpSize(length, 10.dp)) }
    assertRejects("lensSize.height") { glass(lensSize = DpSize(10.dp, length)) }
    assertRejects("cornerRadius") { glass(cornerRadius = length) }
    assertRejects("rimWidth") { glass(rimWidth = length) }
  }
}

/** The pixel version keeps what it accepted before the lengths became Dp. */
@Suppress("DEPRECATION")
internal fun assertPixelLiquidGlassAcceptsInfiniteAndRejectsUnspecifiedLengths() {
  val infinity = Float.POSITIVE_INFINITY
  assertNotSame(
    receiver,
    compose {
      receiver.liquidGlass(Offset.Zero, Size(infinity, infinity), infinity, rimWidth = infinity)
    },
  )
  assertRejects("cornerRadius") {
    receiver.liquidGlass(Offset.Zero, Size(10f, 10f), cornerRadius = Float.NaN)
  }
}

/** Arguments are checked before `enabled`, so a disabled call still proves the values are accepted. */
internal fun assertDisabledLiquidGlassAcceptsZerosAndReturnsReceiver() {
  assertSame(receiver, compose { glass(enabled = false) })
  assertSame(
    receiver,
    compose {
      glass(
        cornerRadius = 0.dp,
        refractionHeight = 0f,
        refractionAmount = 0f,
        dispersion = 0f,
        saturation = 0f,
        contrast = 0f,
        rimWidth = 0.dp,
        enabled = false,
      )
    },
  )
}

private fun glass(
  lensSize: DpSize = LiquidGlassDefaults.LensSize,
  cornerRadius: Dp = LiquidGlassDefaults.CornerRadius,
  refractionHeight: Float = LiquidGlassDefaults.REFRACTION_HEIGHT,
  refractionAmount: Float = LiquidGlassDefaults.REFRACTION_AMOUNT,
  dispersion: Float = LiquidGlassDefaults.DISPERSION,
  saturation: Float = LiquidGlassDefaults.SATURATION,
  contrast: Float = LiquidGlassDefaults.CONTRAST,
  rimWidth: Dp = LiquidGlassDefaults.RimWidth,
  enabled: Boolean = true,
  zoom: Float = LiquidGlassDefaults.ZOOM,
): Modifier = receiver.liquidGlass(
  lensCenter = Offset.Zero,
  lensSize = lensSize,
  cornerRadius = cornerRadius,
  refractionHeight = refractionHeight,
  refractionAmount = refractionAmount,
  dispersion = dispersion,
  saturation = saturation,
  contrast = contrast,
  rimWidth = rimWidth,
  enabled = enabled,
  zoom = zoom,
)

/** Checks the message too, so another argument's failure cannot pass for this one. */
private fun assertRejects(argument: String, content: @Composable () -> Modifier) {
  val failure = assertFailsWith<IllegalArgumentException>(argument) { compose(content) }
  assertContains(failure.message.orEmpty(), "$argument must be")
}

/** Runs [content] in a composition without a UI host and returns its value. */
private fun compose(content: @Composable () -> Modifier): Modifier {
  val recomposer = Recomposer(EmptyCoroutineContext)
  val composition = Composition(NoNodesApplier, recomposer)
  var result: Modifier? = null
  try {
    composition.setContent {
      CompositionLocalProvider(LocalDensity provides Density(1f)) { result = content() }
    }
  } finally {
    composition.dispose()
    recomposer.cancel()
  }
  return checkNotNull(result)
}

private object NoNodesApplier : AbstractApplier<Unit>(Unit) {
  override fun insertTopDown(index: Int, instance: Unit) = Unit
  override fun insertBottomUp(index: Int, instance: Unit) = Unit
  override fun remove(index: Int, count: Int) = Unit
  override fun move(from: Int, to: Int, count: Int) = Unit
  override fun onClear() = Unit
}
