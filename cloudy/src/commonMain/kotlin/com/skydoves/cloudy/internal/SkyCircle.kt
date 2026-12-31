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

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.skydoves.cloudy.Sky

/**
 * Skies that show each other, on a platform where overlays draw the layer of their sky. The overlay that would
 * close the circle shows a capture instead, and all others still draw layers.
 *
 * Nothing tells there whether a change of the app changed a backdrop. So every one of them records again with any
 * change, and each time one has, the captured ones are captured again: the last of them to draw leaves captures of
 * them all as they are on the screen. Only one with other pixels than before is news for its overlay, or a change
 * beside the skies would take one more frame.
 */
internal class SkyCircle(val skies: Set<Sky>) {
  private val toDraw = LinkedHashSet<Sky>()

  /** The overlays that show a capture because of this circle. It ends with the last of them. */
  private val closers = LinkedHashSet<EffectNode>()

  fun join(node: EffectNode) {
    closers += node
  }

  fun leave(node: EffectNode) {
    if (closers.remove(node)) endIfOpen()
  }

  /** Lets the overlays that close the circle find out whether they still have to. */
  fun checkAgain() = closers.toList().forEach { it.invalidate() }

  /** Puts [skies], and the overlays of them that closed another circle, into this one. */
  fun takeOver() {
    val others = skies.mapNotNullTo(LinkedHashSet()) { sky -> sky.circle.takeIf { it !== this } }
    for (sky in skies) sky.circle = this
    for (other in others) {
      val moving = other.closers.filter { it.sky in skies }
      closers += moving
      other.closers -= moving.toSet()
      other.endIfOpen()
    }
  }

  private fun endIfOpen() {
    if (closers.isNotEmpty()) return
    for (sky in skies) if (sky.circle === this) sky.circle = null
  }

  /** How many more times a new capture may lead to another one, when several overlays show captures. */
  private var rounds = 0

  /** Called for each sky before the frame that shows a change of the app. */
  fun onChange(sky: Sky) {
    toDraw += sky
    rounds = skies.count { it.snapshots.samplesCaptures }
  }

  /** Called when an overlay shows a new capture of [sky], which the captures of the others may contain. */
  fun onNewCaptureShown(sky: Sky) {
    if (--rounds > 0) toDraw += skies.filter { it !== sky }
  }

  /** Called when [sky] is drawn. */
  fun DrawScope.onDrawn(sky: Sky) {
    if (!toDraw.remove(sky)) return
    for (captured in skies) {
      val layer = captured.backgroundLayer ?: continue
      val changed = with(captured.snapshots) { captureAgain(layer, captured.recordedVersion) }
      if (changed) {
        captured.changes++
        captured.snapshots.picture = Picture(captured, captured.changes, emptyMap())
      }
    }
  }
}

/**
 * Waits until no recording from before is left. A change is recorded by the end of the next frame, which the
 * second one from here tells for sure.
 */
internal suspend fun awaitNewRecordings() = repeat(2) { withFrameNanos { } }

/**
 * The skies that a layer of this one reaches, itself included, through overlays that draw the layer of another
 * sky.
 */
private fun Sky.reachedSkies(): Set<Sky> {
  val reached = linkedSetOf(this)
  val open = ArrayDeque(listOf(this))
  while (open.isNotEmpty()) {
    val inside = open.removeFirst().insiders ?: continue
    for (sky in inside.liveSkies()) if (reached.add(sky)) open += sky
  }
  return reached
}

/**
 * Whether drawing the layer of [sky] in this node would put a layer into itself, which no renderer comes back
 * from. That is so when the layer reaches a sky that this node is in the backdrop of. Puts those skies into a
 * [SkyCircle] then.
 */
internal fun EffectNode.wouldCloseCircle(sky: Sky): Boolean {
  val around = LinkedHashSet<Sky>()
  for ((holder, leftOutOf) in possibleHolders()) {
    val holding = (holder as? SkyRecorderNode)?.recordedSky ?: continue
    if (holding !in leftOutOf) around += holding
  }
  if (around.isEmpty()) return false
  val reached = sky.reachedSkies()
  if (around.none { it in reached }) return false
  // Some of them may only be reached from the circle. They cost a recording more with a change.
  val circle = sky.circle?.takeIf { it.skies == reached } ?: SkyCircle(reached)
  circle.takeOver()
  circle.join(this)
  return true
}
