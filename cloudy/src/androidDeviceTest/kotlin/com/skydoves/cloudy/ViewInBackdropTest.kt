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

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.core.app.ActivityScenario
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.skydoves.cloudy.internal.mayHoldViews
import org.junit.Assert.assertEquals
import org.junit.Test

/** A capture that runs the drawing again must notice every View, or the glass would not show it. */
@SdkSuppress(minSdkVersion = 29, maxSdkVersion = 30) // Only these versions ask.
internal class ViewInBackdropTest {

  private var shown by mutableStateOf(false)

  private fun onMain(block: () -> Unit) =
    InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

  /** Shows [content] in a sky with a glass, and lets [content] add and remove its View. */
  private fun assertNoticed(content: @Composable () -> Unit) {
    ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
      lateinit var root: ComposeView
      scenario.onActivity {
        root = ComposeView(it)
        it.setContentView(
          root.apply {
            setContent {
              val sky = remember { Sky() }
              Box(Modifier.fillMaxSize().background(Color.White).sky(sky)) {
                content()
                Box(Modifier.graphicsLayer().size(90.dp).cloudy(sky, radius = 8.dp))
              }
            }
          },
        )
      }
      val seen = mutableListOf<Boolean>()
      for (show in listOf(false, true, false, true)) {
        onMain { shown = show }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(300)
        onMain { seen += mayHoldViews((root as ViewGroup).getChildAt(0)) }
      }
      assertEquals(listOf(false, true, false, true), seen)
    }
  }

  @Composable
  private fun PlainView() = AndroidView(::View, Modifier.size(40.dp))

  @Test
  fun viewInTheBackdrop() = assertNoticed { if (shown) PlainView() }

  @Test
  fun viewBelowLayers() = assertNoticed {
    Box(Modifier.graphicsLayer { alpha = 0.5f }) {
      Box(Modifier.clip(RectangleShape).graphicsLayer()) { if (shown) PlainView() }
    }
  }

  @Test
  fun viewInAListItem() = assertNoticed {
    LazyColumn(Modifier.fillMaxSize()) {
      items(if (shown) 3 else 0) { PlainView() }
    }
  }

  @Test
  fun viewBehindAnotherGlass() = assertNoticed {
    val inner = remember { Sky() }
    Box(Modifier.offset(50.dp, 50.dp).size(200.dp).sky(inner)) {
      if (shown) PlainView()
      Box(Modifier.graphicsLayer().size(60.dp).cloudy(inner, radius = 8.dp))
    }
  }
}
