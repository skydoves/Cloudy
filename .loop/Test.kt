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

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** An app that shows what onStateChanged told it, in different places around the effect. */
internal class ReportedStateLoopTest {

  private val sky = Sky()
  private var reported by mutableStateOf<CloudyState>(CloudyState.Idle)
  private var white by mutableStateOf(false)
  private var stopped = true
  private var radius by mutableStateOf(20.dp)
  private var glassSize by mutableStateOf(100.dp)
  private var newest: CloudyState = CloudyState.Idle
  private val reports = AtomicInteger()

  private val onState: (CloudyState) -> Unit = {
    reports.incrementAndGet()
    newest = it
    if (!stopped) reported = it
  }

  /** Such as a spinner that shows while the state is Loading. */
  @Composable
  private fun Status(modifier: Modifier = Modifier, layer: Modifier = Modifier.graphicsLayer()) = Box(
    modifier.size(20.dp).then(layer)
      .drawBehind { drawRect(if (reported is CloudyState.Loading) Color.Red else Color.Green) },
  )

  /** Such as a preview of the result: something that looks different for each bitmap. */
  @Composable
  private fun Result(modifier: Modifier = Modifier, layer: Modifier = Modifier.graphicsLayer()) = Box(
    modifier.size(20.dp).then(layer).drawBehind {
      val bitmap = (reported as? CloudyState.Success.Captured)?.bitmap ?: return@drawBehind
      drawRect(Color(System.identityHashCode(bitmap) or (0xFF shl 24)))
    },
  )

  @Composable
  private fun Background() = Box(Modifier.fillMaxSize().background(if (white) Color.White else Color.Gray))

  @Composable
  private fun BoxScope.Glass(content: @Composable BoxScope.() -> Unit = {}) = Box(
    Modifier.align(Alignment.Center).size(glassSize)
      .cloudy(sky = sky, radius = radius, fallback = BlurFallback.CpuBlur, onStateChanged = onState),
    content = content,
  )

  private fun check(change: () -> Unit = { white = true }, content: @Composable () -> Unit) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    // The app hears nothing at first. A screen that never rests would keep launch() waiting.
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity { it.setContentView(ComposeView(it).apply { setContent(content) }) }
      Thread.sleep(2_000)
      instrumentation.runOnMainSync {
        stopped = false
        change()
      }
      val counts = List(5) {
        val versions = sky.contentVersion
        val before = reports.get()
        Thread.sleep(1_000)
        "${sky.contentVersion - versions}/${reports.get() - before}"
      }
      var last = ""
      instrumentation.runOnMainSync {
        stopped = true
        val bitmap = (newest as? CloudyState.Success.Captured)?.bitmap?.bitmap
        val green = bitmap?.let { AndroidColor.green(it.getPixel(it.width / 2, it.height / 2)) }
        last = "${newest.javaClass.simpleName}:$green"
      }
      android.util.Log.i("StateLoop", "refreshes/reports in each second: $counts, last $last")
    }
  }

  @Test
  fun statusBesideTheGlassInTheSky() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Status()
      Glass()
    }
  }

  @Test
  fun statusBesideTheGlass_radiusChanges() = check({ white = true; radius = 10.dp }) {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Status()
      Glass()
    }
  }

  @Test
  fun statusBesideTheGlass_sizeChanges() = check({ white = true; glassSize = 140.dp }) {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Status()
      Glass()
    }
  }

  @Test
  fun statusInTheBlurredContent_radiusChanges() = check({ white = true; radius = 10.dp }) {
    Box(
      Modifier.fillMaxSize()
        .cloudy(radius = radius, onStateChanged = onState),
    ) {
      Background()
      Status()
    }
  }

  @Test
  fun resultBesideTheGlassInTheSky() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Result()
      Glass()
    }
  }

  @Test
  fun resultBehindTheGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Result(Modifier.align(Alignment.Center).offset(x = 30.dp))
      Glass()
    }
  }

  @Test
  fun statusOnTheGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Glass { Status() }
    }
  }

  @Test
  fun statusOutsideTheSky() = check {
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().sky(sky)) { Background() }
      Glass()
      Status()
    }
  }

  @Test
  fun statusInTheBlurredContent() = check {
    Box(
      Modifier.fillMaxSize()
        .cloudy(radius = 20.dp, onStateChanged = onState),
    ) {
      Background()
      Status()
    }
  }

  @Test
  fun statusOfBlurredContentBehindAGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(
        Modifier.fillMaxSize()
          .cloudy(radius = 20.dp, onStateChanged = onState),
      ) { Background() }
      Status()
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  /** The same as above, but the app draws nothing of it. */
  @Test
  fun control_blurredContentBehindAGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  @Test
  fun control_blurredContentBehindAGlass_nobodyListens() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp)) { Background() }
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  @Test
  fun control_glass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Background()
      Glass()
    }
  }

  @Test
  fun resultInTheBlurredContent() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Background()
      Result()
    }
  }

  @Test
  fun resultOfBlurredContentBehindAGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Result()
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  @Test
  fun noLayer_statusInTheBlurredContent() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Background()
      Status(layer = Modifier)
    }
  }

  @Test
  fun noLayer_statusOfBlurredContentBehindAGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Status(layer = Modifier)
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  @Test
  fun noSky_statusBesideBlurredContent() = check {
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Status(layer = Modifier)
    }
  }

  @Test
  fun noLayer_resultInTheBlurredContent() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Background()
      Result(layer = Modifier)
    }
  }

  @Test
  fun noLayer_resultOfBlurredContentBehindAGlass() = check {
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Result(layer = Modifier)
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  @Test
  fun noSky_resultBesideBlurredContent() = check {
    Box(Modifier.fillMaxSize()) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Result(layer = Modifier)
    }
  }

  /** The same picture, but a new bitmap does not draw it again. */
  @Test
  fun derived_statusOfBlurredContentBehindAGlass() = check {
    val loading by androidx.compose.runtime.remember {
      androidx.compose.runtime.derivedStateOf { reported is CloudyState.Loading }
    }
    Box(Modifier.fillMaxSize().sky(sky)) {
      Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) { Background() }
      Box(Modifier.size(20.dp).graphicsLayer().drawBehind { drawRect(if (loading) Color.Red else Color.Green) })
      Box(Modifier.align(Alignment.Center).size(100.dp).cloudy(sky = sky, radius = 20.dp, fallback = BlurFallback.CpuBlur))
    }
  }

  /** Only something with a layer of its own changes in the blurred content. The blur has to end up bright. */
  @Test
  fun layerInContent_drawsSomethingElse() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Box(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawRect(if (white) Color.White else Color.Gray) })
    }
  }

  @Test
  fun layerInContent_changesItsAlpha() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Box(Modifier.fillMaxSize().background(Color.Gray))
      Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (white) 1f else 0f }.background(Color.White))
    }
  }

  @Test
  fun control_noLayerInContent() = check {
    Box(Modifier.fillMaxSize().cloudy(radius = 20.dp, onStateChanged = onState)) {
      Box(Modifier.fillMaxSize().drawBehind { drawRect(if (white) Color.White else Color.Gray) })
    }
  }
}
