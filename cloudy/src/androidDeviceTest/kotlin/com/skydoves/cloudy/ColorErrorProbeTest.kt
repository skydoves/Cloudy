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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import kotlin.math.abs

/** How far the colors of a glass are from what the guide expects. Temporary. */
internal class ColorErrorProbeTest {
  @Test
  fun errors() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val gray = mutableIntStateOf(20)
    val red = Color.Red.copy(alpha = 0.25f)
    for (layered in listOf(false, true)) {
      ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
        lateinit var root: android.view.View
        scenario.onActivity {
          it.setContentView(
            ComposeView(it).apply {
              root = this
              setContent {
                val sky = remember { Sky() }
                Box(Modifier.fillMaxSize().sky(sky)) {
                  // Three bands of other steps, as the frame number has them.
                  Canvas(Modifier.fillMaxSize()) {
                    for (band in 0..2) {
                      val v = 20 + (gray.intValue - 20 + band * 100) % 220
                      drawRect(
                        Color(v, v, v),
                        Offset(0f, band * 100.dp.toPx()),
                        Size(size.width, 100.dp.toPx()),
                      )
                    }
                  }
                  val layer = if (layered) Modifier.graphicsLayer() else Modifier
                  val tall = layer.size(90.dp, 300.dp)
                  Box(
                    Modifier.offset(10.dp).then(tall).cloudy(
                      sky = sky,
                      radius = 12.dp,
                      tint = red,
                      fallback = BlurFallback.CpuBlur,
                    ),
                  )
                  Box(
                    Modifier.offset(110.dp).then(tall).cloudy(
                      sky = sky,
                      radius = 12.dp,
                      fallback = BlurFallback.ColorOverlay(red),
                      tint = red,
                    ),
                  )
                  Box(Modifier.offset(210.dp).then(tall).marked(sky))
                }
              }
            },
          )
        }
        val worst = Array(3) { IntArray(3) }
        for (step in 0..10) {
          instrumentation.runOnMainSync { gray.intValue = 20 + 20 * step }
          Thread.sleep(700)
          val picture = instrumentation.uiAutomation.takeScreenshot()
          val at = IntArray(2)
          instrumentation.runOnMainSync { root.getLocationOnScreen(at) }
          val density = root.resources.displayMetrics.density
          for (band in 0..2) {
            val b = 20 + (20 * step + band * 100) % 220
            for (glass in 0..2) {
              val pixel = picture.getPixel(
                at[0] + ((55 + 100 * glass) * density).toInt(),
                at[1] + ((50 + 100 * band) * density).toInt(),
              )
              val expected = if (glass <
                2
              ) {
                intArrayOf((b * 0.75f + 63.75f).toInt(), (b * 0.75f).toInt())
              } else {
                intArrayOf(
                  (
                    b *
                      0.5f +
                      63.75f
                    ).toInt(),
                  (b * 0.5f).toInt(),
                )
              }
              val seen =
                intArrayOf(android.graphics.Color.red(pixel), android.graphics.Color.green(pixel))
              for (c in 0..1) worst[glass][c] = maxOf(worst[glass][c], abs(seen[c] - expected[c]))
              worst[glass][2] = maxOf(worst[glass][2], abs(seen[0] - seen[1] - 64))
            }
          }
        }
        Log.i(
          "PROBE",
          "ERRORS api=${android.os.Build.VERSION.SDK_INT} layered=$layered " +
            "blur=${worst[0].toList()} overlay=${worst[1].toList()} " +
            "mark=${worst[2].toList()} (red, green, difference)",
        )
      }
    }
  }
}
