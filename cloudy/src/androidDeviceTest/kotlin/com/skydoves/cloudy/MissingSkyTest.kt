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

import android.os.Build
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections

/** A glass whose sky is not on the screen, such as one that is shown before the background. */
internal class MissingSkyTest {

  /** An app that draws the state it is told must not redraw forever. */
  @Test
  fun reportsOnlyThePendingCpuBlur() = repeat(LAUNCHES) { launch ->
    val cpu = Build.VERSION.SDK_INT < 31 && launch % 2 == 0
    val fallback = if (cpu) BlurFallback.CpuBlur else BlurFallback.ColorOverlay()
    val states = Collections.synchronizedList(mutableListOf<CloudyState>())
    var shown by mutableStateOf<CloudyState?>(null)
    val sky = Sky()
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      scenario.onActivity {
        it.setContentView(
          ComposeView(it).apply {
            setContent {
              Box(
                Modifier.size(100.dp)
                  .drawBehind { if (shown != null) drawRect(Color.Red) }
                  .cloudy(sky = sky, radius = 10.dp, fallback = fallback) { state ->
                    states += state
                    // Ends the loop that this looks for, or the screen could not close.
                    if (states.size < ENOUGH) shown = state
                  },
              )
            }
          },
        )
      }
      val deadline = SystemClock.uptimeMillis() + 10_000
      while (cpu && states.isEmpty() && SystemClock.uptimeMillis() < deadline) Thread.sleep(50)
      Thread.sleep(SETTLE_MS)
      InstrumentationRegistry.getInstrumentation().runOnMainSync {
        val expected = if (cpu) listOf(CloudyState.Loading) else emptyList()
        assertEquals("launch $launch: $states", expected, states.toList())
      }
    }
  }

  private companion object {
    const val LAUNCHES = 5
    const val ENOUGH = 20
    const val SETTLE_MS = 1_000L
  }
}
