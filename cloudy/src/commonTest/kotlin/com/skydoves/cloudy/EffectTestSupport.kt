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

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Drives a composition that emits no nodes, so effects can be tested without a host view. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EffectComposition(
  private val scope: TestScope,
  private val clock: BroadcastFrameClock,
  private val composition: Composition,
) {
  /** Applies pending snapshot writes and runs the resulting recomposition and its effects. */
  fun recompose() {
    Snapshot.sendApplyNotifications()
    scope.runCurrent()
    clock.sendFrame(0L)
    scope.runCurrent()
  }

  fun dispose() = composition.dispose()
}

/** Composes [content], runs [block] against it, then disposes everything. */
internal fun runEffectTest(content: @Composable () -> Unit, block: EffectComposition.() -> Unit) =
  runTest {
    val clock = BroadcastFrameClock()
    val recomposer = Recomposer(coroutineContext + clock)
    launch(clock) { recomposer.runRecomposeAndApplyChanges() }
    val composition = Composition(NodelessApplier(), recomposer)
    try {
      composition.setContent(content)
      EffectComposition(this, clock, composition).block()
    } finally {
      composition.dispose()
      recomposer.cancel()
    }
  }

private class NodelessApplier : AbstractApplier<Unit>(Unit) {
  override fun insertTopDown(index: Int, instance: Unit) = Unit
  override fun insertBottomUp(index: Int, instance: Unit) = Unit
  override fun remove(index: Int, count: Int) = Unit
  override fun move(from: Int, to: Int, count: Int) = Unit
  override fun onClear() = Unit
}
