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
import kotlin.test.assertTrue

internal class CloudyStateTest {

  @Test
  fun appliedAndScrim_areSuccess() {
    val states: List<CloudyState> = listOf(CloudyState.Success.Applied, CloudyState.Success.Scrim)
    assertTrue(states.all { it is CloudyState.Success })
  }

  @Test
  fun unfinishedAndFailedStates_areNotSuccess() {
    val states: List<CloudyState> =
      listOf(CloudyState.Nothing, CloudyState.Loading, CloudyState.Error(RuntimeException()))
    assertFalse(states.any { it is CloudyState.Success })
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
