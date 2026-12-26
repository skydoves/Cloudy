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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.skydoves.cloudy.internal.SkySnapshotCache
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Covers the suspending capture, which only runs below API 28. */
internal class SkySnapshotCacheTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private var tick by mutableStateOf(0)

  /** Content version to capture scale. */
  private var request by mutableStateOf(1L to 1)

  @Volatile
  private var returned = emptyList<Pair<Pair<Long, Int>, Long?>>()

  @Test
  fun returningToAScale_doesNotServeTheContentItLastCaptured() {
    composeTestRule.setContent {
      val scope = rememberCoroutineScope()
      val context = LocalGraphicsContext.current
      val layer = rememberGraphicsLayer()
      val cache = remember {
        SkySnapshotCache(invalidateOverlays = { tick++ }, requestRefresh = {})
          .also { it.attach(scope, context) }
      }
      Box(
        Modifier.size(40.dp).drawBehind {
          tick
          val (version, scale) = request
          layer.record { drawRect(Color.Red) }
          val snapshot = with(cache) { obtain(layer, version, scale) }
          returned = returned + (request to snapshot?.version)
        },
      )
    }
    awaitCapture(1L to 1)
    awaitCapture(2L to 4)
    awaitCapture(2L to 1)

    val stale = returned.filter { (asked, version) -> asked == (2L to 1) && version == 1L }
    assertTrue("served content of version 1 for version 2: $returned", stale.isEmpty())
  }

  private fun awaitCapture(next: Pair<Long, Int>) {
    request = next
    composeTestRule.waitUntil(5_000) { returned.lastOrNull() == next to next.first }
  }
}
