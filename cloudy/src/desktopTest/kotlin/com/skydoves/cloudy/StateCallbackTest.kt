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
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.ReusableContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe

/** Every user of a node hears of its state, not only the first one. */
internal class StateCallbackTest :
  FunSpec({

    test("a lazy list item that reuses the node of another one hears of its state") {
      val reports = mutableListOf<Pair<String, CloudyState>>()
      var item by mutableStateOf("first")
      withScene(
        content = {
          // What a lazy list does with an item that scrolled away.
          val current = item
          ReusableContent(current) {
            Box(Modifier.size(50.dp).cloudy(radius = 10.dp) { reports += current to it })
          }
        },
      ) {
        pump(2)
        item = "second"
        pump(2)
      }
      reports.shouldContainExactly(
        "first" to CloudyState.Success.Applied,
        "second" to CloudyState.Success.Applied,
      )
    }

    test("a reused node does not report the blur of the item before it") {
      val reports = mutableListOf<Pair<String, CloudyState>>()
      var item by mutableStateOf("recorded")
      withScene(
        content = {
          val recorded = rememberSky()
          val empty = rememberSky() // No Modifier.sky records it.
          Box(Modifier.size(50.dp).sky(recorded)) { Stripes() }
          val current = item
          ReusableContent(current) {
            val sky = if (current == "recorded") recorded else empty
            Box(Modifier.size(50.dp).cloudy(sky, radius = 10.dp) { reports += current to it })
          }
        },
      ) {
        pump(3)
        item = "empty"
        pump(3)
      }
      reports.last { it.first == "recorded" }.second shouldBe CloudyState.Success.Applied
      reports.none { it.first == "empty" && it.second is CloudyState.Success } shouldBe true
    }

    test("a listener hears the current state once per subscription") {
      val reports = mutableListOf<CloudyState>()
      val same: (CloudyState) -> Unit = { reports += it }
      var listener by mutableStateOf(same)
      withScene(content = { Box(Modifier.size(64.dp).cloudy(2.dp, onStateChanged = listener)) }) {
        pump(4)
        repeat(5) { i ->
          reports.size shouldBe i + 1
          listener = IgnoreState
          pump(5)
          reports.size shouldBe i + 1
          listener = same
          pump(5)
          reports.size shouldBe i + 2
          listener = { reports += it }
          pump(5)
          reports.size shouldBe i + 2
          reports.last() shouldBe CloudyState.Success.Applied
        }
      }
    }

    test("recomposing a callback does not report the same state forever") {
      var serial by mutableIntStateOf(0)
      val seen = mutableListOf<CloudyState>()
      withScene(content = {
        val current = serial
        Box(
          Modifier.size(64.dp).cloudy(2.dp, onStateChanged = { state ->
            seen += state
            if (current < 80) serial = current + 1
          }).background(Color.Red),
        )
      }) {
        pump(5)
        val requests = (1..30).count { wantsFrame.also { if (it) pump(1) } }
        seen shouldBe listOf(CloudyState.Success.Applied)
        requests shouldBe 0
        wantsFrame shouldBe false
      }
    }

    test("a callback that comes after the first blur hears of its state") {
      val reports = mutableListOf<CloudyState>()
      var callback by mutableStateOf<(CloudyState) -> Unit>(IgnoreState)
      withScene(
        content = {
          Box(Modifier.size(50.dp).cloudy(radius = 10.dp, onStateChanged = callback))
        },
      ) {
        pump(2)
        callback = { reports += it }
        pump(2)
      }
      reports.shouldContainExactly(CloudyState.Success.Applied)
    }
  })
