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
package com.skydoves.cloudy.internal

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import com.skydoves.cloudy.ExperimentalMirage
import com.skydoves.cloudy.MirageClock
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalMirage::class)
internal class PausedClockTest {
  @Test
  fun pauseKeepsTheMostRecentFixedValue() {
    val post = PostProcess(RectangleShape, Color.Unspecified, null)
    val node = EffectNode(MirageEffect, null, MirageClock.Fixed(2f), true, emptyList(), post, null)
    for (seconds in listOf(2f, 7f)) {
      node.update(MirageEffect, null, MirageClock.Fixed(seconds), true, emptyList(), post, null)
      assertEquals(seconds, node.resolveTime())
      node.update(MirageEffect, null, MirageClock.Paused, true, emptyList(), post, null)
      assertEquals(seconds, node.resolveTime())
    }
  }
}
