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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import com.skydoves.cloudy.internal.offsetOnScreen
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

/**
 * A glass in a popup or a dialog shows the part of the sky that lies behind it. The glass stands on
 * black and changes nothing, so the scene looks as if it was not there.
 */
internal class PopupBackdropRasterTest :
  FunSpec({

    test("a window without a position on the screen gives no offset") {
      offsetOnScreen(Offset(9f, 7f), Offset(4f, 1f)) shouldBe Offset(5f, 6f)
      offsetOnScreen(Offset.Unspecified, Offset(4f, 1f)) shouldBe null
      offsetOnScreen(Offset(9f, 7f), Offset.Unspecified) shouldBe null
    }

    val glasses: Map<String, (Sky) -> Modifier> = mapOf(
      "cloudy" to { sky -> Modifier.cloudy(sky, radius = 0.dp) },
      "mirage" to { sky -> Modifier.mirage(sky) { filter(Same) } },
    )

    for ((name, glass) in glasses) {
      test("$name in a popup shows what is behind it, also after the popup moved") {
        var place by mutableStateOf(IntOffset(31, 47))
        val covered = withScene({ Backdrop() }) { pump(3) }
        withScene({ Backdrop { sky -> Popup(offset = place) { Card(glass(sky)) } } }) {
          pump(3).contentEquals(covered) shouldBe true
          place = IntOffset(83, 102)
          pump(3).contentEquals(covered) shouldBe true
        }
      }

      test("$name in a popup follows a backdrop that changes without a scroll") {
        var bar by mutableStateOf(20f)
        val moved = withScene({ Backdrop(bar = { 70f }) }) { pump(3) }
        withScene({
          Backdrop(bar = { bar }) { sky -> Popup(offset = IntOffset(31, 47)) { Card(glass(sky)) } }
        }) {
          pump(3)
          bar = 70f
          pump(3).contentEquals(moved) shouldBe true
        }
      }

      test("$name in a dialog shows what is behind it") {
        val covered = withScene({ Backdrop() }) { pump(3) }
        withScene({
          Backdrop { sky ->
            Dialog({}, DialogProperties(scrimColor = Color.Transparent)) { Card(glass(sky)) }
          }
        }) {
          // The dialog fades in first.
          pump(60)
          pump(3).contentEquals(covered) shouldBe true
        }
      }
    }
  })

@Composable
private fun Backdrop(bar: () -> Float = { 0f }, glass: @Composable (Sky) -> Unit = {}) {
  val sky = rememberSky()
  Box(Modifier.size(SURFACE.dp).background(Color.Gray)) {
    Box(Modifier.padding(start = 5.dp, top = 9.dp).size(220.dp).sky(sky)) {
      Stripes()
      Canvas(Modifier.fillMaxSize()) {
        drawRect(Color.Red, Offset(0f, bar()), Size(size.width, 15f))
      }
    }
    glass(sky)
  }
}

@Composable
private fun Card(glass: Modifier) = Box(Modifier.size(70.dp).background(Color.Black).then(glass))

private class PopupUniforms : ShaderUniforms()

private val Same = MirageShader.imageFilter("same", ::PopupUniforms) { content, xy ->
  content.eval(xy)
}
