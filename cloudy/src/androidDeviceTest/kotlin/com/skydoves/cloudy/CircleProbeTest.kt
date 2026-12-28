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

import android.util.Log
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

/** Temporary, for a measurement in CI. */
internal class CircleProbeTest {
  private var shown by mutableStateOf(true)
  private var color by mutableStateOf(Color.White)

  @Composable
  private fun Scene(skies: List<Sky>, outer: Boolean) = Box(Modifier.fillMaxSize()) {
    val around = if (outer) Modifier.sky(skies[2]) else Modifier
    Box(Modifier.fillMaxSize().then(around)) {
      for ((own, other) in listOf(skies[0] to skies[1], skies[1] to skies[0])) {
        Box(Modifier.fillMaxSize().sky(own).background(color)) {
          Box(Modifier.size(120.dp).cloudy(sky = other, radius = 12.dp, fallback = BlurFallback.CpuBlur))
        }
      }
      if (outer) {
        Box(
          Modifier.align(Alignment.Center).graphicsLayer().size(80.dp)
            .cloudy(sky = skies[2], radius = 12.dp, fallback = BlurFallback.CpuBlur),
        )
      }
    }
  }

  @Test(timeout = 1_500_000)
  fun probeCircle() {
    val onMain = InstrumentationRegistry.getInstrumentation()::runOnMainSync
    for (outer in listOf(true, false)) {
      for (change in listOf(false, true)) {
        var endless = 0
        val counts = mutableListOf<Long>()
        repeat(12) { launch ->
          val skies = List(3) { Sky() }
          onMain { shown = true }
          ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity {
              it.setContentView(ComposeView(it).apply { setContent { if (shown) Scene(skies, outer) } })
            }
            Thread.sleep(2000)
            if (change) onMain { color = if (color == Color.White) Color.Gray else Color.White }
            Thread.sleep(3000)
            val seen = (1..3).map {
              val before = skies.sumOf { it.contentVersion }
              Thread.sleep(1000)
              skies.sumOf { it.contentVersion } - before
            }
            if (seen.last() > 0) endless++
            counts += seen.last()
            // A loop would keep the activity from closing.
            onMain { shown = false }
            Thread.sleep(300)
          }
        }
        Log.i("PROBE", "SUM circle outer=$outer change=$change endless=$endless of 12, refreshes in the sixth second=$counts")
      }
    }
  }
}
