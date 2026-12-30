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

import android.util.Log
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/** A screen that never changes draws no frames, with glasses deep inside their own sky. */
internal class RestFromTheStartTest {
  private enum class Place { TwoLayers, ThreeLayers, LazyItem, LazyItemInALayer, ManyLazyItems }

  private enum class Glass { None, Overlay, Blur, Mirage, Texture }

  private var shown by mutableStateOf(true)
  private var skyVersion: () -> Long = { 0 }

  private fun Modifier.glass(glass: Glass, sky: Sky): Modifier = when (glass) {
    Glass.None -> this
    Glass.Overlay -> cloudy(sky = sky, radius = 12.dp)
    Glass.Blur -> cloudy(sky = sky, radius = 12.dp, fallback = BlurFallback.CpuBlur)
    Glass.Mirage -> marked(sky)
    Glass.Texture -> markedTexture(sky)
  }

  @Composable
  private fun Screen(place: Place, glass: Glass) {
    val sky = remember { Sky() }.also { skyVersion = { it.contentVersion } }
    val layer = Modifier.graphicsLayer()
    val card = Modifier.size(100.dp).glass(glass, sky)
    Box(Modifier.fillMaxSize().sky(sky)) {
      Canvas(Modifier.fillMaxSize()) { drawRect(Color.Gray) }
      when (place) {
        Place.TwoLayers -> Box(Modifier.align(Alignment.Center).then(layer)) {
          Box(layer.then(card))
        }

        Place.ThreeLayers -> Box(Modifier.align(Alignment.Center).then(layer)) {
          Box(layer) { Box(layer.then(card)) }
        }

        Place.LazyItem -> LazyColumn(Modifier.fillMaxSize()) {
          items(3) {
            Box(
              if (it ==
                1
              ) {
                card
              } else {
                Modifier.size(100.dp)
              },
            )
          }
        }

        Place.LazyItemInALayer -> LazyColumn(Modifier.fillMaxSize().then(layer)) {
          items(3) { Box(layer.then(card)) }
        }

        Place.ManyLazyItems -> LazyColumn(Modifier.fillMaxSize()) {
          items(30) { Box(Modifier.fillMaxWidth().height(80.dp).glass(glass, sky)) }
        }
      }
    }
  }

  @Test(timeout = 1_500_000)
  fun nothingEverChanges() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val onMain = instrumentation::runOnMainSync
    val endless = mutableListOf<String>()
    for (glass in Glass.entries) {
      for (place in Place.entries) {
        onMain { shown = true }
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
          var frames = 0
          scenario.onActivity {
            it.setContentView(
              ComposeView(it).apply {
                setContent { if (shown) Screen(place, glass) }
              },
            )
            it.window.decorView.viewTreeObserver.addOnDrawListener(
              ViewTreeObserver.OnDrawListener {
                frames++
              },
            )
          }
          Thread.sleep(3000)
          var before = 0
          var version = 0L
          onMain {
            before = frames
            version = skyVersion()
          }
          Thread.sleep(10_000)
          onMain {
            Log.i(
              "PROBE",
              "REST $glass $place first3s=$before next10s=${frames - before} refreshes=${skyVersion() - version}",
            )
            if (frames != before) endless += "$glass $place ${frames - before}"
            shown = false
          }
          Thread.sleep(200)
        }
      }
    }
    assertEquals("frames of a still screen", emptyList<String>(), endless)
  }

  /** A list that was scrolled without a finger, and then left alone. */
  @Test(timeout = 1_500_000)
  fun afterAScroll() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val onMain = instrumentation::runOnMainSync
    for (glass in Glass.entries) {
      val list = androidx.compose.foundation.lazy.LazyListState()
      onMain { shown = true }
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        var frames = 0
        scenario.onActivity {
          it.setContentView(
            ComposeView(it).apply {
              setContent {
                if (shown) {
                  val sky = remember { Sky() }.also { skyVersion = { it.contentVersion } }
                  Box(Modifier.size(200.dp).sky(sky)) {
                    LazyColumn(Modifier.fillMaxSize(), list) {
                      items(200) { Box(Modifier.size(80.dp, 40.dp).glass(glass, sky)) }
                    }
                  }
                }
              }
            },
          )
          it.window.decorView.viewTreeObserver.addOnDrawListener(
            ViewTreeObserver.OnDrawListener {
              frames++
            },
          )
        }
        Thread.sleep(1500)
        repeat(12) {
          onMain { list.dispatchRawDelta(60f) }
          Thread.sleep(33)
        }
        Thread.sleep(3000)
        val seen = (1..6).map {
          var before = 0
          var version = 0L
          onMain {
            before = frames
            version = skyVersion()
          }
          Thread.sleep(10_000)
          var line = ""
          onMain { line = "${frames - before}/${skyVersion() - version}" }
          line
        }
        onMain {
          Log.i(
            "PROBE",
            "SCROLLED $glass at=${list.firstVisibleItemIndex} frames/refreshes per 10 s: $seen",
          )
          shown = false
        }
        Thread.sleep(200)
      }
    }
  }
}
