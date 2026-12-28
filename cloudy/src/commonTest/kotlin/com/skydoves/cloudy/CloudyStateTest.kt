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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class CloudyStateTest {

  @Test
  fun appliedAndColorOverlay_areSuccess() {
    val states: List<CloudyState> =
      listOf(CloudyState.Success.Applied, CloudyState.Success.ColorOverlay)
    assertTrue(states.all { it is CloudyState.Success })
  }

  @Test
  fun unfinishedAndFailedStates_areNotSuccess() {
    val states: List<CloudyState> =
      listOf(CloudyState.Idle, CloudyState.Loading, CloudyState.Error(RuntimeException()))
    assertFalse(states.any { it is CloudyState.Success })
  }

  /** Code written for the old names must keep matching what the library reports now. */
  @Suppress("DEPRECATION")
  @Test
  fun formerNames_matchTheRenamedStates() {
    val states: List<CloudyState> = listOf(
      CloudyState.Idle,
      CloudyState.Success.ColorOverlay,
      CloudyState.Loading,
      CloudyState.Success.Applied,
    )
    assertSame(CloudyState.Nothing, states[0])
    assertSame(CloudyState.Success.Scrim, states[1])

    fun byValue(state: CloudyState) = when (state) {
      CloudyState.Nothing -> "nothing"
      CloudyState.Success.Scrim -> "scrim"
      else -> "other"
    }

    fun byType(state: CloudyState) = when (state) {
      is CloudyState.Nothing -> "nothing"
      is CloudyState.Success.Scrim -> "scrim"
      else -> "other"
    }
    val expected = listOf("nothing", "scrim", "other", "other")
    assertEquals(expected, states.map(::byValue))
    assertEquals(expected, states.map(::byType))
  }

  /** The effect node skips `onStateChanged` for an equal state, so equality decides what is reported. */
  @Test
  fun errorStates_compareByThrowable() {
    val throwable = RuntimeException("first")
    assertEquals(CloudyState.Error(throwable), CloudyState.Error(throwable))
    assertNotEquals(
      CloudyState.Error(throwable),
      CloudyState.Error(RuntimeException("second")),
    )
  }
}
