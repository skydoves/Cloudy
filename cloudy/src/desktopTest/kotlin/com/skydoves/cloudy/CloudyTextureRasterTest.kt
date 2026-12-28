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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.edsl.clamp
import com.skydoves.cloudy.edsl.float2
import com.skydoves.cloudy.edsl.minus
import com.skydoves.cloudy.edsl.mirageResolution
import com.skydoves.cloudy.edsl.plus
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.doubles.shouldBeLessThan
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe

/** `cloudy(sky, texture)` where every shader runs. CloudyTextureTest covers the Android versions. */
internal class CloudyTextureRasterTest :
  FunSpec({

    fun card(recording: Boolean = true, modifier: (Sky) -> Modifier) = renderScene {
      BackdropScene(recording = recording) { sky ->
        Box(Modifier.size(CARD_W.dp, CARD_H.dp).then(modifier(sky)))
      }
    }

    infix fun ByteArray.shouldLookLike(other: ByteArray) =
      cardMeanAbsDiff(this, other).shouldBeLessThan(0.5)

    infix fun ByteArray.shouldNotLookLike(other: ByteArray) =
      cardMeanAbsDiff(this, other).shouldBeGreaterThan(2.0)

    test("a shader is a texture that looks the same in mirage") {
      card { Modifier.cloudy(it, Shift) } shouldLookLike
        card { sky -> Modifier.mirage(sky) { filter(Shift) } }
      card { Modifier.cloudy(it, Shift { by(5f) }) } shouldLookLike
        card { sky -> Modifier.mirage(sky) { filter(Shift) { by(5f) } } }
      card { Modifier.cloudy(it, Shift { by(5f) }) } shouldNotLookLike
        card { Modifier.cloudy(it, Shift) }
    }

    test("a parameter that changes redraws the texture") {
      var by by mutableFloatStateOf(0f)
      withScene({
        BackdropScene { sky ->
          Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, Shift { by(by) }))
        }
      }) {
        pump(2) shouldLookLike renderScene { StripedBackdrop() }
        by = 5f
        pump(2) shouldLookLike card { Modifier.cloudy(it, Shift { by(5f) }) }
      }
    }

    test("another texture replaces the first") {
      var texture by mutableStateOf<CloudyTexture>(Shift)
      withScene({
        BackdropScene { sky -> Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, texture)) }
      }) {
        pump(2)
        texture = Blue
        pump(2) shouldLookLike card { Modifier.background(Color.Blue) }
      }
    }

    test("the tint lies over the texture and over the fallback") {
      val tint = Color.Red.copy(alpha = 0.5f)
      card { Modifier.cloudy(it, Blue, tint = tint) } shouldLookLike
        card { Modifier.background(Color.Blue).background(tint) }
      card(recording = false) {
        Modifier.cloudy(it, Blue, tint, fallback = Color.Green)
      } shouldLookLike
        card(recording = false) { Modifier.background(Color.Green).background(tint) }
    }

    test("the fallback is the opaque tint, or black") {
      card(recording = false) {
        Modifier.cloudy(it, Blue, tint = Color.Red.copy(alpha = 0.2f))
      } shouldLookLike
        card(recording = false) { Modifier.background(Color.Red) }
      for (panel in listOf<(Sky) -> Modifier>(
        { Modifier.cloudy(it, Blue) },
        { Modifier.cloudy(it, Blue, fallback = Color.Unspecified) },
        { Modifier.cloudy(it, Blue, tint = Color.Unspecified) },
      )) {
        card(recording = false, panel) shouldLookLike
          card(recording = false) { Modifier.background(Color.Black) }
      }
    }

    test("a translucent fallback is drawn once") {
      val half = Color.Green.copy(alpha = 0.5f)
      card(recording = false) { Modifier.cloudy(it, Blue, fallback = half) } shouldLookLike
        card(recording = false) { Modifier.background(half) }
    }

    test("the fallback lies under a translucent texture and hides the backdrop there") {
      card { Modifier.cloudy(it, HalfBlue, fallback = Color.Green) } shouldLookLike
        card { Modifier.background(Color.Green).background(Color.Blue.copy(alpha = 0.5f)) }
    }

    test("the shape clips the texture, its tint and the fallback") {
      val tint = Color.Red.copy(alpha = 0.5f)
      for (recording in listOf(true, false)) {
        val under = if (recording) Color.Blue else Color.Green
        card(recording) {
          Modifier.cloudy(it, Blue, tint, fallback = under, shape = CircleShape)
        } shouldLookLike card(recording) {
          Modifier.background(under, CircleShape).background(tint, CircleShape)
        }
      }
    }

    val rounded = RoundedCornerShape(24.dp)
    for ((name, panel) in mapOf<String, (Sky) -> Modifier>(
      "with a shape" to { Modifier.cloudy(it, Shift, shape = rounded) },
      "in a clip" to { Modifier.clip(rounded).cloudy(it, Shift) },
      "that is rotated" to { Modifier.graphicsLayer { rotationZ = 7f }.cloudy(it, Shift) },
    )) {
      test("the fallback does not show around a texture $name") {
        // Below a layer, the first frames show only the fallback.
        val frame = renderScene(frames = 5) {
          val sky = rememberSky()
          Box(Modifier.size(SURFACE.dp).sky(sky).background(Color.White), Alignment.Center) {
            Box(Modifier.size(CARD_W.dp, CARD_H.dp).then(panel(sky)))
          }
        }
        frame.minOf { it.toInt() and 0xFF }.shouldBeGreaterThan(250)
      }
    }

    test("a fallback has its tint from the first frame below two layers") {
      withScene({
        BackdropScene { sky ->
          Box(Modifier.graphicsLayer()) {
            Box(Modifier.graphicsLayer()) {
              Box(
                Modifier.size(CARD_W.dp, CARD_H.dp)
                  .cloudy(
                    sky,
                    White,
                    tint = Color.Black.copy(alpha = 0.5f),
                    fallback = Color.White,
                  ),
              )
            }
          }
        }
      }) {
        val gray =
          card { Modifier.background(Color.White).background(Color.Black.copy(alpha = 0.5f)) }
        repeat(3) { pump(1) shouldLookLike gray }
      }
    }

    test("a disabled texture shows nothing") {
      card { Modifier.cloudy(it, Blue, enabled = false) } shouldLookLike
        renderScene { StripedBackdrop() }
    }

    test("only an enabled texture that reads the time keeps drawing") {
      fun wantsFrame(enabled: Boolean) = withScene({
        BackdropScene { sky ->
          Box(Modifier.size(CARD_W.dp, CARD_H.dp).cloudy(sky, Moving, enabled = enabled))
        }
      }) {
        pump(10)
        wantsFrame
      }
      wantsFrame(enabled = true) shouldBe true
      wantsFrame(enabled = false) shouldBe false
    }

    test("a texture covers a blur of the same backdrop") {
      card { Modifier.cloudy(it, 6.dp).cloudy(it, Shift) } shouldLookLike
        card { Modifier.cloudy(it, Shift) }
    }

    test("a content blur before the texture blurs its result") {
      card { Modifier.cloudy(radius = 6.dp).cloudy(it, Shift) } shouldNotLookLike
        card { Modifier.cloudy(it, Shift) }
    }

    test("a texture hides the backdrop from the first frame below a layer") {
      // A corner in dp reads the density, also while the node records its layer.
      val shape = RoundedCornerShape(12.dp)
      withScene({
        BackdropScene { sky ->
          Box(Modifier.graphicsLayer()) {
            Box(
              Modifier.size(CARD_W.dp, CARD_H.dp)
                .cloudy(sky, Blue, fallback = Color.Blue, shape = shape),
            )
          }
        }
      }) {
        repeat(3) { pump(1) shouldLookLike card { Modifier.background(Color.Blue, shape) } }
      }
    }

    test("textures with the same shader and block are equal") {
      val block: ShiftUniforms.() -> Unit = { by(5f) }
      val sky = Sky()
      Modifier.cloudy(sky, Shift(block)) shouldBe Modifier.cloudy(sky, Shift(block))
      (Modifier.cloudy(sky, Shift(block)) == Modifier.cloudy(sky, Shift)) shouldBe false
      (Modifier.cloudy(sky, Shift) == Modifier.cloudy(sky, Shift, tint = Color.Red)) shouldBe false
    }
  })

private class ShiftUniforms : ShaderUniforms() {
  val by by uniform(0f)
}

private val Shift = MirageShader.imageFilter("shift", ::ShiftUniforms) { content, xy ->
  // Outside it would read transparent, which shows the fallback in cloudy and the backdrop in mirage.
  content.eval(clamp(xy + float2(0f, by), float2(0.5f, 0.5f), mirageResolution - 0.5f))
}

private fun fill(name: String, color: String) =
  MirageShader.imageFilter(name, ::ShiftUniforms, agsl = "half4 main(float2 xy) { return $color; }")

private val Blue = fill("blue", "half4(0.0, 0.0, 1.0, 1.0)")

private val Moving = fill("moving", "half4(fract(mirageTime), 0.0, 0.0, 1.0)")

private val White = fill("white", "half4(1.0)")

private val HalfBlue = fill("halfBlue", "half4(0.0, 0.0, 0.5, 0.5)")
